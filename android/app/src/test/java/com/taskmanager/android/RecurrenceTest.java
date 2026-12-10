package com.taskmanager.android;

import static org.junit.Assert.assertEquals;
import org.junit.Test;
import java.time.LocalDate;
import java.time.ZoneId;

public class RecurrenceTest {
    private long at(String date, int hour) {
        return LocalDate.parse(date).atTime(hour, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }

    private Task task(String recurrence, String start) {
        Task task = new Task();
        task.recurrence = recurrence;
        task.startDate = start;
        task.hour = 8;
        task.minute = 0;
        return task;
    }

    @Test public void dailyAdvancesFromLastOccurrence() {
        Task task = task("DAILY", "2026-11-29");
        assertEquals(at("2026-11-30", 8), Recurrence.nextAfter(task, at("2026-11-29", 8)));
    }

    @Test public void weeklyUsesSelectedDays() {
        Task task = task("WEEKLY", "2026-11-29");
        task.weekdays = 1 << 1;
        assertEquals(at("2026-11-30", 8), Recurrence.nextAfter(task, at("2026-11-29", 8)));
    }

    @Test public void monthlySkipsMissingDay() {
        Task task = task("MONTHLY", "2026-01-31");
        assertEquals(at("2026-03-31", 8), Recurrence.nextAfter(task, at("2026-01-31", 8)));
    }

    @Test public void endDateStopsGeneration() {
        Task task = task("DAILY", "2026-11-29");
        task.endDate = "2026-11-29";
        assertEquals(0, Recurrence.nextAfter(task, at("2026-11-29", 8)));
    }

    @Test public void completingAnEveningDailyOccurrenceAdvancesToTheFollowingDay() {
        Task task = task("DAILY", "2026-11-29");
        task.hour = 23;
        assertEquals(at("2026-11-30", 23), Recurrence.nextAfter(task, at("2026-11-29", 23)));
    }

    @Test public void completingWeeklyOccurrenceKeepsTheNextSelectedWeekday() {
        Task task = task("WEEKLY", "2026-11-29");
        task.hour = 23;
        task.weekdays = (1 << 1) | (1 << 4);
        assertEquals(at("2026-12-03", 23), Recurrence.nextAfter(task, at("2026-11-30", 23)));
    }

    @Test public void completingAOneTimeOccurrenceHasNoNextDate() {
        Task task = task("ONCE", "2026-11-29");
        task.hour = 23;
        assertEquals(0, Recurrence.nextAfter(task, at("2026-11-29", 23)));
    }
}
