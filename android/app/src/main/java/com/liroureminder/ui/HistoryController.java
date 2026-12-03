package com.liroureminder.ui;

import android.app.Activity;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liroureminder.R;
import com.liroureminder.data.ModulesRepository;
import com.liroureminder.model.RoutineActivity;
import com.liroureminder.model.RoutineLogEntry;
import com.liroureminder.reminders.ReminderExecution;
import com.liroureminder.reminders.RoutineScheduleCalculator;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;

public final class HistoryController {
    private static final int WEEKS = 12;
    private static final int DAYS = WEEKS * 7;

    private final Activity activity;
    private final ModulesRepository repository;
    private final LinearLayout list;
    private final TextView empty;

    public HistoryController(Activity activity, ModulesRepository repository) {
        this.activity = activity;
        this.repository = repository;
        list = activity.findViewById(R.id.history_list);
        empty = activity.findViewById(R.id.history_empty);
        ModuleUi.applyInsets(
                activity.findViewById(R.id.history_scroll_content),
                activity.findViewById(R.id.history_scroll_content)
        );
    }

    public void refresh() {
        ReminderExecution.execute(() -> {
            List<ActivityHistory> histories = new ArrayList<>();
            synchronized (ReminderExecution.LOCK) {
                for (RoutineActivity activity : repository.findRoutineActivities()) {
                    histories.add(build(activity));
                }
            }
            activity.runOnUiThread(() -> render(histories));
        });
    }

    private ActivityHistory build(RoutineActivity activity) {
        List<RoutineLogEntry> logs = repository.findRoutineHistory(activity.getId());
        Set<String> started = new HashSet<>();
        Set<String> completed = new HashSet<>();
        int startedCount = 0;
        for (RoutineLogEntry log : logs) {
            if (log.getAction() == RoutineLogEntry.Action.STARTED) {
                started.add(log.getOccurrenceDate());
                startedCount++;
            } else if (log.getAction() == RoutineLogEntry.Action.COMPLETED) {
                completed.add(log.getOccurrenceDate());
            }
        }

        List<HeatmapView.Status> statuses = new ArrayList<>();
        Calendar cursor = Calendar.getInstance(TimeZone.getDefault());
        cursor.add(Calendar.DAY_OF_YEAR, -(DAYS - 1));
        for (int i = 0; i < DAYS; i++) {
            String date = RoutineScheduleCalculator.occurrenceDate(
                    cursor.getTimeInMillis(), TimeZone.getDefault()
            );
            boolean scheduled = weekday(cursor) == activity.getWeekday();
            if (!scheduled) {
                statuses.add(HeatmapView.Status.NOT_SCHEDULED);
            } else if (completed.contains(date)) {
                statuses.add(HeatmapView.Status.COMPLETED);
            } else if (started.contains(date)) {
                statuses.add(HeatmapView.Status.STARTED);
            } else if (activity.isActive()) {
                statuses.add(HeatmapView.Status.NO_RECORD);
            } else {
                statuses.add(HeatmapView.Status.NOT_SCHEDULED);
            }
            cursor.add(Calendar.DAY_OF_YEAR, 1);
        }

        int current = 0;
        int best = 0;
        int streak = 0;
        for (HeatmapView.Status status : statuses) {
            if (status == HeatmapView.Status.NOT_SCHEDULED) continue;
            if (status == HeatmapView.Status.COMPLETED) {
                streak++;
                best = Math.max(best, streak);
            } else {
                streak = 0;
            }
        }
        current = streak;
        return new ActivityHistory(activity, statuses, completed.size(), startedCount, current, best);
    }

    private void render(List<ActivityHistory> histories) {
        empty.setVisibility(histories.isEmpty() ? android.view.View.VISIBLE : android.view.View.GONE);
        list.removeAllViews();
        for (ActivityHistory history : histories) {
            LinearLayout card = ModuleUi.card(activity);
            card.addView(ModuleUi.text(
                    activity, R.style.TextAppearance_Lirou_CardTitle,
                    history.activity.getTitle()
            ));
            card.addView(ModuleUi.text(
                    activity, R.style.TextAppearance_Lirou_Secondary,
                    activity.getString(
                            R.string.module_history_activity_summary,
                            history.completedCount, history.currentStreak, history.bestStreak
                    ) + " · " + activity.getString(R.string.module_history_started_count, history.startedCount)
            ), ModuleUi.matchWrap());

            HeatmapView heatmap = new HeatmapView(activity);
            heatmap.setStatusColors(
                    activity.getColor(R.color.color_surface),
                    activity.getColor(R.color.periwinkle),
                    activity.getColor(R.color.cornflower),
                    activity.getColor(R.color.indigo)
            );
            heatmap.setCellBorderColor(activity.getColor(R.color.color_text_secondary));
            heatmap.setData(history.statuses, WEEKS);
            heatmap.setContentDescription(
                    "Histórico de " + history.activity.getTitle() + " nas últimas 12 semanas"
            );
            HorizontalScrollView scroll = new HorizontalScrollView(activity);
            scroll.setHorizontalScrollBarEnabled(true);
            scroll.addView(heatmap, new HorizontalScrollView.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            ));
            LinearLayout.LayoutParams params = ModuleUi.matchWrap();
            params.topMargin = ModuleUi.dp(activity, 12);
            card.addView(scroll, params);

            LinearLayout.LayoutParams cardParams = ModuleUi.matchWrap();
            cardParams.topMargin = ModuleUi.dp(activity, 14);
            list.addView(card, cardParams);
        }
    }

    private static int weekday(Calendar calendar) {
        return calendar.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY
                ? 7 : calendar.get(Calendar.DAY_OF_WEEK) - 1;
    }

    private static final class ActivityHistory {
        final RoutineActivity activity;
        final List<HeatmapView.Status> statuses;
        final int completedCount;
        final int startedCount;
        final int currentStreak;
        final int bestStreak;

        ActivityHistory(
                RoutineActivity activity,
                List<HeatmapView.Status> statuses,
                int completedCount,
                int startedCount,
                int currentStreak,
                int bestStreak
        ) {
            this.activity = activity;
            this.statuses = statuses;
            this.completedCount = completedCount;
            this.startedCount = startedCount;
            this.currentStreak = currentStreak;
            this.bestStreak = bestStreak;
        }
    }
}
