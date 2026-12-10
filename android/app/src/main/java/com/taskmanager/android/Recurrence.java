package com.taskmanager.android;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

final class Recurrence {
    private Recurrence() { }

    static long nextAfter(Task task, long afterExclusive) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate start = LocalDate.parse(task.startDate);
        LocalDate current = Instant.ofEpochMilli(afterExclusive).atZone(zone).toLocalDate();
        LocalDate day = current.isAfter(start) ? current : start;
        LocalDate end = task.endDate == null ? null : LocalDate.parse(task.endDate);
        for (int i = 0; i < 370; i++, day = day.plusDays(1)) {
            if (end != null && day.isAfter(end)) return 0;
            if (!matches(task, start, day)) continue;
            LocalDateTime local = day.atTime(task.hour, task.minute);
            long at = local.atZone(zone).toInstant().toEpochMilli();
            if (at > afterExclusive) return at;
        }
        return 0;
    }

    private static boolean matches(Task task, LocalDate start, LocalDate day) {
        if (day.isBefore(start)) return false;
        switch (task.recurrence) {
            case "ONCE": return day.equals(start);
            case "DAILY": return true;
            case "WEEKLY":
                int weekday = day.getDayOfWeek().getValue() % 7;
                return (task.weekdays & (1 << weekday)) != 0;
            case "MONTHLY": return day.getDayOfMonth() == start.getDayOfMonth();
            default: return false;
        }
    }
}
