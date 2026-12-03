package com.liroureminder.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class ModuleSettingsTest {
    @Test
    public void defaultSettingsMatchConfirmedPreferences() {
        assertTrue(ModuleSettings.DEFAULT_ROUTINE_FOLLOWUP_AFTER_START);
        assertEquals(10, ModuleSettings.DEFAULT_SNOOZE_MINUTES);
    }

    @Test
    public void supportedSnoozeOptionsAreFiveTenFifteenAndThirtyMinutes() {
        for (int valid : new int[]{5, 10, 15, 30}) {
            assertTrue("Esperado válido: " + valid, ModuleSettings.isSupportedSnoozeMinutes(valid));
            assertEquals(valid, ModuleSettings.normalizeSnoozeMinutes(valid));
            assertEquals(valid * 60_000L, ModuleSettings.snoozeDelayMillis(valid));
        }

        for (int invalid : new int[]{-5, 0, 1, 7, 20, 45, 60}) {
            assertFalse("Esperado inválido: " + invalid, ModuleSettings.isSupportedSnoozeMinutes(invalid));
            assertEquals(10, ModuleSettings.normalizeSnoozeMinutes(invalid));
            assertEquals(10L * 60_000L, ModuleSettings.snoozeDelayMillis(invalid));
        }
    }
}
