package com.taskmanager.android;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class CalendarAgenda {
    static final class Item {
        final long scheduledAt;
        final String status;
        final Task task;
        final Occurrence occurrence;

        Item(long scheduledAt, String status, Task task, Occurrence occurrence) {
            this.scheduledAt = scheduledAt;
            this.status = status;
            this.task = task;
            this.occurrence = occurrence;
        }
    }

    static List<Item> build(List<Task> activeTasks, List<Occurrence> occurrences, long from, long until) {
        List<Item> items = new ArrayList<>();
        Set<String> existing = new HashSet<>();
        for (Occurrence occurrence : occurrences) {
            if (occurrence.scheduledAt < from || occurrence.scheduledAt >= until) continue;
            existing.add(occurrence.taskId + ":" + occurrence.scheduledAt);
            items.add(new Item(occurrence.scheduledAt, occurrence.status, null, occurrence));
        }
        for (Task task : activeTasks) {
            if (!task.active || task.nextDue <= 0 || task.nextDue >= until) continue;
            long cursor = Math.max(from, task.nextDue) - 1;
            while (true) {
                long next = Recurrence.nextAfter(task, cursor);
                if (next == 0 || next >= until) break;
                if (!existing.contains(task.id + ":" + next)) items.add(new Item(next, "PROJECTED", task, null));
                cursor = next;
            }
        }
        items.sort(Comparator.comparingLong(item -> item.scheduledAt));
        return items;
    }

    static boolean matches(String status, int filter) {
        switch (filter) {
            case 1: return "COMPLETED".equals(status) || "IGNORED".equals(status);
            case 2: return "COMPLETED".equals(status);
            case 3: return "IGNORED".equals(status);
            case 4: return "PENDING".equals(status) || "PROJECTED".equals(status);
            default: return true;
        }
    }
}
