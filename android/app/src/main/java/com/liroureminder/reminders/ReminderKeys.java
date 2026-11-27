package com.liroureminder.reminders;

public final class ReminderKeys {
    private ReminderKeys() {
    }

    public static String create(
            long medicationId,
            long occurrenceScheduledFor,
            long reminderScheduledFor,
            long scheduleRevision
    ) {
        if (medicationId <= 0L || scheduleRevision < 0L) {
            throw new IllegalArgumentException("Identificação da ocorrência inválida.");
        }
        return medicationId + ":" + occurrenceScheduledFor + ":" + reminderScheduledFor
                + ":" + scheduleRevision;
    }

    public static String base(long medicationId, long occurrenceScheduledFor, long scheduleRevision) {
        return create(medicationId, occurrenceScheduledFor, occurrenceScheduledFor, scheduleRevision);
    }
}
