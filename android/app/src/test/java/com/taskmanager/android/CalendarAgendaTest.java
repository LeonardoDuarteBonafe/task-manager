package com.taskmanager.android;

import static org.junit.Assert.*;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class CalendarAgendaTest {
    private long at(String date, int hour) {
        return LocalDate.parse(date).atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    @Test public void filtersIncludeFinishedAndFuturePending() {
        assertTrue(CalendarAgenda.matches("COMPLETED", 1));
        assertTrue(CalendarAgenda.matches("IGNORED", 1));
        assertFalse(CalendarAgenda.matches("PENDING", 1));
        assertTrue(CalendarAgenda.matches("PENDING", 4));
        assertTrue(CalendarAgenda.matches("PROJECTED", 4));
        assertFalse(CalendarAgenda.matches("COMPLETED", 4));
        assertFalse(CalendarAgenda.matches("IGNORED", 2));
        assertFalse(CalendarAgenda.matches("COMPLETED", 3));
    }

    @Test public void combinesHistoryAndFutureWithoutDuplicatingExistingOccurrences() {
        Task task = new Task();
        task.id = 1;
        task.recurrence = "DAILY";
        task.startDate = "2026-11-01";
        task.hour = 8;
        task.nextDue = at("2026-11-29", 8);
        Occurrence occurrence = new Occurrence();
        occurrence.taskId = 1;
        occurrence.scheduledAt = at("2026-11-29", 8);
        occurrence.status = "COMPLETED";
        List<CalendarAgenda.Item> items = CalendarAgenda.build(Collections.singletonList(task), Collections.singletonList(occurrence), at("2026-11-28", 0), at("2026-12-01", 0));
        assertEquals(2, items.size());
        assertEquals("COMPLETED", items.get(0).status);
        assertEquals(at("2026-11-30", 8), items.get(1).scheduledAt);
        assertEquals("PROJECTED", items.get(1).status);
    }

    @Test public void keepsHistoryOfEndedTasksWithoutProjectingThem() {
        Task task = new Task();
        task.id = 7;
        task.active = false;
        task.recurrence = "DAILY";
        task.startDate = "2026-11-01";
        task.nextDue = at("2026-11-29", 8);
        Occurrence ignored = new Occurrence();
        ignored.taskId = 7;
        ignored.scheduledAt = at("2026-11-28", 8);
        ignored.status = "IGNORED";
        List<CalendarAgenda.Item> items = CalendarAgenda.build(Arrays.asList(task), Arrays.asList(ignored), at("2026-11-28", 0), at("2026-12-01", 0));
        assertEquals(1, items.size());
        assertEquals("IGNORED", items.get(0).status);
    }

    @Test public void earlyCompletionStaysInHistoryAndNextDayIsProjected() {
        Task task = new Task();
        task.id = 9;
        task.recurrence = "DAILY";
        task.startDate = "2026-11-29";
        task.hour = 23;
        task.nextDue = at("2026-11-30", 23);
        Occurrence completed = new Occurrence();
        completed.taskId = task.id;
        completed.scheduledAt = at("2026-11-29", 23);
        completed.treatedAt = at("2026-11-29", 18);
        completed.status = "COMPLETED";
        List<CalendarAgenda.Item> items = CalendarAgenda.build(Collections.singletonList(task), Collections.singletonList(completed), at("2026-11-29", 0), at("2026-12-01", 0));
        assertEquals(2, items.size());
        assertEquals("COMPLETED", items.get(0).status);
        assertEquals("PROJECTED", items.get(1).status);
        assertEquals(at("2026-11-30", 23), items.get(1).scheduledAt);
    }
}
