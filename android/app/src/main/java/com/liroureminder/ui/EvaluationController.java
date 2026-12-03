package com.liroureminder.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liroureminder.R;
import com.liroureminder.data.ModulesRepository;
import com.liroureminder.model.Evaluation;
import com.liroureminder.model.EvaluationType;
import com.liroureminder.reminders.ModuleAlarmScheduler;
import com.liroureminder.reminders.ModuleNotifier;
import com.liroureminder.reminders.ModuleReminderCoordinator;
import com.liroureminder.reminders.ReconcileReason;
import com.liroureminder.reminders.ReminderExecution;

import java.util.List;

public final class EvaluationController {
    private final Activity activity;
    private final ModulesRepository repository;
    private final ModuleAlarmScheduler scheduler;
    private final ModuleNotifier notifier;
    private final LinearLayout list;
    private final TextView empty;

    public EvaluationController(Activity activity, ModulesRepository repository) {
        this.activity = activity;
        this.repository = repository;
        scheduler = new ModuleAlarmScheduler(activity);
        notifier = new ModuleNotifier(activity);
        list = activity.findViewById(R.id.evaluations_list);
        empty = activity.findViewById(R.id.evaluations_empty);
        activity.findViewById(R.id.btn_add_evaluation).setOnClickListener(v ->
                new EvaluationFormDialog(activity, result -> save(null, result)).show()
        );
        ModuleUi.applyInsets(
                activity.findViewById(R.id.evaluations_scroll_content),
                activity.findViewById(R.id.evaluations_scroll_content)
        );
    }

    public void refresh() {
        ReminderExecution.execute(() -> {
            List<Evaluation> evaluations;
            synchronized (ReminderExecution.LOCK) {
                evaluations = repository.findUpcomingEvaluations(System.currentTimeMillis());
            }
            activity.runOnUiThread(() -> render(evaluations));
        });
    }

    private void render(List<Evaluation> evaluations) {
        empty.setVisibility(evaluations.isEmpty() ? View.VISIBLE : View.GONE);
        list.removeAllViews();
        for (Evaluation evaluation : evaluations) {
            LinearLayout card = ModuleUi.card(activity);
            card.addView(ModuleUi.text(
                    activity, R.style.TextAppearance_Lirou_CardTitle, evaluation.getTitle()
            ));
            card.addView(ModuleUi.text(
                    activity, R.style.TextAppearance_Lirou_Secondary,
                    typeLabel(evaluation.getType()) + " · "
                            + DoseFormatter.formatShortDateTime(evaluation.getScheduledFor())
            ), ModuleUi.matchWrap());
            if (!evaluation.getSubject().trim().isEmpty()) {
                card.addView(ModuleUi.text(
                        activity, R.style.TextAppearance_Lirou_Secondary, evaluation.getSubject()
                ), ModuleUi.matchWrap());
            }
            if (!evaluation.getNotes().trim().isEmpty()) {
                card.addView(ModuleUi.text(
                        activity, R.style.TextAppearance_Lirou_Secondary, evaluation.getNotes()
                ), ModuleUi.matchWrap());
            }
            card.addView(ModuleUi.text(
                    activity, R.style.TextAppearance_Lirou_Secondary,
                    "Lembretes: 7, 5, 3 e 1 dia antes"
            ), ModuleUi.matchWrap());
            card.addView(actions(evaluation), ModuleUi.matchWrap());
            LinearLayout.LayoutParams params = ModuleUi.matchWrap();
            params.topMargin = ModuleUi.dp(activity, 12);
            list.addView(card, params);
        }
    }

    private LinearLayout actions(Evaluation evaluation) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = ModuleUi.matchWrap();
        rowParams.topMargin = ModuleUi.dp(activity, 12);
        row.setLayoutParams(rowParams);
        row.addView(action("Editar", v -> edit(evaluation)), params());
        row.addView(action("Excluir", v -> confirmDelete(evaluation)), params());
        return row;
    }

    private LinearLayout.LayoutParams params() {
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

    private void edit(Evaluation evaluation) {
        EvaluationFormDialog.Result existing = new EvaluationFormDialog.Result(
                evaluation.getTitle(), evaluation.getSubject(), evaluation.getType(),
                evaluation.getScheduledFor(), evaluation.getNotes()
        );
        new EvaluationFormDialog(activity, existing, result -> save(evaluation, result)).show();
    }

    private void save(Evaluation existing, EvaluationFormDialog.Result result) {
        ReminderExecution.execute(() -> {
            synchronized (ReminderExecution.LOCK) {
                Evaluation evaluation = new Evaluation(
                        existing == null ? 0 : existing.getId(), result.title, result.subject,
                        result.type, result.scheduledFor, result.notes, true,
                        existing == null ? 0 : existing.getRevision() + 1
                );
                if (existing != null) {
                    ModuleReminderCoordinator.cancelEvaluation(
                            activity, repository, scheduler, notifier, existing
                    );
                    repository.updateEvaluation(evaluation);
                } else {
                    evaluation = evaluation.withId(repository.insertEvaluation(evaluation));
                }
                repository.ensureEvaluationReminders(evaluation);
                ModuleReminderCoordinator.reconcile(activity, ReconcileReason.RESUME);
            }
            refresh();
        });
    }

    private void confirmDelete(Evaluation evaluation) {
        new AlertDialog.Builder(activity)
                .setTitle(R.string.delete_item_title)
                .setMessage(activity.getString(R.string.delete_item_message, evaluation.getTitle()))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    ReminderExecution.execute(() -> {
                        synchronized (ReminderExecution.LOCK) {
                            ModuleReminderCoordinator.cancelEvaluation(
                                    activity, repository, scheduler, notifier, evaluation
                            );
                            repository.deleteEvaluation(evaluation.getId());
                            ModuleReminderCoordinator.reconcile(activity, ReconcileReason.RESUME);
                        }
                        refresh();
                    });
                })
                .show();
    }

    private String typeLabel(EvaluationType type) {
        switch (type) {
            case SEMINAR:
                return activity.getString(R.string.evaluation_type_seminar);
            case PRESENTATION:
                return activity.getString(R.string.evaluation_type_presentation);
            case WORK:
                return activity.getString(R.string.evaluation_type_work);
            case EXAM:
            default:
                return activity.getString(R.string.evaluation_type_exam);
        }
    }
}
