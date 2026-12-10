package com.taskmanager.android;

final class Occurrence {
    long id;
    long taskId;
    long scheduledAt;
    long nextReminder;
    long treatedAt;
    String status;
    String title;
    String notes;
    int repeatMinutes;
    String soundMode;
    String soundUri;
}
