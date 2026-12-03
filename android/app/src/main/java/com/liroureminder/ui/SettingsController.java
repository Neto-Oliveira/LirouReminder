package com.liroureminder.ui;

import android.app.Activity;
import android.widget.Switch;

import com.liroureminder.R;

public final class SettingsController {
    public interface Store {
        boolean isMedicationEnabled();
        boolean isRoutineEnabled();
        boolean areEvaluationsEnabled();
        void setMedicationEnabled(boolean enabled);
        void setRoutineEnabled(boolean enabled);
        void setEvaluationsEnabled(boolean enabled);
    }

    public interface Listener {
        void onSettingsChanged();
    }

    private final Switch medication;
    private final Switch routine;
    private final Switch evaluations;
    private final Store store;
    private final Listener listener;
    private boolean refreshing;

    public SettingsController(Activity activity, Store store, Listener listener) {
        this.store = store;
        this.listener = listener;
        ModuleUi.applyInsets(
                activity.findViewById(R.id.settings_scroll_content),
                activity.findViewById(R.id.settings_scroll_content)
        );
        medication = activity.findViewById(R.id.toggle_medication);
        routine = activity.findViewById(R.id.toggle_routine);
        evaluations = activity.findViewById(R.id.toggle_evaluations);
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
        refresh();
    }

    public void refresh() {
        refreshing = true;
        medication.setChecked(store.isMedicationEnabled());
        routine.setChecked(store.isRoutineEnabled());
        evaluations.setChecked(store.areEvaluationsEnabled());
        refreshing = false;
    }
}
