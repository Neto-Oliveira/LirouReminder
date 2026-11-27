package com.liroureminder.reminders;

public final class ReminderRequestCodes {
    private static final int SNOOZE_DOMAIN_BIT = 0x40000000;
    private static final int VALUE_MASK = 0x3fffffff;

    private ReminderRequestCodes() {
    }

    public static int baseAlarm(long medicationId, long occurrenceScheduledFor) {
        return occurrenceHash(medicationId, occurrenceScheduledFor) & VALUE_MASK;
    }

    public static int snoozeAlarm(long medicationId, long occurrenceScheduledFor) {
        return baseAlarm(medicationId, occurrenceScheduledFor) | SNOOZE_DOMAIN_BIT;
    }

    public static int notification(long medicationId, long occurrenceScheduledFor) {
        return occurrenceHash(medicationId, occurrenceScheduledFor) & Integer.MAX_VALUE;
    }

    public static int action(String reminderKey, String action) {
        return (reminderKey.hashCode() * 31 + action.hashCode()) & Integer.MAX_VALUE;
    }

    private static int occurrenceHash(long medicationId, long occurrenceScheduledFor) {
        long value = medicationId * 31L + occurrenceScheduledFor;
        value ^= value >>> 32;
        value *= 0x45d9f3bL;
        value ^= value >>> 28;
        return (int) value;
    }
}
