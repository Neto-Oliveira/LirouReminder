package com.liroureminder.ui;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public final class DoseFormatterTest {
    @Test
    public void parsesCommaAndDotDecimalDoses() {
        assertEquals(1.0d, DoseFormatter.parseDose("1"), 0.0001d);
        assertEquals(2.5d, DoseFormatter.parseDose("2,5"), 0.0001d);
        assertEquals(2.5d, DoseFormatter.parseDose("2.5"), 0.0001d);
        assertEquals("2,5", DoseFormatter.formatDose(2.5d));
        assertEquals("2", DoseFormatter.formatDose(2.0d));
    }

    @Test
    public void formatsDateTimeInPtBrPattern() {
        TimeZone previous = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            cal.set(2026, Calendar.NOVEMBER, 27, 14, 17, 0);
            cal.set(Calendar.MILLISECOND, 0);
            assertEquals("27/11/2026 14:17", DoseFormatter.formatDateTime(cal.getTimeInMillis()));
            assertEquals("27/11/2026", DoseFormatter.formatDate(cal.getTimeInMillis()));
            assertEquals("14:17", DoseFormatter.formatTime(cal.getTimeInMillis()));
        } finally {
            TimeZone.setDefault(previous);
        }
    }
}
