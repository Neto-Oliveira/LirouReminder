package com.liroureminder.reminders;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Objects;

/** Preferências dos módulos; desativar um módulo não remove nenhum dado persistido. */
public final class ModuleSettings {
    public static final int DEFAULT_SNOOZE_MINUTES = 10;
    public static final int[] SUPPORTED_SNOOZE_MINUTES = {5, 10, 15, 30};
    public static final boolean DEFAULT_ROUTINE_FOLLOWUP_AFTER_START = true;
    public static final boolean DEFAULT_ONBOARDING_COMPLETED = false;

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
    private static final String KEY_ROUTINE_FOLLOWUP_AFTER_START = "routine_followup_after_start";
    private static final String KEY_SNOOZE_MINUTES = "snooze_minutes";
    private static final String KEY_ONBOARDING_COMPLETED = "onboarding_completed";

    private final SharedPreferences preferences;

    public ModuleSettings(Context context) {
        Objects.requireNonNull(context, "Informe o contexto.");
        Context applicationContext = context.getApplicationContext();
        Context safeContext = applicationContext == null ? context : applicationContext;
        preferences = safeContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
    }

    ModuleSettings(SharedPreferences preferences) {
        this.preferences = Objects.requireNonNull(preferences, "Informe as preferências.");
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

    /**
     * Quando ativo (padrão {@code true}), mantém o check-in de acompanhamento (+30 min) mesmo
     * após o usuário tocar em "Comecei", perguntando se ainda está na atividade.
     */
    public boolean isRoutineFollowupAfterStartEnabled() {
        return preferences.getBoolean(
                KEY_ROUTINE_FOLLOWUP_AFTER_START, DEFAULT_ROUTINE_FOLLOWUP_AFTER_START
        );
    }

    public void setRoutineFollowupAfterStartEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_ROUTINE_FOLLOWUP_AFTER_START, enabled).apply();
    }

    /** Duração configurada do adiamento (5, 10, 15 ou 30 min; padrão 10 min). */
    public int getSnoozeMinutes() {
        return normalizeSnoozeMinutes(preferences.getInt(KEY_SNOOZE_MINUTES, DEFAULT_SNOOZE_MINUTES));
    }

    public void setSnoozeMinutes(int minutes) {
        if (!isSupportedSnoozeMinutes(minutes)) {
            throw new IllegalArgumentException(
                    "O adiamento deve ser de 5, 10, 15 ou 30 minutos."
            );
        }
        preferences.edit().putInt(KEY_SNOOZE_MINUTES, minutes).apply();
    }

    public long getSnoozeDelayMillis() {
        return snoozeDelayMillis(getSnoozeMinutes());
    }

    /** Indica se o tutorial interativo inicial já foi concluído ou pulado pelo usuário. */
    public boolean hasCompletedOnboarding() {
        return preferences.getBoolean(KEY_ONBOARDING_COMPLETED, DEFAULT_ONBOARDING_COMPLETED);
    }

    public void setOnboardingCompleted(boolean completed) {
        preferences.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply();
    }

    /** Conta quantos módulos principais estão ativos no conjunto informado. */
    public static int countEnabledModules(
            boolean medicationEnabled, boolean routineEnabled, boolean evaluationsEnabled
    ) {
        int count = 0;
        if (medicationEnabled) count++;
        if (routineEnabled) count++;
        if (evaluationsEnabled) count++;
        return count;
    }

    /** Garante que pelo menos um módulo permaneça ativo ao desmarcar uma área no tutorial. */
    public static boolean canDisableModule(
            boolean medicationEnabled,
            boolean routineEnabled,
            boolean evaluationsEnabled,
            Module target
    ) {
        Objects.requireNonNull(target, "Informe o módulo.");
        boolean currentlyEnabled;
        switch (target) {
            case MEDICATION:
                currentlyEnabled = medicationEnabled;
                break;
            case ROUTINE:
                currentlyEnabled = routineEnabled;
                break;
            case EVALUATIONS:
            default:
                currentlyEnabled = evaluationsEnabled;
                break;
        }
        if (!currentlyEnabled) {
            return true;
        }
        return countEnabledModules(medicationEnabled, routineEnabled, evaluationsEnabled) > 1;
    }

    public static boolean isSupportedSnoozeMinutes(int minutes) {
        for (int supported : SUPPORTED_SNOOZE_MINUTES) {
            if (supported == minutes) {
                return true;
            }
        }
        return false;
    }

    public static int normalizeSnoozeMinutes(int minutes) {
        return isSupportedSnoozeMinutes(minutes) ? minutes : DEFAULT_SNOOZE_MINUTES;
    }

    public static long snoozeDelayMillis(int minutes) {
        return normalizeSnoozeMinutes(minutes) * 60_000L;
    }
}
