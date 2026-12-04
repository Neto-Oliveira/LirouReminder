package com.liroureminder.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public final class ModuleSettingsTest {
    @Test
    public void defaultSettingsMatchConfirmedPreferences() {
        assertTrue(ModuleSettings.DEFAULT_ROUTINE_FOLLOWUP_AFTER_START);
        assertEquals(10, ModuleSettings.DEFAULT_SNOOZE_MINUTES);
        assertFalse(ModuleSettings.DEFAULT_ONBOARDING_COMPLETED);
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

    @Test
    public void onboardingCompletionDefaultsToFalseAndPersistsChanges() {
        InMemorySharedPreferences prefs = new InMemorySharedPreferences();
        ModuleSettings settings = new ModuleSettings(prefs);

        assertFalse(settings.hasCompletedOnboarding());

        settings.setOnboardingCompleted(true);
        assertTrue(settings.hasCompletedOnboarding());

        ModuleSettings reloaded = new ModuleSettings(prefs);
        assertTrue(reloaded.hasCompletedOnboarding());

        reloaded.setOnboardingCompleted(false);
        assertFalse(settings.hasCompletedOnboarding());
    }

    @Test
    public void moduleSelectionGuardKeepsAtLeastOneModuleEnabled() {
        assertEquals(3, ModuleSettings.countEnabledModules(true, true, true));
        assertEquals(1, ModuleSettings.countEnabledModules(false, true, false));
        assertEquals(0, ModuleSettings.countEnabledModules(false, false, false));

        assertTrue(ModuleSettings.canDisableModule(
                true, true, false, ModuleSettings.Module.MEDICATION
        ));
        assertFalse(ModuleSettings.canDisableModule(
                true, false, false, ModuleSettings.Module.MEDICATION
        ));
        assertFalse(ModuleSettings.canDisableModule(
                false, true, false, ModuleSettings.Module.ROUTINE
        ));
        assertFalse(ModuleSettings.canDisableModule(
                false, false, true, ModuleSettings.Module.EVALUATIONS
        ));
        assertTrue(ModuleSettings.canDisableModule(
                true, false, false, ModuleSettings.Module.ROUTINE
        ));
    }

    private static final class InMemorySharedPreferences implements SharedPreferences {
        private final Map<String, Object> values = new HashMap<>();

        @Override
        public Map<String, ?> getAll() {
            return Collections.unmodifiableMap(values);
        }

        @Override
        public String getString(String key, String defValue) {
            Object val = values.get(key);
            return val instanceof String ? (String) val : defValue;
        }

        @Override
        @SuppressWarnings("unchecked")
        public Set<String> getStringSet(String key, Set<String> defValues) {
            Object val = values.get(key);
            return val instanceof Set ? (Set<String>) val : defValues;
        }

        @Override
        public int getInt(String key, int defValue) {
            Object val = values.get(key);
            return val instanceof Integer ? (Integer) val : defValue;
        }

        @Override
        public long getLong(String key, long defValue) {
            Object val = values.get(key);
            return val instanceof Long ? (Long) val : defValue;
        }

        @Override
        public float getFloat(String key, float defValue) {
            Object val = values.get(key);
            return val instanceof Float ? (Float) val : defValue;
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            Object val = values.get(key);
            return val instanceof Boolean ? (Boolean) val : defValue;
        }

        @Override
        public boolean contains(String key) {
            return values.containsKey(key);
        }

        @Override
        public Editor edit() {
            return new Editor() {
                private final Map<String, Object> staged = new HashMap<>();
                private boolean clearRequested;

                @Override
                public Editor putString(String key, String value) {
                    staged.put(key, value);
                    return this;
                }

                @Override
                public Editor putStringSet(String key, Set<String> valuesSet) {
                    staged.put(key, valuesSet);
                    return this;
                }

                @Override
                public Editor putInt(String key, int value) {
                    staged.put(key, value);
                    return this;
                }

                @Override
                public Editor putLong(String key, long value) {
                    staged.put(key, value);
                    return this;
                }

                @Override
                public Editor putFloat(String key, float value) {
                    staged.put(key, value);
                    return this;
                }

                @Override
                public Editor putBoolean(String key, boolean value) {
                    staged.put(key, value);
                    return this;
                }

                @Override
                public Editor remove(String key) {
                    staged.put(key, null);
                    return this;
                }

                @Override
                public Editor clear() {
                    clearRequested = true;
                    return this;
                }

                @Override
                public boolean commit() {
                    apply();
                    return true;
                }

                @Override
                public void apply() {
                    if (clearRequested) {
                        values.clear();
                    }
                    for (Map.Entry<String, Object> entry : staged.entrySet()) {
                        if (entry.getValue() == null) {
                            values.remove(entry.getKey());
                        } else {
                            values.put(entry.getKey(), entry.getValue());
                        }
                    }
                }
            };
        }

        @Override
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
        }

        @Override
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) {
        }
    }
}
