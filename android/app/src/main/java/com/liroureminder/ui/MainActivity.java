package com.liroureminder.ui;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.DisplayCutout;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.liroureminder.R;
import com.liroureminder.data.MedicationRepository;
import com.liroureminder.model.DoseLogEntry;
import com.liroureminder.model.DoseOccurrence;
import com.liroureminder.model.LogSummary;
import com.liroureminder.model.LogType;
import com.liroureminder.model.Medication;
import com.liroureminder.model.OccurrenceState;
import com.liroureminder.model.PendingSnooze;
import com.liroureminder.model.ScheduleType;
import com.liroureminder.receivers.SystemEventsReceiver;
import com.liroureminder.reminders.MedicationAlarmScheduler;
import com.liroureminder.reminders.MedicationNotifier;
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
    private LinearLayout statusContainer;
    private LinearLayout todayList;
    private TextView todayEmptyView;
    private LinearLayout medicationList;
    private TextView emptyView;
    private TextView logSummaryView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        repository = new MedicationRepository(this);
        alarmScheduler = new MedicationAlarmScheduler(this);
        notifier = new MedicationNotifier(this);
        notifier.createChannel();
        setContentView(createContentView());
        requestNotificationPermissionIfNeeded();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePermissionWarnings();
        reloadMedications();
        ReminderExecution.execute(() -> {
            synchronized (ReminderExecution.LOCK) {
                SystemEventsReceiver.reconcile(getApplicationContext(), ReconcileReason.RESUME);
            }
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    reloadMedications();
                }
            });
        });
    }

    @Override
    protected void onDestroy() {
        repository.close();
        super.onDestroy();
    }

    private View createContentView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.color_surface));
        applySystemBarInsets(root);

        ScrollView scrollView = new ScrollView(this);
        scrollView.setFillViewport(true);
        root.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = dimension(R.dimen.space_m);
        content.setPadding(padding, padding, padding, dimension(R.dimen.space_xl));
        scrollView.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        content.addView(createHeader());
        statusContainer = new LinearLayout(this);
        statusContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(statusContainer, matchWrapParams());

        LinearLayout primaryActions = new LinearLayout(this);
        primaryActions.setOrientation(LinearLayout.HORIZONTAL);
        Button addButton = createButton(R.style.Widget_Lirou_Button, R.string.add_medication);
        addButton.setOnClickListener(view -> showMedicationForm(null));
        Button historyButton = createButton(
                R.style.Widget_Lirou_Button_Secondary, R.string.view_history
        );
        historyButton.setOnClickListener(view -> showHistoryDialog());
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.4f
        );
        addParams.rightMargin = dimension(R.dimen.space_s);
        LinearLayout.LayoutParams historyParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        primaryActions.addView(addButton, addParams);
        primaryActions.addView(historyButton, historyParams);
        LinearLayout.LayoutParams actionsRowParams = matchWrapParams();
        actionsRowParams.topMargin = dimension(R.dimen.space_m);
        content.addView(primaryActions, actionsRowParams);

        logSummaryView = createText(R.style.TextAppearance_Lirou_Secondary, "");
        LinearLayout.LayoutParams summaryParams = matchWrapParams();
        summaryParams.topMargin = dimension(R.dimen.space_s);
        content.addView(logSummaryView, summaryParams);

        LinearLayout todayCard = createCardContainer();
        todayCard.addView(createText(
                R.style.TextAppearance_Lirou_CardTitle, getString(R.string.today_routine_title)
        ));
        todayEmptyView = createText(
                R.style.TextAppearance_Lirou_Secondary, getString(R.string.today_routine_empty)
        );
        LinearLayout.LayoutParams todayEmptyParams = matchWrapParams();
        todayEmptyParams.topMargin = dimension(R.dimen.space_xs);
        todayCard.addView(todayEmptyView, todayEmptyParams);
        todayList = new LinearLayout(this);
        todayList.setOrientation(LinearLayout.VERTICAL);
        todayCard.addView(todayList, matchWrapParams());
        LinearLayout.LayoutParams todayCardParams = matchWrapParams();
        todayCardParams.topMargin = dimension(R.dimen.space_m);
        content.addView(todayCard, todayCardParams);

        TextView medicationsHeader = createText(
                R.style.TextAppearance_Lirou_CardTitle, getString(R.string.medications_section_title)
        );
        LinearLayout.LayoutParams medHeaderParams = matchWrapParams();
        medHeaderParams.topMargin = dimension(R.dimen.space_l);
        content.addView(medicationsHeader, medHeaderParams);

        emptyView = createText(
                R.style.TextAppearance_Lirou_Body, getString(R.string.empty_medications)
        );
        LinearLayout.LayoutParams emptyParams = matchWrapParams();
        emptyParams.topMargin = dimension(R.dimen.space_s);
        content.addView(emptyView, emptyParams);

        medicationList = new LinearLayout(this);
        medicationList.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams listParams = matchWrapParams();
        listParams.topMargin = dimension(R.dimen.space_xs);
        content.addView(medicationList, listParams);
        return root;
    }

    private View createHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);

        ImageView brandIcon = new ImageView(this);
        brandIcon.setImageResource(R.drawable.ic_brand_mark);
        brandIcon.setContentDescription(getString(R.string.brand_icon_description));
        brandIcon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int iconSize = dimension(R.dimen.brand_icon_size);
        header.addView(brandIcon, new LinearLayout.LayoutParams(iconSize, iconSize));

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.addView(createText(
                R.style.TextAppearance_Lirou_Title, getString(R.string.app_name)
        ));
        titles.addView(createText(
                R.style.TextAppearance_Lirou_Subtitle, getString(R.string.app_subtitle)
        ));
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        titleParams.leftMargin = dimension(R.dimen.space_m);
        header.addView(titles, titleParams);
        return header;
    }

    private void applySystemBarInsets(View root) {
        root.setOnApplyWindowInsetsListener((view, windowInsets) -> {
            int left;
            int top;
            int right;
            int bottom;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets bars = windowInsets.getInsets(WindowInsets.Type.systemBars());
                Insets cutout = windowInsets.getInsets(WindowInsets.Type.displayCutout());
                left = Math.max(bars.left, cutout.left);
                top = Math.max(bars.top, cutout.top);
                right = Math.max(bars.right, cutout.right);
                bottom = Math.max(bars.bottom, cutout.bottom);
            } else {
                left = windowInsets.getSystemWindowInsetLeft();
                top = windowInsets.getSystemWindowInsetTop();
                right = windowInsets.getSystemWindowInsetRight();
                bottom = windowInsets.getSystemWindowInsetBottom();
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    DisplayCutout cutout = windowInsets.getDisplayCutout();
                    if (cutout != null) {
                        left = Math.max(left, cutout.getSafeInsetLeft());
                        top = Math.max(top, cutout.getSafeInsetTop());
                        right = Math.max(right, cutout.getSafeInsetRight());
                        bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                    }
                }
            }
            view.setPadding(left, top, right, bottom);
            return windowInsets;
        });
    }

    private void showMedicationForm(Medication existing) {
        new MedicationFormDialog(this, existing, input -> ReminderExecution.execute(() -> {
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
            }
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    Toast.makeText(this, R.string.medication_saved, Toast.LENGTH_SHORT).show();
                    reloadMedications();
                }
            });
        })).show();
    }

    private void showHistoryDialog() {
        List<DoseLogEntry> logs = repository.findRecentLogs(HISTORY_LIMIT);
        ScrollView scrollView = new ScrollView(this);
        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        int padding = dimension(R.dimen.space_m);
        container.setPadding(padding, padding, padding, padding);
        scrollView.addView(container, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        if (logs.isEmpty()) {
            container.addView(createText(
                    R.style.TextAppearance_Lirou_Body, getString(R.string.history_empty)
            ));
        } else {
            for (DoseLogEntry entry : logs) {
                String actionLabel = getString(
                        entry.getType() == LogType.TAKEN
                                ? R.string.history_action_taken
                                : R.string.history_action_snoozed
                );
                String line = getString(
                        R.string.history_entry_line,
                        entry.getMedicationName(),
                        actionLabel,
                        DoseFormatter.formatDateTime(entry.getOccurrenceScheduledFor()),
                        DoseFormatter.formatDateTime(entry.getLoggedAt())
                );
                TextView row = createText(R.style.TextAppearance_Lirou_Body, line);
                LinearLayout.LayoutParams params = matchWrapParams();
                params.bottomMargin = dimension(R.dimen.space_s);
                container.addView(row, params);
            }
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.history_title)
                .setView(scrollView)
                .setPositiveButton(R.string.close, null)
                .show();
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

    private void reloadMedications() {
        List<Medication> medications = repository.findAll();
        Map<Long, PendingSnooze> snoozesByMed = repository.findEarliestPendingSnoozesByMedication();

        renderTodayRoutine(medications, snoozesByMed);

        medicationList.removeAllViews();
        emptyView.setVisibility(medications.isEmpty() ? View.VISIBLE : View.GONE);
        for (Medication medication : medications) {
            LinearLayout card = createMedicationCard(
                    medication, snoozesByMed.get(medication.getId())
            );
            LinearLayout.LayoutParams params = matchWrapParams();
            params.topMargin = dimension(R.dimen.space_m);
            medicationList.addView(card, params);
        }

        LogSummary summary = repository.getLogSummary();
        String takenText = getResources().getQuantityString(
                R.plurals.confirmations_count, summary.getTakenCount(), summary.getTakenCount()
        );
        String snoozedText = getResources().getQuantityString(
                R.plurals.snoozes_count, summary.getSnoozedCount(), summary.getSnoozedCount()
        );
        logSummaryView.setText(getString(R.string.log_summary, takenText, snoozedText));
    }

    private void renderTodayRoutine(
            List<Medication> medications, Map<Long, PendingSnooze> snoozesByMed
    ) {
        todayList.removeAllViews();
        TimeZone timeZone = TimeZone.getDefault();
        Calendar startOfDay = Calendar.getInstance(timeZone);
        startOfDay.set(Calendar.HOUR_OF_DAY, 0);
        startOfDay.set(Calendar.MINUTE, 0);
        startOfDay.set(Calendar.SECOND, 0);
        startOfDay.set(Calendar.MILLISECOND, 0);
        long dayStart = startOfDay.getTimeInMillis();
        Calendar endOfDay = (Calendar) startOfDay.clone();
        endOfDay.add(Calendar.DAY_OF_MONTH, 1);
        long dayEnd = endOfDay.getTimeInMillis();

        List<TodayItem> items = new ArrayList<>();
        for (Medication medication : medications) {
            if (!medication.isActive()) {
                continue;
            }
            Set<Long> takenTimes = repository.findTakenOccurrenceTimes(
                    medication.getId(), dayStart, dayEnd
            );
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
                items.add(new TodayItem(medication, time, taken, snoozedUntil));
            }
        }

        Collections.sort(items, Comparator.comparingLong(item -> item.scheduledAt));
        todayEmptyView.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);

        for (TodayItem item : items) {
            String doseText = DoseFormatter.formatDoseWithUnit(
                    this, item.medication.getDose(), item.medication.getUnit()
            );
            String title = getString(
                    R.string.today_item_line,
                    DoseFormatter.formatTime(item.scheduledAt),
                    item.medication.getName(),
                    doseText
            );
            String status;
            if (item.taken) {
                status = getString(R.string.today_status_taken);
            } else if (item.snoozedUntil != null) {
                status = getString(
                        R.string.today_status_snoozed,
                        DoseFormatter.formatTime(item.snoozedUntil)
                );
            } else {
                status = getString(R.string.today_status_pending);
            }

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.addView(createText(R.style.TextAppearance_Lirou_Body, title));
            row.addView(createText(R.style.TextAppearance_Lirou_Secondary, status));
            LinearLayout.LayoutParams params = matchWrapParams();
            params.topMargin = dimension(R.dimen.space_s);
            todayList.addView(row, params);
        }
    }

    private LinearLayout createCardContainer() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(
                dimension(R.dimen.space_m), dimension(R.dimen.space_m),
                dimension(R.dimen.space_m), dimension(R.dimen.space_m)
        );
        card.setElevation(dimension(R.dimen.space_xs));
        GradientDrawable background = new GradientDrawable();
        background.setColor(getColor(R.color.color_card));
        background.setCornerRadius(getResources().getDimension(R.dimen.card_corner_radius));
        background.setStroke(
                dimension(R.dimen.card_stroke_width), getColor(R.color.color_card_stroke)
        );
        card.setBackground(background);
        return card;
    }

    private LinearLayout createMedicationCard(Medication medication, PendingSnooze pendingSnooze) {
        LinearLayout card = createCardContainer();

        card.addView(createText(R.style.TextAppearance_Lirou_CardTitle, medication.getName()));
        card.addView(createText(
                R.style.TextAppearance_Lirou_Body,
                getString(
                        R.string.dose_value,
                        DoseFormatter.formatDoseWithUnit(
                                this, medication.getDose(), medication.getUnit()
                        )
                )
        ));
        card.addView(createText(
                R.style.TextAppearance_Lirou_Body,
                scheduleDescription(medication)
        ));
        if (medication.getDurationDays() != null) {
            card.addView(createText(
                    R.style.TextAppearance_Lirou_Body,
                    getString(R.string.duration_value, medication.getDurationDays())
            ));
        }
        card.addView(createText(
                R.style.TextAppearance_Lirou_Body,
                getString(
                        R.string.state_value,
                        getString(medication.isActive() ? R.string.active : R.string.paused)
                )
        ));
        card.addView(createText(
                R.style.TextAppearance_Lirou_Secondary, nextDoseText(medication, pendingSnooze)
        ));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button editButton = createButton(R.style.Widget_Lirou_Button, R.string.edit);
        editButton.setOnClickListener(view -> showMedicationForm(medication));
        Button pauseButton = createButton(
                R.style.Widget_Lirou_Button,
                medication.isActive() ? R.string.pause : R.string.resume
        );
        pauseButton.setOnClickListener(view -> toggleActive(medication));
        Button deleteButton = createButton(R.style.Widget_Lirou_Button_Destructive, R.string.delete);
        deleteButton.setOnClickListener(view -> confirmDelete(medication));

        actions.addView(editButton, actionParams());
        actions.addView(pauseButton, actionParams());
        actions.addView(deleteButton, actionParams());
        LinearLayout.LayoutParams actionsParams = matchWrapParams();
        actionsParams.topMargin = dimension(R.dimen.space_s);
        card.addView(actions, actionsParams);
        return card;
    }

    private String scheduleDescription(Medication medication) {
        ScheduleType type = medication.getScheduleType();
        if (type == ScheduleType.FIXED_TIMES) {
            return getString(R.string.fixed_times_value, medication.getFixedTimes());
        }
        if (type == ScheduleType.SPECIFIC_DAYS) {
            return getString(
                    R.string.specific_days_value,
                    DoseFormatter.formatDaysMask(this, medication.getDaysOfWeekMask()),
                    medication.getFixedTimes()
            );
        }
        return getString(R.string.interval_value, medication.getIntervalHours());
    }

    private String nextDoseText(Medication medication, PendingSnooze pendingSnooze) {
        if (!medication.isActive()) {
            return getString(R.string.next_dose_paused);
        }
        if (pendingSnooze != null
                && pendingSnooze.getScheduleRevision() == medication.getScheduleRevision()) {
            return getString(
                    R.string.next_dose_snoozed,
                    DoseFormatter.formatDateTime(pendingSnooze.getReminderScheduledFor())
            );
        }
        try {
            Long next = NextDoseCalculator.nextOccurrence(
                    medication, System.currentTimeMillis(), TimeZone.getDefault()
            );
            if (next == null) {
                return getString(R.string.next_dose_finished);
            }
            return getString(R.string.next_dose, DoseFormatter.formatDateTime(next));
        } catch (ArithmeticException | IllegalArgumentException exception) {
            return getString(R.string.next_dose_unavailable);
        }
    }

    private void toggleActive(Medication medication) {
        boolean active = !medication.isActive();
        long revision = medication.getScheduleRevision() + 1L;
        ReminderExecution.execute(() -> {
            synchronized (ReminderExecution.LOCK) {
                cancelMedicationAlarmsAndNotifications(medication.getId());
                repository.setActiveAndInvalidate(medication.getId(), active, revision);
                if (active) {
                    Medication updated = medication.withActive(true).withScheduleRevision(revision);
                    scheduleNext(updated);
                }
            }
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    reloadMedications();
                }
            });
        });
    }

    private void confirmDelete(Medication medication) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_medication_title)
                .setMessage(getString(R.string.delete_medication_message, medication.getName()))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) ->
                        ReminderExecution.execute(() -> {
                            synchronized (ReminderExecution.LOCK) {
                                cancelMedicationAlarmsAndNotifications(medication.getId());
                                repository.delete(medication.getId());
                            }
                            runOnUiThread(() -> {
                                if (!isFinishing() && !isDestroyed()) {
                                    Toast.makeText(
                                            this, R.string.medication_deleted, Toast.LENGTH_SHORT
                                    ).show();
                                    reloadMedications();
                                }
                            });
                        }))
                .show();
    }

    private void updatePermissionWarnings() {
        statusContainer.removeAllViews();
        boolean appAllowed = areAppNotificationsAllowed();
        if (!appAllowed) {
            addPermissionWarning(
                    R.string.notification_permission_warning,
                    R.string.open_notification_settings,
                    this::openNotificationSettings
            );
        } else if (!notifier.isChannelEnabled()) {
            addPermissionWarning(
                    R.string.notification_channel_warning,
                    R.string.open_channel_settings,
                    this::openChannelSettings
            );
        }
        if (!alarmScheduler.canScheduleExactAlarms()) {
            addPermissionWarning(
                    R.string.exact_alarm_warning,
                    R.string.request_exact_alarm,
                    this::openExactAlarmSettings
            );
        }
    }

    private void addPermissionWarning(int messageRes, int actionRes, Runnable action) {
        TextView warning = createText(R.style.TextAppearance_Lirou_Body, getString(messageRes));
        warning.setTextColor(getColor(R.color.color_error));
        LinearLayout.LayoutParams warningParams = matchWrapParams();
        warningParams.topMargin = dimension(R.dimen.space_m);
        statusContainer.addView(warning, warningParams);
        Button button = createButton(R.style.Widget_Lirou_Button, actionRes);
        button.setOnClickListener(view -> action.run());
        LinearLayout.LayoutParams buttonParams = matchWrapParams();
        buttonParams.topMargin = dimension(R.dimen.space_xs);
        statusContainer.addView(button, buttonParams);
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

    private void openChannelSettings() {
        Intent intent = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);
        intent.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        intent.putExtra(Settings.EXTRA_CHANNEL_ID, notifier.getChannelId());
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
        }
    }

    private TextView createText(int appearanceRes, CharSequence text) {
        TextView view = new TextView(this);
        view.setTextAppearance(appearanceRes);
        view.setText(text);
        return view;
    }

    private Button createButton(int styleRes, int textRes) {
        Button button = new Button(this, null, 0, styleRes);
        button.setText(textRes);
        return button;
    }

    private LinearLayout.LayoutParams actionParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        params.setMargins(dimension(R.dimen.space_xs), 0, dimension(R.dimen.space_xs), 0);
        return params;
    }

    private LinearLayout.LayoutParams matchWrapParams() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private int dimension(int dimenRes) {
        return getResources().getDimensionPixelSize(dimenRes);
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
}
