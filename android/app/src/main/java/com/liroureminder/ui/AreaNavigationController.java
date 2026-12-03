package com.liroureminder.ui;

import android.app.Activity;
import android.graphics.Insets;
import android.os.Build;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ViewFlipper;

import com.liroureminder.R;

import java.util.ArrayList;
import java.util.List;

public final class AreaNavigationController {
    public interface SettingsProvider {
        boolean isMedicationEnabled();
        boolean isRoutineEnabled();
        boolean areEvaluationsEnabled();
    }

    public interface Listener {
        void onAreaChanged(AppArea area);
    }

    private final Activity activity;
    private final ViewFlipper flipper;
    private final LinearLayout navigation;
    private final SettingsProvider settings;
    private final Listener listener;
    private final List<AppArea> visibleAreas = new ArrayList<>();
    private AppArea currentArea = AppArea.MEDICATION;

    public AreaNavigationController(
            Activity activity,
            ViewFlipper flipper,
            LinearLayout navigation,
            SettingsProvider settings,
            Listener listener
    ) {
        this.activity = activity;
        this.flipper = flipper;
        this.navigation = navigation;
        this.settings = settings;
        this.listener = listener;
        bindButton(R.id.nav_medication, AppArea.MEDICATION);
        bindButton(R.id.nav_routine, AppArea.ROUTINE);
        bindButton(R.id.nav_evaluations, AppArea.EVALUATIONS);
        bindButton(R.id.nav_history, AppArea.HISTORY);
        bindButton(R.id.nav_settings, AppArea.SETTINGS);
        applyNavigationInsets();
        GestureDetector gestures = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onFling(MotionEvent first, MotionEvent second, float velocityX, float velocityY) {
                float deltaX = second.getX() - first.getX();
                float deltaY = second.getY() - first.getY();
                if (Math.abs(deltaX) > 120 && Math.abs(deltaX) > Math.abs(deltaY) * 1.4f) {
                    move(deltaX < 0 ? 1 : -1);
                    return true;
                }
                return false;
            }
        });
        flipper.setOnTouchListener((view, event) -> {
            gestures.onTouchEvent(event);
            return false;
        });
    }

    public void refresh() {
        visibleAreas.clear();
        if (settings.isMedicationEnabled()) visibleAreas.add(AppArea.MEDICATION);
        if (settings.isRoutineEnabled()) visibleAreas.add(AppArea.ROUTINE);
        if (settings.areEvaluationsEnabled()) visibleAreas.add(AppArea.EVALUATIONS);
        visibleAreas.add(AppArea.HISTORY);
        visibleAreas.add(AppArea.SETTINGS);

        updateButton(R.id.nav_medication, settings.isMedicationEnabled());
        updateButton(R.id.nav_routine, settings.isRoutineEnabled());
        updateButton(R.id.nav_evaluations, settings.areEvaluationsEnabled());
        if (!visibleAreas.contains(currentArea)) {
            currentArea = visibleAreas.get(0);
        }
        show(currentArea);
    }

    public void show(AppArea area) {
        if (!visibleAreas.contains(area)) {
            area = AppArea.SETTINGS;
        }
        currentArea = area;
        flipper.setDisplayedChild(area.ordinal());
        updateSelection();
        listener.onAreaChanged(area);
    }

    private void move(int direction) {
        int current = visibleAreas.indexOf(currentArea);
        if (current < 0) return;
        int next = (current + direction + visibleAreas.size()) % visibleAreas.size();
        show(visibleAreas.get(next));
    }

    private void bindButton(int id, AppArea area) {
        activity.findViewById(id).setOnClickListener(view -> show(area));
    }

    private void updateButton(int id, boolean visible) {
        activity.findViewById(id).setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void updateSelection() {
        updateSelected(R.id.nav_medication, AppArea.MEDICATION);
        updateSelected(R.id.nav_routine, AppArea.ROUTINE);
        updateSelected(R.id.nav_evaluations, AppArea.EVALUATIONS);
        updateSelected(R.id.nav_history, AppArea.HISTORY);
        updateSelected(R.id.nav_settings, AppArea.SETTINGS);
    }

    private void updateSelected(int id, AppArea area) {
        Button button = activity.findViewById(id);
        boolean selected = currentArea == area;
        button.setTextColor(activity.getColor(selected
                ? R.color.cornflower
                : R.color.color_text_secondary));
        button.setTypeface(selected ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
    }

    private void applyNavigationInsets() {
        navigation.setOnApplyWindowInsetsListener((view, insets) -> {
            int bottom = 0;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                Insets cutout = insets.getInsets(WindowInsets.Type.displayCutout());
                bottom = Math.max(bars.bottom, cutout.bottom);
            } else {
                bottom = insets.getSystemWindowInsetBottom();
            }
            int side = ModuleUi.dp(activity, 4);
            navigation.setPadding(side, 0, side, bottom);
            return insets;
        });
    }
}
