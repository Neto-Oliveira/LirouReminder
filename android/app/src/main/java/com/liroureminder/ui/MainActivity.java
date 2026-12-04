package com.liroureminder.ui;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.liroureminder.R;
import com.liroureminder.data.MedicationRepository;
import com.liroureminder.data.ModulesRepository;
import com.liroureminder.model.DoseLogEntry;
import com.liroureminder.model.DoseOccurrence;
import com.liroureminder.model.LogType;
import com.liroureminder.model.Medication;
import com.liroureminder.model.OccurrenceState;
import com.liroureminder.model.PendingSnooze;
import com.liroureminder.model.ScheduleType;
import com.liroureminder.receivers.ModuleReminderReceiver;
import com.liroureminder.receivers.SystemEventsReceiver;
import com.liroureminder.reminders.HomeScheduleHelper;
import com.liroureminder.reminders.MedicationAlarmScheduler;
import com.liroureminder.reminders.MedicationNotifier;
import com.liroureminder.reminders.ModuleNotifier;
import com.liroureminder.reminders.ModuleSettings;
import com.liroureminder.reminders.NextDoseCalculator;
import com.liroureminder.reminders.ReconcileReason;
import com.liroureminder.reminders.ReminderExecution;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

public final class MainActivity extends Activity {
    private static final int NOTIFICATION_PERMISSION_REQUEST = 41;
    private static final int HISTORY_LIMIT = 40;

    private MedicationRepository repository;
    private MedicationAlarmScheduler alarmScheduler;
    private MedicationNotifier notifier;
    private ModuleSettings moduleSettings;
    private ModuleNotifier moduleNotifier;

    private LinearLayout statusContainer;
    private View heroActiveContent;
    private View heroEmptyContent;
    private ImageView heroEmptyIcon;
    private TextView heroEmptyTitle;
    private TextView heroEmptySubtitle;
    private View heroEmptyCta;
    private TextView heroStatusLabel;
    private TextView heroMedName;
    private TextView heroMedMeta;
    private TextView heroTime;
    private TextView heroDayBadge;
    private TextView heroAvailabilityHint;
    private View heroBtnTaken;
    private ImageView heroBtnTakenIcon;
    private TextView heroBtnTakenLabel;
    private View heroBtnSnooze;
    private TextView heroBtnSnoozeLabel;
    private boolean heroActionInFlight;

    private TextView todayProgressText;
    private ProgressBar todayProgressBar;
    private TextView todayEmptyView;
    private LinearLayout todayList;

    private TextView medicationsCountText;
    private TextView emptyMedicationsView;
    private LinearLayout medicationList;
    private View fabAdd;

    private HomeScheduleHelper.HeroDose currentHeroDose;
    private ModulesRepository modulesRepository;
    private RoutineController routineController;
    private EvaluationController evaluationController;
    private HistoryController historyController;
    private SettingsController settingsController;
    private AreaNavigationController areaNavigation;
    private OnboardingOverlayController onboardingController;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        repository = new MedicationRepository(this);
        alarmScheduler = new MedicationAlarmScheduler(this);
        notifier = new MedicationNotifier(this);
        notifier.createChannel();
        modulesRepository = new ModulesRepository(this);
        moduleSettings = new ModuleSettings(this);
        moduleNotifier = new ModuleNotifier(this);
        moduleNotifier.createChannels();
        setContentView(R.layout.activity_shell);
        bindViews();
        applySystemBarInsets();
        initializeModules();
        if (!moduleSettings.hasCompletedOnboarding()) {
            onboardingController.show(false);
        } else {
            requestNotificationPermissionIfNeeded();
        }
    }

    private void initializeModules() {
        routineController = new RoutineController(this, modulesRepository);
        evaluationController = new EvaluationController(this, modulesRepository);
        historyController = new HistoryController(
                this, repository, modulesRepository, moduleSettings
        );

        areaNavigation = new AreaNavigationController(
                this,
                findViewById(R.id.area_pager),
                findViewById(R.id.swipe_indicator_bar),
                new AreaNavigationController.SettingsProvider() {
                    @Override
                    public boolean isMedicationEnabled() {
                        return moduleSettings.isMedicationEnabled();
                    }

                    @Override
                    public boolean isRoutineEnabled() {
                        return moduleSettings.isRoutineEnabled();
                    }

                    @Override
                    public boolean areEvaluationsEnabled() {
                        return moduleSettings.isEvaluationsEnabled();
                    }
                },
                this::refreshArea
        );
        bindHeaderIndicatorShortcuts();
        settingsController = new SettingsController(
                this,
                new SettingsController.Store() {
                    @Override
                    public boolean isMedicationEnabled() {
                        return moduleSettings.isMedicationEnabled();
                    }

                    @Override
                    public boolean isRoutineEnabled() {
                        return moduleSettings.isRoutineEnabled();
                    }

                    @Override
                    public boolean areEvaluationsEnabled() {
                        return moduleSettings.isEvaluationsEnabled();
                    }

                    @Override
                    public void setMedicationEnabled(boolean enabled) {
                        moduleSettings.setMedicationEnabled(enabled);
                    }

                    @Override
                    public void setRoutineEnabled(boolean enabled) {
                        moduleSettings.setRoutineEnabled(enabled);
                    }

                    @Override
                    public void setEvaluationsEnabled(boolean enabled) {
                        moduleSettings.setEvaluationsEnabled(enabled);
                    }

                    @Override
                    public boolean isRoutineFollowupAfterStartEnabled() {
                        return moduleSettings.isRoutineFollowupAfterStartEnabled();
                    }

                    @Override
                    public void setRoutineFollowupAfterStartEnabled(boolean enabled) {
                        moduleSettings.setRoutineFollowupAfterStartEnabled(enabled);
                    }

                    @Override
                    public int getSnoozeMinutes() {
                        return moduleSettings.getSnoozeMinutes();
                    }

                    @Override
                    public void setSnoozeMinutes(int minutes) {
                        moduleSettings.setSnoozeMinutes(minutes);
                    }
                },
                new SettingsController.Listener() {
                    @Override
                    public void onSettingsChanged() {
                        applySettingsAndReconcile();
                    }

                    @Override
                    public void onReplayTutorialRequested() {
                        if (onboardingController != null) {
                            onboardingController.show(true);
                        }
                    }
                }
        );
        onboardingController = new OnboardingOverlayController(
                this,
                moduleSettings,
                new OnboardingOverlayController.Listener() {
                    @Override
                    public void onOnboardingDismissed(boolean modulesChanged) {
                        settingsController.refresh();
                        applySettingsAndReconcile();
                    }

                    @Override
                    public void onRequestNotificationPermission() {
                        requestNotificationPermissionIfNeeded();
                    }
                }
        );
        areaNavigation.refresh();
        updateHeroSnoozeLabel();
        handleAreaIntent(getIntent());
    }

    private void applySettingsAndReconcile() {
        areaNavigation.refresh();
        updatePermissionWarnings();
        updateHeroSnoozeLabel();
        routineController.refresh();
        historyController.refresh();
        ReminderExecution.execute(() -> {
            synchronized (ReminderExecution.LOCK) {
                SystemEventsReceiver.reconcile(
                        getApplicationContext(), ReconcileReason.RESUME
                );
            }
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    refreshArea(areaNavigation.getCurrentArea());
                }
            });
        });
    }

    private void bindHeaderIndicatorShortcuts() {
        int[] headerIds = {
                R.id.med_header_title,
                R.id.routine_header_title,
                R.id.evaluations_header_title,
                R.id.history_header_title,
                R.id.settings_header_title
        };
        for (int id : headerIds) {
            View header = findViewById(id);
            if (header != null) {
                header.setOnClickListener(v -> areaNavigation.revealIndicatorTemporarily());
            }
        }
    }

    private void updateHeroSnoozeLabel() {
        if (heroBtnSnoozeLabel != null && moduleSettings != null) {
            heroBtnSnoozeLabel.setText(getString(
                    R.string.medication_action_snooze_minutes,
                    moduleSettings.getSnoozeMinutes()
            ));
        }
    }

    private void refreshArea(AppArea area) {
        if (area == AppArea.ROUTINE) {
            routineController.refresh();
        } else if (area == AppArea.EVALUATIONS) {
            evaluationController.refresh();
        } else if (area == AppArea.HISTORY) {
            historyController.refresh();
        } else if (area == AppArea.SETTINGS) {
            settingsController.refresh();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePermissionWarnings();
        if (onboardingController != null) {
            onboardingController.onNotificationPermissionUpdated();
        }
        updateHeroSnoozeLabel();
        areaNavigation.refresh();
        refreshArea(AppArea.ROUTINE);
        refreshArea(AppArea.EVALUATIONS);
        refreshArea(AppArea.HISTORY);
        reloadScreenAsync(true);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (onboardingController != null && onboardingController.handleBackPressed()) {
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (onboardingController != null) {
            onboardingController.destroy();
        }
        if (areaNavigation != null) {
            areaNavigation.destroy();
        }
        repository.close();
        modulesRepository.close();
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleAreaIntent(intent);
    }

    private void handleAreaIntent(Intent intent) {
        if (intent == null || areaNavigation == null) return;
        String area = intent.getStringExtra(ModuleReminderReceiver.EXTRA_AREA);
        if ("ROUTINE".equals(area)) {
            areaNavigation.show(AppArea.ROUTINE);
        } else if ("EVALUATIONS".equals(area)) {
            areaNavigation.show(AppArea.EVALUATIONS);
        } else if ("MEDICATION".equals(area)) {
            areaNavigation.show(AppArea.MEDICATION);
        }
    }

    private void bindViews() {
        ImageButton historyBtn = findViewById(R.id.btn_history);
        historyBtn.setOnClickListener(v -> showHistoryDialog());

        statusContainer = findViewById(R.id.global_status_container);
        heroActiveContent = findViewById(R.id.hero_active_content);
        heroEmptyContent = findViewById(R.id.hero_empty_content);
        heroEmptyIcon = findViewById(R.id.hero_empty_icon);
        heroEmptyTitle = findViewById(R.id.hero_empty_title);
        heroEmptySubtitle = findViewById(R.id.hero_empty_subtitle);
        heroEmptyCta = findViewById(R.id.hero_empty_cta);
        heroStatusLabel = findViewById(R.id.hero_status_label);
        heroMedName = findViewById(R.id.hero_med_name);
        heroMedMeta = findViewById(R.id.hero_med_meta);
        heroTime = findViewById(R.id.hero_time);
        heroDayBadge = findViewById(R.id.hero_day_badge);
        heroAvailabilityHint = findViewById(R.id.hero_availability_hint);
        heroBtnTaken = findViewById(R.id.hero_btn_taken);
        heroBtnTakenIcon = findViewById(R.id.hero_btn_taken_icon);
        heroBtnTakenLabel = findViewById(R.id.hero_btn_taken_label);
        heroBtnSnooze = findViewById(R.id.hero_btn_snooze);
        heroBtnSnoozeLabel = findViewById(R.id.hero_btn_snooze_label);

        todayProgressText = findViewById(R.id.today_progress_text);
        todayProgressBar = findViewById(R.id.today_progress_bar);
        todayEmptyView = findViewById(R.id.today_empty_view);
        todayList = findViewById(R.id.today_list);

        medicationsCountText = findViewById(R.id.medications_count_text);
        emptyMedicationsView = findViewById(R.id.empty_medications_view);
        medicationList = findViewById(R.id.medication_list);
        fabAdd = findViewById(R.id.fab_add);

        fabAdd.setOnClickListener(v -> showMedicationForm(null));
        heroEmptyCta.setOnClickListener(v -> showMedicationForm(null));
        heroBtnTaken.setOnClickListener(v -> {
            if (heroActionInFlight
                    || currentHeroDose == null
                    || !currentHeroDose.actionableToday) {
                return;
            }
            lockHeroActionsWhileInFlight();
            markDoseTaken(
                    currentHeroDose.medication,
                    currentHeroDose.occurrenceScheduledFor,
                    currentHeroDose.displayScheduledFor
            );
        });
        heroBtnSnooze.setOnClickListener(v -> {
            if (heroActionInFlight
                    || currentHeroDose == null
                    || !currentHeroDose.actionableToday) {
                return;
            }
            lockHeroActionsWhileInFlight();
            snoozeDose(
                    currentHeroDose.medication,
                    currentHeroDose.occurrenceScheduledFor,
                    currentHeroDose.displayScheduledFor
            );
        });
    }

    private void applySystemBarInsets() {
        View shellColumn = findViewById(R.id.shell_content_column);
        shellColumn.setOnApplyWindowInsetsListener((view, windowInsets) -> {
            int[] bars = ModuleUi.extractSystemBarInsets(windowInsets);
            shellColumn.setPadding(bars[0], bars[1], bars[2], 0);
            return windowInsets;
        });

        ModuleUi.applyPageWithFabInsets(
                findViewById(R.id.root_container),
                findViewById(R.id.scroll_content),
                fabAdd,
                104,
                20
        );
    }

    private void reloadScreenAsync(boolean reconcileFirst) {
        ReminderExecution.execute(() -> {
            ScreenData data;
            synchronized (ReminderExecution.LOCK) {
                if (reconcileFirst) {
                    SystemEventsReceiver.reconcile(getApplicationContext(), ReconcileReason.RESUME);
                }
                data = loadScreenDataLocked();
            }
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    renderScreen(data);
                }
            });
        });
    }

    private ScreenData loadScreenDataLocked() {
        long now = System.currentTimeMillis();
        TimeZone timeZone = TimeZone.getDefault();
        Calendar startOfDay = Calendar.getInstance(timeZone);
        startOfDay.setTimeInMillis(now);
        startOfDay.set(Calendar.HOUR_OF_DAY, 0);
        startOfDay.set(Calendar.MINUTE, 0);
        startOfDay.set(Calendar.SECOND, 0);
        startOfDay.set(Calendar.MILLISECOND, 0);
        long dayStart = startOfDay.getTimeInMillis();
        Calendar endOfDay = (Calendar) startOfDay.clone();
        endOfDay.add(Calendar.DAY_OF_MONTH, 1);
        long dayEnd = endOfDay.getTimeInMillis();

        List<Medication> medications = repository.findAll();
        Map<Long, PendingSnooze> snoozesByMed = repository.findEarliestPendingSnoozesByMedication();
        Map<Long, Set<Long>> takenByMed = repository.findTakenOccurrenceTimesFrom(dayStart);
        Map<Long, Long> duePendingByMed = repository.findEarliestPendingDueOccurrences(dayStart, now);
        HomeScheduleHelper.HeroDose heroDose = HomeScheduleHelper.findNextHeroDose(
                medications, snoozesByMed, takenByMed, duePendingByMed, now, timeZone
        );

        List<TodayItem> todayItems = new ArrayList<>();
        int activeCount = 0;
        boolean hasTakenToday = false;
        for (Medication medication : medications) {
            if (!medication.isActive()) {
                continue;
            }
            activeCount++;
            Set<Long> takenTimes = repository.findTakenOccurrenceTimes(
                    medication.getId(), dayStart, dayEnd
            );
            if (!takenTimes.isEmpty()) {
                hasTakenToday = true;
            }
            PendingSnooze snooze = snoozesByMed.get(medication.getId());
            List<Long> times;
            try {
                times = NextDoseCalculator.occurrencesForDay(
                        medication, dayStart, dayEnd, timeZone
                );
            } catch (RuntimeException ignored) {
                continue;
            }
            for (long time : times) {
                boolean taken = takenTimes.contains(time);
                Long snoozedUntil = (!taken && snooze != null
                        && snooze.getOccurrenceScheduledFor() == time)
                        ? snooze.getReminderScheduledFor()
                        : null;
                todayItems.add(new TodayItem(medication, time, taken, snoozedUntil));
            }
        }
        Collections.sort(todayItems, Comparator.comparingLong(item -> item.scheduledAt));
        return new ScreenData(
                medications, snoozesByMed, takenByMed, heroDose, todayItems,
                activeCount, hasTakenToday, now
        );
    }

    private void lockHeroActionsWhileInFlight() {
        heroActionInFlight = true;
        heroBtnTaken.setEnabled(false);
        heroBtnTaken.setClickable(false);
        heroBtnSnooze.setEnabled(false);
        heroBtnSnooze.setClickable(false);
    }

    private void renderScreen(ScreenData data) {
        heroActionInFlight = false;
        renderHero(data);
        renderTodaySection(data);
        renderMedicationsSection(data);
    }

    private void renderHero(ScreenData data) {
        currentHeroDose = data.heroDose;
        if (data.heroDose != null) {
            heroActiveContent.setVisibility(View.VISIBLE);
            heroEmptyContent.setVisibility(View.GONE);

            Medication med = data.heroDose.medication;
            heroMedName.setText(med.getName());
            String doseText = DoseFormatter.formatDoseWithUnit(this, med.getDose(), med.getUnit());
            heroMedMeta.setText(doseText + " · " + scheduleShortText(med));
            heroTime.setText(DoseFormatter.formatTime(data.heroDose.displayScheduledFor));

            if (data.heroDose.snoozed) {
                heroDayBadge.setText(R.string.hero_badge_snoozed);
                heroDayBadge.setVisibility(View.VISIBLE);
            } else if (data.heroDose.tomorrow) {
                heroDayBadge.setText(R.string.hero_badge_tomorrow);
                heroDayBadge.setVisibility(View.VISIBLE);
            } else if (!data.heroDose.today) {
                heroDayBadge.setText(DoseFormatter.formatShortDate(data.heroDose.displayScheduledFor));
                heroDayBadge.setVisibility(View.VISIBLE);
            } else {
                heroDayBadge.setVisibility(View.GONE);
            }

            LinearLayout.LayoutParams takenParams =
                    (LinearLayout.LayoutParams) heroBtnTaken.getLayoutParams();
            if (data.heroDose.actionableToday) {
                heroStatusLabel.setText(R.string.hero_next_label);
                heroAvailabilityHint.setVisibility(View.GONE);

                heroBtnTaken.setBackgroundResource(R.drawable.bg_hero_btn_orange);
                heroBtnTaken.setEnabled(true);
                heroBtnTaken.setClickable(true);
                heroBtnTaken.setFocusable(true);
                heroBtnTaken.setAlpha(1f);
                heroBtnTakenIcon.setImageResource(R.drawable.ic_check);
                heroBtnTakenIcon.setColorFilter(getColor(R.color.hero_on_orange));
                heroBtnTakenLabel.setText(R.string.hero_action_taken);
                heroBtnTakenLabel.setTextColor(getColor(R.color.hero_on_orange));
                takenParams.setMarginEnd(dp(6));
                heroBtnTaken.setLayoutParams(takenParams);

                heroBtnSnooze.setVisibility(View.VISIBLE);
                heroBtnSnooze.setEnabled(true);
                heroBtnSnooze.setClickable(true);
                heroBtnSnooze.setFocusable(true);
            } else {
                heroStatusLabel.setText(data.hasTakenToday
                        ? R.string.hero_completed_today_label
                        : R.string.hero_next_label);
                String nextTimeText = DoseFormatter.formatTime(data.heroDose.displayScheduledFor);
                if (data.heroDose.tomorrow) {
                    heroAvailabilityHint.setText(getString(
                            R.string.hero_next_available_tomorrow, nextTimeText
                    ));
                } else {
                    heroAvailabilityHint.setText(getString(
                            R.string.hero_next_available_date,
                            DoseFormatter.formatShortWeekdayDate(data.heroDose.displayScheduledFor),
                            nextTimeText
                    ));
                }
                heroAvailabilityHint.setVisibility(View.VISIBLE);

                heroBtnTaken.setBackgroundResource(R.drawable.bg_hero_btn_completed);
                heroBtnTaken.setEnabled(false);
                heroBtnTaken.setClickable(false);
                heroBtnTaken.setFocusable(false);
                heroBtnTaken.setAlpha(0.95f);
                if (data.hasTakenToday) {
                    heroBtnTakenIcon.setImageResource(R.drawable.ic_check);
                    heroBtnTakenLabel.setText(R.string.hero_action_completed);
                } else {
                    heroBtnTakenIcon.setImageResource(R.drawable.ic_clock);
                    heroBtnTakenLabel.setText(data.heroDose.tomorrow
                            ? getString(R.string.hero_action_available_tomorrow)
                            : getString(
                                    R.string.hero_action_available_date,
                                    DoseFormatter.formatShortDate(data.heroDose.displayScheduledFor)
                            ));
                }
                heroBtnTakenIcon.setColorFilter(Color.WHITE);
                heroBtnTakenLabel.setTextColor(Color.WHITE);
                takenParams.setMarginEnd(0);
                heroBtnTaken.setLayoutParams(takenParams);

                heroBtnSnooze.setVisibility(View.GONE);
                heroBtnSnooze.setEnabled(false);
                heroBtnSnooze.setClickable(false);
                heroBtnSnooze.setFocusable(false);
            }
            return;
        }

        heroActiveContent.setVisibility(View.GONE);
        heroEmptyContent.setVisibility(View.VISIBLE);
        if (data.medications.isEmpty()) {
            heroEmptyIcon.setImageResource(R.drawable.ic_pill);
            heroEmptyTitle.setText(R.string.hero_empty_title);
            heroEmptySubtitle.setText(R.string.hero_empty_subtitle);
            heroEmptyCta.setVisibility(View.VISIBLE);
        } else {
            heroEmptyIcon.setImageResource(R.drawable.ic_check);
            heroEmptyTitle.setText(R.string.hero_done_title);
            heroEmptySubtitle.setText(R.string.hero_done_subtitle);
            heroEmptyCta.setVisibility(View.GONE);
        }
    }

    private void renderTodaySection(ScreenData data) {
        todayList.removeAllViews();
        int total = data.todayItems.size();
        int done = 0;
        for (TodayItem item : data.todayItems) {
            if (item.taken) {
                done++;
            }
        }
        todayProgressText.setText(getString(R.string.today_progress_label, done, total));
        todayProgressBar.setProgress(total == 0 ? 0 : Math.round((done * 100f) / total));
        todayEmptyView.setVisibility(total == 0 ? View.VISIBLE : View.GONE);

        boolean nextHighlighted = false;
        for (int i = 0; i < data.todayItems.size(); i++) {
            TodayItem item = data.todayItems.get(i);
            boolean isNextPending = !item.taken && !nextHighlighted;
            if (isNextPending) {
                nextHighlighted = true;
            }
            View card = createTodayCard(item, isNextPending);
            LinearLayout.LayoutParams params = matchWrapParams();
            if (i > 0) {
                params.topMargin = dp(10);
            }
            todayList.addView(card, params);
        }
    }

    private View createTodayCard(TodayItem item, boolean isNextPending) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setElevation(dp(1));
        card.setPadding(dp(16), dp(14), dp(16), dp(14));

        // Left circular 40dp icon badge
        boolean warmHighlight = !item.taken && (isNextPending || item.snoozedUntil != null);
        int iconRes;
        int iconBgRes;
        int iconTintRes;
        if (item.taken) {
            iconRes = R.drawable.ic_check;
            iconBgRes = R.color.color_icon_blue_bg;
            iconTintRes = R.color.cornflower;
        } else if (warmHighlight) {
            iconRes = R.drawable.ic_pill;
            iconBgRes = R.color.color_icon_orange_bg;
            iconTintRes = R.color.orange;
        } else {
            iconRes = R.drawable.ic_clock;
            iconBgRes = R.color.color_icon_blue_bg;
            iconTintRes = R.color.cornflower;
        }
        card.addView(createCircleIconBadge(dp(40), iconBgRes, iconRes, iconTintRes));

        // Center title + subtitle
        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView nameView = new TextView(this);
        nameView.setTextAppearance(R.style.TextAppearance_Lirou_CardTitle);
        nameView.setText(item.medication.getName());
        textCol.addView(nameView, matchWrapParams());

        String doseText = DoseFormatter.formatDoseWithUnit(
                this, item.medication.getDose(), item.medication.getUnit()
        );
        String subtitle;
        if (item.taken) {
            subtitle = getString(
                    R.string.today_subtitle_taken,
                    doseText,
                    DoseFormatter.formatTime(item.scheduledAt)
            );
        } else if (item.snoozedUntil != null) {
            subtitle = getString(
                    R.string.today_subtitle_snoozed,
                    doseText,
                    DoseFormatter.formatTime(item.snoozedUntil)
            );
        } else {
            subtitle = doseText;
        }
        TextView subView = new TextView(this);
        subView.setTextAppearance(R.style.TextAppearance_Lirou_Secondary);
        subView.setText(subtitle);
        LinearLayout.LayoutParams subParams = matchWrapParams();
        subParams.topMargin = dp(2);
        textCol.addView(subView, subParams);

        LinearLayout.LayoutParams centerParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        centerParams.setMarginStart(dp(12));
        centerParams.setMarginEnd(dp(12));
        card.addView(textCol, centerParams);

        // Right status indicator
        if (item.taken) {
            card.addView(createSolidCheckCircle(dp(32)));
        } else {
            long pillTime = item.snoozedUntil != null ? item.snoozedUntil : item.scheduledAt;
            TextView timePill = new TextView(this);
            timePill.setText(DoseFormatter.formatTime(pillTime));
            timePill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            timePill.setTypeface(Typeface.DEFAULT_BOLD);
            timePill.setTextColor(getColor(R.color.color_pill_text));
            timePill.setGravity(Gravity.CENTER);
            timePill.setPadding(dp(12), dp(6), dp(12), dp(6));
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setCornerRadius(dp(999));
            pillBg.setColor(getColor(R.color.color_pill_bg));
            timePill.setBackground(pillBg);
            card.addView(timePill);

            card.setClickable(true);
            card.setFocusable(true);
            card.setOnClickListener(v -> showTodayQuickActionDialog(item));
        }
        return card;
    }

    private void renderMedicationsSection(ScreenData data) {
        medicationList.removeAllViews();
        medicationsCountText.setText(getResources().getQuantityString(
                R.plurals.active_medications_count, data.activeCount, data.activeCount
        ));
        emptyMedicationsView.setVisibility(data.medications.isEmpty() ? View.VISIBLE : View.GONE);

        for (int i = 0; i < data.medications.size(); i++) {
            Medication medication = data.medications.get(i);
            View card = createMedicationCard(
                    medication,
                    data.snoozesByMed.get(medication.getId()),
                    data.takenByMed.get(medication.getId()),
                    data.now
            );
            LinearLayout.LayoutParams params = matchWrapParams();
            if (i > 0) {
                params.topMargin = dp(12);
            }
            medicationList.addView(card, params);
        }
    }

    private View createMedicationCard(
            Medication medication, PendingSnooze pendingSnooze, Set<Long> takenTimes, long now
    ) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setElevation(dp(1));
        card.setPadding(dp(16), dp(16), dp(16), dp(14));

        // Top row: circular pill icon + name + status badge
        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        topRow.addView(createCircleIconBadge(
                dp(40),
                medication.isActive() ? R.color.color_icon_blue_bg : R.color.color_badge_paused_bg,
                R.drawable.ic_pill,
                medication.isActive() ? R.color.cornflower : R.color.color_text_secondary
        ));

        LinearLayout infoCol = new LinearLayout(this);
        infoCol.setOrientation(LinearLayout.VERTICAL);
        TextView nameView = new TextView(this);
        nameView.setTextAppearance(R.style.TextAppearance_Lirou_CardTitle);
        nameView.setText(medication.getName());
        infoCol.addView(nameView, matchWrapParams());

        StringBuilder meta = new StringBuilder();
        meta.append(DoseFormatter.formatDoseWithUnit(
                this, medication.getDose(), medication.getUnit()
        ));
        meta.append(" · ").append(scheduleShortText(medication));
        if (medication.getDurationDays() != null) {
            meta.append(" · ").append(getResources().getQuantityString(
                    R.plurals.duration_days_short,
                    medication.getDurationDays(),
                    medication.getDurationDays()
            ));
        }
        TextView metaView = new TextView(this);
        metaView.setTextAppearance(R.style.TextAppearance_Lirou_Secondary);
        metaView.setText(meta.toString());
        LinearLayout.LayoutParams metaParams = matchWrapParams();
        metaParams.topMargin = dp(2);
        infoCol.addView(metaView, metaParams);

        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        infoParams.setMarginStart(dp(12));
        infoParams.setMarginEnd(dp(8));
        topRow.addView(infoCol, infoParams);

        TextView badge = new TextView(this);
        badge.setText(medication.isActive() ? R.string.active : R.string.paused);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        badge.setTypeface(Typeface.DEFAULT_BOLD);
        badge.setPadding(dp(10), dp(4), dp(10), dp(4));
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(999));
        badgeBg.setColor(getColor(medication.isActive()
                ? R.color.color_badge_active_bg
                : R.color.color_badge_paused_bg));
        badge.setBackground(badgeBg);
        badge.setTextColor(getColor(medication.isActive()
                ? R.color.color_badge_active_text
                : R.color.color_badge_paused_text));
        topRow.addView(badge);
        card.addView(topRow, matchWrapParams());

        // Next dose line
        TextView nextView = new TextView(this);
        nextView.setTextAppearance(R.style.TextAppearance_Lirou_Secondary);
        nextView.setText(nextDoseText(medication, pendingSnooze, takenTimes, now));
        LinearLayout.LayoutParams nextParams = matchWrapParams();
        nextParams.topMargin = dp(10);
        card.addView(nextView, nextParams);

        // Subtle pill footer actions (Edit, Pause/Resume, discreet Delete)
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionsParams = matchWrapParams();
        actionsParams.topMargin = dp(12);

        View editBtn = createCardActionPill(
                R.drawable.ic_edit, getString(R.string.edit), false
        );
        editBtn.setOnClickListener(v -> showMedicationForm(medication));

        View pauseBtn = createCardActionPill(
                medication.isActive() ? R.drawable.ic_pause : R.drawable.ic_play,
                getString(medication.isActive() ? R.string.pause : R.string.resume),
                false
        );
        pauseBtn.setOnClickListener(v -> toggleActive(medication));

        View deleteBtn = createCardActionPill(
                R.drawable.ic_trash, getString(R.string.delete), true
        );
        deleteBtn.setOnClickListener(v -> confirmDelete(medication));

        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(
                0, dp(36), 1f
        );
        p1.setMarginEnd(dp(6));
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(
                0, dp(36), 1f
        );
        p2.setMarginEnd(dp(6));
        LinearLayout.LayoutParams p3 = new LinearLayout.LayoutParams(
                0, dp(36), 1f
        );
        actions.addView(editBtn, p1);
        actions.addView(pauseBtn, p2);
        actions.addView(deleteBtn, p3);
        card.addView(actions, actionsParams);

        return card;
    }

    private View createCardActionPill(int iconRes, String label, boolean danger) {
        LinearLayout pill = new LinearLayout(this);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER);
        pill.setBackgroundResource(danger ? R.drawable.bg_pill_danger : R.drawable.bg_pill_subtle);
        pill.setClickable(true);
        pill.setFocusable(true);
        pill.setPadding(dp(8), 0, dp(8), 0);

        int tint = getColor(danger ? R.color.color_danger : R.color.color_pill_text);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(tint);
        int iconSize = dp(15);
        pill.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));

        TextView text = new TextView(this);
        text.setText(label);
        text.setAllCaps(false);
        text.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setTextColor(tint);
        text.setSingleLine(true);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        textParams.setMarginStart(dp(5));
        pill.addView(text, textParams);
        return pill;
    }

    private View createCircleIconBadge(int sizePx, int bgColorRes, int iconRes, int iconTintRes) {
        FrameLayout circle = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(getColor(bgColorRes));
        circle.setBackground(bg);

        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(getColor(iconTintRes));
        int iconSize = Math.round(sizePx * 0.48f);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(iconSize, iconSize);
        lp.gravity = Gravity.CENTER;
        circle.addView(icon, lp);
        circle.setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));
        return circle;
    }

    private View createSolidCheckCircle(int sizePx) {
        FrameLayout circle = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(getColor(R.color.cornflower));
        circle.setBackground(bg);

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_check);
        icon.setColorFilter(Color.WHITE);
        int iconSize = Math.round(sizePx * 0.52f);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(iconSize, iconSize);
        lp.gravity = Gravity.CENTER;
        circle.addView(icon, lp);
        circle.setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));
        return circle;
    }

    private String scheduleShortText(Medication medication) {
        ScheduleType type = medication.getScheduleType();
        if (type == ScheduleType.FIXED_TIMES) {
            return getString(R.string.schedule_fixed_short, medication.getFixedTimes());
        }
        if (type == ScheduleType.MONTHLY) {
            Calendar cal = Calendar.getInstance(TimeZone.getDefault());
            cal.setTimeInMillis(medication.getFirstDoseAt());
            return getString(
                    R.string.schedule_monthly_short,
                    cal.get(Calendar.DAY_OF_MONTH),
                    medication.getFixedTimes()
            );
        }
        if (type == ScheduleType.BIWEEKLY) {
            return getString(
                    R.string.schedule_biweekly_short,
                    DoseFormatter.formatDaysMask(this, medication.getDaysOfWeekMask()),
                    medication.getFixedTimes()
            );
        }
        if (type == ScheduleType.SPECIFIC_DAYS) {
            int cleanMask = medication.getDaysOfWeekMask() & Medication.ALL_DAYS_MASK;
            String daysText = DoseFormatter.formatDaysMask(this, cleanMask);
            if (Integer.bitCount(cleanMask) == 1) {
                return getString(
                        R.string.schedule_once_week_short,
                        daysText,
                        medication.getFixedTimes()
                );
            }
            return getString(
                    R.string.schedule_days_short,
                    daysText,
                    medication.getFixedTimes()
            );
        }
        return getString(R.string.schedule_interval_short, medication.getIntervalHours());
    }

    private String nextDoseText(
            Medication medication, PendingSnooze pendingSnooze, Set<Long> takenTimes, long now
    ) {
        if (!medication.isActive()) {
            return getString(R.string.next_dose_paused);
        }
        if (pendingSnooze != null
                && pendingSnooze.getScheduleRevision() == medication.getScheduleRevision()) {
            return getString(
                    R.string.next_dose_snoozed,
                    DoseFormatter.formatShortDateTime(pendingSnooze.getReminderScheduledFor())
            );
        }
        try {
            Long next = HomeScheduleHelper.nextPendingOccurrence(
                    medication, now, TimeZone.getDefault(), takenTimes
            );
            if (next == null) {
                return getString(R.string.next_dose_finished);
            }
            return getString(R.string.next_dose, DoseFormatter.formatShortDateTime(next));
        } catch (ArithmeticException | IllegalArgumentException exception) {
            return getString(R.string.next_dose_unavailable);
        }
    }

    private void markDoseTaken(
            Medication medication, long occurrenceScheduledFor, long reminderScheduledFor
    ) {
        ReminderExecution.execute(() -> {
            boolean changed;
            ScreenData data;
            synchronized (ReminderExecution.LOCK) {
                changed = HomeScheduleHelper.markTakenFromApp(
                        repository, alarmScheduler, notifier,
                        medication, occurrenceScheduledFor, reminderScheduledFor
                );
                data = loadScreenDataLocked();
            }
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    if (changed) {
                        Toast.makeText(this, R.string.dose_taken_feedback, Toast.LENGTH_SHORT).show();
                    }
                    renderScreen(data);
                    if (historyController != null) {
                        historyController.refresh();
                    }
                }
            });
        });
    }

    private void snoozeDose(
            Medication medication, long occurrenceScheduledFor, long reminderScheduledFor
    ) {
        ReminderExecution.execute(() -> {
            PendingSnooze pending;
            ScreenData data;
            synchronized (ReminderExecution.LOCK) {
                pending = HomeScheduleHelper.snoozeFromApp(
                        getApplicationContext(), repository, alarmScheduler, notifier,
                        medication, occurrenceScheduledFor, reminderScheduledFor
                );
                data = loadScreenDataLocked();
            }
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    if (pending != null) {
                        Toast.makeText(
                                this,
                                getString(
                                        R.string.dose_snoozed_minutes_feedback,
                                        moduleSettings.getSnoozeMinutes()
                                ),
                                Toast.LENGTH_SHORT
                        ).show();
                    }
                    renderScreen(data);
                    if (historyController != null) {
                        historyController.refresh();
                    }
                }
            });
        });
    }

    private void showTodayQuickActionDialog(TodayItem item) {
        if (item.taken) {
            return;
        }
        LinearLayout container = createDialogShell(
                getString(
                        R.string.today_quick_action_title,
                        item.medication.getName(),
                        DoseFormatter.formatTime(item.scheduledAt)
                ),
                getString(R.string.today_quick_action_message)
        );

        long reminderAt = item.snoozedUntil != null ? item.snoozedUntil : item.scheduledAt;

        AlertDialog dialog = new AlertDialog.Builder(this).setView(container).create();
        styleDialogWindow(dialog);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = matchWrapParams();
        rowParams.topMargin = dp(16);

        TextView takenBtn = createPillDialogButton(
                getString(R.string.hero_action_taken), R.drawable.bg_hero_btn_orange,
                getColor(R.color.hero_on_orange)
        );
        TextView snoozeBtn = createPillDialogButton(
                getString(
                        R.string.medication_action_snooze_minutes,
                        moduleSettings.getSnoozeMinutes()
                ),
                R.drawable.bg_pill_subtle,
                getColor(R.color.color_pill_text)
        );
        takenBtn.setOnClickListener(v -> {
            takenBtn.setEnabled(false);
            snoozeBtn.setEnabled(false);
            lockHeroActionsWhileInFlight();
            dialog.dismiss();
            markDoseTaken(item.medication, item.scheduledAt, reminderAt);
        });
        snoozeBtn.setOnClickListener(v -> {
            takenBtn.setEnabled(false);
            snoozeBtn.setEnabled(false);
            lockHeroActionsWhileInFlight();
            dialog.dismiss();
            snoozeDose(item.medication, item.scheduledAt, reminderAt);
        });

        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        p1.setMarginEnd(dp(6));
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        p2.setMarginStart(dp(6));
        row.addView(takenBtn, p1);
        row.addView(snoozeBtn, p2);
        container.addView(row, rowParams);

        TextView editLink = createPillDialogButton(
                getString(R.string.edit), R.drawable.bg_pill_subtle,
                getColor(R.color.color_text_secondary)
        );
        editLink.setOnClickListener(v -> {
            dialog.dismiss();
            showMedicationForm(item.medication);
        });
        LinearLayout.LayoutParams editParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42)
        );
        editParams.topMargin = dp(10);
        container.addView(editLink, editParams);

        dialog.show();
    }

    private void showMedicationForm(Medication existing) {
        new MedicationFormDialog(this, existing, input -> ReminderExecution.execute(() -> {
            ScreenData data;
            synchronized (ReminderExecution.LOCK) {
                Medication medication = input;
                if (medication.getId() == 0L) {
                    medication = medication.withId(repository.insert(medication));
                } else {
                    cancelMedicationAlarmsAndNotifications(medication.getId());
                    medication = medication.withScheduleRevision(
                            medication.getScheduleRevision() + 1L
                    );
                    repository.updateAndInvalidate(medication);
                }
                if (medication.isActive()) {
                    scheduleNext(medication);
                }
                data = loadScreenDataLocked();
            }
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(this, R.string.medication_saved, Toast.LENGTH_SHORT).show();
                    renderScreen(data);
                }
            });
        })).show();
    }

    private void showHistoryDialog() {
        ReminderExecution.execute(() -> {
            List<DoseLogEntry> logs;
            synchronized (ReminderExecution.LOCK) {
                logs = repository.findRecentLogs(HISTORY_LIMIT);
            }
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    displayHistoryDialog(logs);
                }
            });
        });
    }

    private void displayHistoryDialog(List<DoseLogEntry> logs) {
        LinearLayout outer = createDialogShell(getString(R.string.history_title), null);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(12), 0, dp(8));
        scrollView.addView(list, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        outer.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        if (logs.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setTextAppearance(R.style.TextAppearance_Lirou_Secondary);
            empty.setText(R.string.history_empty);
            empty.setPadding(0, dp(8), 0, dp(8));
            list.addView(empty, matchWrapParams());
        } else {
            for (int i = 0; i < logs.size(); i++) {
                DoseLogEntry entry = logs.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);

                boolean taken = entry.getType() == LogType.TAKEN;
                row.addView(createCircleIconBadge(
                        dp(36),
                        taken ? R.color.color_icon_blue_bg : R.color.color_icon_orange_bg,
                        taken ? R.drawable.ic_check : R.drawable.ic_clock,
                        taken ? R.color.cornflower : R.color.orange
                ));

                LinearLayout col = new LinearLayout(this);
                col.setOrientation(LinearLayout.VERTICAL);
                TextView title = new TextView(this);
                title.setTextAppearance(R.style.TextAppearance_Lirou_CardTitle);
                title.setText(entry.getMedicationName());
                col.addView(title, matchWrapParams());

                TextView meta = new TextView(this);
                meta.setTextAppearance(R.style.TextAppearance_Lirou_Secondary);
                meta.setText(getString(
                        R.string.history_meta_line,
                        getString(taken
                                ? R.string.history_action_taken
                                : R.string.history_action_snoozed),
                        DoseFormatter.formatTime(entry.getOccurrenceScheduledFor()),
                        DoseFormatter.formatDateTime(entry.getLoggedAt())
                ));
                col.addView(meta, matchWrapParams());

                LinearLayout.LayoutParams colParams = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                );
                colParams.setMarginStart(dp(12));
                row.addView(col, colParams);

                LinearLayout.LayoutParams rowParams = matchWrapParams();
                if (i > 0) {
                    rowParams.topMargin = dp(12);
                }
                list.addView(row, rowParams);
            }
        }

        AlertDialog dialog = new AlertDialog.Builder(this).setView(outer).create();
        styleDialogWindow(dialog);

        TextView closeBtn = createPillDialogButton(
                getString(R.string.close), R.drawable.bg_pill_subtle,
                getColor(R.color.color_pill_text)
        );
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)
        );
        closeParams.topMargin = dp(12);
        outer.addView(closeBtn, closeParams);
        dialog.show();
    }

    private void toggleActive(Medication medication) {
        boolean active = !medication.isActive();
        long revision = medication.getScheduleRevision() + 1L;
        ReminderExecution.execute(() -> {
            ScreenData data;
            synchronized (ReminderExecution.LOCK) {
                cancelMedicationAlarmsAndNotifications(medication.getId());
                repository.setActiveAndInvalidate(medication.getId(), active, revision);
                if (active) {
                    Medication updated = medication.withActive(true).withScheduleRevision(revision);
                    scheduleNext(updated);
                }
                data = loadScreenDataLocked();
            }
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    renderScreen(data);
                }
            });
        });
    }

    private void confirmDelete(Medication medication) {
        LinearLayout outer = createDialogShell(
                getString(R.string.delete_medication_title),
                getString(R.string.delete_medication_message, medication.getName())
        );
        AlertDialog dialog = new AlertDialog.Builder(this).setView(outer).create();
        styleDialogWindow(dialog);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = matchWrapParams();
        rowParams.topMargin = dp(18);

        TextView cancelBtn = createPillDialogButton(
                getString(R.string.cancel), R.drawable.bg_pill_subtle,
                getColor(R.color.color_pill_text)
        );
        cancelBtn.setOnClickListener(v -> dialog.dismiss());

        TextView deleteBtn = createPillDialogButton(
                getString(R.string.delete), R.drawable.bg_pill_danger,
                getColor(R.color.color_danger)
        );
        deleteBtn.setOnClickListener(v -> {
            dialog.dismiss();
            ReminderExecution.execute(() -> {
                ScreenData data;
                synchronized (ReminderExecution.LOCK) {
                    cancelMedicationAlarmsAndNotifications(medication.getId());
                    repository.delete(medication.getId());
                    data = loadScreenDataLocked();
                }
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) {
                        Toast.makeText(this, R.string.medication_deleted, Toast.LENGTH_SHORT).show();
                        renderScreen(data);
                    }
                });
            });
        });

        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        p1.setMarginEnd(dp(6));
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, dp(44), 1f);
        p2.setMarginStart(dp(6));
        row.addView(cancelBtn, p1);
        row.addView(deleteBtn, p2);
        outer.addView(row, rowParams);
        dialog.show();
    }

    private void scheduleNext(Medication medication) {
        DoseOccurrence next = repository.ensureNextOccurrence(
                medication, System.currentTimeMillis(), true
        );
        if (next != null && next.getState() == OccurrenceState.PENDING) {
            alarmScheduler.scheduleBase(next);
        }
    }

    private void cancelMedicationAlarmsAndNotifications(long medicationId) {
        for (long occurrence : repository.findOccurrenceTimes(medicationId)) {
            alarmScheduler.cancelBase(medicationId, occurrence);
            alarmScheduler.cancelSnooze(medicationId, occurrence);
            notifier.cancelOccurrence(medicationId, occurrence);
        }
    }

    private void updatePermissionWarnings() {
        statusContainer.removeAllViews();
        boolean medEnabled = moduleSettings != null && moduleSettings.isMedicationEnabled();
        boolean routineEnabled = moduleSettings != null && moduleSettings.isRoutineEnabled();
        boolean evalEnabled = moduleSettings != null && moduleSettings.isEvaluationsEnabled();
        boolean anyModuleEnabled = medEnabled || routineEnabled || evalEnabled;

        if (!anyModuleEnabled) {
            statusContainer.setVisibility(View.GONE);
            return;
        }

        boolean appAllowed = areAppNotificationsAllowed();
        if (!appAllowed) {
            addPermissionBanner(
                    R.string.notification_permission_warning,
                    R.string.open_notification_settings,
                    this::openNotificationSettings
            );
        } else {
            boolean medChannelBlocked = medEnabled && !notifier.isChannelEnabled();
            boolean routineChannelBlocked = routineEnabled
                    && moduleNotifier != null && !moduleNotifier.isRoutineChannelEnabled();
            boolean evalChannelBlocked = evalEnabled
                    && moduleNotifier != null && !moduleNotifier.isEvaluationChannelEnabled();
            int blockedCount = (medChannelBlocked ? 1 : 0)
                    + (routineChannelBlocked ? 1 : 0)
                    + (evalChannelBlocked ? 1 : 0);

            if (blockedCount == 1 && medChannelBlocked) {
                addPermissionBanner(
                        R.string.notification_channel_warning,
                        R.string.open_channel_settings,
                        () -> openChannelSettings(notifier.getChannelId())
                );
            } else if (blockedCount == 1 && routineChannelBlocked) {
                addPermissionBanner(
                        R.string.permission_warning_channels_disabled,
                        R.string.open_channel_settings,
                        () -> openChannelSettings(ModuleNotifier.ROUTINE_CHANNEL)
                );
            } else if (blockedCount == 1 && evalChannelBlocked) {
                addPermissionBanner(
                        R.string.permission_warning_channels_disabled,
                        R.string.open_channel_settings,
                        () -> openChannelSettings(ModuleNotifier.EVALUATION_CHANNEL)
                );
            } else if (blockedCount > 1) {
                addPermissionBanner(
                        R.string.permission_warning_channels_disabled,
                        R.string.open_notification_settings,
                        this::openNotificationSettings
                );
            }
        }
        if (!alarmScheduler.canScheduleExactAlarms()) {
            addPermissionBanner(
                    R.string.exact_alarm_warning,
                    R.string.request_exact_alarm,
                    this::openExactAlarmSettings
            );
        }
        statusContainer.setVisibility(
                statusContainer.getChildCount() > 0 ? View.VISIBLE : View.GONE
        );
    }

    private void addPermissionBanner(int messageRes, int actionRes, Runnable action) {
        LinearLayout banner = new LinearLayout(this);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setBackgroundResource(R.drawable.bg_card);
        banner.setPadding(dp(12), dp(12), dp(12), dp(12));

        banner.addView(createCircleIconBadge(
                dp(34), R.color.color_icon_orange_bg, R.drawable.ic_bell, R.color.orange
        ));

        TextView msg = new TextView(this);
        msg.setText(messageRes);
        msg.setTextColor(getColor(R.color.color_text_primary));
        msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        LinearLayout.LayoutParams msgParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        msgParams.setMarginStart(dp(10));
        msgParams.setMarginEnd(dp(8));
        banner.addView(msg, msgParams);

        TextView actionBtn = new TextView(this);
        actionBtn.setText(actionRes);
        actionBtn.setAllCaps(false);
        actionBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        actionBtn.setTypeface(Typeface.DEFAULT_BOLD);
        actionBtn.setTextColor(getColor(R.color.color_pill_text));
        actionBtn.setBackgroundResource(R.drawable.bg_pill_subtle);
        actionBtn.setPadding(dp(12), dp(7), dp(12), dp(7));
        actionBtn.setClickable(true);
        actionBtn.setFocusable(true);
        actionBtn.setOnClickListener(v -> action.run());
        banner.addView(actionBtn);

        LinearLayout.LayoutParams params = matchWrapParams();
        if (statusContainer.getChildCount() > 0) {
            params.topMargin = dp(8);
        }
        statusContainer.addView(banner, params);
    }

    private LinearLayout createDialogShell(String titleText, String messageText) {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundResource(R.drawable.bg_dialog);
        int pad = dp(20);
        outer.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText(titleText);
        title.setTextColor(getColor(R.color.color_text_primary));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        outer.addView(title, matchWrapParams());

        if (messageText != null) {
            TextView message = new TextView(this);
            message.setText(messageText);
            message.setTextAppearance(R.style.TextAppearance_Lirou_Secondary);
            LinearLayout.LayoutParams msgParams = matchWrapParams();
            msgParams.topMargin = dp(8);
            outer.addView(message, msgParams);
        }
        return outer;
    }

    private TextView createPillDialogButton(String text, int bgRes, int textColor) {
        TextView btn = new TextView(this);
        btn.setText(text);
        btn.setAllCaps(false);
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setBackgroundResource(bgRes);
        btn.setTextColor(textColor);
        btn.setClickable(true);
        btn.setFocusable(true);
        return btn;
    }

    private static void styleDialogWindow(AlertDialog dialog) {
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
        }
    }

    private boolean areAppNotificationsAllowed() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        return notifier.areAppNotificationsEnabled();
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    NOTIFICATION_PERMISSION_REQUEST
            );
        }
    }

    private void openNotificationSettings() {
        Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
        intent.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException exception) {
            openApplicationSettings();
        }
    }

    private void openChannelSettings(String channelId) {
        Intent intent = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
        intent.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        intent.putExtra(Settings.EXTRA_CHANNEL_ID, channelId);
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException exception) {
            openNotificationSettings();
        }
    }

    private void openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return;
        }
        Intent intent = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
        intent.setData(Uri.parse("package:" + getPackageName()));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException exception) {
            openApplicationSettings();
        }
    }

    private void openApplicationSettings() {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
        intent.setData(Uri.parse("package:" + getPackageName()));
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException exception) {
            Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode, String[] permissions, int[] grantResults
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST) {
            updatePermissionWarnings();
            if (onboardingController != null) {
                onboardingController.onNotificationPermissionUpdated();
            }
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()
        ));
    }

    private static LinearLayout.LayoutParams matchWrapParams() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private static final class TodayItem {
        final Medication medication;
        final long scheduledAt;
        final boolean taken;
        final Long snoozedUntil;

        TodayItem(Medication medication, long scheduledAt, boolean taken, Long snoozedUntil) {
            this.medication = medication;
            this.scheduledAt = scheduledAt;
            this.taken = taken;
            this.snoozedUntil = snoozedUntil;
        }
    }

    private static final class ScreenData {
        final List<Medication> medications;
        final Map<Long, PendingSnooze> snoozesByMed;
        final Map<Long, Set<Long>> takenByMed;
        final HomeScheduleHelper.HeroDose heroDose;
        final List<TodayItem> todayItems;
        final int activeCount;
        final boolean hasTakenToday;
        final long now;

        ScreenData(
                List<Medication> medications,
                Map<Long, PendingSnooze> snoozesByMed,
                Map<Long, Set<Long>> takenByMed,
                HomeScheduleHelper.HeroDose heroDose,
                List<TodayItem> todayItems,
                int activeCount,
                boolean hasTakenToday,
                long now
        ) {
            this.medications = medications;
            this.snoozesByMed = snoozesByMed;
            this.takenByMed = takenByMed;
            this.heroDose = heroDose;
            this.todayItems = todayItems;
            this.activeCount = activeCount;
            this.hasTakenToday = hasTakenToday;
            this.now = now;
        }
    }
}
