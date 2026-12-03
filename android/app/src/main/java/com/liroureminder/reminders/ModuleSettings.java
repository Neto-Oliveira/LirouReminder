package com.liroureminder.reminders;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Objects;

/** Preferências dos módulos; desativar um módulo não remove nenhum dado persistido. */
public final class ModuleSettings {
    public enum Module {
        MEDICATION("medication_enabled"),
        ROUTINE("routine_enabled"),
        EVALUATIONS("evaluations_enabled");

        private final String preferenceKey;

        Module(String preferenceKey) {
            this.preferenceKey = preferenceKey;
        }
    }

    private static final String PREFERENCES_NAME = "lirou_module_settings";

    private final SharedPreferences preferences;

    public ModuleSettings(Context context) {
        Objects.requireNonNull(context, "Informe o contexto.");
        Context applicationContext = context.getApplicationContext();
        Context safeContext = applicationContext == null ? context : applicationContext;
        preferences = safeContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
    }

    public boolean isEnabled(Module module) {
        Objects.requireNonNull(module, "Informe o módulo.");
        return preferences.getBoolean(module.preferenceKey, true);
    }

    public void setEnabled(Module module, boolean enabled) {
        Objects.requireNonNull(module, "Informe o módulo.");
        preferences.edit().putBoolean(module.preferenceKey, enabled).apply();
    }

    public boolean isMedicationEnabled() {
        return isEnabled(Module.MEDICATION);
    }

    public boolean isRoutineEnabled() {
        return isEnabled(Module.ROUTINE);
    }

    public boolean isEvaluationsEnabled() {
        return isEnabled(Module.EVALUATIONS);
    }

    public void setMedicationEnabled(boolean enabled) {
        setEnabled(Module.MEDICATION, enabled);
    }

    public void setRoutineEnabled(boolean enabled) {
        setEnabled(Module.ROUTINE, enabled);
    }

    public void setEvaluationsEnabled(boolean enabled) {
        setEnabled(Module.EVALUATIONS, enabled);
    }
}
