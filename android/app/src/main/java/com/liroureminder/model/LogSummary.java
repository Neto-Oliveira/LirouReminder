package com.liroureminder.model;

public final class LogSummary {
    private final int takenCount;
    private final int snoozedCount;

    public LogSummary(int takenCount, int snoozedCount) {
        this.takenCount = takenCount;
        this.snoozedCount = snoozedCount;
    }

    public int getTakenCount() {
        return takenCount;
    }

    public int getSnoozedCount() {
        return snoozedCount;
    }
}
