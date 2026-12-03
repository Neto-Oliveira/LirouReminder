package com.liroureminder.ui;

import android.app.Activity;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.liroureminder.R;
import com.liroureminder.data.ModulesRepository;
import com.liroureminder.model.RoutineActivity;
import com.liroureminder.model.RoutineDayStatus;
import com.liroureminder.model.RoutineLogEntry;
import com.liroureminder.reminders.ModuleAlarmScheduler;
import com.liroureminder.reminders.ModuleNotifier;
import com.liroureminder.reminders.ModuleReminderCoordinator;
import com.liroureminder.reminders.ModuleSettings;
import com.liroureminder.reminders.ReconcileReason;
import com.liroureminder.reminders.ReminderExecution;
import com.liroureminder.reminders.RoutineScheduleCalculator;

import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

public final class RoutineController {
    private static final String[] WEEKDAYS = {"Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom"};
    private static final String[] FULL_WEEKDAYS = {
            "segunda-feira", "terça-feira", "quarta-feira", "quinta-feira",
            "sexta-feira", "sábado", "domingo"
    };

    private final Activity activity;
    private final ModulesRepository repository;
    private final ModuleAlarmScheduler scheduler;
    private final ModuleNotifier notifier;
    private final ModuleSettings moduleSettings;

    private final LinearLayout weekdayContainer;
    private final LinearLayout list;
    private final TextView dayTitle;
    private final TextView empty;
    private final TextView todayProgressText;
    private final ProgressBar todayProgressBar;

    private final View heroCard;
    private final View heroActive;
    private final View heroDone;
    private final TextView heroTitle;
    private final TextView heroMeta;
    private final TextView heroHint;
    private final View heroBtnPrimary;
    private final ImageView heroBtnPrimaryIcon;
    private final TextView heroBtnPrimaryText;
    private final View heroBtnSecondary;
    private final ImageView heroBtnSecondaryIcon;
    private final TextView heroBtnSecondaryText;
    private final View heroBtnRescue;
    private final View heroBtnSnooze;
    private final TextView heroBtnSnoozeText;

    private int selectedWeekday;
    private RoutineActivity currentHeroActivity;
    private boolean currentHeroStarted;
    private String currentTodayDate;

    public RoutineController(Activity activity, ModulesRepository repository) {
        this.activity = activity;
        this.repository = repository;
        scheduler = new ModuleAlarmScheduler(activity);
        notifier = new ModuleNotifier(activity);
        moduleSettings = new ModuleSettings(activity);

        weekdayContainer = activity.findViewById(R.id.weekday_container);
        list = activity.findViewById(R.id.routine_list);
        dayTitle = activity.findViewById(R.id.routine_day_title);
        empty = activity.findViewById(R.id.routine_empty);
        todayProgressText = activity.findViewById(R.id.routine_today_progress_text);
        todayProgressBar = activity.findViewById(R.id.routine_today_progress_bar);

        heroCard = activity.findViewById(R.id.routine_hero_card);
        heroActive = activity.findViewById(R.id.routine_hero_active);
        heroDone = activity.findViewById(R.id.routine_hero_done);
        heroTitle = activity.findViewById(R.id.routine_hero_title);
        heroMeta = activity.findViewById(R.id.routine_hero_meta);
        heroHint = activity.findViewById(R.id.routine_hero_hint);
        heroBtnPrimary = activity.findViewById(R.id.routine_hero_btn_primary);
        heroBtnPrimaryIcon = activity.findViewById(R.id.routine_hero_btn_primary_icon);
        heroBtnPrimaryText = activity.findViewById(R.id.routine_hero_btn_primary_text);
        heroBtnSecondary = activity.findViewById(R.id.routine_hero_btn_secondary);
        heroBtnSecondaryIcon = activity.findViewById(R.id.routine_hero_btn_secondary_icon);
        heroBtnSecondaryText = activity.findViewById(R.id.routine_hero_btn_secondary_text);
        heroBtnRescue = activity.findViewById(R.id.routine_hero_btn_rescue);
        heroBtnSnooze = activity.findViewById(R.id.routine_hero_btn_snooze);
        heroBtnSnoozeText = activity.findViewById(R.id.routine_hero_btn_snooze_text);

        selectedWeekday = calendarWeekday(Calendar.getInstance());
        buildWeekdays();
        bindHeroActions();

        View fab = activity.findViewById(R.id.btn_add_routine);
        fab.setOnClickListener(v ->
                new RoutineFormDialog(activity, selectedWeekday, result -> save(null, result)).show()
        );
        ModuleUi.applyPageWithFabInsets(
                activity.findViewById(R.id.routine_root),
                activity.findViewById(R.id.routine_scroll_content),
                fab,
                104,
                20
        );
    }

    private void bindHeroActions() {
        heroBtnPrimary.setOnClickListener(v -> {
            if (currentHeroActivity == null || currentTodayDate == null) {
                return;
            }
            if (currentHeroStarted) {
                completeActivity(currentHeroActivity, currentTodayDate);
            } else {
                startActivity(currentHeroActivity, currentTodayDate);
            }
        });
        heroBtnSecondary.setOnClickListener(v -> {
            if (currentHeroActivity == null || currentTodayDate == null) {
                return;
            }
            if (currentHeroStarted) {
                pauseActivityToday(currentHeroActivity, currentTodayDate);
            } else {
                completeActivity(currentHeroActivity, currentTodayDate);
            }
        });
        heroBtnRescue.setOnClickListener(v -> {
            if (currentHeroActivity != null && currentTodayDate != null) {
                completeRescueActivity(currentHeroActivity, currentTodayDate);
            }
        });
        heroBtnSnooze.setOnClickListener(v -> {
            if (currentHeroActivity != null && currentTodayDate != null) {
                snoozeActivity(currentHeroActivity, currentTodayDate);
            }
        });
    }

    private void buildWeekdays() {
        weekdayContainer.removeAllViews();
        for (int i = 0; i < WEEKDAYS.length; i++) {
            final int weekday = i + 1;
            TextView chip = ModuleUi.createChip(activity, WEEKDAYS[i], weekday == selectedWeekday);
            chip.setContentDescription(FULL_WEEKDAYS[i]);
            chip.setOnClickListener(v -> {
                selectedWeekday = weekday;
                refresh();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ModuleUi.dp(activity, 44)
            );
            params.setMarginEnd(ModuleUi.dp(activity, 8));
            weekdayContainer.addView(chip, params);
        }
    }

    public void refresh() {
        final int weekdaySnapshot = selectedWeekday;
        ReminderExecution.execute(() -> {
            long now = System.currentTimeMillis();
            TimeZone zone = TimeZone.getDefault();
            Calendar cal = Calendar.getInstance(zone);
            cal.setTimeInMillis(now);
            int todayWeekday = calendarWeekday(cal);
            String todayDate = RoutineScheduleCalculator.occurrenceDate(now, zone);
            boolean viewingToday = weekdaySnapshot == todayWeekday;

            List<RoutineActivity> activities;
            Map<Long, RoutineDayStatus> statusMap;
            synchronized (ReminderExecution.LOCK) {
                activities = repository.findRoutineActivitiesByWeekday(weekdaySnapshot);
                statusMap = viewingToday
                        ? repository.findRoutineDayStatusMap(weekdaySnapshot, todayDate, false)
                        : Collections.emptyMap();
            }
            renderOnUiThread(weekdaySnapshot, viewingToday, todayDate, activities, statusMap);
        });
    }

    private void renderOnUiThread(
            int weekdaySnapshot,
            boolean viewingToday,
            String todayDate,
            List<RoutineActivity> activities,
            Map<Long, RoutineDayStatus> statusMap
    ) {
        activity.runOnUiThread(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            currentTodayDate = todayDate;
            dayTitle.setText("Rotina de " + FULL_WEEKDAYS[weekdaySnapshot - 1]);
            empty.setVisibility(activities.isEmpty() ? View.VISIBLE : View.GONE);

            for (int i = 0; i < WEEKDAYS.length; i++) {
                TextView chip = (TextView) weekdayContainer.getChildAt(i);
                ModuleUi.styleChip(chip, (i + 1) == weekdaySnapshot);
            }

            int snoozeMinutes = moduleSettings.getSnoozeMinutes();
            renderTodayHeroAndProgress(viewingToday, activities, statusMap, snoozeMinutes);

            list.removeAllViews();
            for (int i = 0; i < activities.size(); i++) {
                RoutineActivity item = activities.get(i);
                RoutineDayStatus status = viewingToday ? statusMap.get(item.getId()) : null;
                LinearLayout card = buildActivityCard(
                        item, viewingToday, todayDate, status, snoozeMinutes
                );
                LinearLayout.LayoutParams params = ModuleUi.matchWrap();
                if (i > 0) {
                    params.topMargin = ModuleUi.dp(activity, 12);
                }
                list.addView(card, params);
            }
        });
    }

    private void renderTodayHeroAndProgress(
            boolean viewingToday,
            List<RoutineActivity> activities,
            Map<Long, RoutineDayStatus> statusMap,
            int snoozeMinutes
    ) {
        if (!viewingToday) {
            currentHeroActivity = null;
            heroCard.setVisibility(View.GONE);
            todayProgressText.setVisibility(View.GONE);
            todayProgressBar.setVisibility(View.GONE);
            return;
        }

        int activeTotal = 0;
        int doneCount = 0;
        RoutineActivity nextStarted = null;
        RoutineActivity nextPending = null;

        for (RoutineActivity item : activities) {
            if (!item.isActive()) {
                continue;
            }
            activeTotal++;
            RoutineDayStatus status = statusMap.get(item.getId());
            if (status != null && status.isDoneForDay()) {
                doneCount++;
            }
            if (status == null || !status.isTerminal()) {
                if (status != null && status.isStarted() && nextStarted == null) {
                    nextStarted = item;
                } else if (nextPending == null) {
                    nextPending = item;
                }
            }
        }

        if (activeTotal == 0) {
            currentHeroActivity = null;
            heroCard.setVisibility(View.GONE);
            todayProgressText.setVisibility(View.GONE);
            todayProgressBar.setVisibility(View.GONE);
            return;
        }

        todayProgressText.setVisibility(View.VISIBLE);
        todayProgressBar.setVisibility(View.VISIBLE);
        todayProgressText.setText(activity.getString(
                R.string.routine_today_progress, doneCount, activeTotal
        ));
        todayProgressBar.setProgress(Math.round((doneCount * 100f) / activeTotal));

        heroCard.setVisibility(View.VISIBLE);
        RoutineActivity chosen = nextStarted != null ? nextStarted : nextPending;
        if (chosen == null) {
            currentHeroActivity = null;
            heroActive.setVisibility(View.GONE);
            heroDone.setVisibility(View.VISIBLE);
            return;
        }

        currentHeroActivity = chosen;
        RoutineDayStatus chosenStatus = statusMap.get(chosen.getId());
        currentHeroStarted = chosenStatus != null && chosenStatus.isStarted();

        heroActive.setVisibility(View.VISIBLE);
        heroDone.setVisibility(View.GONE);

        heroTitle.setText(chosen.getTitle());
        heroMeta.setText(activity.getString(
                R.string.routine_time_value,
                formatTime(chosen.getStartMinutes()),
                chosen.getDurationMinutes(),
                chosen.getFollowupMinutes()
        ));

        String firstStep = chosen.getFirstStep();
        String rescueStep = chosen.getRescueStep();
        if (firstStep != null && !firstStep.trim().isEmpty()) {
            heroHint.setText(activity.getString(R.string.routine_first_step_value, firstStep));
            heroHint.setVisibility(View.VISIBLE);
        } else if (rescueStep != null && !rescueStep.trim().isEmpty()) {
            heroHint.setText(activity.getString(R.string.routine_notification_rescue_hint, rescueStep));
            heroHint.setVisibility(View.VISIBLE);
        } else {
            heroHint.setVisibility(View.GONE);
        }

        if (currentHeroStarted) {
            heroBtnPrimaryIcon.setImageResource(R.drawable.ic_check);
            heroBtnPrimaryText.setText(R.string.routine_completed);
            heroBtnSecondaryIcon.setImageResource(R.drawable.ic_pause);
            heroBtnSecondaryText.setText(R.string.routine_action_pause_today);
        } else {
            heroBtnPrimaryIcon.setImageResource(R.drawable.ic_play);
            heroBtnPrimaryText.setText(R.string.routine_started);
            heroBtnSecondaryIcon.setImageResource(R.drawable.ic_check);
            heroBtnSecondaryText.setText(R.string.routine_completed);
        }

        boolean hasRescue = rescueStep != null && !rescueStep.trim().isEmpty();
        heroBtnRescue.setVisibility(hasRescue ? View.VISIBLE : View.GONE);
        heroBtnSnoozeText.setText(activity.getString(
                R.string.routine_action_snooze_minutes, snoozeMinutes
        ));
    }

    private LinearLayout buildActivityCard(
            RoutineActivity item,
            boolean viewingToday,
            String todayDate,
            RoutineDayStatus status,
            int snoozeMinutes
    ) {
        LinearLayout card = ModuleUi.card(activity);

        // Top row: title + status badge
        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = ModuleUi.text(
                activity, R.style.TextAppearance_Lirou_CardTitle, item.getTitle()
        );
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        titleParams.setMarginEnd(ModuleUi.dp(activity, 8));
        topRow.addView(titleView, titleParams);
        topRow.addView(createStatusBadge(item, viewingToday, status));
        card.addView(topRow, ModuleUi.matchWrap());

        TextView timeView = ModuleUi.text(
                activity, R.style.TextAppearance_Lirou_Secondary,
                activity.getString(
                        R.string.routine_time_value,
                        formatTime(item.getStartMinutes()),
                        item.getDurationMinutes(),
                        item.getFollowupMinutes()
                )
        );
        LinearLayout.LayoutParams timeParams = ModuleUi.matchWrap();
        timeParams.topMargin = ModuleUi.dp(activity, 4);
        card.addView(timeView, timeParams);

        if (item.getFirstStep() != null && !item.getFirstStep().trim().isEmpty()) {
            TextView firstStepView = ModuleUi.text(
                    activity, R.style.TextAppearance_Lirou_Secondary,
                    activity.getString(R.string.routine_first_step_value, item.getFirstStep())
            );
            LinearLayout.LayoutParams fp = ModuleUi.matchWrap();
            fp.topMargin = ModuleUi.dp(activity, 4);
            card.addView(firstStepView, fp);
        }

        boolean hasRescue = item.getRescueStep() != null && !item.getRescueStep().trim().isEmpty();
        if (hasRescue) {
            TextView rescueView = ModuleUi.text(
                    activity, R.style.TextAppearance_Lirou_Secondary,
                    activity.getString(R.string.routine_notification_rescue_hint, item.getRescueStep())
            );
            LinearLayout.LayoutParams rp = ModuleUi.matchWrap();
            rp.topMargin = ModuleUi.dp(activity, 3);
            card.addView(rescueView, rp);
        }

        // 1-tap in-app actions for today's active non-terminal items
        if (viewingToday && item.isActive() && (status == null || !status.isTerminal())) {
            boolean started = status != null && status.isStarted();

            LinearLayout primaryRow = new LinearLayout(activity);
            primaryRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams prParams = ModuleUi.matchWrap();
            prParams.topMargin = ModuleUi.dp(activity, 12);

            if (!started) {
                View startBtn = ModuleUi.createPrimaryActionPill(
                        activity, R.drawable.ic_play, activity.getString(R.string.routine_started)
                );
                startBtn.setOnClickListener(v -> startActivity(item, todayDate));
                primaryRow.addView(startBtn, weightedRowParams(true));

                View completeBtn = ModuleUi.createCardActionPill(
                        activity, R.drawable.ic_check,
                        activity.getString(R.string.routine_completed), false
                );
                completeBtn.setOnClickListener(v -> completeActivity(item, todayDate));
                primaryRow.addView(completeBtn, weightedRowParams(false));
            } else {
                View completeBtn = ModuleUi.createPrimaryActionPill(
                        activity, R.drawable.ic_check, activity.getString(R.string.routine_completed)
                );
                completeBtn.setOnClickListener(v -> completeActivity(item, todayDate));
                primaryRow.addView(completeBtn, weightedRowParams(true));

                View pauseTodayBtn = ModuleUi.createCardActionPill(
                        activity, R.drawable.ic_pause,
                        activity.getString(R.string.routine_action_pause_today), false
                );
                pauseTodayBtn.setOnClickListener(v -> pauseActivityToday(item, todayDate));
                primaryRow.addView(pauseTodayBtn, weightedRowParams(false));
            }
            card.addView(primaryRow, prParams);

            LinearLayout secondaryRow = new LinearLayout(activity);
            secondaryRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams srParams = ModuleUi.matchWrap();
            srParams.topMargin = ModuleUi.dp(activity, 8);

            if (hasRescue) {
                View rescueBtn = ModuleUi.createCardActionPill(
                        activity, R.drawable.ic_feather,
                        activity.getString(R.string.routine_action_rescue), false
                );
                rescueBtn.setOnClickListener(v -> completeRescueActivity(item, todayDate));
                secondaryRow.addView(rescueBtn, weightedRowParams(true));
            }

            View snoozeBtn = ModuleUi.createCardActionPill(
                    activity, R.drawable.ic_snooze,
                    activity.getString(R.string.routine_action_snooze_minutes, snoozeMinutes),
                    false
            );
            snoozeBtn.setOnClickListener(v -> snoozeActivity(item, todayDate));
            secondaryRow.addView(snoozeBtn, weightedRowParams(true));

            View skipBtn = ModuleUi.createCardActionPill(
                    activity, 0, activity.getString(R.string.routine_action_skip_today), false
            );
            skipBtn.setOnClickListener(v -> skipActivity(item, todayDate));
            secondaryRow.addView(skipBtn, weightedRowParams(false));

            card.addView(secondaryRow, srParams);
        }

        // Management actions: Edit, Pause/Resume, Delete
        card.addView(buildManageRow(item), ModuleUi.matchWrap());
        return card;
    }

    private TextView createStatusBadge(
            RoutineActivity item, boolean viewingToday, RoutineDayStatus status
    ) {
        if (!item.isActive()) {
            return ModuleUi.createBadge(
                    activity, activity.getString(R.string.paused),
                    R.color.color_badge_paused_bg, R.color.color_badge_paused_text
            );
        }
        if (viewingToday && status != null) {
            if (status.isCompleted()) {
                return ModuleUi.createBadge(
                        activity, activity.getString(R.string.routine_status_completed),
                        R.color.color_badge_active_bg, R.color.color_badge_active_text
                );
            }
            if (status.isRescueCompleted()) {
                return ModuleUi.createBadge(
                        activity, activity.getString(R.string.routine_status_rescue),
                        R.color.color_badge_rescue_bg, R.color.color_badge_rescue_text
                );
            }
            if (status.isSkipped()) {
                return ModuleUi.createBadge(
                        activity, activity.getString(R.string.routine_status_skipped),
                        R.color.color_badge_paused_bg, R.color.color_badge_paused_text
                );
            }
            if (status.isPausedByUser()) {
                return ModuleUi.createBadge(
                        activity, activity.getString(R.string.routine_status_paused),
                        R.color.color_badge_paused_bg, R.color.color_badge_paused_text
                );
            }
            if (status.isStarted()) {
                return ModuleUi.createBadge(
                        activity, activity.getString(R.string.routine_status_started),
                        R.color.color_badge_active_bg, R.color.color_badge_active_text
                );
            }
            return ModuleUi.createBadge(
                    activity, activity.getString(R.string.routine_status_pending),
                    R.color.color_badge_paused_bg, R.color.color_badge_paused_text
            );
        }
        return ModuleUi.createBadge(
                activity, activity.getString(R.string.active),
                R.color.color_badge_active_bg, R.color.color_badge_active_text
        );
    }

    private LinearLayout buildManageRow(RoutineActivity item) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = ModuleUi.matchWrap();
        rowParams.topMargin = ModuleUi.dp(activity, 12);
        row.setLayoutParams(rowParams);

        View editBtn = ModuleUi.createCardActionPill(
                activity, R.drawable.ic_edit, activity.getString(R.string.edit), false
        );
        editBtn.setOnClickListener(v -> edit(item));

        View toggleBtn = ModuleUi.createCardActionPill(
                activity,
                item.isActive() ? R.drawable.ic_pause : R.drawable.ic_play,
                activity.getString(item.isActive() ? R.string.pause : R.string.resume),
                false
        );
        toggleBtn.setOnClickListener(v -> toggle(item));

        View deleteBtn = ModuleUi.createCardActionPill(
                activity, R.drawable.ic_trash, activity.getString(R.string.delete), true
        );
        deleteBtn.setOnClickListener(v -> confirmDelete(item));

        row.addView(editBtn, weightedRowParams(true));
        row.addView(toggleBtn, weightedRowParams(true));
        row.addView(deleteBtn, weightedRowParams(false));
        return row;
    }

    private LinearLayout.LayoutParams weightedRowParams(boolean addEndMargin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ModuleUi.dp(activity, 44), 1f
        );
        if (addEndMargin) {
            params.setMarginEnd(ModuleUi.dp(activity, 6));
        }
        return params;
    }

    private void startActivity(RoutineActivity item, String occurrenceDate) {
        ReminderExecution.execute(() -> {
            RoutineLogEntry entry;
            synchronized (ReminderExecution.LOCK) {
                entry = ModuleReminderCoordinator.markRoutineStarted(
                        activity, repository, item.getId(), occurrenceDate
                );
            }
            if (entry != null) {
                showToast(activity.getString(R.string.routine_started_toast));
            }
            refresh();
        });
    }

    private void completeActivity(RoutineActivity item, String occurrenceDate) {
        ReminderExecution.execute(() -> {
            RoutineLogEntry entry;
            synchronized (ReminderExecution.LOCK) {
                entry = ModuleReminderCoordinator.markRoutineCompleted(
                        activity, repository, item.getId(), occurrenceDate
                );
            }
            if (entry != null) {
                showToast(activity.getString(R.string.routine_completed_toast));
            }
            refresh();
        });
    }

    private void completeRescueActivity(RoutineActivity item, String occurrenceDate) {
        ReminderExecution.execute(() -> {
            RoutineLogEntry entry;
            synchronized (ReminderExecution.LOCK) {
                entry = ModuleReminderCoordinator.markRoutineRescueCompleted(
                        activity, repository, item.getId(), occurrenceDate
                );
            }
            if (entry != null) {
                showToast(activity.getString(R.string.routine_rescue_toast));
            }
            refresh();
        });
    }

    private void skipActivity(RoutineActivity item, String occurrenceDate) {
        ReminderExecution.execute(() -> {
            RoutineLogEntry entry;
            synchronized (ReminderExecution.LOCK) {
                entry = ModuleReminderCoordinator.markRoutineSkipped(
                        activity, repository, item.getId(), occurrenceDate
                );
            }
            if (entry != null) {
                showToast(activity.getString(R.string.routine_skipped_toast));
            }
            refresh();
        });
    }

    private void pauseActivityToday(RoutineActivity item, String occurrenceDate) {
        ReminderExecution.execute(() -> {
            RoutineLogEntry entry;
            synchronized (ReminderExecution.LOCK) {
                entry = ModuleReminderCoordinator.markRoutinePausedToday(
                        activity, repository, item.getId(), occurrenceDate
                );
            }
            if (entry != null) {
                showToast(activity.getString(R.string.routine_paused_today_toast));
            }
            refresh();
        });
    }

    private void snoozeActivity(RoutineActivity item, String occurrenceDate) {
        int snoozeMinutes = moduleSettings.getSnoozeMinutes();
        ReminderExecution.execute(() -> {
            RoutineDayStatus.PendingSnooze pending;
            synchronized (ReminderExecution.LOCK) {
                pending = ModuleReminderCoordinator.snoozeRoutine(
                        activity, repository, item.getId(), occurrenceDate
                );
            }
            if (pending != null) {
                showToast(activity.getString(
                        R.string.dose_snoozed_minutes_feedback, snoozeMinutes
                ));
            }
            refresh();
        });
    }

    private void showToast(String message) {
        activity.runOnUiThread(() -> {
            if (!activity.isFinishing() && !activity.isDestroyed()) {
                Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void edit(RoutineActivity item) {
        RoutineFormDialog.Result existing = new RoutineFormDialog.Result(
                item.getTitle(),
                item.getFirstStep(),
                item.getRescueStep(),
                item.getStartMinutes(),
                item.getDurationMinutes(),
                item.getFollowupMinutes(),
                Collections.singletonList(item.getWeekday())
        );
        new RoutineFormDialog(activity, item.getWeekday(), existing, result -> save(item, result))
                .show();
    }

    private void save(RoutineActivity existing, RoutineFormDialog.Result result) {
        final int targetWeekday = selectedWeekday;
        ReminderExecution.execute(() -> {
            synchronized (ReminderExecution.LOCK) {
                if (existing == null) {
                    RoutineActivity template = new RoutineActivity(
                            0L, targetWeekday, result.title, result.firstStep, result.rescueStep,
                            result.startMinutes, result.durationMinutes, result.followupMinutes,
                            true, 0L, System.currentTimeMillis(), false, null
                    );
                    if (result.weekdays != null && result.weekdays.size() > 1) {
                        repository.insertRoutineActivitiesForWeekdays(template, result.weekdays);
                    } else {
                        repository.insertRoutineActivity(template);
                    }
                } else {
                    ModuleReminderCoordinator.cancelRoutineActivity(
                            activity, repository, scheduler, notifier, existing
                    );
                    RoutineActivity updated = new RoutineActivity(
                            existing.getId(), existing.getWeekday(), result.title, result.firstStep,
                            result.rescueStep, result.startMinutes, result.durationMinutes,
                            result.followupMinutes, existing.isActive(), existing.getRevision() + 1L,
                            existing.getCreatedAt(), existing.isArchived(),
                            existing.getActivityGroupKey()
                    );
                    repository.updateRoutineActivity(updated);
                }
                ModuleReminderCoordinator.reconcile(activity, ReconcileReason.RESUME);
            }
            refresh();
        });
    }

    private void toggle(RoutineActivity item) {
        ReminderExecution.execute(() -> {
            synchronized (ReminderExecution.LOCK) {
                ModuleReminderCoordinator.cancelRoutineActivity(
                        activity, repository, scheduler, notifier, item
                );
                repository.setRoutineActivityActive(
                        item.getId(), !item.isActive(), item.getRevision() + 1L
                );
                ModuleReminderCoordinator.reconcile(activity, ReconcileReason.RESUME);
            }
            refresh();
        });
    }

    private void confirmDelete(RoutineActivity item) {
        ModuleUi.showConfirmDeleteDialog(activity, item.getTitle(), () ->
                ReminderExecution.execute(() -> {
                    synchronized (ReminderExecution.LOCK) {
                        ModuleReminderCoordinator.cancelRoutineActivity(
                                activity, repository, scheduler, notifier, item
                        );
                        repository.deleteRoutineActivity(item.getId());
                        ModuleReminderCoordinator.reconcile(activity, ReconcileReason.RESUME);
                    }
                    refresh();
                })
        );
    }

    private String formatTime(int minutes) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, minutes / 60);
        calendar.set(Calendar.MINUTE, minutes % 60);
        return DateFormat.getTimeFormat(activity).format(calendar.getTime());
    }

    private static int calendarWeekday(Calendar calendar) {
        return calendar.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                ? 7 : calendar.get(Calendar.DAY_OF_WEEK) - 1;
    }
}
