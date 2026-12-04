package com.liroureminder.ui;

import android.app.Activity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import com.liroureminder.R;
import com.liroureminder.reminders.ModuleSettings;

public final class SettingsController {
    public interface Store {
        boolean isMedicationEnabled();
        boolean isRoutineEnabled();
        boolean areEvaluationsEnabled();
        void setMedicationEnabled(boolean enabled);
        void setRoutineEnabled(boolean enabled);
        void setEvaluationsEnabled(boolean enabled);
        boolean isRoutineFollowupAfterStartEnabled();
        void setRoutineFollowupAfterStartEnabled(boolean enabled);
        int getSnoozeMinutes();
        void setSnoozeMinutes(int minutes);
    }

    public interface Listener {
        void onSettingsChanged();

        default void onReplayTutorialRequested() {
        }
    }

    private final Activity activity;
    private final Switch medication;
    private final Switch routine;
    private final Switch evaluations;
    private final Switch routineFollowupAfterStart;
    private final LinearLayout snoozeOptionsContainer;
    private final TextView[] snoozeChips;
    private final Store store;
    private final Listener listener;
    private boolean refreshing;

    public SettingsController(Activity activity, Store store, Listener listener) {
        this.activity = activity;
        this.store = store;
        this.listener = listener;
        ModuleUi.applyPageBottomInsets(
                activity.findViewById(R.id.settings_root),
                activity.findViewById(R.id.settings_scroll_content),
                96
        );
        medication = activity.findViewById(R.id.toggle_medication);
        routine = activity.findViewById(R.id.toggle_routine);
        evaluations = activity.findViewById(R.id.toggle_evaluations);
        routineFollowupAfterStart = activity.findViewById(R.id.toggle_routine_followup_after_start);
        snoozeOptionsContainer = activity.findViewById(R.id.settings_snooze_options);
        snoozeChips = new TextView[ModuleSettings.SUPPORTED_SNOOZE_MINUTES.length];

        buildSnoozeOptions();

        medication.setOnCheckedChangeListener((button, checked) -> {
            if (!refreshing) {
                store.setMedicationEnabled(checked);
                listener.onSettingsChanged();
            }
        });
        routine.setOnCheckedChangeListener((button, checked) -> {
            if (!refreshing) {
                store.setRoutineEnabled(checked);
                listener.onSettingsChanged();
            }
        });
        evaluations.setOnCheckedChangeListener((button, checked) -> {
            if (!refreshing) {
                store.setEvaluationsEnabled(checked);
                listener.onSettingsChanged();
            }
        });
        routineFollowupAfterStart.setOnCheckedChangeListener((button, checked) -> {
            if (!refreshing) {
                store.setRoutineFollowupAfterStartEnabled(checked);
                listener.onSettingsChanged();
            }
        });
        View replayTutorialBtn = activity.findViewById(R.id.settings_btn_replay_tutorial);
        if (replayTutorialBtn != null) {
            replayTutorialBtn.setOnClickListener(v -> listener.onReplayTutorialRequested());
        }
        refresh();
    }

    private void buildSnoozeOptions() {
        snoozeOptionsContainer.removeAllViews();
        int[] options = ModuleSettings.SUPPORTED_SNOOZE_MINUTES;
        for (int i = 0; i < options.length; i++) {
            final int minutes = options[i];
            TextView chip = ModuleUi.createChip(
                    activity,
                    activity.getString(R.string.settings_snooze_option, minutes),
                    false
            );
            chip.setPadding(
                    ModuleUi.dp(activity, 6), ModuleUi.dp(activity, 10),
                    ModuleUi.dp(activity, 6), ModuleUi.dp(activity, 10)
            );
            chip.setOnClickListener(v -> {
                if (!refreshing && store.getSnoozeMinutes() != minutes) {
                    store.setSnoozeMinutes(minutes);
                    updateSnoozeSelection(minutes);
                    listener.onSettingsChanged();
                }
            });
            snoozeChips[i] = chip;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, ModuleUi.dp(activity, 44), 1f
            );
            if (i > 0) {
                params.setMarginStart(ModuleUi.dp(activity, 8));
            }
            snoozeOptionsContainer.addView(chip, params);
        }
    }

    public void refresh() {
        refreshing = true;
        medication.setChecked(store.isMedicationEnabled());
        routine.setChecked(store.isRoutineEnabled());
        evaluations.setChecked(store.areEvaluationsEnabled());
        routineFollowupAfterStart.setChecked(store.isRoutineFollowupAfterStartEnabled());
        updateSnoozeSelection(store.getSnoozeMinutes());
        refreshing = false;
    }

    private void updateSnoozeSelection(int selectedMinutes) {
        int[] options = ModuleSettings.SUPPORTED_SNOOZE_MINUTES;
        for (int i = 0; i < options.length; i++) {
            ModuleUi.styleChip(snoozeChips[i], options[i] == selectedMinutes);
        }
    }
}
