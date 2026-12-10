package com.taskmanager.android;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Insets;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.view.Gravity;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import android.widget.Toast;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.ArrayList;
import java.util.Locale;
import java.util.function.Consumer;

public final class MainActivity extends Activity {
    private static final int INK = DesignTheme.FOREGROUND;
    private static final int BLUE = DesignTheme.PRIMARY;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", new Locale("pt", "BR"));
    private LinearLayout content;
    private LinearLayout root;
    private ScrollView scroll;
    private int page;
    private LocalDate calendarDate = LocalDate.now();
    private int calendarFilter;
    private Typeface bodyFont;
    private Typeface boldFont;
    private Typeface headingFont;
    private Consumer<Uri> ringtoneChoice;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            page = savedInstanceState.getInt("page", 0);
            String savedDate = savedInstanceState.getString("calendarDate");
            if (savedDate != null) calendarDate = LocalDate.parse(savedDate);
            calendarFilter = savedInstanceState.getInt("calendarFilter", 0);
        }
        getWindow().setStatusBarColor(DesignTheme.BACKGROUND);
        getWindow().setNavigationBarColor(Color.WHITE);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        bodyFont = Typeface.createFromAsset(getAssets(), "fonts/atkinson-regular.ttf");
        boldFont = Typeface.createFromAsset(getAssets(), "fonts/atkinson-bold.ttf");
        headingFont = Typeface.create(Typeface.createFromAsset(getAssets(), "fonts/atkinson-next.ttf"), Typeface.BOLD);
        if (Build.VERSION.SDK_INT >= 35) {
            root.setOnApplyWindowInsetsListener((view, insets) -> {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
                return insets;
            });
        }
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(DesignTheme.BACKGROUND);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(24), dp(18), dp(32));
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("page", page);
        state.putString("calendarDate", calendarDate.toString());
        state.putInt("calendarFilter", calendarFilter);
    }

    @Override protected void onResume() {
        super.onResume();
        ReminderEngine.refresh(this);
        render();
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        ReminderEngine.refresh(this);
        render();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == 2 && resultCode == RESULT_OK && data != null && ringtoneChoice != null) {
            Uri selected = data.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI);
            if (selected != null) ringtoneChoice.accept(selected);
        }
    }

    private void render() {
        content.removeAllViews();
        while (root.getChildCount() > 1) root.removeViewAt(1);
        TaskDatabase db = new TaskDatabase(this);
        List<Occurrence> pending = db.pending();
        List<Task> tasks = db.tasks();
        db.close();
        if (page == 3) renderCalendar(tasks);
        else if (page == 2) renderSettings();
        else if (page == 1) renderTasks(tasks);
        else renderHome(pending, tasks);
        renderNavigation();
    }

    private void renderNavigation() {
        LinearLayout bar = row();
        bar.setPadding(dp(8), dp(4), dp(8), dp(4));
        bar.setBackgroundColor(Color.WHITE);
        String[] names = {"Início", "Tarefas", "Ajustes", "Agenda"};
        int[] icons = {R.drawable.ic_plant, R.drawable.ic_list_checks, R.drawable.ic_gear, R.drawable.ic_calendar};
        for (int i = 0; i < names.length; i++) {
            final int destination = i;
            Button tab = button(names[i], () -> { page = destination; render(); scroll.smoothScrollTo(0, 0); });
            tab.setMinWidth(0);
            tab.setMinimumWidth(0);
            tab.setTextColor(i == page ? DesignTheme.GREEN : DesignTheme.MUTED);
            Drawable icon = getDrawable(icons[i]).mutate();
            icon.setTint(i == page ? DesignTheme.GREEN : DesignTheme.MUTED);
            icon.setBounds(0, 0, dp(20), dp(20));
            tab.setCompoundDrawables(null, icon, null, null);
            tab.setCompoundDrawablePadding(dp(2));
            tab.setBackground(background(i == page ? DesignTheme.GREEN_LIGHT : Color.WHITE, 20, 0));
            tab.setContentDescription(names[i] + (i == page ? ", selecionado" : ""));
            bar.addView(tab, new LinearLayout.LayoutParams(0, -2, 1));
        }
        root.addView(bar);
    }

    private void addCreateButton() {
        Button add = button("+ Nova tarefa", () -> showForm(null));
        add.setBackground(background(BLUE, 12, 0));
        add.setTextColor(Color.WHITE);
        content.addView(add, new LinearLayout.LayoutParams(-1, -2));
    }

    private void renderHome(List<Occurrence> pending, List<Task> tasks) {
        addText(content, LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM", new Locale("pt", "BR"))), 14, true, DesignTheme.MUTED);
        addText(content, "Início", 30, true, INK);
        addCreateButton();
        if (!notificationsEnabled() || !exactAlarmsEnabled()) {
            LinearLayout warning = card();
            warning.setBackground(background(DesignTheme.AMBER_LIGHT, 14, 0));
            addText(warning, "Confira seus lembretes", 17, true, DesignTheme.AMBER);
            addText(warning, !notificationsEnabled() ? "As notificações estão bloqueadas." : "Sem alarmes exatos, os avisos podem atrasar.", 14, false, INK);
            warning.addView(button("Ver ajustes", () -> { page = 2; render(); scroll.smoothScrollTo(0, 0); }));
            content.addView(warning);
        }
        heading("Pendências vencidas");
        if (pending.isEmpty()) emptyCard("Tudo em dia", "Nenhuma pendência vencida por aqui.");
        for (Occurrence occurrence : pending) occurrenceCard(occurrence);

        Task next = null;
        for (Task task : tasks) if (task.nextDue > 0 && (next == null || task.nextDue < next.nextDue)) next = task;
        heading("Próxima tarefa");
        if (next == null) emptyCard("Nenhuma tarefa agendada", "Crie uma tarefa para começar.");
        else nextEventCard(next);
        heading("Próximas tarefas");
        boolean hasUpcoming = false;
        for (Task task : tasks) {
            if (task.nextDue > 0 && task != next) {
                taskSummary(task);
                hasUpcoming = true;
            }
        }
        if (!hasUpcoming) addText(content, "Nenhuma outra tarefa agendada.", 15, false, DesignTheme.MUTED);
    }

    private void renderTasks(List<Task> tasks) {
        addText(content, "Tarefas", 30, true, INK);
        addText(content, "Organize suas tarefas e recorrências.", 15, false, DesignTheme.MUTED);
        addCreateButton();
        heading("Suas tarefas");
        if (tasks.isEmpty()) emptyCard("Comece por uma tarefa", "Crie uma tarefa única ou recorrente para receber lembretes.");
        for (Task task : tasks) taskCard(task);
    }

    private void renderCalendar(List<Task> tasks) {
        addText(content, "Agenda", 30, true, INK);
        addText(content, "Acompanhe suas tarefas por dia.", 15, false, DesignTheme.MUTED);
        YearMonth month = YearMonth.from(calendarDate);
        ZoneId zone = ZoneId.systemDefault();
        long from = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli();
        long until = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli();
        TaskDatabase db = new TaskDatabase(this);
        List<CalendarAgenda.Item> items = CalendarAgenda.build(tasks, db.occurrencesBetween(from, until), from, until);
        db.close();

        LinearLayout monthBar = row();
        Button previous = button("‹", () -> { calendarDate = calendarDate.minusMonths(1).withDayOfMonth(1); render(); });
        previous.setContentDescription("Mês anterior");
        monthBar.addView(previous, new LinearLayout.LayoutParams(dp(48), -2));
        TextView monthText = addText(monthBar, month.format(DateTimeFormatter.ofPattern("MMMM yyyy", new Locale("pt", "BR"))), 18, true, INK);
        monthText.setGravity(Gravity.CENTER);
        monthText.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1));
        Button next = button("›", () -> { calendarDate = calendarDate.plusMonths(1).withDayOfMonth(1); render(); });
        next.setContentDescription("Próximo mês");
        monthBar.addView(next, new LinearLayout.LayoutParams(dp(48), -2));
        content.addView(monthBar);
        Button today = button("Ir para hoje", () -> { calendarDate = LocalDate.now(); render(); });
        content.addView(today, new LinearLayout.LayoutParams(-1, -2));

        addText(content, "Filtrar por situação", 15, true, INK);
        String[] labels = {"Todas", "Finalizadas", "Concluídas", "Ignoradas", "Pendentes"};
        Spinner filter = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        filter.setAdapter(adapter);
        filter.setSelection(calendarFilter);
        filter.setContentDescription("Filtrar tarefas por situação");
        filter.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (calendarFilter != position) { calendarFilter = position; render(); }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
        content.addView(filter, new LinearLayout.LayoutParams(-1, dp(48)));

        LinearLayout calendar = card();
        String[] weekdays = {"D", "S", "T", "Q", "Q", "S", "S"};
        LinearLayout header = row();
        for (String weekday : weekdays) {
            TextView day = addText(header, weekday, 12, true, DesignTheme.MUTED);
            day.setGravity(Gravity.CENTER);
            day.setLayoutParams(new LinearLayout.LayoutParams(0, dp(30), 1));
        }
        calendar.addView(header);
        int firstWeekday = month.atDay(1).getDayOfWeek().getValue() % 7;
        int cells = ((firstWeekday + month.lengthOfMonth() + 6) / 7) * 7;
        for (int week = 0; week < cells / 7; week++) {
            LinearLayout row = row();
            for (int weekday = 0; weekday < 7; weekday++) {
                int number = week * 7 + weekday - firstWeekday + 1;
                if (number < 1 || number > month.lengthOfMonth()) {
                    row.addView(new View(this), new LinearLayout.LayoutParams(0, dp(54), 1));
                    continue;
                }
                LocalDate date = month.atDay(number);
                int count = 0;
                for (CalendarAgenda.Item item : items) {
                    if (Instant.ofEpochMilli(item.scheduledAt).atZone(zone).toLocalDate().equals(date) && CalendarAgenda.matches(item.status, calendarFilter)) count++;
                }
                Button day = button(number + (count > 0 ? "\n" + count : ""), () -> { calendarDate = date; render(); });
                day.setTextSize(12);
                day.setPadding(0, 0, 0, 0);
                day.setMinimumWidth(0);
                day.setMinWidth(0);
                day.setMinHeight(0);
                boolean selected = date.equals(calendarDate);
                day.setBackground(background(selected ? BLUE : Color.WHITE, 10, selected ? 0 : DesignTheme.BORDER));
                day.setTextColor(selected ? Color.WHITE : INK);
                day.setContentDescription(date.format(DATE) + ", " + count + (count == 1 ? " tarefa" : " tarefas") + " no filtro " + labels[calendarFilter]);
                LinearLayout.LayoutParams dayParams = new LinearLayout.LayoutParams(0, dp(54), 1);
                dayParams.setMargins(dp(1), dp(1), dp(1), dp(1));
                row.addView(day, dayParams);
            }
            calendar.addView(row);
        }
        content.addView(calendar);

        heading("Dia " + calendarDate.format(DATE));
        List<CalendarAgenda.Item> dayItems = new ArrayList<>();
        int finished = 0, completed = 0, ignored = 0, pending = 0;
        for (CalendarAgenda.Item item : items) {
            if (!Instant.ofEpochMilli(item.scheduledAt).atZone(zone).toLocalDate().equals(calendarDate)) continue;
            dayItems.add(item);
            if (CalendarAgenda.matches(item.status, 1)) finished++;
            if (CalendarAgenda.matches(item.status, 2)) completed++;
            if (CalendarAgenda.matches(item.status, 3)) ignored++;
            if (CalendarAgenda.matches(item.status, 4)) pending++;
        }
        LinearLayout summary = card();
        addText(summary, "Resumo do dia", 18, true, INK);
        addText(summary, "Finalizadas: " + finished + "  ·  Concluídas: " + completed, 15, false, INK);
        addText(summary, "Ignoradas: " + ignored + "  ·  Pendentes: " + pending, 15, false, INK);
        addText(summary, "Finalizadas incluem concluídas e ignoradas. Pendentes incluem tarefas previstas.", 13, false, DesignTheme.MUTED);
        content.addView(summary);
        boolean found = false;
        for (CalendarAgenda.Item item : dayItems) {
            if (!CalendarAgenda.matches(item.status, calendarFilter)) continue;
            found = true;
            calendarItemCard(item);
        }
        if (!found) emptyCard(dayItems.isEmpty() ? "Nenhuma tarefa neste dia" : "Nenhuma tarefa neste filtro", "Escolha outro dia ou altere o filtro.");
    }

    private void calendarItemCard(CalendarAgenda.Item item) {
        Occurrence occurrence = item.occurrence;
        LinearLayout box = card();
        addText(box, occurrence == null ? item.task.title : occurrence.title, 19, true, INK);
        String label;
        switch (item.status) {
            case "COMPLETED": label = "Concluída"; break;
            case "IGNORED": label = "Ignorada"; break;
            case "PROJECTED": label = "Prevista"; break;
            default: label = item.scheduledAt < System.currentTimeMillis() ? "Atrasada" : "Pendente";
        }
        addText(box, label + " · " + formatTime(item.scheduledAt), 14, true, DesignTheme.GREEN);
        String notes = occurrence == null ? item.task.notes : occurrence.notes;
        if (notes != null && !notes.isEmpty()) addText(box, notes, 14, false, DesignTheme.MUTED);
        if (occurrence != null && occurrence.treatedAt > 0) addText(box, "Tratada em " + formatTime(occurrence.treatedAt), 13, false, DesignTheme.MUTED);
        if (occurrence != null && "PENDING".equals(item.status)) {
            LinearLayout actions = row();
            Button complete = button("Concluir", () -> { ReminderEngine.treat(this, occurrence.id, "COMPLETED"); render(); });
            complete.setTextColor(Color.WHITE);
            complete.setBackground(background(BLUE, 12, 0));
            actions.addView(complete, actionWeight());
            actions.addView(button("Ignorar", () -> { ReminderEngine.treat(this, occurrence.id, "IGNORED"); render(); }), actionWeight());
            box.addView(actions);
        }
        if (item.task != null) {
            addText(box, "Prevista conforme a programação atual; pode mudar se a tarefa for editada ou encerrada.", 13, false, DesignTheme.MUTED);
            if (item.scheduledAt == item.task.nextDue) box.addView(button("Concluir esta ocorrência", () -> confirmCompleteNext(item.task)));
            box.addView(button("Editar tarefa", () -> showForm(item.task)));
        } else {
            TaskDatabase db = new TaskDatabase(this);
            Task task = db.task(occurrence.taskId);
            db.close();
            if (task != null && task.active) box.addView(button("Editar tarefa", () -> showForm(task)));
        }
        content.addView(box);
    }

    private void renderSettings() {
        addText(content, "Configurações", 30, true, INK);
        boolean notifications = notificationsEnabled();
        boolean exact = exactAlarmsEnabled();
        LinearLayout status = card();
        status.setBackground(background(notifications && exact ? DesignTheme.GREEN_LIGHT : DesignTheme.AMBER_LIGHT, 14, 0));
        addText(status, notifications && exact ? "Permissões concedidas" : "Confira as permissões", 20, true, notifications && exact ? DesignTheme.GREEN : DesignTheme.AMBER);
        addText(status, !notifications ? "As notificações estão bloqueadas; os avisos não serão exibidos." : !exact ? "Os alarmes podem atrasar sem a permissão de horário exato." : "O Android ainda controla a entrega dos avisos.", 15, false, INK);
        content.addView(status);
        heading("Permissões");
        LinearLayout permissions = card();
        addText(permissions, "Notificações", 18, true, INK);
        addText(permissions, notifications ? "Permitidas" : "Bloqueadas", 15, false, notifications ? DesignTheme.GREEN : DesignTheme.AMBER);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permissions.addView(button("Permitir notificações", () -> requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1)));
        }
        permissions.addView(button("Configurações de notificações", () -> {
            Intent settings = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            settings.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(settings);
        }));
        addText(permissions, "Alarmes exatos", 18, true, INK);
        addText(permissions, exact ? "Permitidos" : "Não permitidos — os avisos podem atrasar", 15, false, exact ? DesignTheme.GREEN : DesignTheme.AMBER);
        if (Build.VERSION.SDK_INT >= 31 && !exact) permissions.addView(button("Permitir alarmes exatos", () -> startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())))));
        content.addView(permissions);
        heading("Sobre os lembretes");
        emptyCard("Configuração por tarefa", "O Android pode silenciar canais ou atrasar avisos, inclusive por economia de bateria.");
        heading("Sobre");
        addText(content, "Dia a Dia · funciona sem login e sem internet.", 15, false, DesignTheme.MUTED);
    }

    private boolean notificationsEnabled() {
        return ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled()
                && (Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED);
    }

    private boolean exactAlarmsEnabled() {
        return Build.VERSION.SDK_INT < 31 || ((AlarmManager) getSystemService(ALARM_SERVICE)).canScheduleExactAlarms();
    }

    private void emptyCard(String title, String description) {
        LinearLayout box = card();
        addText(box, title, 17, true, INK);
        addText(box, description, 15, false, DesignTheme.MUTED);
        content.addView(box);
    }

    private void taskSummary(Task task) {
        LinearLayout box = card();
        addText(box, task.title, 19, true, INK);
        addText(box, formatTime(task.nextDue), 14, false, DesignTheme.MUTED);
        addText(box, recurrenceLabel(task), 14, true, DesignTheme.MUTED);
        box.addView(button("Concluir próxima", () -> confirmCompleteNext(task)));
        content.addView(box);
    }

    private void occurrenceCard(Occurrence o) {
        LinearLayout box = card();
        addText(box, o.title, 19, true, INK);
        addText(box, "Prevista: " + formatTime(o.scheduledAt), 13, false, Color.DKGRAY);
        if (o.notes != null && !o.notes.isEmpty()) addText(box, o.notes, 14, false, Color.DKGRAY);
        LinearLayout actions = row();
        Button complete = button("Concluir", () -> { ReminderEngine.treat(this, o.id, "COMPLETED"); render(); });
        complete.setTextColor(Color.WHITE);
        complete.setBackground(background(BLUE, 12, 0));
        actions.addView(complete, actionWeight());
        actions.addView(button("Ignorar", () -> { ReminderEngine.treat(this, o.id, "IGNORED"); render(); }), actionWeight());
        box.addView(actions);
        content.addView(box);
    }

    private void nextEventCard(Task task) {
        LinearLayout box = card();
        GradientDrawable background = new GradientDrawable();
        background.setColor(BLUE);
        background.setCornerRadius(dp(18));
        box.setBackground(background);
        addText(box, "PRÓXIMA TAREFA", 12, true, Color.rgb(255, 237, 222));
        addText(box, task.title, 23, true, Color.WHITE);
        addText(box, formatTime(task.nextDue), 16, false, Color.WHITE);
        addText(box, task.leadMinutes > 0 ? "Aviso prévio: " + task.leadMinutes + " min antes" : "Sem aviso prévio", 13, false, Color.rgb(255, 237, 222));
        box.addView(button("Concluir próxima", () -> confirmCompleteNext(task)));
        content.addView(box);
    }

    private void confirmCompleteNext(Task task) {
        long scheduledAt = task.nextDue;
        String future = "ONCE".equals(task.recurrence)
                ? "Esta tarefa não possui outras recorrências."
                : "As próximas recorrências continuarão normalmente.";
        new AlertDialog.Builder(this)
                .setTitle("Concluir antes do horário?")
                .setMessage(task.title + "\nAgendada para " + formatTime(scheduledAt) + ".\n\n" + future)
                .setNegativeButton("Voltar", null)
                .setPositiveButton("Concluir", (dialog, which) -> {
                    try {
                        boolean completed = ReminderEngine.completeNext(this, task.id, scheduledAt);
                        Toast.makeText(this, completed ? "Ocorrência concluída." : "A próxima ocorrência mudou. Confira a agenda e tente novamente.", Toast.LENGTH_LONG).show();
                        render();
                    } catch (RuntimeException error) {
                        Toast.makeText(this, "Não foi possível concluir. Tente novamente.", Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private void taskCard(Task task) {
        LinearLayout box = card();
        addText(box, task.title, 19, true, INK);
        addText(box, recurrenceLabel(task) + (task.nextDue > 0 ? " · Próxima: " + formatTime(task.nextDue) : " · Sem próxima ocorrência"), 13, false, Color.DKGRAY);
        addText(box, "Aviso: " + soundLabel(task.soundMode) + " · Prévio: " + (task.leadMinutes == 0 ? "desligado" : task.leadMinutes + " min"), 13, false, Color.DKGRAY);
        LinearLayout actions = row();
        actions.addView(button("Editar", () -> showForm(task)), actionWeight());
        actions.addView(button("Encerrar", () -> new AlertDialog.Builder(this)
                .setTitle("Encerrar tarefa?")
                .setMessage("As pendências e os próximos lembretes desta tarefa serão cancelados.")
                .setNegativeButton("Voltar", null)
                .setPositiveButton("Encerrar", (dialog, which) -> { ReminderEngine.end(this, task.id); render(); })
                .show()), actionWeight());
        box.addView(actions);
        if (task.nextDue > 0) box.addView(button("Concluir próxima ocorrência", () -> confirmCompleteNext(task)));
        content.addView(box);
    }

    private void showForm(Task existing) {
        Task original = existing == null ? new Task() : existing;
        final int[] weekdays = { original.weekdays };
        final LocalDate[] start = { LocalDate.parse(existing == null ? LocalDate.now().toString() : original.startDate) };
        final LocalDate[] end = { original.endDate == null ? null : LocalDate.parse(original.endDate) };
        final int[] hour = { existing == null ? 8 : original.hour };
        final int[] minute = { existing == null ? 0 : original.minute };
        final String[] soundUri = { original.soundUri };

        LinearLayout form = new LinearLayout(this);
        form.setPadding(dp(18), dp(8), dp(18), dp(4));
        form.setOrientation(LinearLayout.VERTICAL);
        EditText title = input("Nome da tarefa", original.title);
        EditText notes = input("Notas opcionais", original.notes);
        EditText repeat = input("Repetir aviso a cada quantos minutos?", existing == null ? "10" : String.valueOf(original.repeatMinutes));
        repeat.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        addText(form, "O que você precisa fazer?", 18, true, INK);
        form.addView(title);
        form.addView(notes);
        addText(form, "Quando e com que frequência?", 18, true, INK);
        Spinner recurrence = new Spinner(this);
        String[] types = {"Uma vez", "Diariamente", "Semanalmente", "Mensalmente"};
        String[] values = {"ONCE", "DAILY", "WEEKLY", "MONTHLY"};
        recurrence.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, types));
        for (int i = 0; i < values.length; i++) if (values[i].equals(original.recurrence)) recurrence.setSelection(i);
        form.addView(recurrence);
        Button startButton = button("Data inicial: " + DATE.format(start[0]), null);
        startButton.setOnClickListener(v -> pickDate(start[0], date -> { start[0] = date; startButton.setText("Data inicial: " + DATE.format(date)); }));
        form.addView(startButton);
        Button timeButton = button(String.format(Locale.getDefault(), "Horário: %02d:%02d", hour[0], minute[0]), null);
        timeButton.setOnClickListener(v -> new TimePickerDialog(this, (picker, h, m) -> {
            hour[0] = h; minute[0] = m;
            timeButton.setText(String.format(Locale.getDefault(), "Horário: %02d:%02d", h, m));
        }, hour[0], minute[0], true).show());
        form.addView(timeButton);
        Button weekdaysButton = button("Dias da semana: " + weekdayLabel(weekdays[0]), null);
        weekdaysButton.setOnClickListener(v -> {
            String[] names = {"Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb"};
            boolean[] checked = new boolean[7];
            for (int i = 0; i < 7; i++) checked[i] = (weekdays[0] & (1 << i)) != 0;
            new AlertDialog.Builder(this).setTitle("Dias da semana")
                    .setMultiChoiceItems(names, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                    .setPositiveButton("OK", (dialog, which) -> {
                        weekdays[0] = 0;
                        for (int i = 0; i < 7; i++) if (checked[i]) weekdays[0] |= 1 << i;
                        weekdaysButton.setText("Dias da semana: " + weekdayLabel(weekdays[0]));
                    }).show();
        });
        form.addView(weekdaysButton);
        recurrence.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                weekdaysButton.setVisibility("WEEKLY".equals(values[position]) ? View.VISIBLE : View.GONE);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { weekdaysButton.setVisibility(View.GONE); }
        });
        Button endButton = button("Data final: " + (end[0] == null ? "sem limite" : DATE.format(end[0])), null);
        endButton.setOnClickListener(v -> pickDate(end[0] == null ? start[0] : end[0], date -> {
            end[0] = date; endButton.setText("Data final: " + DATE.format(date));
        }));
        form.addView(endButton);
        form.addView(button("Remover data final", () -> { end[0] = null; endButton.setText("Data final: sem limite"); }));
        addText(form, "Como lembrar?", 18, true, INK);
        addText(form, "Aviso prévio", 15, true, INK);
        Spinner lead = new Spinner(this);
        int[] leadValues = {0, 5, 15, 30, 60};
        String[] leadLabels = {"Desligado", "5 minutos antes", "15 minutos antes", "30 minutos antes", "60 minutos antes"};
        lead.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, leadLabels));
        for (int i = 0; i < leadValues.length; i++) if (leadValues[i] == original.leadMinutes) lead.setSelection(i);
        form.addView(lead);
        addText(form, "Som da pendência", 15, true, INK);
        Spinner sound = new Spinner(this);
        String[] soundValues = {"NOTIFICATION", "ALARM", "SILENT", "CUSTOM"};
        String[] soundLabels = {"Som de notificação", "Som de alarme do aparelho", "Sem som", "Escolher toque"};
        sound.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, soundLabels));
        for (int i = 0; i < soundValues.length; i++) if (soundValues[i].equals(original.soundMode)) sound.setSelection(i);
        form.addView(sound);
        Button toneButton = button(soundUri[0] == null ? "Escolher toque no Android" : "Alterar toque escolhido", null);
        toneButton.setOnClickListener(v -> {
            Intent picker = new Intent(RingtoneManager.ACTION_RINGTONE_PICKER);
            picker.putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION | RingtoneManager.TYPE_ALARM);
            picker.putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Toque da pendência");
            picker.putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false);
            picker.putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, soundUri[0] == null ? null : Uri.parse(soundUri[0]));
            ringtoneChoice = selected -> { soundUri[0] = selected.toString(); toneButton.setText("Toque escolhido: alterar"); };
            startActivityForResult(picker, 2);
        });
        form.addView(toneButton);
        sound.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                toneButton.setVisibility("CUSTOM".equals(soundValues[position]) ? View.VISIBLE : View.GONE);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { toneButton.setVisibility(View.GONE); }
        });
        addText(form, "O som de alarme usa o toque padrão do celular. O aviso prévio usa o som de notificação.", 13, false, Color.DKGRAY);
        addText(form, "Repetir lembrete (de 1 a 1440 minutos)", 15, true, INK);
        form.addView(repeat);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Nova tarefa" : "Editar tarefa")
                .setView(scroll)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Salvar", null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String nextTitle = title.getText().toString().trim();
            int minutes;
            try { minutes = Integer.parseInt(repeat.getText().toString()); }
            catch (NumberFormatException error) { minutes = 0; }
            String type = values[recurrence.getSelectedItemPosition()];
            String selectedSound = soundValues[sound.getSelectedItemPosition()];
            if (nextTitle.isEmpty()) { title.setError("Informe o nome da tarefa."); title.requestFocus(); return; }
            if (minutes < 1 || minutes > 1440) { repeat.setError("Informe um intervalo entre 1 e 1440 minutos."); repeat.requestFocus(); return; }
            if ("WEEKLY".equals(type) && weekdays[0] == 0) { Toast.makeText(this, "Escolha ao menos um dia da semana.", Toast.LENGTH_LONG).show(); return; }
            if (end[0] != null && end[0].isBefore(start[0])) { Toast.makeText(this, "A data final deve ser igual ou posterior à inicial.", Toast.LENGTH_LONG).show(); return; }
            if ("CUSTOM".equals(selectedSound) && soundUri[0] == null) { Toast.makeText(this, "Escolha um toque no Android.", Toast.LENGTH_LONG).show(); return; }
            Task task = new Task();
            task.id = original.id;
            task.title = nextTitle;
            task.notes = notes.getText().toString().trim();
            task.recurrence = type;
            task.weekdays = "WEEKLY".equals(type) ? weekdays[0] : 0;
            task.startDate = start[0].toString();
            task.endDate = end[0] == null ? null : end[0].toString();
            task.hour = hour[0]; task.minute = minute[0]; task.repeatMinutes = minutes;
            task.leadMinutes = leadValues[lead.getSelectedItemPosition()];
            task.soundMode = selectedSound;
            task.soundUri = "CUSTOM".equals(selectedSound) ? soundUri[0] : null;
            ReminderEngine.save(this, task);
            dialog.dismiss();
            render();
        }));
        dialog.show();
    }

    private interface DateChoice { void choose(LocalDate date); }
    private void pickDate(LocalDate date, DateChoice choice) {
        new DatePickerDialog(this, (picker, year, month, day) -> choice.choose(LocalDate.of(year, month + 1, day)),
                date.getYear(), date.getMonthValue() - 1, date.getDayOfMonth()).show();
    }

    private String recurrenceLabel(Task task) {
        switch (task.recurrence) {
            case "ONCE": return "Uma vez";
            case "DAILY": return "Diariamente";
            case "WEEKLY": return "Semanalmente (" + weekdayLabel(task.weekdays) + ")";
            default: return "Mensalmente";
        }
    }

    private String soundLabel(String mode) {
        if ("ALARM".equals(mode)) return "alarme do aparelho";
        if ("SILENT".equals(mode)) return "sem som";
        if ("CUSTOM".equals(mode)) return "toque escolhido";
        return "notificação";
    }

    private String weekdayLabel(int mask) {
        String[] names = {"Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb"};
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < 7; i++) if ((mask & (1 << i)) != 0) {
            if (result.length() > 0) result.append(", ");
            result.append(names[i]);
        }
        return result.length() == 0 ? "nenhum" : result.toString();
    }

    private String formatTime(long millis) {
        return DATE.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())) + " às "
                + DateTimeFormatter.ofPattern("HH:mm").format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
    }

    private void heading(String label) {
        TextView text = addText(content, label, 22, true, INK);
        text.setPadding(0, dp(24), 0, dp(10));
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(12));
        GradientDrawable background = new GradientDrawable();
        background.setColor(Color.WHITE);
        background.setCornerRadius(dp(14));
        background.setStroke(dp(1), DesignTheme.BORDER);
        box.setBackground(background);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(10);
        box.setLayoutParams(params);
        return box;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private Button button(String label, Runnable click) {
        Button button = new Button(this);
        button.setText(label);
        button.setAllCaps(false);
        button.setTypeface(boldFont);
        button.setMinHeight(dp(48));
        button.setTextColor(INK);
        button.setBackground(background(Color.WHITE, 12, DesignTheme.BORDER));
        if (click != null) button.setOnClickListener(v -> click.run());
        return button;
    }

    private LinearLayout.LayoutParams actionWeight() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, -2, 1);
        params.setMargins(dp(2), dp(6), dp(2), 0);
        return params;
    }

    private GradientDrawable background(int color, int radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(radius));
        if (stroke != 0) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private EditText input(String hint, String value) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setTypeface(bodyFont);
        input.setHint(hint);
        input.setText(value == null ? "" : value);
        return input;
    }

    private TextView addText(LinearLayout parent, String value, int sp, boolean bold, int color) {
        TextView text = new TextView(this);
        text.setText(value);
        text.setTextSize(sp);
        text.setTextColor(color);
        text.setPadding(0, dp(3), 0, dp(3));
        text.setTypeface(bold ? (sp >= 18 ? headingFont : boldFont) : bodyFont);
        parent.addView(text);
        return text;
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
