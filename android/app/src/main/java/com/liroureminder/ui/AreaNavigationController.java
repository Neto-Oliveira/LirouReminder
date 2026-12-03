package com.liroureminder.ui;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;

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

    private static final long INITIAL_VISIBLE_MS = 2200L;
    private static final long AUTO_HIDE_DELAY_MS = 1600L;
    private static final long FADE_IN_MS = 150L;
    private static final long FADE_OUT_MS = 250L;

    private final Activity activity;
    private final HorizontalSwipePager pager;
    private final LinearLayout indicatorBar;
    private final SettingsProvider settings;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<AppArea> visibleAreas = new ArrayList<>();
    private final float hiddenTranslationY;

    private AppArea currentArea = AppArea.MEDICATION;
    private AppArea highlightedArea = AppArea.MEDICATION;
    private AppArea lastAnnouncedArea;
    private boolean indicatorShown;
    private boolean initialHintScheduled;

    private final Runnable hideIndicatorRunnable = this::hideIndicator;

    public AreaNavigationController(
            Activity activity,
            HorizontalSwipePager pager,
            LinearLayout indicatorBar,
            SettingsProvider settings,
            Listener listener
    ) {
        this.activity = activity;
        this.pager = pager;
        this.indicatorBar = indicatorBar;
        this.settings = settings;
        this.listener = listener;
        this.hiddenTranslationY = ModuleUi.dp(activity, 10);

        bindButton(R.id.nav_medication, AppArea.MEDICATION);
        bindButton(R.id.nav_routine, AppArea.ROUTINE);
        bindButton(R.id.nav_evaluations, AppArea.EVALUATIONS);
        bindButton(R.id.nav_history, AppArea.HISTORY);
        bindButton(R.id.nav_settings, AppArea.SETTINGS);

        pager.setOnPageChangeListener(new HorizontalSwipePager.OnPageChangeListener() {
            @Override
            public void onDragStarted() {
                showIndicator(false);
            }

            @Override
            public void onPageScrolled(int position, float positionOffset) {
                if (visibleAreas.isEmpty()) {
                    return;
                }
                int liveIndex = Math.max(0, Math.min(
                        visibleAreas.size() - 1, Math.round(position + positionOffset)
                ));
                AppArea liveArea = visibleAreas.get(liveIndex);
                if (liveArea != highlightedArea) {
                    highlightedArea = liveArea;
                    updateSelection(highlightedArea);
                }
            }

            @Override
            public void onPageSelected(int position) {
                if (position >= 0 && position < visibleAreas.size()) {
                    currentArea = visibleAreas.get(position);
                    highlightedArea = currentArea;
                    updateSelection(highlightedArea);
                }
            }

            @Override
            public void onPageSettled(int position) {
                if (position >= 0 && position < visibleAreas.size()) {
                    AppArea settled = visibleAreas.get(position);
                    currentArea = settled;
                    highlightedArea = settled;
                    updateSelection(highlightedArea);
                    announceAreaIfChanged(settled);
                    listener.onAreaChanged(settled);
                }
                scheduleAutoHide(AUTO_HIDE_DELAY_MS);
            }
        });

        applyIndicatorInsets();
        indicatorBar.setAlpha(0f);
        indicatorBar.setTranslationY(hiddenTranslationY);
        indicatorBar.setVisibility(View.INVISIBLE);
        setButtonsEnabled(false);
    }

    public AppArea getCurrentArea() {
        return currentArea;
    }

    public void refresh() {
        visibleAreas.clear();
        if (settings.isMedicationEnabled()) {
            visibleAreas.add(AppArea.MEDICATION);
        }
        if (settings.isRoutineEnabled()) {
            visibleAreas.add(AppArea.ROUTINE);
        }
        if (settings.areEvaluationsEnabled()) {
            visibleAreas.add(AppArea.EVALUATIONS);
        }
        visibleAreas.add(AppArea.HISTORY);
        visibleAreas.add(AppArea.SETTINGS);

        updateButtonVisibility(R.id.nav_medication, settings.isMedicationEnabled());
        updateButtonVisibility(R.id.nav_routine, settings.isRoutineEnabled());
        updateButtonVisibility(R.id.nav_evaluations, settings.areEvaluationsEnabled());
        updateButtonVisibility(R.id.nav_history, true);
        updateButtonVisibility(R.id.nav_settings, true);

        if (!visibleAreas.contains(currentArea)) {
            currentArea = visibleAreas.get(0);
        }
        highlightedArea = currentArea;
        if (lastAnnouncedArea == null) {
            lastAnnouncedArea = currentArea;
        }

        List<Integer> activeIndices = new ArrayList<>(visibleAreas.size());
        for (AppArea area : visibleAreas) {
            activeIndices.add(area.ordinal());
        }
        int targetIndex = visibleAreas.indexOf(currentArea);
        pager.setActiveChildIndices(activeIndices, targetIndex);
        updateSelection(currentArea);
        listener.onAreaChanged(currentArea);

        if (!initialHintScheduled) {
            initialHintScheduled = true;
            showIndicator(true, INITIAL_VISIBLE_MS);
        }
    }

    public void show(AppArea area) {
        show(area, false, true);
    }

    public void show(AppArea area, boolean smooth, boolean revealIndicator) {
        if (!visibleAreas.contains(area)) {
            area = visibleAreas.isEmpty() ? AppArea.SETTINGS : visibleAreas.get(0);
        }
        int targetIndex = visibleAreas.indexOf(area);
        if (targetIndex < 0) {
            return;
        }
        currentArea = area;
        highlightedArea = area;
        updateSelection(currentArea);
        if (revealIndicator) {
            showIndicator(true, AUTO_HIDE_DELAY_MS);
        }
        pager.setCurrentItem(targetIndex, smooth);
        announceAreaIfChanged(area);
        if (!smooth) {
            listener.onAreaChanged(area);
        }
    }

    private void announceAreaIfChanged(AppArea area) {
        if (area != null && area != lastAnnouncedArea) {
            lastAnnouncedArea = area;
            announceArea(area);
        }
    }

    /** Alternativa acessível ao arraste: exibe a barra flutuante de ícones sob demanda. */
    public void revealIndicatorTemporarily() {
        showIndicator(true, INITIAL_VISIBLE_MS);
    }

    public void destroy() {
        handler.removeCallbacks(hideIndicatorRunnable);
        indicatorBar.animate().cancel();
    }

    private void showIndicator(boolean autoHide) {
        showIndicator(autoHide, AUTO_HIDE_DELAY_MS);
    }

    private void showIndicator(boolean autoHide, long hideDelayMs) {
        handler.removeCallbacks(hideIndicatorRunnable);
        indicatorBar.animate().cancel();
        indicatorBar.setVisibility(View.VISIBLE);
        setButtonsEnabled(true);

        if (!indicatorShown) {
            indicatorShown = true;
            if (ModuleUi.areAnimationsEnabled(activity)) {
                indicatorBar.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setDuration(FADE_IN_MS)
                        .withEndAction(null)
                        .start();
            } else {
                indicatorBar.setAlpha(1f);
                indicatorBar.setTranslationY(0f);
            }
        } else {
            indicatorBar.setAlpha(1f);
            indicatorBar.setTranslationY(0f);
        }

        if (autoHide) {
            scheduleAutoHide(hideDelayMs);
        }
    }

    private void scheduleAutoHide(long delayMs) {
        handler.removeCallbacks(hideIndicatorRunnable);
        handler.postDelayed(hideIndicatorRunnable, delayMs);
    }

    private void hideIndicator() {
        if (!indicatorShown) {
            return;
        }
        indicatorShown = false;
        setButtonsEnabled(false);
        indicatorBar.animate().cancel();

        if (ModuleUi.areAnimationsEnabled(activity)) {
            indicatorBar.animate()
                    .alpha(0f)
                    .translationY(hiddenTranslationY)
                    .setDuration(FADE_OUT_MS)
                    .withEndAction(() -> {
                        if (!indicatorShown) {
                            indicatorBar.setVisibility(View.INVISIBLE);
                        }
                    })
                    .start();
        } else {
            indicatorBar.setAlpha(0f);
            indicatorBar.setTranslationY(hiddenTranslationY);
            indicatorBar.setVisibility(View.INVISIBLE);
        }
    }

    private void setButtonsEnabled(boolean enabled) {
        indicatorBar.setClickable(enabled);
        for (int i = 0; i < indicatorBar.getChildCount(); i++) {
            View child = indicatorBar.getChildAt(i);
            child.setClickable(enabled);
            child.setFocusable(enabled);
        }
    }

    private void bindButton(int id, AppArea area) {
        ImageButton button = activity.findViewById(id);
        button.setOnClickListener(view -> {
            if (!indicatorShown) {
                return;
            }
            show(area, true, true);
        });
    }

    private void updateButtonVisibility(int id, boolean visible) {
        View button = activity.findViewById(id);
        button.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void updateSelection(AppArea activeArea) {
        updateSelected(R.id.nav_medication, AppArea.MEDICATION, activeArea);
        updateSelected(R.id.nav_routine, AppArea.ROUTINE, activeArea);
        updateSelected(R.id.nav_evaluations, AppArea.EVALUATIONS, activeArea);
        updateSelected(R.id.nav_history, AppArea.HISTORY, activeArea);
        updateSelected(R.id.nav_settings, AppArea.SETTINGS, activeArea);
    }

    private void updateSelected(int id, AppArea area, AppArea activeArea) {
        ImageButton button = activity.findViewById(id);
        boolean selected = activeArea == area;
        button.setSelected(selected);
        button.setBackgroundResource(selected
                ? R.drawable.bg_swipe_icon_active
                : R.drawable.bg_swipe_icon_inactive);
        button.setImageTintList(ColorStateList.valueOf(activity.getColor(selected
                ? R.color.swipe_indicator_icon_active
                : R.color.swipe_indicator_icon_inactive)));
    }

    private void announceArea(AppArea area) {
        int labelRes;
        switch (area) {
            case MEDICATION:
                labelRes = R.string.nav_area_medication;
                break;
            case ROUTINE:
                labelRes = R.string.nav_area_routine;
                break;
            case EVALUATIONS:
                labelRes = R.string.nav_area_evaluations;
                break;
            case HISTORY:
                labelRes = R.string.nav_area_history;
                break;
            case SETTINGS:
            default:
                labelRes = R.string.nav_area_settings;
                break;
        }
        pager.announceForAccessibility(activity.getString(labelRes));
    }

    private void applyIndicatorInsets() {
        int baseMargin = activity.getResources()
                .getDimensionPixelSize(R.dimen.swipe_indicator_margin_bottom);
        indicatorBar.setOnApplyWindowInsetsListener((view, insets) -> {
            int bottom = ModuleUi.extractSystemBarInsets(insets)[3];
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) indicatorBar.getLayoutParams();
            params.bottomMargin = baseMargin + bottom;
            indicatorBar.setLayoutParams(params);
            return insets;
        });
    }
}
