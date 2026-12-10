package com.taskmanager.android;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class ReminderEngine {
    static final String DUE = "com.taskmanager.android.DUE";
    static final String REMIND = "com.taskmanager.android.REMIND";
    static final String PREVIEW = "com.taskmanager.android.PREVIEW";
    static final String COMPLETE = "com.taskmanager.android.COMPLETE";
    static final String IGNORE = "com.taskmanager.android.IGNORE";
    private static final String PREVIEW_CHANNEL = "previews_v1";
    private ReminderEngine() { }

    static synchronized void save(Context context, Task task) {
        TaskDatabase db = new TaskDatabase(context);
        if (task.id != 0) {
            cancel(context, DUE, task.id);
            cancel(context, PREVIEW, task.id);
            notifications(context).cancel(-(int) task.id);
        }
        task.previewFor = 0;
        long now = System.currentTimeMillis();
        LocalDate today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate();
        LocalDate start = LocalDate.parse(task.startDate);
        LocalDate firstDay = start.isAfter(today) ? start : today;
        long beforeDay = firstDay.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1;
        task.nextDue = Recurrence.nextAfter(task, beforeDay);
        db.saveTask(task);
        db.close();
        refresh(context);
    }

    static synchronized void end(Context context, long taskId) {
        TaskDatabase db = new TaskDatabase(context);
        cancel(context, DUE, taskId);
        cancel(context, PREVIEW, taskId);
        notifications(context).cancel(-(int) taskId);
        for (Occurrence o : db.pending()) {
            if (o.taskId == taskId) {
                cancel(context, REMIND, o.id);
                notifications(context).cancel((int) o.id);
            }
        }
        db.endTask(taskId);
        db.close();
    }

    static synchronized void treat(Context context, long occurrenceId, String status) {
        TaskDatabase db = new TaskDatabase(context);
        Occurrence o = db.occurrence(occurrenceId);
        if (o != null && "PENDING".equals(o.status)) {
            db.treat(occurrenceId, status);
            cancel(context, REMIND, occurrenceId);
            notifications(context).cancel((int) occurrenceId);
        }
        db.close();
    }

    static synchronized boolean completeNext(Context context, long taskId, long expectedDue) {
        TaskDatabase db = new TaskDatabase(context);
        long occurrenceId;
        try {
            occurrenceId = db.completeNextOccurrence(taskId, expectedDue, System.currentTimeMillis());
        } finally {
            db.close();
        }
        if (occurrenceId == 0) return false;
        cancel(context, DUE, taskId);
        cancel(context, PREVIEW, taskId);
        cancel(context, REMIND, occurrenceId);
        notifications(context).cancel(-(int) taskId);
        notifications(context).cancel((int) occurrenceId);
        refresh(context);
        return true;
    }

    static synchronized void refresh(Context context) {
        TaskDatabase db = new TaskDatabase(context);
        long now = System.currentTimeMillis();
        Set<Long> created = new HashSet<>();
        for (Task task : db.tasks()) {
            int count = 0;
            while (task.nextDue > 0 && count++ < 1000) {
                Occurrence existing = db.occurrenceAt(task.id, task.nextDue);
                if (existing != null && !"PENDING".equals(existing.status)) {
                    task.previewFor = 0;
                    task.nextDue = Recurrence.nextAfter(task, task.nextDue);
                    continue;
                }
                if (task.nextDue > now) break;
                cancel(context, PREVIEW, task.id);
                notifications(context).cancel(-(int) task.id);
                task.previewFor = 0;
                Occurrence o = db.createOccurrence(task, task.nextDue, now);
                if (o != null) created.add(o.id);
                task.nextDue = Recurrence.nextAfter(task, task.nextDue);
            }
            if (task.nextDue > 0) schedule(context, DUE, task.id, task.nextDue);
            if (task.nextDue > 0 && task.leadMinutes > 0 && task.previewFor != task.nextDue) {
                long previewAt = task.nextDue - task.leadMinutes * 60_000L;
                if (previewAt <= now) {
                    if (canNotify(context)) {
                        notifyPreview(context, task);
                        task.previewFor = task.nextDue;
                    }
                } else schedule(context, PREVIEW, task.id, previewAt);
            }
            db.saveTask(task);
        }
        List<Occurrence> pending = db.pending();
        for (Occurrence o : pending) {
            if (created.contains(o.id) || o.nextReminder <= now) {
                notifyOccurrence(context, o);
                long next = now + o.repeatMinutes * 60_000L;
                db.setNextReminder(o.id, next);
                schedule(context, REMIND, o.id, next);
            } else {
                schedule(context, REMIND, o.id, o.nextReminder);
            }
        }
        db.close();
    }

    static synchronized void timezoneChanged(Context context) {
        TaskDatabase db = new TaskDatabase(context);
        long now = System.currentTimeMillis();
        LocalDate today = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate();
        long beforeToday = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() - 1;
        for (Task task : db.tasks()) {
            cancel(context, DUE, task.id);
            cancel(context, PREVIEW, task.id);
            notifications(context).cancel(-(int) task.id);
            task.nextDue = Recurrence.nextAfter(task, beforeToday);
            task.previewFor = 0;
            db.saveTask(task);
        }
        db.close();
        refresh(context);
    }

    static synchronized void remind(Context context, long occurrenceId) {
        TaskDatabase db = new TaskDatabase(context);
        Occurrence o = db.occurrence(occurrenceId);
        if (o != null && "PENDING".equals(o.status)) {
            long now = System.currentTimeMillis();
            if (o.nextReminder <= now) {
                notifyOccurrence(context, o);
                long next = now + o.repeatMinutes * 60_000L;
                db.setNextReminder(o.id, next);
                schedule(context, REMIND, o.id, next);
            } else schedule(context, REMIND, o.id, o.nextReminder);
        }
        db.close();
    }

    private static void notifyOccurrence(Context context, Occurrence o) {
        if (!canNotify(context)) return;
        NotificationManager manager = notifications(context);
        String channelId = mainChannel(context, o);
        Intent open = new Intent(context, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent content = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(o.title)
                .setContentText(o.notes == null || o.notes.isEmpty() ? "Pendência aguardando sua ação" : o.notes)
                .setCategory("ALARM".equals(o.soundMode) ? Notification.CATEGORY_ALARM : Notification.CATEGORY_REMINDER)
                .setContentIntent(content)
                .setAutoCancel(false)
                .setOnlyAlertOnce(false)
                .addAction(new Notification.Action.Builder(null, "Concluir", action(context, COMPLETE, o.id)).build())
                .addAction(new Notification.Action.Builder(null, "Ignorar", action(context, IGNORE, o.id)).build())
                .build();
        manager.notify((int) o.id, notification);
    }

    private static void notifyPreview(Context context, Task task) {
        if (!canNotify(context)) return;
        NotificationManager manager = notifications(context);
        NotificationChannel channel = new NotificationChannel(PREVIEW_CHANNEL, "Avisos prévios", NotificationManager.IMPORTANCE_DEFAULT);
        manager.createNotificationChannel(channel);
        Intent open = new Intent(context, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent content = PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, PREVIEW_CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Em " + task.leadMinutes + " min: " + task.title)
                .setContentText("Próxima tarefa às " + String.format(java.util.Locale.getDefault(), "%02d:%02d", task.hour, task.minute))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setContentIntent(content)
                .setAutoCancel(true)
                .build();
        manager.notify(-(int) task.id, notification);
    }

    private static boolean canNotify(Context context) {
        return Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private static String mainChannel(Context context, Occurrence o) {
        String mode = o.soundMode == null ? "NOTIFICATION" : o.soundMode;
        String id = "main_" + mode.toLowerCase(java.util.Locale.ROOT) + "_v1";
        Uri sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
        int usage = AudioAttributes.USAGE_NOTIFICATION;
        int importance = NotificationManager.IMPORTANCE_HIGH;
        String name = "Pendências · som de notificação";
        if ("SILENT".equals(mode)) {
            sound = null;
            importance = NotificationManager.IMPORTANCE_DEFAULT;
            name = "Pendências · sem som";
        } else if ("ALARM".equals(mode)) {
            sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            usage = AudioAttributes.USAGE_ALARM;
            name = "Pendências · som de alarme";
        } else if ("CUSTOM".equals(mode) && o.soundUri != null && !o.soundUri.isEmpty()) {
            sound = Uri.parse(o.soundUri);
            id = "main_custom_" + Integer.toHexString(o.soundUri.hashCode());
            name = "Pendências · toque escolhido";
        }
        NotificationManager manager = notifications(context);
        if (manager.getNotificationChannel(id) == null) {
            NotificationChannel channel = new NotificationChannel(id, name, importance);
            channel.setSound(sound, new AudioAttributes.Builder().setUsage(usage).build());
            if ("SILENT".equals(mode)) channel.enableVibration(false);
            manager.createNotificationChannel(channel);
        }
        return id;
    }

    private static NotificationManager notifications(Context context) {
        return (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    private static void schedule(Context context, String action, long id, long at) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        PendingIntent intent = alarmIntent(context, action, id, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        long when = Math.max(System.currentTimeMillis() + 1000, at);
        if (Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, intent);
                return;
            } catch (SecurityException ignored) { }
        }
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, intent);
    }

    private static void cancel(Context context, String action, long id) {
        PendingIntent intent = alarmIntent(context, action, id, PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (intent != null) {
            ((AlarmManager) context.getSystemService(Context.ALARM_SERVICE)).cancel(intent);
            intent.cancel();
        }
    }

    private static PendingIntent action(Context context, String action, long id) {
        return alarmIntent(context, action, id, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent alarmIntent(Context context, String action, long id, int flags) {
        Intent intent = new Intent(context, AlarmReceiver.class).setAction(action)
                .setData(Uri.parse("taskmanager://" + action + "/" + id));
        return PendingIntent.getBroadcast(context, 0, intent, flags);
    }
}
