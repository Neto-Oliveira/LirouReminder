package com.liroureminder.model;

public final class DoseLogEntry {
    private final long id;
    private final long medicationId;
    private final String medicationName;
    private final long occurrenceScheduledFor;
    private final long reminderScheduledFor;
    private final LogType type;
    private final long loggedAt;

    public DoseLogEntry(
            long id,
            long medicationId,
            String medicationName,
            long occurrenceScheduledFor,
            long reminderScheduledFor,
            LogType type,
            long loggedAt
    ) {
        this.id = id;
        this.medicationId = medicationId;
        this.medicationName = medicationName;
        this.occurrenceScheduledFor = occurrenceScheduledFor;
        this.reminderScheduledFor = reminderScheduledFor;
        this.type = type;
        this.loggedAt = loggedAt;
    }

    public long getId() {
        return id;
    }

    public long getMedicationId() {
        return medicationId;
    }

    public String getMedicationName() {
        return medicationName;
    }

    public long getOccurrenceScheduledFor() {
        return occurrenceScheduledFor;
    }

    public long getReminderScheduledFor() {
        return reminderScheduledFor;
    }

    public LogType getType() {
        return type;
    }

    public long getLoggedAt() {
        return loggedAt;
    }
}
