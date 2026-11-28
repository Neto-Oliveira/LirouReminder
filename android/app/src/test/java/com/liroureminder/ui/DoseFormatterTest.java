package com.liroureminder.ui;

import static org.junit.Assert.assertEquals;

import com.liroureminder.model.DoseUnit;
import com.liroureminder.model.Medication;
import com.liroureminder.model.ScheduleType;
import com.liroureminder.reminders.NextDoseCalculator;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

public final class DoseFormatterTest {
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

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
            TimeZone.setDefault(UTC);
            Calendar cal = Calendar.getInstance(UTC);
            cal.set(2026, Calendar.NOVEMBER, 27, 14, 17, 0);
            cal.set(Calendar.MILLISECOND, 0);
            assertEquals("27/11/2026 14:17", DoseFormatter.formatDateTime(cal.getTimeInMillis()));
            assertEquals("27/11/2026", DoseFormatter.formatDate(cal.getTimeInMillis()));
            assertEquals("14:17", DoseFormatter.formatTime(cal.getTimeInMillis()));
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    @Test
    public void formatsWeeklyOnceBiweeklyAndMonthlySummaries() {
        Calendar cal = Calendar.getInstance(UTC);
        cal.set(2026, Calendar.NOVEMBER, 27, 0, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);
        long nov27 = cal.getTimeInMillis();

        int monMask = NextDoseCalculator.dayBit(Calendar.MONDAY);
        Medication onceWeek = new Medication(
                1L, "Vitamina D", 1.0, DoseUnit.CAPSULE, 24, nov27, true, 0L,
                ScheduleType.SPECIFIC_DAYS, "09:30", monMask, null
        );
        assertEquals("1x/semana · Seg às 09:30",
                DoseFormatter.formatScheduleSummary(onceWeek, UTC));

        Medication biweekly = new Medication(
                2L, "Injeção", 1.0, DoseUnit.MILLILITER, 24, nov27, true, 0L,
                ScheduleType.BIWEEKLY, "09:30", monMask, null
        );
        assertEquals("Quinzenal · Seg às 09:30",
                DoseFormatter.formatScheduleSummary(biweekly, UTC));

        Medication monthly = new Medication(
                3L, "B12", 1.0, DoseUnit.TABLET, 24, nov27, true, 0L,
                ScheduleType.MONTHLY, "09:30", Medication.ALL_DAYS_MASK, null
        );
        assertEquals("Mensal · Dia 27 às 09:30",
                DoseFormatter.formatScheduleSummary(monthly, UTC));
    }
}
