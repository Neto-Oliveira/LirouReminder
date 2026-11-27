package com.liroureminder.model;

public final class Medication {
    public static final int ALL_DAYS_MASK = 0x7F;
    private static final long MILLIS_PER_DAY = 24L * 60L * 60L * 1000L;

    private final long id;
    private final String name;
    private final double dose;
    private final DoseUnit unit;
    private final int intervalHours;
    private final long firstDoseAt;
    private final boolean active;
    private final long scheduleRevision;
    private final ScheduleType scheduleType;
    private final String fixedTimes;
    private final int daysOfWeekMask;
    private final Integer durationDays;

    public Medication(
            long id,
            String name,
            double dose,
            DoseUnit unit,
            int intervalHours,
            long firstDoseAt,
            boolean active,
            long scheduleRevision
    ) {
        this(
                id, name, dose, unit, intervalHours, firstDoseAt, active, scheduleRevision,
                ScheduleType.INTERVAL, "", ALL_DAYS_MASK, null
        );
    }

    public Medication(
            long id,
            String name,
            double dose,
            DoseUnit unit,
            int intervalHours,
            long firstDoseAt,
            boolean active,
            long scheduleRevision,
            ScheduleType scheduleType,
            String fixedTimes,
            int daysOfWeekMask,
            Integer durationDays
    ) {
        this.id = id;
        this.name = name;
        this.dose = dose;
        this.unit = unit;
        this.intervalHours = intervalHours;
        this.firstDoseAt = firstDoseAt;
        this.active = active;
        this.scheduleRevision = scheduleRevision;
        this.scheduleType = scheduleType == null ? ScheduleType.INTERVAL : scheduleType;
        this.fixedTimes = fixedTimes == null ? "" : fixedTimes;
        this.daysOfWeekMask = daysOfWeekMask <= 0 ? ALL_DAYS_MASK : (daysOfWeekMask & ALL_DAYS_MASK);
        this.durationDays = durationDays;
    }

    public long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public double getDose() {
        return dose;
    }

    public DoseUnit getUnit() {
        return unit;
    }

    public int getIntervalHours() {
        return intervalHours;
    }

    public long getFirstDoseAt() {
        return firstDoseAt;
    }

    public boolean isActive() {
        return active;
    }

    public long getScheduleRevision() {
        return scheduleRevision;
    }

    public ScheduleType getScheduleType() {
        return scheduleType;
    }

    public String getFixedTimes() {
        return fixedTimes;
    }

    public int getDaysOfWeekMask() {
        return daysOfWeekMask;
    }

    public Integer getDurationDays() {
        return durationDays;
    }

    public Long getEndAt() {
        if (durationDays == null || durationDays <= 0) {
            return null;
        }
        return Math.addExact(firstDoseAt, Math.multiplyExact((long) durationDays, MILLIS_PER_DAY));
    }

    public Medication withId(long newId) {
        return new Medication(
                newId, name, dose, unit, intervalHours, firstDoseAt, active, scheduleRevision,
                scheduleType, fixedTimes, daysOfWeekMask, durationDays
        );
    }

    public Medication withActive(boolean newActive) {
        return new Medication(
                id, name, dose, unit, intervalHours, firstDoseAt, newActive, scheduleRevision,
                scheduleType, fixedTimes, daysOfWeekMask, durationDays
        );
    }

    public Medication withScheduleRevision(long newScheduleRevision) {
        return new Medication(
                id, name, dose, unit, intervalHours, firstDoseAt, active, newScheduleRevision,
                scheduleType, fixedTimes, daysOfWeekMask, durationDays
        );
    }
}
