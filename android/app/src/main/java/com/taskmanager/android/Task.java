package com.taskmanager.android;

final class Task {
    long id;
    String title;
    String notes;
    String recurrence;
    int weekdays;
    String startDate;
    String endDate;
    int hour;
    int minute;
    int repeatMinutes;
    int leadMinutes = 30;
    String soundMode = "NOTIFICATION";
    String soundUri;
    long previewFor;
    boolean active = true;
    long nextDue;
}
