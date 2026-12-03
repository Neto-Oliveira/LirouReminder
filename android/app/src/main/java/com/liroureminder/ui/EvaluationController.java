package com.liroureminder.ui;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.liroureminder.R;
import com.liroureminder.data.ModulesRepository;
import com.liroureminder.model.Evaluation;
import com.liroureminder.model.EvaluationMilestone;
import com.liroureminder.model.EvaluationType;
import com.liroureminder.reminders.ModuleAlarmScheduler;
import com.liroureminder.reminders.ModuleNotifier;
import com.liroureminder.reminders.ModuleReminderCoordinator;
import com.liroureminder.reminders.ReconcileReason;
import com.liroureminder.reminders.ReminderExecution;

import java.util.ArrayList;
import java.util.Calendar;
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
        View fab = activity.findViewById(R.id.btn_add_evaluation);
        fab.setOnClickListener(v ->
                new EvaluationFormDialog(activity, result -> save(null, result)).show()
        );
        ModuleUi.applyPageWithFabInsets(
                activity.findViewById(R.id.evaluations_root),
                activity.findViewById(R.id.evaluations_scroll_content),
                fab,
                104,
                20
        );
    }

    public void refresh() {
        ReminderExecution.execute(() -> {
            List<EvaluationCardData> cards = new ArrayList<>();
            synchronized (ReminderExecution.LOCK) {
                List<Evaluation> evaluations = repository.findUpcomingEvaluations(
                        System.currentTimeMillis()
                );
                for (Evaluation evaluation : evaluations) {
                    List<EvaluationMilestone> milestones = repository.listMilestones(
                            evaluation.getId()
                    );
                    cards.add(new EvaluationCardData(evaluation, milestones));
                }
            }
            activity.runOnUiThread(() -> {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    render(cards);
                }
            });
        });
    }

    private void render(List<EvaluationCardData> cards) {
        empty.setVisibility(cards.isEmpty() ? View.VISIBLE : View.GONE);
        list.removeAllViews();
        for (int i = 0; i < cards.size(); i++) {
            EvaluationCardData data = cards.get(i);
            LinearLayout card = buildEvaluationCard(data);
            LinearLayout.LayoutParams params = ModuleUi.matchWrap();
            if (i > 0) {
                params.topMargin = ModuleUi.dp(activity, 12);
            }
            list.addView(card, params);
        }
    }

    private LinearLayout buildEvaluationCard(EvaluationCardData data) {
        Evaluation evaluation = data.evaluation;
        LinearLayout card = ModuleUi.card(activity);

        // Top row: title + type badge
        LinearLayout topRow = new LinearLayout(activity);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = ModuleUi.text(
                activity, R.style.TextAppearance_Lirou_CardTitle, evaluation.getTitle()
        );
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        titleParams.setMarginEnd(ModuleUi.dp(activity, 8));
        topRow.addView(titleView, titleParams);
        topRow.addView(ModuleUi.createBadge(
                activity, typeLabel(evaluation.getType()),
                R.color.color_badge_active_bg, R.color.color_badge_active_text
        ));
        card.addView(topRow, ModuleUi.matchWrap());

        // Date/time + optional subject
        StringBuilder meta = new StringBuilder();
        meta.append(DoseFormatter.formatShortDateTime(evaluation.getScheduledFor()));
        if (evaluation.hasSubject()) {
            meta.append(" · ").append(evaluation.getSubject());
        }
        TextView metaView = ModuleUi.text(
                activity, R.style.TextAppearance_Lirou_Secondary, meta.toString()
        );
        LinearLayout.LayoutParams metaParams = ModuleUi.matchWrap();
        metaParams.topMargin = ModuleUi.dp(activity, 4);
        card.addView(metaView, metaParams);

        if (!evaluation.getNotes().trim().isEmpty()) {
            TextView notesView = ModuleUi.text(
                    activity, R.style.TextAppearance_Lirou_Secondary, evaluation.getNotes()
            );
            LinearLayout.LayoutParams notesParams = ModuleUi.matchWrap();
            notesParams.topMargin = ModuleUi.dp(activity, 4);
            card.addView(notesView, notesParams);
        }

        TextView remindersView = ModuleUi.text(
                activity, R.style.TextAppearance_Lirou_Secondary,
                "Lembretes: 7, 5, 3 e 1 dia antes · "
                        + formatMinutes(evaluation.getReminderHourMinutes())
        );
        LinearLayout.LayoutParams remParams = ModuleUi.matchWrap();
        remParams.topMargin = ModuleUi.dp(activity, 4);
        card.addView(remindersView, remParams);

        // Inline micro-etapas (milestones)
        if (!data.milestones.isEmpty()) {
            card.addView(buildMilestonesSection(data.milestones), ModuleUi.matchWrap());
        }

        // Actions
        card.addView(buildActionsRow(evaluation, data.milestones), ModuleUi.matchWrap());
        return card;
    }

    private LinearLayout buildMilestonesSection(List<EvaluationMilestone> milestones) {
        LinearLayout section = new LinearLayout(activity);
        section.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams sectionParams = ModuleUi.matchWrap();
        sectionParams.topMargin = ModuleUi.dp(activity, 12);
        section.setLayoutParams(sectionParams);

        int done = 0;
        for (EvaluationMilestone m : milestones) {
            if (m.isCompleted()) {
                done++;
            }
        }

        LinearLayout headerRow = new LinearLayout(activity);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView progressLabel = ModuleUi.text(
                activity, R.style.TextAppearance_Lirou_Secondary,
                activity.getString(R.string.evaluation_progress_format, done, milestones.size())
        );
        headerRow.addView(progressLabel, ModuleUi.matchWrap());
        section.addView(headerRow, ModuleUi.matchWrap());

        ProgressBar progressBar = new ProgressBar(
                activity, null, android.R.attr.progressBarStyleHorizontal
        );
        progressBar.setMax(100);
        progressBar.setProgress(Math.round((done * 100f) / milestones.size()));
        progressBar.setProgressDrawable(activity.getDrawable(R.drawable.bg_progress_bar));
        LinearLayout.LayoutParams barParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ModuleUi.dp(activity, 5)
        );
        barParams.topMargin = ModuleUi.dp(activity, 6);
        barParams.bottomMargin = ModuleUi.dp(activity, 6);
        section.addView(progressBar, barParams);

        for (EvaluationMilestone milestone : milestones) {
            section.addView(buildMilestoneRow(milestone), ModuleUi.matchWrap());
        }
        return section;
    }

    private View buildMilestoneRow(EvaluationMilestone milestone) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ModuleUi.dp(activity, 44));
        row.setPadding(
                ModuleUi.dp(activity, 4), ModuleUi.dp(activity, 6),
                ModuleUi.dp(activity, 4), ModuleUi.dp(activity, 6)
        );
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> toggleMilestone(milestone));

        int circleSize = ModuleUi.dp(activity, 24);
        FrameLayout checkCircle = new FrameLayout(activity);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        if (milestone.isCompleted()) {
            bg.setColor(activity.getColor(R.color.cornflower));
        } else {
            bg.setColor(Color.TRANSPARENT);
            bg.setStroke(ModuleUi.dp(activity, 2), activity.getColor(R.color.color_text_secondary));
        }
        checkCircle.setBackground(bg);

        if (milestone.isCompleted()) {
            ImageView icon = new ImageView(activity);
            icon.setImageResource(R.drawable.ic_check);
            icon.setColorFilter(Color.WHITE);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            int iconSize = ModuleUi.dp(activity, 14);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(iconSize, iconSize);
            lp.gravity = Gravity.CENTER;
            checkCircle.addView(icon, lp);
        }
        row.addView(checkCircle, new LinearLayout.LayoutParams(circleSize, circleSize));

        TextView label = ModuleUi.text(
                activity,
                milestone.isCompleted()
                        ? R.style.TextAppearance_Lirou_Secondary
                        : R.style.TextAppearance_Lirou_Body,
                milestone.getTitle()
        );
        if (milestone.isCompleted()) {
            label.setPaintFlags(label.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        }
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        textParams.setMarginStart(ModuleUi.dp(activity, 10));
        row.addView(label, textParams);
        row.setSelected(milestone.isCompleted());
        return row;
    }

    private void toggleMilestone(EvaluationMilestone milestone) {
        boolean nextCompleted = !milestone.isCompleted();
        ReminderExecution.execute(() -> {
            boolean updated;
            synchronized (ReminderExecution.LOCK) {
                updated = repository.toggleMilestone(
                        milestone.getId(), nextCompleted, System.currentTimeMillis()
                );
                if (updated) {
                    ModuleReminderCoordinator.reconcile(activity, ReconcileReason.RESUME);
                }
            }
            if (updated && nextCompleted) {
                activity.runOnUiThread(() -> {
                    if (!activity.isFinishing() && !activity.isDestroyed()) {
                        Toast.makeText(
                                activity, R.string.evaluation_step_done_toast, Toast.LENGTH_SHORT
                        ).show();
                    }
                });
            }
            refresh();
        });
    }

    private LinearLayout buildActionsRow(
            Evaluation evaluation, List<EvaluationMilestone> milestones
    ) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowParams = ModuleUi.matchWrap();
        rowParams.topMargin = ModuleUi.dp(activity, 12);
        row.setLayoutParams(rowParams);

        View editBtn = ModuleUi.createCardActionPill(
                activity, R.drawable.ic_edit, activity.getString(R.string.edit), false
        );
        editBtn.setOnClickListener(v -> edit(evaluation, milestones));

        View deleteBtn = ModuleUi.createCardActionPill(
                activity, R.drawable.ic_trash, activity.getString(R.string.delete), true
        );
        deleteBtn.setOnClickListener(v -> confirmDelete(evaluation));

        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(
                0, ModuleUi.dp(activity, 44), 1f
        );
        p1.setMarginEnd(ModuleUi.dp(activity, 6));
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(
                0, ModuleUi.dp(activity, 44), 1f
        );
        row.addView(editBtn, p1);
        row.addView(deleteBtn, p2);
        return row;
    }

    private void edit(Evaluation evaluation, List<EvaluationMilestone> milestones) {
        List<String> titles = new ArrayList<>();
        for (EvaluationMilestone m : milestones) {
            titles.add(m.getTitle());
        }
        EvaluationFormDialog.Result existing = new EvaluationFormDialog.Result(
                evaluation.getTitle(),
                evaluation.getSubject(),
                evaluation.getType(),
                evaluation.getScheduledFor(),
                evaluation.getReminderHourMinutes(),
                evaluation.getNotes(),
                titles
        );
        new EvaluationFormDialog(activity, existing, result -> save(evaluation, result)).show();
    }

    private void save(Evaluation existing, EvaluationFormDialog.Result result) {
        ReminderExecution.execute(() -> {
            synchronized (ReminderExecution.LOCK) {
                long now = System.currentTimeMillis();
                Evaluation evaluation = new Evaluation(
                        existing == null ? 0L : existing.getId(),
                        result.title,
                        result.subject,
                        result.type,
                        result.scheduledFor,
                        result.notes,
                        true,
                        existing == null ? 0L : existing.getRevision() + 1L,
                        existing == null ? now : existing.getCreatedAt(),
                        false,
                        result.reminderHourMinutes,
                        existing == null ? null : existing.getCompletedAt()
                );
                if (existing != null) {
                    ModuleReminderCoordinator.cancelEvaluation(
                            activity, repository, scheduler, notifier, existing
                    );
                    repository.updateEvaluation(evaluation);
                } else {
                    evaluation = evaluation.withId(repository.insertEvaluation(evaluation));
                }
                repository.replaceMilestones(evaluation.getId(), result.milestones);
                repository.ensureEvaluationReminders(evaluation);
                ModuleReminderCoordinator.reconcile(activity, ReconcileReason.RESUME);
            }
            refresh();
        });
    }

    private void confirmDelete(Evaluation evaluation) {
        ModuleUi.showConfirmDeleteDialog(activity, evaluation.getTitle(), () ->
                ReminderExecution.execute(() -> {
                    synchronized (ReminderExecution.LOCK) {
                        ModuleReminderCoordinator.cancelEvaluation(
                                activity, repository, scheduler, notifier, evaluation
                        );
                        repository.deleteEvaluation(evaluation.getId());
                        ModuleReminderCoordinator.reconcile(activity, ReconcileReason.RESUME);
                    }
                    refresh();
                })
        );
    }

    private String formatMinutes(int minutes) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, minutes / 60);
        cal.set(Calendar.MINUTE, minutes % 60);
        return DateFormat.getTimeFormat(activity).format(cal.getTime());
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

    private static final class EvaluationCardData {
        final Evaluation evaluation;
        final List<EvaluationMilestone> milestones;

        EvaluationCardData(Evaluation evaluation, List<EvaluationMilestone> milestones) {
            this.evaluation = evaluation;
            this.milestones = milestones;
        }
    }
}
