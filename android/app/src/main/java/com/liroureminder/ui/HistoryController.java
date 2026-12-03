package com.liroureminder.ui;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liroureminder.R;
import com.liroureminder.data.MedicationRepository;
import com.liroureminder.data.ModulesRepository;
import com.liroureminder.model.Medication;
import com.liroureminder.model.MedicationDaySummary;
import com.liroureminder.model.RoutineActivity;
import com.liroureminder.model.RoutineHistoryGroup;
import com.liroureminder.model.RoutineLogEntry;
import com.liroureminder.reminders.ModuleSettings;
import com.liroureminder.reminders.ReminderExecution;
import com.liroureminder.reminders.RoutineScheduleCalculator;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

public final class HistoryController {
    private static final int WEEKS = 26;
    private static final String PREFERENCES_NAME = "lirou_module_settings";
    private static final String KEY_HEATMAP_ZOOM = "history_heatmap_zoom";
    private static final float ZOOM_EPSILON = 0.002f;
    private static final Locale PT_BR = new Locale("pt", "BR");
    private static final String[] MONTH_ABBR = {
            "jan", "fev", "mar", "abr", "mai", "jun",
            "jul", "ago", "set", "out", "nov", "dez"
    };

    private enum Filter {
        ALL,
        MEDICATION,
        ROUTINE
    }

    private final Activity activity;
    private final MedicationRepository medicationRepository;
    private final ModulesRepository modulesRepository;
    private final ModuleSettings moduleSettings;
    private final SharedPreferences preferences;

    private final LinearLayout filterRow;
    private final LinearLayout legendContainer;
    private final View zoomRow;
    private final TextView zoomOutButton;
    private final TextView zoomResetButton;
    private final TextView zoomInButton;
    private final LinearLayout list;
    private final TextView empty;
    private final List<HeatmapCardBinding> activeHeatmaps = new ArrayList<>();

    private Filter selectedFilter = Filter.ALL;
    private float currentZoom;
    private boolean isSyncingZoom;

    public HistoryController(
            Activity activity,
            MedicationRepository medicationRepository,
            ModulesRepository modulesRepository,
            ModuleSettings moduleSettings
    ) {
        this.activity = activity;
        this.medicationRepository = medicationRepository;
        this.modulesRepository = modulesRepository;
        this.moduleSettings = moduleSettings;

        Context appContext = activity.getApplicationContext();
        Context prefContext = appContext != null ? appContext : activity;
        this.preferences = prefContext.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE);
        this.currentZoom = HeatmapView.clampZoom(
                preferences.getFloat(KEY_HEATMAP_ZOOM, HeatmapView.DEFAULT_ZOOM)
        );

        filterRow = activity.findViewById(R.id.history_filter_row);
        legendContainer = activity.findViewById(R.id.history_legend_container);
        zoomRow = activity.findViewById(R.id.history_zoom_row);
        zoomOutButton = activity.findViewById(R.id.history_zoom_out);
        zoomResetButton = activity.findViewById(R.id.history_zoom_reset);
        zoomInButton = activity.findViewById(R.id.history_zoom_in);
        list = activity.findViewById(R.id.history_list);
        empty = activity.findViewById(R.id.history_empty);

        setupZoomControls();
        buildLegend();
        ModuleUi.applyPageBottomInsets(
                activity.findViewById(R.id.history_root),
                activity.findViewById(R.id.history_scroll_content),
                96
        );
    }

    public void refresh() {
        final boolean medEnabled = moduleSettings.isMedicationEnabled();
        final boolean routineEnabled = moduleSettings.isRoutineEnabled();
        if (selectedFilter == Filter.MEDICATION && !medEnabled) {
            selectedFilter = Filter.ALL;
        } else if (selectedFilter == Filter.ROUTINE && !routineEnabled) {
            selectedFilter = Filter.ALL;
        }
        final Filter filterSnapshot = selectedFilter;

        ReminderExecution.execute(() -> {
            long now = System.currentTimeMillis();
            TimeZone zone = TimeZone.getDefault();
            CalendarWindow window = buildCalendarWindow(now, zone);

            MedicationCardModel medCard = null;
            List<RoutineCardModel> routineCards = new ArrayList<>();

            synchronized (ReminderExecution.LOCK) {
                if (medEnabled && (filterSnapshot == Filter.ALL || filterSnapshot == Filter.MEDICATION)) {
                    medCard = buildMedicationCard(window, zone);
                }
                if (routineEnabled && (filterSnapshot == Filter.ALL || filterSnapshot == Filter.ROUTINE)) {
                    for (RoutineHistoryGroup group : modulesRepository.findRoutineHistoryGroups()) {
                        routineCards.add(buildRoutineCard(group, window, now));
                    }
                }
            }

            MedicationCardModel finalMedCard = medCard;
            activity.runOnUiThread(() -> {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    renderFilterChips(medEnabled, routineEnabled);
                    renderCards(window, finalMedCard, routineCards);
                }
            });
        });
    }

    private void buildLegend() {
        legendContainer.removeAllViews();
        int[][] items = {
                {R.color.heatmap_not_scheduled, R.string.history_legend_not_scheduled},
                {R.color.heatmap_no_record, R.string.history_legend_no_record},
                {R.color.heatmap_skipped, R.string.history_legend_skipped},
                {R.color.heatmap_started, R.string.history_legend_started},
                {R.color.heatmap_rescue, R.string.history_legend_rescue},
                {R.color.heatmap_completed, R.string.history_legend_completed}
        };

        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 3; col++) {
                int idx = rowIdx * 3 + col;
                LinearLayout cell = new LinearLayout(activity);
                cell.setOrientation(LinearLayout.HORIZONTAL);
                cell.setGravity(Gravity.CENTER_VERTICAL);

                View swatch = new View(activity);
                GradientDrawable bg = new GradientDrawable();
                bg.setColor(activity.getColor(items[idx][0]));
                bg.setCornerRadius(ModuleUi.dp(activity, 3));
                swatch.setBackground(bg);
                int swatchSize = ModuleUi.dp(activity, 12);
                cell.addView(swatch, new LinearLayout.LayoutParams(swatchSize, swatchSize));

                TextView label = new TextView(activity);
                label.setText(items[idx][1]);
                label.setTextColor(activity.getColor(R.color.color_text_secondary));
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                label.setSingleLine(true);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                );
                lp.setMarginStart(ModuleUi.dp(activity, 5));
                cell.addView(label, lp);

                LinearLayout.LayoutParams cellParams = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
                );
                if (col > 0) {
                    cellParams.setMarginStart(ModuleUi.dp(activity, 6));
                }
                row.addView(cell, cellParams);
            }
            LinearLayout.LayoutParams rowParams = ModuleUi.matchWrap();
            if (rowIdx > 0) {
                rowParams.topMargin = ModuleUi.dp(activity, 8);
            }
            legendContainer.addView(row, rowParams);
        }
    }

    private void renderFilterChips(boolean medEnabled, boolean routineEnabled) {
        filterRow.removeAllViews();
        if (!medEnabled || !routineEnabled) {
            filterRow.setVisibility(View.GONE);
            return;
        }
        filterRow.setVisibility(View.VISIBLE);
        addFilterChip(Filter.ALL, R.string.history_filter_all, false);
        addFilterChip(Filter.MEDICATION, R.string.history_filter_medication, true);
        addFilterChip(Filter.ROUTINE, R.string.history_filter_routine, true);
    }

    private void addFilterChip(Filter filter, int labelRes, boolean startMargin) {
        TextView chip = ModuleUi.createChip(
                activity, activity.getString(labelRes), selectedFilter == filter
        );
        chip.setOnClickListener(v -> {
            if (selectedFilter != filter) {
                selectedFilter = filter;
                refresh();
            }
        });
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ModuleUi.dp(activity, 44)
        );
        if (startMargin) {
            params.setMarginStart(ModuleUi.dp(activity, 8));
        }
        filterRow.addView(chip, params);
    }

    private MedicationCardModel buildMedicationCard(CalendarWindow window, TimeZone zone) {
        List<Medication> medications = medicationRepository.findAll();
        Map<String, MedicationDaySummary> adherence = medicationRepository.findAdherenceByDateRange(
                window.startMillis, window.endExclusiveMillis, zone
        );
        if (medications.isEmpty() && adherence.isEmpty()) {
            return null;
        }

        long earliestTrackingDay = Long.MAX_VALUE;
        boolean hasActiveMedication = false;
        for (Medication med : medications) {
            if (med.isActive()) {
                hasActiveMedication = true;
            }
            if (med.getFirstDoseAt() > 0L) {
                earliestTrackingDay = Math.min(
                        earliestTrackingDay, startOfDayMillis(med.getFirstDoseAt(), zone)
                );
            }
        }
        for (int i = 0; i < window.dates.size(); i++) {
            if (adherence.containsKey(window.dates.get(i))) {
                earliestTrackingDay = Math.min(earliestTrackingDay, window.dayStarts.get(i));
                break;
            }
        }

        List<HeatmapView.Status> statuses = new ArrayList<>(window.dates.size());
        int daysWithRecords = 0;
        int totalTaken = 0;
        int showedUpDays = 0;

        for (int i = 0; i < window.dates.size(); i++) {
            String date = window.dates.get(i);
            long dayStart = window.dayStarts.get(i);
            MedicationDaySummary summary = adherence.get(date);
            if (summary != null && summary.hasTaken()) {
                statuses.add(HeatmapView.Status.COMPLETED);
                daysWithRecords++;
                totalTaken += summary.getTakenCount();
                showedUpDays++;
            } else if (summary != null && summary.hasAnyRecord()) {
                statuses.add(HeatmapView.Status.STARTED);
                daysWithRecords++;
                showedUpDays++;
            } else if (!hasActiveMedication || dayStart < earliestTrackingDay) {
                statuses.add(HeatmapView.Status.NOT_SCHEDULED);
            } else {
                statuses.add(HeatmapView.Status.NO_RECORD);
            }
        }
        return new MedicationCardModel(
                statuses, adherence, daysWithRecords, totalTaken, showedUpDays
        );
    }

    private RoutineCardModel buildRoutineCard(
            RoutineHistoryGroup group, CalendarWindow window, long nowMillis
    ) {
        Map<String, RoutineLogEntry.Action> bestActionByDate = new HashMap<>();
        for (RoutineLogEntry log : group.getLogs()) {
            String date = log.getOccurrenceDate();
            RoutineLogEntry.Action existing = bestActionByDate.get(date);
            if (actionPriority(log.getAction()) > actionPriority(existing)) {
                bestActionByDate.put(date, log.getAction());
            }
        }

        TimeZone zone = TimeZone.getDefault();
        long earliestActiveDay = group.getEarliestCreatedAt() > 0L
                ? startOfDayMillis(group.getEarliestCreatedAt(), zone)
                : window.todayStartMillis;
        for (int i = 0; i < window.dates.size(); i++) {
            if (bestActionByDate.containsKey(window.dates.get(i))) {
                earliestActiveDay = Math.min(earliestActiveDay, window.dayStarts.get(i));
                break;
            }
        }

        Calendar nowCal = Calendar.getInstance(zone);
        nowCal.setTimeInMillis(nowMillis);
        int nowMinutesOfDay = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE);
        int todayWeekday = window.endDayOfWeekIso;
        int earliestTodayStartMinutes = Integer.MAX_VALUE;
        for (RoutineActivity act : group.getActivities()) {
            if (act.isActive() && !act.isArchived() && act.getWeekday() == todayWeekday) {
                earliestTodayStartMinutes = Math.min(earliestTodayStartMinutes, act.getStartMinutes());
            }
        }

        Set<Integer> scheduledWeekdays = group.getScheduledWeekdays();
        List<HeatmapView.Status> statuses = new ArrayList<>(window.dates.size());
        int showedUpDays = 0;

        for (int i = 0; i < window.dates.size(); i++) {
            String date = window.dates.get(i);
            long dayStart = window.dayStarts.get(i);
            int dayIsoWeekday = window.isoWeekdays.get(i);
            RoutineLogEntry.Action action = bestActionByDate.get(date);

            if (action == RoutineLogEntry.Action.COMPLETED) {
                statuses.add(HeatmapView.Status.COMPLETED);
                showedUpDays++;
            } else if (action == RoutineLogEntry.Action.RESCUE_COMPLETED) {
                statuses.add(HeatmapView.Status.RESCUE_COMPLETED);
                showedUpDays++;
            } else if (action == RoutineLogEntry.Action.STARTED) {
                statuses.add(HeatmapView.Status.STARTED);
                showedUpDays++;
            } else if (action == RoutineLogEntry.Action.SKIPPED
                    || action == RoutineLogEntry.Action.PAUSED_BY_USER) {
                statuses.add(HeatmapView.Status.SKIPPED);
            } else if (!scheduledWeekdays.contains(dayIsoWeekday)) {
                statuses.add(HeatmapView.Status.NOT_SCHEDULED);
            } else if (dayStart < earliestActiveDay) {
                statuses.add(HeatmapView.Status.NOT_SCHEDULED);
            } else if (dayStart == window.todayStartMillis
                    && earliestTodayStartMinutes != Integer.MAX_VALUE
                    && nowMinutesOfDay < earliestTodayStartMinutes) {
                statuses.add(HeatmapView.Status.NOT_SCHEDULED);
            } else if (!group.hasActiveActivity()) {
                statuses.add(HeatmapView.Status.NOT_SCHEDULED);
            } else {
                statuses.add(HeatmapView.Status.NO_RECORD);
            }
        }

        return new RoutineCardModel(group.getDisplayTitle(), statuses, showedUpDays);
    }

    private void renderCards(
            CalendarWindow window,
            MedicationCardModel medCard,
            List<RoutineCardModel> routineCards
    ) {
        list.removeAllViews();
        activeHeatmaps.clear();
        boolean isEmpty = medCard == null && routineCards.isEmpty();
        empty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        if (zoomRow != null) {
            zoomRow.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        }
        updateZoomControls();
        if (isEmpty) {
            return;
        }

        if (medCard != null) {
            list.addView(createMedicationHeatmapCard(window, medCard), cardLayoutParams());
        }
        for (RoutineCardModel model : routineCards) {
            list.addView(createRoutineHeatmapCard(window, model), cardLayoutParams());
        }
    }

    private void setupZoomControls() {
        if (zoomOutButton != null) {
            zoomOutButton.setOnClickListener(
                    v -> applyZoomFromButton(HeatmapView.stepZoom(currentZoom, -1))
            );
        }
        if (zoomResetButton != null) {
            zoomResetButton.setOnClickListener(
                    v -> applyZoomFromButton(HeatmapView.DEFAULT_ZOOM)
            );
        }
        if (zoomInButton != null) {
            zoomInButton.setOnClickListener(
                    v -> applyZoomFromButton(HeatmapView.stepZoom(currentZoom, 1))
            );
        }
        updateZoomControls();
    }

    private void updateZoomControls() {
        int percent = HeatmapView.zoomPercent(currentZoom);
        if (zoomResetButton != null) {
            zoomResetButton.setText(activity.getString(R.string.history_zoom_percent, percent));
            zoomResetButton.setContentDescription(
                    activity.getString(R.string.history_zoom_reset_desc, percent)
            );
        }
        boolean canZoomOut = currentZoom > HeatmapView.MIN_ZOOM + 0.005f;
        boolean canZoomIn = currentZoom < HeatmapView.MAX_ZOOM - 0.005f;
        if (zoomOutButton != null) {
            zoomOutButton.setEnabled(canZoomOut);
            zoomOutButton.setAlpha(canZoomOut ? 1f : 0.4f);
        }
        if (zoomInButton != null) {
            zoomInButton.setEnabled(canZoomIn);
            zoomInButton.setAlpha(canZoomIn ? 1f : 0.4f);
        }
    }

    private void applyZoomFromButton(float targetZoom) {
        float clamped = HeatmapView.clampZoom(targetZoom);
        float oldZoom = currentZoom;
        if (Math.abs(clamped - oldZoom) < ZOOM_EPSILON) {
            return;
        }
        currentZoom = clamped;
        persistZoom(currentZoom);
        updateZoomControls();
        syncAllHeatmaps(null, oldZoom, currentZoom, 0f, false);
        if (zoomResetButton != null) {
            zoomResetButton.announceForAccessibility(activity.getString(
                    R.string.history_zoom_announced, HeatmapView.zoomPercent(currentZoom)
            ));
        }
    }

    private void syncAllHeatmaps(
            HeatmapView source, float oldZoom, float newZoom, float focusX, boolean fromPinch
    ) {
        if (isSyncingZoom) {
            return;
        }
        isSyncingZoom = true;
        try {
            for (HeatmapCardBinding binding : activeHeatmaps) {
                int viewportWidth = binding.scrollView.getWidth();
                int currentWidth = binding.heatmap.getWidth();
                int scrollX = binding.scrollView.getScrollX();
                boolean atRightEdge = currentWidth <= viewportWidth
                        || (scrollX + viewportWidth >= currentWidth - 8);

                if (binding.heatmap != source) {
                    binding.heatmap.setZoomFactor(newZoom);
                }

                int newWidth = binding.heatmap.getDesiredGridWidth();
                if (viewportWidth > 0 && newWidth != currentWidth) {
                    if (binding.heatmap == source && fromPinch) {
                        int baseScrollX = binding.pendingScrollX >= 0
                                ? binding.pendingScrollX
                                : scrollX;
                        binding.pendingScrollX = HeatmapView.computeZoomedScrollX(
                                baseScrollX, focusX, oldZoom, newZoom, newWidth, viewportWidth
                        );
                    } else if (atRightEdge) {
                        binding.pendingScrollX = Math.max(0, newWidth - viewportWidth);
                    } else {
                        float centerFocalX = scrollX + viewportWidth / 2f;
                        binding.pendingScrollX = HeatmapView.computeZoomedScrollX(
                                scrollX, centerFocalX, oldZoom, newZoom, newWidth, viewportWidth
                        );
                    }
                } else {
                    binding.pendingScrollX = -1;
                }

                binding.axisView.requestLayout();
                binding.axisView.invalidate();
            }
        } finally {
            isSyncingZoom = false;
        }
    }

    private void persistZoom(float zoom) {
        preferences.edit().putFloat(KEY_HEATMAP_ZOOM, HeatmapView.clampZoom(zoom)).apply();
    }

    private LinearLayout createMedicationHeatmapCard(
            CalendarWindow window, MedicationCardModel model
    ) {
        String title = activity.getString(R.string.history_medication_card_title);
        String summary = activity.getString(
                R.string.history_medication_card_summary,
                model.daysWithRecords, model.totalTaken
        ) + " · " + activity.getString(R.string.history_days_showed_up, model.showedUpDays);
        String a11yTitle = activity.getString(R.string.history_heatmap_a11y_medication);

        return createHeatmapCard(
                title,
                summary,
                a11yTitle,
                window,
                model.statuses,
                (dayIndex, status) -> {
                    String dateKey = window.dates.get(dayIndex);
                    String prettyDate = window.displayDates.get(dayIndex);
                    MedicationDaySummary daySummary = model.adherence.get(dateKey);
                    String detail;
                    if (daySummary != null && daySummary.hasTaken()) {
                        int count = daySummary.getTakenCount();
                        detail = count == 1 ? "1 dose tomada" : count + " doses tomadas";
                    } else if (daySummary != null && daySummary.hasAnyRecord()) {
                        detail = activity.getString(R.string.history_action_snoozed);
                    } else {
                        detail = statusLabel(status);
                    }
                    return activity.getString(R.string.history_day_tap_summary, prettyDate, detail);
                }
        );
    }

    private LinearLayout createRoutineHeatmapCard(
            CalendarWindow window, RoutineCardModel model
    ) {
        String summary = activity.getString(R.string.history_days_showed_up, model.showedUpDays);
        String a11yTitle = activity.getString(R.string.history_heatmap_a11y_routine, model.title);

        return createHeatmapCard(
                model.title,
                summary,
                a11yTitle,
                window,
                model.statuses,
                (dayIndex, status) -> activity.getString(
                        R.string.history_day_tap_summary,
                        window.displayDates.get(dayIndex),
                        statusLabel(status)
                )
        );
    }

    private interface DayDetailFormatter {
        String format(int dayIndex, HeatmapView.Status status);
    }

    private LinearLayout createHeatmapCard(
            String title,
            String summary,
            String a11yTitle,
            CalendarWindow window,
            List<HeatmapView.Status> statuses,
            DayDetailFormatter detailFormatter
    ) {
        LinearLayout card = ModuleUi.card(activity);
        card.addView(ModuleUi.text(activity, R.style.TextAppearance_Lirou_CardTitle, title));

        TextView summaryView = ModuleUi.text(
                activity, R.style.TextAppearance_Lirou_Secondary, summary
        );
        LinearLayout.LayoutParams sp = ModuleUi.matchWrap();
        sp.topMargin = ModuleUi.dp(activity, 2);
        card.addView(summaryView, sp);

        // Inline tap detail pill (shown when user taps any day cell)
        TextView detailPill = new TextView(activity);
        detailPill.setTextColor(activity.getColor(R.color.color_pill_text));
        detailPill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        detailPill.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        detailPill.setBackgroundResource(R.drawable.bg_pill_subtle);
        detailPill.setPadding(
                ModuleUi.dp(activity, 12), ModuleUi.dp(activity, 6),
                ModuleUi.dp(activity, 12), ModuleUi.dp(activity, 6)
        );
        detailPill.setVisibility(View.GONE);
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        detailParams.topMargin = ModuleUi.dp(activity, 8);
        card.addView(detailPill, detailParams);

        // Heatmap grid row: sticky weekday axis (S T Q Q S S D) + horizontally scrollable 26-week grid
        HeatmapView heatmap = new HeatmapView(activity);
        heatmap.setStatusColors(
                activity.getColor(R.color.heatmap_not_scheduled),
                activity.getColor(R.color.heatmap_no_record),
                activity.getColor(R.color.heatmap_skipped),
                activity.getColor(R.color.heatmap_started),
                activity.getColor(R.color.heatmap_rescue),
                activity.getColor(R.color.heatmap_completed)
        );
        heatmap.setCellBorderColor(android.graphics.Color.TRANSPARENT);
        heatmap.setSelectedBorderColor(activity.getColor(R.color.color_text_primary));
        heatmap.setLabelTextColor(activity.getColor(R.color.color_text_secondary));
        heatmap.setAccessibilityTitle(a11yTitle);
        heatmap.setData(
                statuses, WEEKS, window.endDayOfWeekIso, window.monthLabels, window.dayOfMonthNumbers
        );
        heatmap.setZoomFactor(currentZoom);
        heatmap.setOnDayClickListener((dayIndex, status) -> {
            String message = detailFormatter.format(dayIndex, status);
            detailPill.setText(message);
            detailPill.setVisibility(View.VISIBLE);
            detailPill.announceForAccessibility(message);
        });

        LinearLayout gridRow = new LinearLayout(activity);
        gridRow.setOrientation(LinearLayout.HORIZONTAL);
        gridRow.setGravity(Gravity.TOP);

        View axisView = heatmap.createWeekdayAxisView();
        LinearLayout.LayoutParams axisParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
        axisParams.setMarginEnd(ModuleUi.dp(activity, 4));
        gridRow.addView(axisView, axisParams);

        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.addView(heatmap, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        HeatmapCardBinding binding = new HeatmapCardBinding(heatmap, axisView, scroll);
        activeHeatmaps.add(binding);

        heatmap.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (binding.pendingScrollX >= 0) {
                int targetX = binding.pendingScrollX;
                binding.pendingScrollX = -1;
                int maxScroll = Math.max(0, (r - l) - scroll.getWidth());
                scroll.scrollTo(Math.max(0, Math.min(maxScroll, targetX)), 0);
            }
        });
        heatmap.setOnZoomChangeListener(new HeatmapView.OnZoomChangeListener() {
            @Override
            public void onZoomChanged(
                    HeatmapView view, float oldZoom, float newZoom, float focusX, boolean fromPinch
            ) {
                if (isSyncingZoom || !fromPinch) {
                    return;
                }
                currentZoom = newZoom;
                updateZoomControls();
                syncAllHeatmaps(view, oldZoom, newZoom, focusX, true);
            }

            @Override
            public void onZoomGestureEnd(HeatmapView view, float finalZoom) {
                currentZoom = HeatmapView.clampZoom(finalZoom);
                persistZoom(currentZoom);
                updateZoomControls();
            }
        });

        scroll.post(() -> {
            if (binding.pendingScrollX < 0) {
                scroll.fullScroll(View.FOCUS_RIGHT);
            }
        });

        gridRow.addView(scroll, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ));

        LinearLayout.LayoutParams gridParams = ModuleUi.matchWrap();
        gridParams.topMargin = ModuleUi.dp(activity, 12);
        card.addView(gridRow, gridParams);
        return card;
    }

    private LinearLayout.LayoutParams cardLayoutParams() {
        LinearLayout.LayoutParams params = ModuleUi.matchWrap();
        params.topMargin = ModuleUi.dp(activity, 14);
        return params;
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

    private static int actionPriority(RoutineLogEntry.Action action) {
        if (action == null) {
            return 0;
        }
        switch (action) {
            case COMPLETED:
                return 5;
            case RESCUE_COMPLETED:
                return 4;
            case STARTED:
                return 3;
            case SKIPPED:
            case PAUSED_BY_USER:
                return 2;
            case SNOOZED:
            default:
                return 1;
        }
    }

    private static CalendarWindow buildCalendarWindow(long nowMillis, TimeZone zone) {
        Calendar today = Calendar.getInstance(zone);
        today.setTimeInMillis(nowMillis);
        zeroTimeOfDay(today);
        long todayStartMillis = today.getTimeInMillis();
        int endDayOfWeekIso = isoWeekday(today);

        Calendar tomorrow = (Calendar) today.clone();
        tomorrow.add(Calendar.DAY_OF_YEAR, 1);
        long endExclusiveMillis = tomorrow.getTimeInMillis();

        int totalDays = (WEEKS - 1) * 7 + endDayOfWeekIso;
        Calendar cursor = (Calendar) today.clone();
        cursor.add(Calendar.DAY_OF_YEAR, -(totalDays - 1));
        long startMillis = cursor.getTimeInMillis();

        List<String> dates = new ArrayList<>(totalDays);
        List<String> displayDates = new ArrayList<>(totalDays);
        List<Long> dayStarts = new ArrayList<>(totalDays);
        List<Integer> isoWeekdays = new ArrayList<>(totalDays);
        List<Integer> dayOfMonthNumbers = new ArrayList<>(totalDays);
        List<String> monthLabels = new ArrayList<>(WEEKS);
        for (int w = 0; w < WEEKS; w++) {
            monthLabels.add("");
        }

        SimpleDateFormat shortDisplay = new SimpleDateFormat("dd MMM", PT_BR);
        shortDisplay.setTimeZone(zone);

        int lastMonth = -1;
        int lastLabeledWeek = -10;
        for (int i = 0; i < totalDays; i++) {
            long dayMillis = cursor.getTimeInMillis();
            dates.add(RoutineScheduleCalculator.occurrenceDate(dayMillis, zone));
            displayDates.add(shortDisplay.format(new Date(dayMillis)));
            dayStarts.add(dayMillis);
            isoWeekdays.add(isoWeekday(cursor));
            dayOfMonthNumbers.add(cursor.get(Calendar.DAY_OF_MONTH));

            int weekCol = i / 7;
            int month = cursor.get(Calendar.MONTH);
            if (month != lastMonth) {
                if (weekCol - lastLabeledWeek >= 3 && monthLabels.get(weekCol).isEmpty()) {
                    monthLabels.set(weekCol, MONTH_ABBR[month]);
                    lastLabeledWeek = weekCol;
                }
                lastMonth = month;
            }
            cursor.add(Calendar.DAY_OF_YEAR, 1);
        }

        return new CalendarWindow(
                startMillis, endExclusiveMillis, todayStartMillis, endDayOfWeekIso,
                dates, displayDates, dayStarts, isoWeekdays, dayOfMonthNumbers, monthLabels
        );
    }

    private static void zeroTimeOfDay(Calendar cal) {
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
    }

    private static long startOfDayMillis(long timestamp, TimeZone zone) {
        Calendar cal = Calendar.getInstance(zone);
        cal.setTimeInMillis(timestamp);
        zeroTimeOfDay(cal);
        return cal.getTimeInMillis();
    }

    private static int isoWeekday(Calendar calendar) {
        return calendar.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                ? 7 : calendar.get(Calendar.DAY_OF_WEEK) - 1;
    }

    private static final class HeatmapCardBinding {
        final HeatmapView heatmap;
        final View axisView;
        final HorizontalScrollView scrollView;
        int pendingScrollX = -1;

        HeatmapCardBinding(HeatmapView heatmap, View axisView, HorizontalScrollView scrollView) {
            this.heatmap = heatmap;
            this.axisView = axisView;
            this.scrollView = scrollView;
        }
    }

    private static final class CalendarWindow {
        final long startMillis;
        final long endExclusiveMillis;
        final long todayStartMillis;
        final int endDayOfWeekIso;
        final List<String> dates;
        final List<String> displayDates;
        final List<Long> dayStarts;
        final List<Integer> isoWeekdays;
        final List<Integer> dayOfMonthNumbers;
        final List<String> monthLabels;

        CalendarWindow(
                long startMillis,
                long endExclusiveMillis,
                long todayStartMillis,
                int endDayOfWeekIso,
                List<String> dates,
                List<String> displayDates,
                List<Long> dayStarts,
                List<Integer> isoWeekdays,
                List<Integer> dayOfMonthNumbers,
                List<String> monthLabels
        ) {
            this.startMillis = startMillis;
            this.endExclusiveMillis = endExclusiveMillis;
            this.todayStartMillis = todayStartMillis;
            this.endDayOfWeekIso = endDayOfWeekIso;
            this.dates = dates;
            this.displayDates = displayDates;
            this.dayStarts = dayStarts;
            this.isoWeekdays = isoWeekdays;
            this.dayOfMonthNumbers = dayOfMonthNumbers;
            this.monthLabels = monthLabels;
        }
    }

    private static final class MedicationCardModel {
        final List<HeatmapView.Status> statuses;
        final Map<String, MedicationDaySummary> adherence;
        final int daysWithRecords;
        final int totalTaken;
        final int showedUpDays;

        MedicationCardModel(
                List<HeatmapView.Status> statuses,
                Map<String, MedicationDaySummary> adherence,
                int daysWithRecords,
                int totalTaken,
                int showedUpDays
        ) {
            this.statuses = statuses;
            this.adherence = adherence;
            this.daysWithRecords = daysWithRecords;
            this.totalTaken = totalTaken;
            this.showedUpDays = showedUpDays;
        }
    }

    private static final class RoutineCardModel {
        final String title;
        final List<HeatmapView.Status> statuses;
        final int showedUpDays;

        RoutineCardModel(String title, List<HeatmapView.Status> statuses, int showedUpDays) {
            this.title = title;
            this.statuses = statuses;
            this.showedUpDays = showedUpDays;
        }
    }
}
