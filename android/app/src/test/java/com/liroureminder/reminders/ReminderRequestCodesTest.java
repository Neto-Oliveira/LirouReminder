package com.liroureminder.reminders;

import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

public final class ReminderRequestCodesTest {
    @Test
    public void baseAndSnoozeAlarmCodesNeverCollideForSameOccurrence() {
        long medId = 7L;
        long occurrence = 1_795_800_000_000L;
        assertNotEquals(
                ReminderRequestCodes.baseAlarm(medId, occurrence),
                ReminderRequestCodes.snoozeAlarm(medId, occurrence)
        );
    }
}
