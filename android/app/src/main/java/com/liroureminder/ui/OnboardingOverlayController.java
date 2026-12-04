package com.liroureminder.ui;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.liroureminder.R;
import com.liroureminder.reminders.ModuleSettings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

/**
 * Controlador do tutorial interativo de primeira abertura (5 passos práticos).
 * Reutiliza apenas componentes nativos do Android SDK e respeita animações do sistema e TalkBack.
 */
public final class OnboardingOverlayController {
    public interface Listener {
        void onOnboardingDismissed(boolean modulesChanged);
        void onRequestNotificationPermission();
    }

    private static final int TOTAL_STEPS = 5;
    private static final int MINI_HEATMAP_WEEKS = 8;
    private static final long STEP_TRANSITION_MS = 220L;
    private static final long OVERLAY_FADE_MS = 220L;
    private static final long MINI_BAR_FADE_IN_MS = 140L;
    private static final long MINI_BAR_FADE_OUT_MS = 240L;
    private static final long MINI_BAR_AUTO_HIDE_MS = 1250L;
    private static final String[] MONTH_ABBR = {
            "jan", "fev", "mar", "abr", "mai", "jun",
            "jul", "ago", "set", "out", "nov", "dez"
    };

    private final Activity activity;
    private final ModuleSettings moduleSettings;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final DecelerateInterpolator decelerate = new DecelerateInterpolator(1.6f);

    private final View overlayRoot;
    private final View headerView;
    private final View footerView;
    private final ScrollView scrollView;
    private final View[] progressSegments;
    private final TextView stepCounterText;
    private final View skipButton;
    private final TextView backButton;
    private final TextView primaryButton;
    private final View[] stepViews;

    // Step 1: Module picker
    private final View cardMed;
    private final View cardRoutine;
    private final View cardEval;
    private final ImageView cardMedIcon;
    private final ImageView cardRoutineIcon;
    private final ImageView cardEvalIcon;
    private final TextView cardMedState;
    private final TextView cardRoutineState;
    private final TextView cardEvalState;
    private final TextView step1GuardHint;

    // Step 2: Stories swipe sandbox
    private final HorizontalSwipePager swipePager;
    private final LinearLayout miniIndicatorBar;
    private final ImageView[] miniNavIcons;
    private final ImageButton swipePrevBtn;
    private final ImageButton swipeNextBtn;
    private final View swipeStatusBadge;
    private final ImageView swipeStatusIcon;
    private final TextView swipeStatusText;
    private final float miniBarHiddenOffsetY;
    private boolean miniBarVisible;
    private boolean swipeDemoCompleted;
    private int swipeCurrentPage;
    private final Runnable hideMiniBarRunnable = this::hideMiniIndicatorBar;

    // Step 3: One-tap Tomei sandbox
    private final TextView demoMedLabel;
    private final TextView demoMedHint;
    private final View demoBtnTaken;
    private final ImageView demoBtnTakenIcon;
    private final TextView demoBtnTakenLabel;
    private final View demoBtnSnooze;
    private final View demoBtnReset;
    private boolean demoDoseTaken;

    // Step 4: Mini heatmap zoom sandbox
    private final HeatmapView demoHeatmap;
    private final HorizontalScrollView demoHeatmapScroll;
    private final TextView demoZoomOut;
    private final TextView demoZoomReset;
    private final TextView demoZoomIn;
    private final TextView demoHeatmapStatus;
    private final List<Integer> demoDayNumbers = new ArrayList<>();

    // Step 5: Notifications
    private final View notificationsButton;
    private final View notificationsGrantedBadge;

    private int currentStep;
    private boolean modulesChanged;
    private boolean dismissing;
    private OnBackInvokedCallback backInvokedCallback;

    public OnboardingOverlayController(
            Activity activity, ModuleSettings moduleSettings, Listener listener
    ) {
        this.activity = activity;
        this.moduleSettings = moduleSettings;
        this.listener = listener;
        this.miniBarHiddenOffsetY = ModuleUi.dp(activity, 8);

        overlayRoot = activity.findViewById(R.id.onboarding_overlay);
        headerView = activity.findViewById(R.id.onboarding_header);
        footerView = activity.findViewById(R.id.onboarding_footer);
        scrollView = activity.findViewById(R.id.onboarding_scroll);
        progressSegments = new View[]{
                activity.findViewById(R.id.onboarding_seg_0),
                activity.findViewById(R.id.onboarding_seg_1),
                activity.findViewById(R.id.onboarding_seg_2),
                activity.findViewById(R.id.onboarding_seg_3),
                activity.findViewById(R.id.onboarding_seg_4)
        };
        stepCounterText = activity.findViewById(R.id.onboarding_step_counter);
        skipButton = activity.findViewById(R.id.onboarding_btn_skip);
        backButton = activity.findViewById(R.id.onboarding_btn_back);
        primaryButton = activity.findViewById(R.id.onboarding_btn_primary);
        stepViews = new View[]{
                activity.findViewById(R.id.onboarding_step_1),
                activity.findViewById(R.id.onboarding_step_2),
                activity.findViewById(R.id.onboarding_step_3),
                activity.findViewById(R.id.onboarding_step_4),
                activity.findViewById(R.id.onboarding_step_5)
        };

        // Step 1 views
        cardMed = activity.findViewById(R.id.onboarding_card_med);
        cardRoutine = activity.findViewById(R.id.onboarding_card_routine);
        cardEval = activity.findViewById(R.id.onboarding_card_eval);
        cardMedIcon = activity.findViewById(R.id.onboarding_card_med_icon);
        cardRoutineIcon = activity.findViewById(R.id.onboarding_card_routine_icon);
        cardEvalIcon = activity.findViewById(R.id.onboarding_card_eval_icon);
        cardMedState = activity.findViewById(R.id.onboarding_card_med_state);
        cardRoutineState = activity.findViewById(R.id.onboarding_card_routine_state);
        cardEvalState = activity.findViewById(R.id.onboarding_card_eval_state);
        step1GuardHint = activity.findViewById(R.id.onboarding_step1_guard_hint);

        // Step 2 views
        swipePager = activity.findViewById(R.id.onboarding_swipe_pager);
        miniIndicatorBar = activity.findViewById(R.id.onboarding_mini_indicator_bar);
        miniNavIcons = new ImageView[]{
                activity.findViewById(R.id.onboarding_mini_nav_med),
                activity.findViewById(R.id.onboarding_mini_nav_routine),
                activity.findViewById(R.id.onboarding_mini_nav_eval)
        };
        swipePrevBtn = activity.findViewById(R.id.onboarding_swipe_prev);
        swipeNextBtn = activity.findViewById(R.id.onboarding_swipe_next);
        swipeStatusBadge = activity.findViewById(R.id.onboarding_swipe_status_badge);
        swipeStatusIcon = activity.findViewById(R.id.onboarding_swipe_status_icon);
        swipeStatusText = activity.findViewById(R.id.onboarding_swipe_status_text);

        // Step 3 views
        demoMedLabel = activity.findViewById(R.id.onboarding_demo_med_label);
        demoMedHint = activity.findViewById(R.id.onboarding_demo_med_hint);
        demoBtnTaken = activity.findViewById(R.id.onboarding_demo_btn_taken);
        demoBtnTakenIcon = activity.findViewById(R.id.onboarding_demo_btn_taken_icon);
        demoBtnTakenLabel = activity.findViewById(R.id.onboarding_demo_btn_taken_label);
        demoBtnSnooze = activity.findViewById(R.id.onboarding_demo_btn_snooze);
        demoBtnReset = activity.findViewById(R.id.onboarding_demo_btn_reset);

        // Step 4 views
        demoHeatmap = activity.findViewById(R.id.onboarding_heatmap_view);
        demoHeatmapScroll = activity.findViewById(R.id.onboarding_heatmap_scroll);
        demoZoomOut = activity.findViewById(R.id.onboarding_heatmap_zoom_out);
        demoZoomReset = activity.findViewById(R.id.onboarding_heatmap_zoom_reset);
        demoZoomIn = activity.findViewById(R.id.onboarding_heatmap_zoom_in);
        demoHeatmapStatus = activity.findViewById(R.id.onboarding_heatmap_status);

        // Step 5 views
        notificationsButton = activity.findViewById(R.id.onboarding_btn_notifications);
        notificationsGrantedBadge = activity.findViewById(
                R.id.onboarding_notifications_granted_badge
        );

        applyWindowInsets();
        bindChromeActions();
        bindStep1();
        bindStep2();
        bindStep3();
        bindStep4();
        bindStep5();
    }

    public boolean isVisible() {
        return overlayRoot.getVisibility() == View.VISIBLE && !dismissing;
    }

    public void show(boolean isReplay) {
        handler.removeCallbacksAndMessages(null);
        overlayRoot.animate().cancel();
        dismissing = false;
        modulesChanged = false;
        currentStep = 0;

        resetStep1();
        resetStep2();
        resetStep3();
        resetStep4();
        refreshNotificationPermissionUi();

        for (int i = 0; i < stepViews.length; i++) {
            stepViews[i].animate().cancel();
            stepViews[i].setAlpha(1f);
            stepViews[i].setTranslationX(0f);
            stepViews[i].setVisibility(i == 0 ? View.VISIBLE : View.GONE);
        }
        scrollView.scrollTo(0, 0);
        updateChromeForStep(0, false);

        overlayRoot.setVisibility(View.VISIBLE);
        registerBackCallbackIfNeeded();
        if (ModuleUi.areAnimationsEnabled(activity)) {
            overlayRoot.setAlpha(0f);
            overlayRoot.setTranslationY(ModuleUi.dp(activity, isReplay ? 18 : 10));
            overlayRoot.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(OVERLAY_FADE_MS)
                    .setInterpolator(decelerate)
                    .withEndAction(() -> announceStep(0))
                    .start();
        } else {
            overlayRoot.setAlpha(1f);
            overlayRoot.setTranslationY(0f);
            announceStep(0);
        }
    }

    public void dismiss(boolean markCompleted) {
        if (overlayRoot.getVisibility() != View.VISIBLE || dismissing) {
            return;
        }
        dismissing = true;
        unregisterBackCallbackIfNeeded();
        handler.removeCallbacksAndMessages(null);
        miniIndicatorBar.animate().cancel();
        if (markCompleted) {
            moduleSettings.setOnboardingCompleted(true);
        }
        final boolean changed = modulesChanged;
        Runnable finishAction = () -> {
            overlayRoot.setVisibility(View.GONE);
            overlayRoot.setAlpha(1f);
            overlayRoot.setTranslationY(0f);
            dismissing = false;
            listener.onOnboardingDismissed(changed);
        };
        if (ModuleUi.areAnimationsEnabled(activity)) {
            overlayRoot.animate()
                    .alpha(0f)
                    .translationY(ModuleUi.dp(activity, 14))
                    .setDuration(OVERLAY_FADE_MS)
                    .setInterpolator(decelerate)
                    .withEndAction(finishAction)
                    .start();
        } else {
            finishAction.run();
        }
    }

    public boolean handleBackPressed() {
        if (!isVisible()) {
            return false;
        }
        if (currentStep > 0) {
            goToStep(currentStep - 1);
        } else {
            dismiss(true);
        }
        return true;
    }

    public void onNotificationPermissionUpdated() {
        refreshNotificationPermissionUi();
    }

    public void destroy() {
        unregisterBackCallbackIfNeeded();
        handler.removeCallbacksAndMessages(null);
        overlayRoot.animate().cancel();
        miniIndicatorBar.animate().cancel();
        for (View step : stepViews) {
            step.animate().cancel();
        }
    }

    private void registerBackCallbackIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backInvokedCallback == null) {
            backInvokedCallback = this::handleBackPressed;
            activity.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, backInvokedCallback
            );
        }
    }

    private void unregisterBackCallbackIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && backInvokedCallback != null) {
            activity.getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    backInvokedCallback
            );
            backInvokedCallback = null;
        }
    }

    private void applyWindowInsets() {
        int baseSide = ModuleUi.dp(activity, 20);
        int baseHeaderTop = ModuleUi.dp(activity, 14);
        int baseHeaderBottom = ModuleUi.dp(activity, 8);
        int baseFooterTop = ModuleUi.dp(activity, 10);
        int baseFooterBottom = ModuleUi.dp(activity, 18);

        overlayRoot.setOnApplyWindowInsetsListener((view, insets) -> {
            int[] bars = ModuleUi.extractSystemBarInsets(insets);
            headerView.setPadding(
                    baseSide + bars[0],
                    baseHeaderTop + bars[1],
                    baseSide + bars[2],
                    baseHeaderBottom
            );
            footerView.setPadding(
                    baseSide + bars[0],
                    baseFooterTop,
                    baseSide + bars[2],
                    baseFooterBottom + bars[3]
            );
            return insets;
        });
    }

    private void bindChromeActions() {
        skipButton.setOnClickListener(v -> dismiss(true));
        backButton.setOnClickListener(v -> {
            if (currentStep > 0) {
                goToStep(currentStep - 1);
            }
        });
        primaryButton.setOnClickListener(v -> {
            if (currentStep < TOTAL_STEPS - 1) {
                goToStep(currentStep + 1);
            } else {
                dismiss(true);
            }
        });
    }

    private void goToStep(int targetStep) {
        if (targetStep < 0 || targetStep >= TOTAL_STEPS || targetStep == currentStep) {
            return;
        }
        int previousStep = currentStep;
        currentStep = targetStep;
        boolean forward = targetStep > previousStep;

        View outgoing = stepViews[previousStep];
        View incoming = stepViews[targetStep];
        outgoing.animate().cancel();
        incoming.animate().cancel();

        outgoing.setVisibility(View.GONE);
        outgoing.setAlpha(1f);
        outgoing.setTranslationX(0f);

        incoming.setVisibility(View.VISIBLE);
        scrollView.scrollTo(0, 0);

        if (ModuleUi.areAnimationsEnabled(activity)) {
            float offset = ModuleUi.dp(activity, forward ? 24 : -24);
            incoming.setAlpha(0f);
            incoming.setTranslationX(offset);
            incoming.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(STEP_TRANSITION_MS)
                    .setInterpolator(decelerate)
                    .start();
        } else {
            incoming.setAlpha(1f);
            incoming.setTranslationX(0f);
        }

        updateChromeForStep(targetStep, true);
        onStepEntered(targetStep);
        announceStep(targetStep);
    }

    private void updateChromeForStep(int step, boolean animateSegments) {
        stepCounterText.setText(activity.getString(
                R.string.onboarding_step_progress, step + 1, TOTAL_STEPS
        ));
        backButton.setVisibility(step > 0 ? View.VISIBLE : View.GONE);
        primaryButton.setText(step == TOTAL_STEPS - 1
                ? R.string.onboarding_start
                : R.string.onboarding_continue);

        boolean animate = animateSegments && ModuleUi.areAnimationsEnabled(activity);
        for (int i = 0; i < progressSegments.length; i++) {
            View seg = progressSegments[i];
            float targetScale = i <= step ? 1f : 0f;
            seg.setPivotX(0f);
            seg.animate().cancel();
            if (animate) {
                seg.animate()
                        .scaleX(targetScale)
                        .setDuration(STEP_TRANSITION_MS)
                        .setInterpolator(decelerate)
                        .start();
            } else {
                seg.setScaleX(targetScale);
            }
        }
    }

    private void onStepEntered(int step) {
        if (step == 1) {
            showMiniIndicatorBar(true);
        } else {
            handler.removeCallbacks(hideMiniBarRunnable);
        }
        if (step == 3) {
            demoHeatmapScroll.post(() -> demoHeatmapScroll.fullScroll(View.FOCUS_RIGHT));
        } else if (step == 4) {
            refreshNotificationPermissionUi();
        }
    }

    private void announceStep(int step) {
        int titleId;
        switch (step) {
            case 0:
                titleId = R.string.onboarding_step1_title;
                break;
            case 1:
                titleId = R.string.onboarding_step2_title;
                break;
            case 2:
                titleId = R.string.onboarding_step3_title;
                break;
            case 3:
                titleId = R.string.onboarding_step4_title;
                break;
            case 4:
            default:
                titleId = R.string.onboarding_step5_title;
                break;
        }
        overlayRoot.announceForAccessibility(
                activity.getString(R.string.onboarding_step_progress, step + 1, TOTAL_STEPS)
                        + ". " + activity.getString(titleId)
        );
    }

    // -------------------------------------------------------------------------
    // Step 1: Live Module Picker
    // -------------------------------------------------------------------------

    private void bindStep1() {
        cardMed.setOnClickListener(v -> toggleModule(ModuleSettings.Module.MEDICATION));
        cardRoutine.setOnClickListener(v -> toggleModule(ModuleSettings.Module.ROUTINE));
        cardEval.setOnClickListener(v -> toggleModule(ModuleSettings.Module.EVALUATIONS));
    }

    private void resetStep1() {
        step1GuardHint.setVisibility(View.GONE);
        refreshModuleCards();
    }

    private void toggleModule(ModuleSettings.Module module) {
        boolean med = moduleSettings.isMedicationEnabled();
        boolean routine = moduleSettings.isRoutineEnabled();
        boolean eval = moduleSettings.isEvaluationsEnabled();
        boolean currentlyEnabled = moduleSettings.isEnabled(module);

        if (currentlyEnabled && !ModuleSettings.canDisableModule(med, routine, eval, module)) {
            step1GuardHint.setVisibility(View.VISIBLE);
            step1GuardHint.announceForAccessibility(
                    activity.getString(R.string.onboarding_module_min_one_hint)
            );
            return;
        }

        step1GuardHint.setVisibility(View.GONE);
        moduleSettings.setEnabled(module, !currentlyEnabled);
        modulesChanged = true;
        refreshModuleCards();
    }

    private void refreshModuleCards() {
        styleModuleCard(
                cardMed,
                cardMedIcon,
                cardMedState,
                moduleSettings.isMedicationEnabled(),
                R.string.onboarding_module_medication_title
        );
        styleModuleCard(
                cardRoutine,
                cardRoutineIcon,
                cardRoutineState,
                moduleSettings.isRoutineEnabled(),
                R.string.onboarding_module_routine_title
        );
        styleModuleCard(
                cardEval,
                cardEvalIcon,
                cardEvalState,
                moduleSettings.isEvaluationsEnabled(),
                R.string.onboarding_module_evaluations_title
        );
    }

    private void styleModuleCard(
            View card, ImageView icon, TextView stateBadge, boolean enabled, int titleRes
    ) {
        card.setBackgroundResource(enabled
                ? R.drawable.bg_onboarding_card_selected
                : R.drawable.bg_onboarding_card_unselected);
        card.setAlpha(enabled ? 1f : 0.78f);

        int tintColor = activity.getColor(enabled
                ? R.color.color_badge_active_text
                : R.color.color_badge_paused_text);
        icon.setImageTintList(ColorStateList.valueOf(tintColor));

        stateBadge.setText(enabled
                ? R.string.onboarding_module_state_on
                : R.string.onboarding_module_state_off);
        stateBadge.setBackgroundResource(enabled
                ? R.drawable.bg_onboarding_badge_success
                : R.drawable.bg_pill_subtle);
        stateBadge.setTextColor(activity.getColor(enabled
                ? R.color.color_badge_active_text
                : R.color.color_badge_paused_text));

        String stateLabel = activity.getString(enabled
                ? R.string.onboarding_module_state_on
                : R.string.onboarding_module_state_off);
        card.setContentDescription(activity.getString(titleRes) + ", " + stateLabel);
    }

    // -------------------------------------------------------------------------
    // Step 2: Live Stories Swipe Sandbox
    // -------------------------------------------------------------------------

    private void bindStep2() {
        swipePager.setActiveChildIndices(Arrays.asList(0, 1, 2), 0);
        swipePager.setOnPageChangeListener(new HorizontalSwipePager.OnPageChangeListener() {
            @Override
            public void onDragStarted() {
                showMiniIndicatorBar(false);
            }

            @Override
            public void onPageScrolled(int position, float positionOffset) {
                int liveIndex = Math.max(0, Math.min(2, Math.round(position + positionOffset)));
                updateMiniIndicatorSelection(liveIndex);
            }

            @Override
            public void onPageSelected(int position) {
                swipeCurrentPage = position;
                updateMiniIndicatorSelection(position);
                updateSwipeArrows();
                if (position != 0) {
                    markSwipeDemoCompleted();
                }
            }

            @Override
            public void onPageSettled(int position) {
                swipeCurrentPage = position;
                updateMiniIndicatorSelection(position);
                updateSwipeArrows();
                scheduleMiniBarAutoHide();
            }
        });

        swipePrevBtn.setOnClickListener(v -> {
            if (swipeCurrentPage > 0) {
                int target = swipeCurrentPage - 1;
                showMiniIndicatorBar(true);
                swipePager.setCurrentItem(target, true);
                markSwipeDemoCompleted();
            }
        });
        swipeNextBtn.setOnClickListener(v -> {
            if (swipeCurrentPage < 2) {
                int target = swipeCurrentPage + 1;
                showMiniIndicatorBar(true);
                swipePager.setCurrentItem(target, true);
                markSwipeDemoCompleted();
            }
        });
    }

    private void resetStep2() {
        handler.removeCallbacks(hideMiniBarRunnable);
        swipeDemoCompleted = false;
        swipeCurrentPage = 0;
        swipePager.setCurrentItem(0, false);
        updateMiniIndicatorSelection(0);
        updateSwipeArrows();

        swipeStatusBadge.setBackgroundResource(R.drawable.bg_pill_subtle);
        swipeStatusIcon.setVisibility(View.GONE);
        swipeStatusText.setText(R.string.onboarding_swipe_prompt);
        swipeStatusText.setTextColor(activity.getColor(R.color.color_text_secondary));

        miniIndicatorBar.animate().cancel();
        miniIndicatorBar.setAlpha(0f);
        miniIndicatorBar.setTranslationY(miniBarHiddenOffsetY);
        miniIndicatorBar.setVisibility(View.INVISIBLE);
        miniBarVisible = false;
    }

    private void updateSwipeArrows() {
        boolean canPrev = swipeCurrentPage > 0;
        boolean canNext = swipeCurrentPage < 2;
        swipePrevBtn.setEnabled(canPrev);
        swipePrevBtn.setAlpha(canPrev ? 1f : 0.4f);
        swipeNextBtn.setEnabled(canNext);
        swipeNextBtn.setAlpha(canNext ? 1f : 0.4f);
    }

    private void updateMiniIndicatorSelection(int activeIndex) {
        for (int i = 0; i < miniNavIcons.length; i++) {
            boolean active = i == activeIndex;
            miniNavIcons[i].setBackgroundResource(active
                    ? R.drawable.bg_swipe_icon_active
                    : R.drawable.bg_swipe_icon_inactive);
            miniNavIcons[i].setImageTintList(ColorStateList.valueOf(activity.getColor(active
                    ? R.color.swipe_indicator_icon_active
                    : R.color.swipe_indicator_icon_inactive)));
        }
    }

    private void showMiniIndicatorBar(boolean autoHide) {
        handler.removeCallbacks(hideMiniBarRunnable);
        miniIndicatorBar.animate().cancel();
        miniIndicatorBar.setVisibility(View.VISIBLE);
        if (!miniBarVisible) {
            miniBarVisible = true;
            if (ModuleUi.areAnimationsEnabled(activity)) {
                miniIndicatorBar.animate()
                        .alpha(1f)
                        .translationY(0f)
                        .setDuration(MINI_BAR_FADE_IN_MS)
                        .setInterpolator(decelerate)
                        .withEndAction(null)
                        .start();
            } else {
                miniIndicatorBar.setAlpha(1f);
                miniIndicatorBar.setTranslationY(0f);
            }
        } else {
            miniIndicatorBar.setAlpha(1f);
            miniIndicatorBar.setTranslationY(0f);
        }
        if (autoHide) {
            scheduleMiniBarAutoHide();
        }
    }

    private void scheduleMiniBarAutoHide() {
        handler.removeCallbacks(hideMiniBarRunnable);
        handler.postDelayed(hideMiniBarRunnable, MINI_BAR_AUTO_HIDE_MS);
    }

    private void hideMiniIndicatorBar() {
        if (!miniBarVisible) {
            return;
        }
        miniBarVisible = false;
        miniIndicatorBar.animate().cancel();
        if (ModuleUi.areAnimationsEnabled(activity)) {
            miniIndicatorBar.animate()
                    .alpha(0f)
                    .translationY(miniBarHiddenOffsetY)
                    .setDuration(MINI_BAR_FADE_OUT_MS)
                    .withEndAction(() -> {
                        if (!miniBarVisible) {
                            miniIndicatorBar.setVisibility(View.INVISIBLE);
                        }
                    })
                    .start();
        } else {
            miniIndicatorBar.setAlpha(0f);
            miniIndicatorBar.setTranslationY(miniBarHiddenOffsetY);
            miniIndicatorBar.setVisibility(View.INVISIBLE);
        }
    }

    private void markSwipeDemoCompleted() {
        if (swipeDemoCompleted) {
            return;
        }
        swipeDemoCompleted = true;
        swipeStatusBadge.setBackgroundResource(R.drawable.bg_onboarding_badge_success);
        swipeStatusIcon.setVisibility(View.VISIBLE);
        swipeStatusText.setText(R.string.onboarding_swipe_done);
        swipeStatusText.setTextColor(activity.getColor(R.color.color_badge_active_text));
        swipeStatusBadge.announceForAccessibility(
                activity.getString(R.string.onboarding_swipe_done)
        );
    }

    // -------------------------------------------------------------------------
    // Step 3: One-tap Tomei + Check-in Sandbox
    // -------------------------------------------------------------------------

    private void bindStep3() {
        demoBtnTaken.setOnClickListener(v -> {
            if (!demoDoseTaken) {
                applyDemoDoseState(true, true);
            }
        });
        demoBtnReset.setOnClickListener(v -> applyDemoDoseState(false, false));
    }

    private void resetStep3() {
        applyDemoDoseState(false, false);
    }

    private void applyDemoDoseState(boolean taken, boolean animate) {
        demoDoseTaken = taken;
        LinearLayout.LayoutParams takenParams =
                (LinearLayout.LayoutParams) demoBtnTaken.getLayoutParams();

        if (taken) {
            demoMedLabel.setText(R.string.onboarding_demo_med_done_label);
            demoMedHint.setVisibility(View.VISIBLE);
            demoBtnTaken.setBackgroundResource(R.drawable.bg_hero_btn_completed);
            demoBtnTaken.setEnabled(false);
            demoBtnTaken.setClickable(false);
            demoBtnTaken.setFocusable(false);
            demoBtnTakenIcon.setImageTintList(ColorStateList.valueOf(Color.WHITE));
            demoBtnTakenLabel.setText(R.string.hero_action_completed);
            demoBtnTakenLabel.setTextColor(Color.WHITE);
            takenParams.setMarginEnd(0);
            demoBtnTaken.setLayoutParams(takenParams);
            demoBtnSnooze.setVisibility(View.GONE);
            demoBtnReset.setVisibility(View.VISIBLE);

            if (animate && ModuleUi.areAnimationsEnabled(activity)) {
                demoBtnTaken.setScaleX(0.96f);
                demoBtnTaken.setScaleY(0.96f);
                demoBtnTaken.animate()
                        .scaleX(1f)
                        .scaleY(1f)
                        .setDuration(180L)
                        .setInterpolator(decelerate)
                        .start();
                demoMedHint.setAlpha(0f);
                demoMedHint.animate()
                        .alpha(1f)
                        .setDuration(220L)
                        .setInterpolator(decelerate)
                        .start();
            } else {
                demoBtnTaken.setScaleX(1f);
                demoBtnTaken.setScaleY(1f);
                demoMedHint.setAlpha(1f);
            }
            demoBtnTaken.announceForAccessibility(
                    activity.getString(R.string.hero_action_completed) + ". "
                            + activity.getString(R.string.onboarding_demo_med_hint)
            );
        } else {
            demoMedLabel.setText(R.string.onboarding_demo_med_label);
            demoMedHint.setVisibility(View.GONE);
            demoMedHint.setAlpha(1f);
            demoBtnTaken.setBackgroundResource(R.drawable.bg_hero_btn_orange);
            demoBtnTaken.setEnabled(true);
            demoBtnTaken.setClickable(true);
            demoBtnTaken.setFocusable(true);
            demoBtnTaken.setScaleX(1f);
            demoBtnTaken.setScaleY(1f);
            int onOrange = activity.getColor(R.color.hero_on_orange);
            demoBtnTakenIcon.setImageTintList(ColorStateList.valueOf(onOrange));
            demoBtnTakenLabel.setText(R.string.hero_action_taken);
            demoBtnTakenLabel.setTextColor(onOrange);
            takenParams.setMarginEnd(ModuleUi.dp(activity, 8));
            demoBtnTaken.setLayoutParams(takenParams);
            demoBtnSnooze.setVisibility(View.VISIBLE);
            demoBtnReset.setVisibility(View.GONE);
        }
    }

    // -------------------------------------------------------------------------
    // Step 4: Guilt-free Interactive Heatmap with Zoom
    // -------------------------------------------------------------------------

    private void bindStep4() {
        FrameLayout axisHost = activity.findViewById(R.id.onboarding_heatmap_axis_host);
        axisHost.removeAllViews();
        axisHost.addView(demoHeatmap.createWeekdayAxisView());

        populateDemoHeatmapData();

        demoHeatmap.setOnZoomChangeListener((view, oldZoom, newZoom, focusX, fromPinch) -> {
            updateDemoZoomButtons(newZoom);
            if (fromPinch) {
                int updatedScrollX = HeatmapView.computeZoomedScrollX(
                        demoHeatmapScroll.getScrollX(),
                        focusX,
                        oldZoom,
                        newZoom,
                        view.getDesiredGridWidth(),
                        demoHeatmapScroll.getWidth()
                );
                demoHeatmapScroll.scrollTo(updatedScrollX, 0);
            }
            if (HeatmapView.shouldShowDayNumbers(newZoom)) {
                demoHeatmapStatus.setText(R.string.onboarding_heatmap_days_visible);
            } else {
                demoHeatmapStatus.setText(R.string.onboarding_heatmap_tap_hint);
            }
        });

        demoHeatmap.setOnDayClickListener((dayIndex, status) -> {
            if (dayIndex >= 0 && dayIndex < demoDayNumbers.size()) {
                int dayNum = demoDayNumbers.get(dayIndex);
                demoHeatmapStatus.setText(activity.getString(
                        R.string.onboarding_heatmap_day_selected,
                        dayNum,
                        statusLabel(status)
                ));
            }
        });

        demoZoomOut.setOnClickListener(v -> applyDemoHeatmapZoom(
                HeatmapView.stepZoom(demoHeatmap.getZoomFactor(), -1)
        ));
        demoZoomIn.setOnClickListener(v -> applyDemoHeatmapZoom(
                HeatmapView.stepZoom(demoHeatmap.getZoomFactor(), +1)
        ));
        demoZoomReset.setOnClickListener(v -> applyDemoHeatmapZoom(HeatmapView.DEFAULT_ZOOM));
    }

    private void resetStep4() {
        demoHeatmap.setSelectedDayIndex(-1);
        demoHeatmap.setZoomFactor(HeatmapView.DEFAULT_ZOOM);
        updateDemoZoomButtons(HeatmapView.DEFAULT_ZOOM);
        demoHeatmapStatus.setText(R.string.onboarding_heatmap_tap_hint);
    }

    private void applyDemoHeatmapZoom(float targetZoom) {
        float oldZoom = demoHeatmap.getZoomFactor();
        float clamped = HeatmapView.clampZoom(targetZoom);
        if (Math.abs(clamped - oldZoom) < 0.002f) {
            return;
        }
        int viewportWidth = demoHeatmapScroll.getWidth();
        float focalX = demoHeatmapScroll.getScrollX() + viewportWidth / 2f;
        demoHeatmap.setZoomFactor(clamped);
        demoHeatmapScroll.post(() -> {
            int updatedScrollX = HeatmapView.computeZoomedScrollX(
                    demoHeatmapScroll.getScrollX(),
                    focalX,
                    oldZoom,
                    clamped,
                    demoHeatmap.getDesiredGridWidth(),
                    demoHeatmapScroll.getWidth()
            );
            demoHeatmapScroll.scrollTo(updatedScrollX, 0);
        });
        updateDemoZoomButtons(clamped);
        demoHeatmap.announceForAccessibility(activity.getString(
                R.string.history_zoom_announced, HeatmapView.zoomPercent(clamped)
        ));
    }

    private void updateDemoZoomButtons(float zoom) {
        int pct = HeatmapView.zoomPercent(zoom);
        demoZoomReset.setText(activity.getString(R.string.history_zoom_percent, pct));
        demoZoomReset.setContentDescription(
                activity.getString(R.string.history_zoom_reset_desc, pct)
        );
        boolean canOut = zoom > HeatmapView.MIN_ZOOM + 0.01f;
        boolean canIn = zoom < HeatmapView.MAX_ZOOM - 0.01f;
        demoZoomOut.setEnabled(canOut);
        demoZoomOut.setAlpha(canOut ? 1f : 0.4f);
        demoZoomIn.setEnabled(canIn);
        demoZoomIn.setAlpha(canIn ? 1f : 0.4f);
    }

    private void populateDemoHeatmapData() {
        Calendar today = Calendar.getInstance();
        int dow = today.get(Calendar.DAY_OF_WEEK);
        int endDayOfWeekIso = dow == Calendar.SUNDAY ? 7 : dow - 1;
        int totalDays = (MINI_HEATMAP_WEEKS - 1) * 7 + endDayOfWeekIso;

        Calendar cursor = (Calendar) today.clone();
        cursor.add(Calendar.DAY_OF_MONTH, -(totalDays - 1));

        HeatmapView.Status[] pattern = {
                HeatmapView.Status.COMPLETED,
                HeatmapView.Status.COMPLETED,
                HeatmapView.Status.RESCUE_COMPLETED,
                HeatmapView.Status.STARTED,
                HeatmapView.Status.COMPLETED,
                HeatmapView.Status.SKIPPED,
                HeatmapView.Status.NO_RECORD,
                HeatmapView.Status.COMPLETED,
                HeatmapView.Status.COMPLETED,
                HeatmapView.Status.RESCUE_COMPLETED,
                HeatmapView.Status.NOT_SCHEDULED,
                HeatmapView.Status.COMPLETED
        };

        List<HeatmapView.Status> statuses = new ArrayList<>(totalDays);
        demoDayNumbers.clear();
        List<String> weekMonthLabels = new ArrayList<>(MINI_HEATMAP_WEEKS);
        for (int w = 0; w < MINI_HEATMAP_WEEKS; w++) {
            weekMonthLabels.add("");
        }

        int lastMonth = -1;
        for (int i = 0; i < totalDays; i++) {
            int month = cursor.get(Calendar.MONTH);
            int dayOfMonth = cursor.get(Calendar.DAY_OF_MONTH);
            int weekCol = i / 7;
            if (month != lastMonth && weekCol < MINI_HEATMAP_WEEKS) {
                if (weekMonthLabels.get(weekCol).isEmpty()) {
                    weekMonthLabels.set(weekCol, MONTH_ABBR[month]);
                }
                lastMonth = month;
            }
            statuses.add(pattern[i % pattern.length]);
            demoDayNumbers.add(dayOfMonth);
            cursor.add(Calendar.DAY_OF_MONTH, 1);
        }

        demoHeatmap.setData(
                statuses,
                MINI_HEATMAP_WEEKS,
                endDayOfWeekIso,
                weekMonthLabels,
                demoDayNumbers
        );
    }

    private String statusLabel(HeatmapView.Status status) {
        switch (status) {
            case COMPLETED:
                return activity.getString(R.string.history_legend_completed);
            case RESCUE_COMPLETED:
                return activity.getString(R.string.history_legend_rescue);
            case STARTED:
                return activity.getString(R.string.history_legend_started);
            case SKIPPED:
                return activity.getString(R.string.history_legend_skipped);
            case NO_RECORD:
                return activity.getString(R.string.history_legend_no_record);
            case NOT_SCHEDULED:
            default:
                return activity.getString(R.string.history_legend_not_scheduled);
        }
    }

    // -------------------------------------------------------------------------
    // Step 5: Ready + Notifications
    // -------------------------------------------------------------------------

    private void bindStep5() {
        notificationsButton.setOnClickListener(v -> listener.onRequestNotificationPermission());
    }

    private void refreshNotificationPermissionUi() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            notificationsButton.setVisibility(View.GONE);
            notificationsGrantedBadge.setVisibility(View.GONE);
            return;
        }
        boolean granted = activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
        notificationsButton.setVisibility(granted ? View.GONE : View.VISIBLE);
        notificationsGrantedBadge.setVisibility(granted ? View.VISIBLE : View.GONE);
    }
}
