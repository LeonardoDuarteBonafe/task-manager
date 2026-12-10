package com.taskmanager.android;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;

final class TaskDatabase extends SQLiteOpenHelper {
    TaskDatabase(Context context) { super(context, "taskmanager.db", null, 2); }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE tasks (id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, notes TEXT NOT NULL, recurrence TEXT NOT NULL, weekdays INTEGER NOT NULL, start_date TEXT NOT NULL, end_date TEXT, hour INTEGER NOT NULL, minute INTEGER NOT NULL, repeat_minutes INTEGER NOT NULL, lead_minutes INTEGER NOT NULL DEFAULT 30, sound_mode TEXT NOT NULL DEFAULT 'NOTIFICATION', sound_uri TEXT, preview_for INTEGER NOT NULL DEFAULT 0, active INTEGER NOT NULL, next_due INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE occurrences (id INTEGER PRIMARY KEY AUTOINCREMENT, task_id INTEGER NOT NULL, scheduled_at INTEGER NOT NULL, next_reminder INTEGER NOT NULL, status TEXT NOT NULL, treated_at INTEGER, UNIQUE(task_id, scheduled_at), FOREIGN KEY(task_id) REFERENCES tasks(id))");
        db.execSQL("CREATE INDEX occurrence_status ON occurrences(status, scheduled_at)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN lead_minutes INTEGER NOT NULL DEFAULT 30");
            db.execSQL("ALTER TABLE tasks ADD COLUMN sound_mode TEXT NOT NULL DEFAULT 'NOTIFICATION'");
            db.execSQL("ALTER TABLE tasks ADD COLUMN sound_uri TEXT");
            db.execSQL("ALTER TABLE tasks ADD COLUMN preview_for INTEGER NOT NULL DEFAULT 0");
        }
    }

    synchronized long saveTask(Task task) {
        ContentValues values = new ContentValues();
        values.put("title", task.title);
        values.put("notes", task.notes);
        values.put("recurrence", task.recurrence);
        values.put("weekdays", task.weekdays);
        values.put("start_date", task.startDate);
        values.put("end_date", task.endDate);
        values.put("hour", task.hour);
        values.put("minute", task.minute);
        values.put("repeat_minutes", task.repeatMinutes);
        values.put("lead_minutes", task.leadMinutes);
        values.put("sound_mode", task.soundMode);
        values.put("sound_uri", task.soundUri);
        values.put("preview_for", task.previewFor);
        values.put("active", task.active ? 1 : 0);
        values.put("next_due", task.nextDue);
        if (task.id == 0) task.id = getWritableDatabase().insertOrThrow("tasks", null, values);
        else getWritableDatabase().update("tasks", values, "id=?", new String[]{String.valueOf(task.id)});
        return task.id;
    }

    synchronized Task task(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM tasks WHERE id=?", new String[]{String.valueOf(id)})) {
            return c.moveToFirst() ? readTask(c) : null;
        }
    }

    synchronized List<Task> tasks() {
        List<Task> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT * FROM tasks WHERE active=1 ORDER BY next_due, id", null)) {
            while (c.moveToNext()) result.add(readTask(c));
        }
        return result;
    }

    synchronized List<Occurrence> pending() {
        List<Occurrence> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT o.id, o.task_id, o.scheduled_at, o.next_reminder, o.status, t.title, t.notes, t.repeat_minutes, t.sound_mode, t.sound_uri, o.treated_at FROM occurrences o JOIN tasks t ON t.id=o.task_id WHERE o.status='PENDING' AND t.active=1 ORDER BY o.scheduled_at", null)) {
            while (c.moveToNext()) result.add(readOccurrence(c));
        }
        return result;
    }

    synchronized Occurrence occurrence(long id) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT o.id, o.task_id, o.scheduled_at, o.next_reminder, o.status, t.title, t.notes, t.repeat_minutes, t.sound_mode, t.sound_uri, o.treated_at FROM occurrences o JOIN tasks t ON t.id=o.task_id WHERE o.id=?", new String[]{String.valueOf(id)})) {
            return c.moveToFirst() ? readOccurrence(c) : null;
        }
    }

    synchronized Occurrence occurrenceAt(long taskId, long scheduledAt) {
        try (Cursor c = getReadableDatabase().rawQuery("SELECT o.id, o.task_id, o.scheduled_at, o.next_reminder, o.status, t.title, t.notes, t.repeat_minutes, t.sound_mode, t.sound_uri, o.treated_at FROM occurrences o JOIN tasks t ON t.id=o.task_id WHERE o.task_id=? AND o.scheduled_at=?", new String[]{String.valueOf(taskId), String.valueOf(scheduledAt)})) {
            return c.moveToFirst() ? readOccurrence(c) : null;
        }
    }

    // Record completion and advance the task together so neither can be persisted alone.
    synchronized long completeNextOccurrence(long taskId, long expectedDue, long now) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            Task task = task(taskId);
            if (task == null || !task.active || task.nextDue == 0 || task.nextDue != expectedDue) return 0;
            Occurrence existing = occurrenceAt(taskId, expectedDue);
            long occurrenceId;
            if (existing == null) {
                ContentValues values = new ContentValues();
                values.put("task_id", taskId);
                values.put("scheduled_at", expectedDue);
                values.put("next_reminder", 0);
                values.put("status", "COMPLETED");
                values.put("treated_at", now);
                occurrenceId = db.insertOrThrow("occurrences", null, values);
            } else {
                if (!"PENDING".equals(existing.status)) return 0;
                ContentValues values = new ContentValues();
                values.put("status", "COMPLETED");
                values.put("treated_at", now);
                if (db.update("occurrences", values, "id=? AND status='PENDING'", new String[]{String.valueOf(existing.id)}) != 1) return 0;
                occurrenceId = existing.id;
            }
            task.nextDue = Recurrence.nextAfter(task, expectedDue);
            task.previewFor = 0;
            saveTask(task);
            db.setTransactionSuccessful();
            return occurrenceId;
        } finally {
            db.endTransaction();
        }
    }

    synchronized List<Occurrence> occurrencesBetween(long from, long until) {
        List<Occurrence> result = new ArrayList<>();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT o.id, o.task_id, o.scheduled_at, o.next_reminder, o.status, t.title, t.notes, t.repeat_minutes, t.sound_mode, t.sound_uri, o.treated_at FROM occurrences o JOIN tasks t ON t.id=o.task_id WHERE o.scheduled_at>=? AND o.scheduled_at<? ORDER BY o.scheduled_at, o.id", new String[]{String.valueOf(from), String.valueOf(until)})) {
            while (c.moveToNext()) result.add(readOccurrence(c));
        }
        return result;
    }

    synchronized Occurrence createOccurrence(Task task, long scheduledAt, long now) {
        ContentValues values = new ContentValues();
        values.put("task_id", task.id);
        values.put("scheduled_at", scheduledAt);
        values.put("next_reminder", now + task.repeatMinutes * 60_000L);
        values.put("status", "PENDING");
        long id = getWritableDatabase().insertWithOnConflict("occurrences", null, values, SQLiteDatabase.CONFLICT_IGNORE);
        return id > 0 ? occurrence(id) : null;
    }

    synchronized void setNextReminder(long id, long at) {
        ContentValues values = new ContentValues();
        values.put("next_reminder", at);
        getWritableDatabase().update("occurrences", values, "id=? AND status='PENDING'", new String[]{String.valueOf(id)});
    }

    synchronized void treat(long id, String status) {
        ContentValues values = new ContentValues();
        values.put("status", status);
        values.put("treated_at", System.currentTimeMillis());
        getWritableDatabase().update("occurrences", values, "id=? AND status='PENDING'", new String[]{String.valueOf(id)});
    }

    synchronized void endTask(long id) {
        ContentValues values = new ContentValues();
        values.put("active", 0);
        values.put("next_due", 0);
        getWritableDatabase().update("tasks", values, "id=?", new String[]{String.valueOf(id)});
        values.clear();
        values.put("status", "IGNORED");
        values.put("treated_at", System.currentTimeMillis());
        getWritableDatabase().update("occurrences", values, "task_id=? AND status='PENDING'", new String[]{String.valueOf(id)});
    }

    private Task readTask(Cursor c) {
        Task t = new Task();
        t.id = c.getLong(c.getColumnIndexOrThrow("id"));
        t.title = c.getString(c.getColumnIndexOrThrow("title"));
        t.notes = c.getString(c.getColumnIndexOrThrow("notes"));
        t.recurrence = c.getString(c.getColumnIndexOrThrow("recurrence"));
        t.weekdays = c.getInt(c.getColumnIndexOrThrow("weekdays"));
        t.startDate = c.getString(c.getColumnIndexOrThrow("start_date"));
        t.endDate = c.getString(c.getColumnIndexOrThrow("end_date"));
        t.hour = c.getInt(c.getColumnIndexOrThrow("hour"));
        t.minute = c.getInt(c.getColumnIndexOrThrow("minute"));
        t.repeatMinutes = c.getInt(c.getColumnIndexOrThrow("repeat_minutes"));
        t.leadMinutes = c.getInt(c.getColumnIndexOrThrow("lead_minutes"));
        t.soundMode = c.getString(c.getColumnIndexOrThrow("sound_mode"));
        t.soundUri = c.getString(c.getColumnIndexOrThrow("sound_uri"));
        t.previewFor = c.getLong(c.getColumnIndexOrThrow("preview_for"));
        t.active = c.getInt(c.getColumnIndexOrThrow("active")) == 1;
        t.nextDue = c.getLong(c.getColumnIndexOrThrow("next_due"));
        return t;
    }

    private Occurrence readOccurrence(Cursor c) {
        Occurrence o = new Occurrence();
        o.id = c.getLong(0);
        o.taskId = c.getLong(1);
        o.scheduledAt = c.getLong(2);
        o.nextReminder = c.getLong(3);
        o.status = c.getString(4);
        o.title = c.getString(5);
        o.notes = c.getString(6);
        o.repeatMinutes = c.getInt(7);
        o.soundMode = c.getString(8);
        o.soundUri = c.getString(9);
        o.treatedAt = c.isNull(10) ? 0 : c.getLong(10);
        return o;
    }
}
