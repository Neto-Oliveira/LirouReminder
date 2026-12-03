package com.liroureminder.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liroureminder.R;
import com.liroureminder.data.ModulesRepository;
import com.liroureminder.model.RoutineActivity;
import com.liroureminder.reminders.ModuleAlarmScheduler;
import com.liroureminder.reminders.ModuleNotifier;
import com.liroureminder.reminders.ModuleReminderCoordinator;
import com.liroureminder.reminders.ReconcileReason;
import com.liroureminder.reminders.ReminderExecution;

import java.util.Calendar;
import java.util.List;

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
    private final LinearLayout weekdayContainer;
    private final LinearLayout list;
    private final TextView dayTitle;
    private final TextView empty;
    private int selectedWeekday;

    public RoutineController(Activity activity, ModulesRepository repository) {
        this.activity = activity;
        this.repository = repository;
        scheduler = new ModuleAlarmScheduler(activity);
        notifier = new ModuleNotifier(activity);
        weekdayContainer = activity.findViewById(R.id.weekday_container);
        list = activity.findViewById(R.id.routine_list);
        dayTitle = activity.findViewById(R.id.routine_day_title);
        empty = activity.findViewById(R.id.routine_empty);
        selectedWeekday = calendarWeekday(Calendar.getInstance());
        buildWeekdays();
        activity.findViewById(R.id.btn_add_routine).setOnClickListener(v ->
                new RoutineFormDialog(activity, result -> save(null, result)).show()
        );
        ModuleUi.applyInsets(
                activity.findViewById(R.id.routine_scroll_content),
                activity.findViewById(R.id.routine_scroll_content)
        );
    }

    private void buildWeekdays() {
        weekdayContainer.removeAllViews();
        for (int i = 0; i < WEEKDAYS.length; i++) {
            final int weekday = i + 1;
            Button button = new Button(activity);
            button.setText(WEEKDAYS[i]);
            button.setTextSize(12);
            button.setMinWidth(ModuleUi.dp(activity, 56));
            button.setOnClickListener(v -> {
                selectedWeekday = weekday;
                refresh();
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ModuleUi.dp(activity, 42)
            );
            params.setMarginEnd(ModuleUi.dp(activity, 6));
            weekdayContainer.addView(button, params);
        }
    }

    public void refresh() {
        ReminderExecution.execute(() -> {
            List<RoutineActivity> activities;
            synchronized (ReminderExecution.LOCK) {
                activities = repository.findRoutineActivitiesByWeekday(selectedWeekday);
            }
            runOnUiThread(activities);
        });
    }

    private void runOnUiThread(List<RoutineActivity> activities) {
        activity.runOnUiThread(() -> {
            dayTitle.setText("Rotina de " + FULL_WEEKDAYS[selectedWeekday - 1]);
            empty.setVisibility(activities.isEmpty() ? View.VISIBLE : View.GONE);
            list.removeAllViews();
            for (int i = 0; i < WEEKDAYS.length; i++) {
                Button button = (Button) weekdayContainer.getChildAt(i);
                boolean selected = i + 1 == selectedWeekday;
                button.setTextColor(activity.getColor(selected
                        ? android.R.color.white : R.color.color_text_secondary));
                button.setBackground(ModuleUi.rounded(
                        activity,
                        activity.getColor(selected ? R.color.color_primary : R.color.color_card),
                        12
                ));
            }
            for (RoutineActivity activity : activities) {
                LinearLayout card = ModuleUi.card(this.activity);
                card.addView(ModuleUi.text(
                        this.activity, R.style.TextAppearance_Lirou_CardTitle, activity.getTitle()
                ));
                TextView time = ModuleUi.text(
                        this.activity, R.style.TextAppearance_Lirou_Secondary,
                        this.activity.getString(
                                R.string.routine_time_value,
                                formatTime(activity.getStartMinutes()),
                                activity.getDurationMinutes(),
                                activity.getFollowupMinutes()
                        )
                );
                card.addView(time, ModuleUi.matchWrap());
                if (activity.getFirstStep() != null && !activity.getFirstStep().trim().isEmpty()) {
                    card.addView(ModuleUi.text(
                            this.activity, R.style.TextAppearance_Lirou_Secondary,
                            this.activity.getString(
                                    R.string.routine_first_step_value, activity.getFirstStep()
                            )
                    ), ModuleUi.matchWrap());
                }
                card.addView(ModuleUi.text(
                        this.activity, R.style.TextAppearance_Lirou_Secondary,
                        this.activity.getString(
                                R.string.state_value,
                                this.activity.getString(activity.isActive() ? R.string.active : R.string.paused)
                        )
                ), ModuleUi.matchWrap());
                card.addView(actions(activity), ModuleUi.matchWrap());
                LinearLayout.LayoutParams params = ModuleUi.matchWrap();
                params.topMargin = ModuleUi.dp(this.activity, 12);
                list.addView(card, params);
            }
        });
    }

    private LinearLayout actions(RoutineActivity activity) {
        LinearLayout row = new LinearLayout(this.activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = ModuleUi.matchWrap();
        rowParams.topMargin = ModuleUi.dp(this.activity, 12);
        row.setLayoutParams(rowParams);
        row.addView(action("Editar", v -> edit(activity)), actionParams());
        row.addView(action(activity.isActive() ? "Pausar" : "Retomar", v -> toggle(activity)), actionParams());
        row.addView(action("Excluir", v -> confirmDelete(activity)), actionParams());
        return row;
    }

    private LinearLayout.LayoutParams actionParams() {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                0, ModuleUi.dp(activity, 38), 1f
        );
        params.setMarginEnd(ModuleUi.dp(activity, 6));
        return params;
    }

    private Button action(String text, View.OnClickListener listener) {
        Button button = new Button(activity);
        button.setText(text);
        button.setTextSize(11);
        button.setTextColor(activity.getColor(R.color.color_pill_text));
        button.setBackgroundResource(R.drawable.bg_pill_subtle);
        button.setOnClickListener(listener);
        return button;
    }

    private void edit(RoutineActivity activity) {
        RoutineFormDialog.Result existing = new RoutineFormDialog.Result(
                activity.getTitle(), activity.getFirstStep(), activity.getStartMinutes(),
                activity.getDurationMinutes(), activity.getFollowupMinutes()
        );
        new RoutineFormDialog(this.activity, existing, result -> save(activity, result)).show();
    }

    private void save(RoutineActivity existing, RoutineFormDialog.Result result) {
        ReminderExecution.execute(() -> {
            synchronized (ReminderExecution.LOCK) {
                if (existing == null) {
                    RoutineActivity created = new RoutineActivity(
                            0, selectedWeekday, result.title, result.firstStep,
                            result.startMinutes, result.durationMinutes, result.followupMinutes,
                            true, 0
                    );
                    created = created.withId(repository.insertRoutineActivity(created));
                } else {
                    ModuleReminderCoordinator.cancelRoutineActivity(
                            activity, repository, scheduler, notifier, existing
                    );
                    RoutineActivity updated = new RoutineActivity(
                            existing.getId(), selectedWeekday, result.title, result.firstStep,
                            result.startMinutes, result.durationMinutes, result.followupMinutes,
                            existing.isActive(), existing.getRevision() + 1
                    );
                    repository.updateRoutineActivity(updated);
                }
                ModuleReminderCoordinator.reconcile(activity, ReconcileReason.RESUME);
            }
            refresh();
        });
    }

    private void toggle(RoutineActivity activity) {
        ReminderExecution.execute(() -> {
            synchronized (ReminderExecution.LOCK) {
                ModuleReminderCoordinator.cancelRoutineActivity(
                        this.activity, repository, scheduler, notifier, activity
                );
                repository.setRoutineActivityActive(
                        activity.getId(), !activity.isActive(), activity.getRevision() + 1
                );
                ModuleReminderCoordinator.reconcile(this.activity, ReconcileReason.RESUME);
            }
            refresh();
        });
    }

    private void confirmDelete(RoutineActivity activity) {
        new AlertDialog.Builder(this.activity)
                .setTitle(R.string.delete_item_title)
                .setMessage(this.activity.getString(R.string.delete_item_message, activity.getTitle()))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    ReminderExecution.execute(() -> {
                        synchronized (ReminderExecution.LOCK) {
                            ModuleReminderCoordinator.cancelRoutineActivity(
                                    this.activity, repository, scheduler, notifier, activity
                            );
                            repository.deleteRoutineActivity(activity.getId());
                            ModuleReminderCoordinator.reconcile(this.activity, ReconcileReason.RESUME);
                        }
                        refresh();
                    });
                })
                .show();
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
