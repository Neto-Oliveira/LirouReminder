package com.liroureminder.model;

public final class PendingSnooze {
    private final String reminderKey;
    private final long medicationId;
    private final long occurrenceScheduledFor;
    private final long reminderScheduledFor;
    private final long scheduleRevision;
    private final long triggerElapsedRealtime;
    private final long bootReference;
    private final int bootCount;

    public PendingSnooze(
            String reminderKey,
            long medicationId,
            long occurrenceScheduledFor,
            long reminderScheduledFor,
            long scheduleRevision,
            long triggerElapsedRealtime,
            long bootReference,
            int bootCount
    ) {
        this.reminderKey = reminderKey;
        this.medicationId = medicationId;
        this.occurrenceScheduledFor = occurrenceScheduledFor;
        this.reminderScheduledFor = reminderScheduledFor;
        this.scheduleRevision = scheduleRevision;
        this.triggerElapsedRealtime = triggerElapsedRealtime;
        this.bootReference = bootReference;
        this.bootCount = bootCount;
    }

    public String getReminderKey() {
        return reminderKey;
    }

    public long getMedicationId() {
        return medicationId;
    }

    public long getOccurrenceScheduledFor() {
        return occurrenceScheduledFor;
    }

    public long getReminderScheduledFor() {
        return reminderScheduledFor;
    }

    public long getScheduleRevision() {
        return scheduleRevision;
    }

    public long getTriggerElapsedRealtime() {
        return triggerElapsedRealtime;
    }

    public long getBootReference() {
        return bootReference;
    }

    public int getBootCount() {
        return bootCount;
    }

    public PendingSnooze withTiming(long newTriggerElapsedRealtime, long newBootReference, int newBootCount) {
        return new PendingSnooze(
                reminderKey,
                medicationId,
                occurrenceScheduledFor,
                reminderScheduledFor,
                scheduleRevision,
                newTriggerElapsedRealtime,
                newBootReference,
                newBootCount
        );
    }
}
