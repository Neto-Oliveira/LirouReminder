package com.liroureminder.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;

import com.liroureminder.data.ModulesRepository;
import com.liroureminder.model.Evaluation;
import com.liroureminder.model.EvaluationMilestone;
import com.liroureminder.model.EvaluationReminder;
import com.liroureminder.model.RoutineActivity;
import com.liroureminder.model.RoutineDayStatus;
import com.liroureminder.model.RoutineLogEntry;
import com.liroureminder.reminders.BootInfo;
import com.liroureminder.reminders.EvaluationMessageFactory;
import com.liroureminder.reminders.ModuleAlarmScheduler;
import com.liroureminder.reminders.ModuleNotifier;
import com.liroureminder.reminders.ModuleReminderCoordinator;
import com.liroureminder.reminders.ModuleSettings;
import com.liroureminder.reminders.ReconcileReason;
import com.liroureminder.reminders.ReminderExecution;

public final class ModuleReminderHandler {
    private static final String TAG = "ModuleReminderHandler";

    private ModuleReminderHandler() {
    }

    public static void handle(Context context, Intent intent, BroadcastReceiver.PendingResult result) {
        Context app = context.getApplicationContext();
        ReminderExecution.execute(() -> {
            try {
                synchronized (ReminderExecution.LOCK) {
                    dispatch(app, intent);
                }
            } catch (RuntimeException exception) {
                Log.e(TAG, "Falha ao processar lembrete do módulo.", exception);
            } finally {
                result.finish();
            }
        });
    }

    private static void dispatch(Context context, Intent intent) {
        String action = intent.getAction();
        if (ModuleReminderReceiver.ACTION_EVALUATION.equals(action)
                || ModuleReminderReceiver.ACTION_EVALUATION_STEP_DONE.equals(action)
                || ModuleReminderReceiver.ACTION_EVALUATION_SNOOZE.equals(action)
                || ModuleReminderReceiver.ACTION_EVALUATION_SNOOZE_ALARM.equals(action)) {
            handleEvaluationAction(context, intent, action);
            return;
        }

        long activityId = intent.getLongExtra(ModuleReminderReceiver.EXTRA_ACTIVITY_ID, -1L);
        String occurrenceDate = intent.getStringExtra(ModuleReminderReceiver.EXTRA_OCCURRENCE_DATE);
        if (activityId <= 0 || occurrenceDate == null) return;

        ModuleSettings settings = new ModuleSettings(context);
        ModuleNotifier notifier = new ModuleNotifier(context);
        if (!settings.isRoutineEnabled()) {
            notifier.cancelRoutine(activityId, occurrenceDate);
            return;
        }

        try (ModulesRepository repository = new ModulesRepository(context)) {
            RoutineActivity activity = repository.findRoutineActivityById(activityId);
            if (activity == null || activity.isArchived() || !activity.isActive()) {
                notifier.cancelRoutine(activityId, occurrenceDate);
                return;
            }
            long revision = intent.getLongExtra(
                    ModuleReminderReceiver.EXTRA_REVISION, activity.getRevision()
            );
            if (revision != activity.getRevision()) {
                notifier.cancelRoutine(activityId, occurrenceDate);
                return;
            }

            String title = intent.getStringExtra(ModuleReminderReceiver.EXTRA_TITLE);
            if (title == null || title.trim().isEmpty()) {
                title = activity.getTitle();
            }
            String firstStep = intent.hasExtra(ModuleReminderReceiver.EXTRA_FIRST_STEP)
                    ? intent.getStringExtra(ModuleReminderReceiver.EXTRA_FIRST_STEP)
                    : activity.getFirstStep();
            String rescueStep = intent.hasExtra(ModuleReminderReceiver.EXTRA_RESCUE_STEP)
                    ? intent.getStringExtra(ModuleReminderReceiver.EXTRA_RESCUE_STEP)
                    : activity.getRescueStep();
            ModuleAlarmScheduler scheduler = new ModuleAlarmScheduler(context);
            boolean followupAfterStart = settings.isRoutineFollowupAfterStartEnabled();

            if (ModuleReminderReceiver.ACTION_ROUTINE_START.equals(action)) {
                RoutineDayStatus status = repository.findRoutineDayStatus(activityId, occurrenceDate);
                if (status != null && status.canNotifyStart()) {
                    notifier.showRoutine(
                            activityId, occurrenceDate, title, firstStep, rescueStep, revision,
                            false, false, false
                    );
                }
            } else if (ModuleReminderReceiver.ACTION_ROUTINE_FOLLOWUP.equals(action)) {
                RoutineDayStatus status = repository.findRoutineDayStatus(activityId, occurrenceDate);
                if (status != null && status.canNotifyFollowup(followupAfterStart)) {
                    notifier.showRoutine(
                            activityId, occurrenceDate, title, firstStep, rescueStep, revision,
                            true, false, status.isStarted()
                    );
                }
            } else if (ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE_ALARM.equals(action)) {
                RoutineDayStatus.PendingSnooze pending = repository.consumePendingRoutineSnooze(
                        activityId, occurrenceDate, revision
                );
                if (pending != null) {
                    RoutineDayStatus status = repository.findRoutineDayStatus(activityId, occurrenceDate);
                    if (status != null && !status.isTerminal()) {
                        notifier.showRoutine(
                                activityId, occurrenceDate, title, firstStep, rescueStep, revision,
                                true, true, status.isStarted()
                        );
                    }
                }
            } else if (ModuleReminderReceiver.ACTION_ROUTINE_STARTED.equals(action)) {
                RoutineLogEntry.ReminderType source = sourceType(intent);
                RoutineLogEntry entry = repository.startRoutine(
                        activityId, occurrenceDate, source, revision, System.currentTimeMillis()
                );
                if (entry != null) {
                    ModuleReminderCoordinator.cancelRoutineOccurrenceAlarms(
                            context, scheduler, notifier, activity, occurrenceDate,
                            followupAfterStart
                    );
                }
            } else if (ModuleReminderReceiver.ACTION_ROUTINE_COMPLETED.equals(action)) {
                RoutineLogEntry.ReminderType source = sourceType(intent);
                RoutineLogEntry entry = repository.completeRoutine(
                        activityId, occurrenceDate, source, revision, System.currentTimeMillis()
                );
                if (entry != null) {
                    ModuleReminderCoordinator.cancelRoutineOccurrenceAlarms(
                            context, scheduler, notifier, activity, occurrenceDate, false
                    );
                }
            } else if (ModuleReminderReceiver.ACTION_ROUTINE_RESCUE.equals(action)) {
                RoutineLogEntry.ReminderType source = sourceType(intent);
                RoutineLogEntry entry = repository.completeRoutineRescue(
                        activityId, occurrenceDate, source, revision, System.currentTimeMillis()
                );
                if (entry != null) {
                    ModuleReminderCoordinator.cancelRoutineOccurrenceAlarms(
                            context, scheduler, notifier, activity, occurrenceDate, false
                    );
                }
            } else if (ModuleReminderReceiver.ACTION_ROUTINE_SKIP.equals(action)) {
                RoutineLogEntry.ReminderType source = sourceType(intent);
                RoutineLogEntry entry = repository.skipRoutine(
                        activityId, occurrenceDate, source, revision, System.currentTimeMillis()
                );
                if (entry != null) {
                    ModuleReminderCoordinator.cancelRoutineOccurrenceAlarms(
                            context, scheduler, notifier, activity, occurrenceDate, false
                    );
                }
            } else if (ModuleReminderReceiver.ACTION_ROUTINE_PAUSE.equals(action)) {
                RoutineLogEntry.ReminderType source = sourceType(intent);
                RoutineLogEntry entry = repository.pauseRoutineForDay(
                        activityId, occurrenceDate, source, revision, System.currentTimeMillis()
                );
                if (entry != null) {
                    ModuleReminderCoordinator.cancelRoutineOccurrenceAlarms(
                            context, scheduler, notifier, activity, occurrenceDate, false
                    );
                }
            } else if (ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE.equals(action)) {
                long nowWall = System.currentTimeMillis();
                long nowElapsed = SystemClock.elapsedRealtime();
                long snoozeDelayMillis = settings.getSnoozeDelayMillis();
                RoutineDayStatus.PendingSnooze pending = repository.snoozeRoutine(
                        activityId, occurrenceDate, sourceType(intent), revision,
                        nowWall, nowElapsed, snoozeDelayMillis,
                        nowWall - nowElapsed, BootInfo.currentBootCount(context)
                );
                if (pending != null) {
                    Intent alarm = ModuleReminderReceiver.routineIntent(
                            context, ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE_ALARM,
                            activityId, occurrenceDate, title, firstStep, rescueStep, revision
                    );
                    String key = ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE_ALARM + ":"
                            + activityId + ":" + occurrenceDate;
                    scheduler.scheduleElapsed(key, pending.getTriggerElapsedRealtime(), alarm);
                    notifier.cancelRoutine(activityId, occurrenceDate);
                }
            }
        }
        ModuleReminderCoordinator.reconcile(context, ReconcileReason.RESUME);
    }

    private static RoutineLogEntry.ReminderType sourceType(Intent intent) {
        String value = intent.getStringExtra(ModuleReminderReceiver.EXTRA_SOURCE_TYPE);
        if (value != null) {
            return RoutineLogEntry.ReminderType.fromStorageValue(value);
        }
        return RoutineLogEntry.ReminderType.START;
    }

    private static void handleEvaluationAction(Context context, Intent intent, String action) {
        ModuleSettings settings = new ModuleSettings(context);
        String key = intent.getStringExtra(ModuleReminderReceiver.EXTRA_REMINDER_KEY);
        long evaluationId = intent.getLongExtra(ModuleReminderReceiver.EXTRA_EVALUATION_ID, -1L);
        if (key == null || evaluationId <= 0) return;

        ModuleNotifier notifier = new ModuleNotifier(context);
        if (!settings.isEvaluationsEnabled()) {
            notifier.cancelEvaluation(key);
            return;
        }

        try (ModulesRepository repository = new ModulesRepository(context)) {
            Evaluation evaluation = repository.findEvaluationById(evaluationId);
            if (evaluation == null || evaluation.isArchived() || !evaluation.isActive()) {
                notifier.cancelEvaluation(key);
                return;
            }
            long revision = intent.getLongExtra(
                    ModuleReminderReceiver.EXTRA_REVISION, evaluation.getRevision()
            );
            if (revision != evaluation.getRevision()) {
                notifier.cancelEvaluation(key);
                return;
            }

            if (ModuleReminderReceiver.ACTION_EVALUATION.equals(action)) {
                EvaluationReminder reminder = repository.findEvaluationReminderByKey(key);
                if (reminder == null
                        || reminder.isFired()
                        || reminder.getRevision() != revision
                        || evaluation.isCompleted()) {
                    return;
                }
                // Marca como disparado ANTES de exibir a notificação para eliminar condição de corrida.
                boolean marked = repository.markEvaluationReminderFired(
                        key, System.currentTimeMillis()
                );
                if (!marked) {
                    return;
                }
                int daysBefore = intent.getIntExtra(
                        ModuleReminderReceiver.EXTRA_DAYS_BEFORE, reminder.getDaysBefore()
                );
                String message = buildFreshEvaluationMessage(repository, evaluation, daysBefore);
                notifier.showEvaluation(
                        evaluationId, key, revision, evaluation.getTitle(),
                        message, evaluation.getType().name(), daysBefore
                );
            } else if (ModuleReminderReceiver.ACTION_EVALUATION_STEP_DONE.equals(action)) {
                repository.completeNextMilestone(evaluationId, System.currentTimeMillis());
                notifier.cancelEvaluation(key);
            } else if (ModuleReminderReceiver.ACTION_EVALUATION_SNOOZE.equals(action)) {
                int daysBefore = intent.getIntExtra(ModuleReminderReceiver.EXTRA_DAYS_BEFORE, 1);
                String message = buildFreshEvaluationMessage(repository, evaluation, daysBefore);
                Intent snoozeAlarm = ModuleReminderReceiver.evaluationActionIntent(
                        context, ModuleReminderReceiver.ACTION_EVALUATION_SNOOZE_ALARM,
                        evaluationId, key, revision, evaluation.getTitle(),
                        message, evaluation.getType().name(), daysBefore
                );
                long triggerElapsed = SystemClock.elapsedRealtime()
                        + ModuleReminderCoordinator.EVALUATION_SNOOZE_DELAY;
                new ModuleAlarmScheduler(context).scheduleElapsed(
                        "eval_snooze:" + key, triggerElapsed, snoozeAlarm
                );
                notifier.cancelEvaluation(key);
            } else if (ModuleReminderReceiver.ACTION_EVALUATION_SNOOZE_ALARM.equals(action)) {
                if (evaluation.isCompleted()) {
                    notifier.cancelEvaluation(key);
                    return;
                }
                int daysBefore = intent.getIntExtra(ModuleReminderReceiver.EXTRA_DAYS_BEFORE, 1);
                String message = buildFreshEvaluationMessage(repository, evaluation, daysBefore);
                notifier.showEvaluation(
                        evaluationId, key, revision, evaluation.getTitle(),
                        message, evaluation.getType().name(), daysBefore
                );
            }
        }
        ModuleReminderCoordinator.reconcile(context, ReconcileReason.RESUME);
    }

    private static String buildFreshEvaluationMessage(
            ModulesRepository repository,
            Evaluation evaluation,
            int daysBefore
    ) {
        EvaluationMilestone nextStep = repository.findNextPendingMilestone(evaluation.getId());
        String nextStepTitle = nextStep == null ? null : nextStep.getTitle();
        return EvaluationMessageFactory.create(evaluation, daysBefore, nextStepTitle);
    }
}
