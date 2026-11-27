package com.liroureminder.model;

public final class DoseOccurrence {
    private final long medicationId;
    private final long occurrenceScheduledFor;
    private final long scheduleRevision;
    private final OccurrenceState state;

    public DoseOccurrence(
            long medicationId,
            long occurrenceScheduledFor,
            long scheduleRevision,
            OccurrenceState state
    ) {
        this.medicationId = medicationId;
        this.occurrenceScheduledFor = occurrenceScheduledFor;
        this.scheduleRevision = scheduleRevision;
        this.state = state;
    }

    public long getMedicationId() {
        return medicationId;
    }

    public long getOccurrenceScheduledFor() {
        return occurrenceScheduledFor;
    }

    public long getScheduleRevision() {
        return scheduleRevision;
    }

    public OccurrenceState getState() {
        return state;
    }
}
