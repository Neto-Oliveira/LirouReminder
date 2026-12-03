package com.liroureminder.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;

import com.liroureminder.data.ModulesRepository;
import com.liroureminder.model.Evaluation;
import com.liroureminder.model.EvaluationReminder;
import com.liroureminder.model.RoutineActivity;
import com.liroureminder.model.RoutineDayStatus;
import com.liroureminder.model.RoutineLogEntry;
import com.liroureminder.reminders.BootInfo;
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
        if (ModuleReminderReceiver.ACTION_EVALUATION.equals(action)) {
            handleEvaluation(context, intent);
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
            if (activity == null || !activity.isActive()) {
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
            String firstStep = intent.getStringExtra(ModuleReminderReceiver.EXTRA_FIRST_STEP);
            ModuleAlarmScheduler scheduler = new ModuleAlarmScheduler(context);

            if (ModuleReminderReceiver.ACTION_ROUTINE_START.equals(action)
                    || ModuleReminderReceiver.ACTION_ROUTINE_FOLLOWUP.equals(action)) {
                RoutineDayStatus status = repository.findRoutineDayStatus(activityId, occurrenceDate);
                if (status != null && !status.isStarted() && !status.isCompleted()) {
                    notifier.showRoutine(
                            activityId, occurrenceDate, title, firstStep, revision,
                            ModuleReminderReceiver.ACTION_ROUTINE_FOLLOWUP.equals(action), false
                    );
                }
            } else if (ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE_ALARM.equals(action)) {
                RoutineDayStatus.PendingSnooze pending = repository.consumePendingRoutineSnooze(
                        activityId, occurrenceDate, revision
                );
                if (pending != null) {
                    notifier.showRoutine(activityId, occurrenceDate, title, firstStep, revision, true, true);
                }
            } else if (ModuleReminderReceiver.ACTION_ROUTINE_STARTED.equals(action)) {
                RoutineLogEntry.ReminderType source = sourceType(intent);
                RoutineLogEntry entry = repository.startRoutine(
                        activityId, occurrenceDate, source, revision, System.currentTimeMillis()
                );
                if (entry != null) {
                    cancelOccurrence(context, scheduler, notifier, activity, occurrenceDate);
                }
            } else if (ModuleReminderReceiver.ACTION_ROUTINE_COMPLETED.equals(action)) {
                RoutineLogEntry.ReminderType source = sourceType(intent);
                RoutineLogEntry entry = repository.completeRoutine(
                        activityId, occurrenceDate, source, revision, System.currentTimeMillis()
                );
                if (entry != null) {
                    cancelOccurrence(context, scheduler, notifier, activity, occurrenceDate);
                }
            } else if (ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE.equals(action)) {
                long nowWall = System.currentTimeMillis();
                long nowElapsed = SystemClock.elapsedRealtime();
                RoutineDayStatus.PendingSnooze pending = repository.snoozeRoutine(
                        activityId, occurrenceDate, sourceType(intent), revision,
                        nowWall, nowElapsed, ModuleReminderCoordinator.ROUTINE_SNOOZE_DELAY,
                        nowWall - nowElapsed, BootInfo.currentBootCount(context)
                );
                if (pending != null) {
                    Intent alarm = ModuleReminderReceiver.routineIntent(
                            context, ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE_ALARM,
                            activityId, occurrenceDate, title, firstStep, revision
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

    private static void cancelOccurrence(
            Context context,
            ModuleAlarmScheduler scheduler,
            ModuleNotifier notifier,
            RoutineActivity activity,
            String occurrenceDate
    ) {
        String[] actions = {
                ModuleReminderReceiver.ACTION_ROUTINE_START,
                ModuleReminderReceiver.ACTION_ROUTINE_FOLLOWUP,
                ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE_ALARM
        };
        for (String action : actions) {
            Intent intent = ModuleReminderReceiver.routineIntent(
                    context, action, activity.getId(), occurrenceDate,
                    activity.getTitle(), activity.getFirstStep(), activity.getRevision()
            );
            scheduler.cancel(action + ":" + activity.getId() + ":" + occurrenceDate, intent);
        }
        notifier.cancelRoutine(activity.getId(), occurrenceDate);
    }

    private static void handleEvaluation(Context context, Intent intent) {
        ModuleSettings settings = new ModuleSettings(context);
        if (!settings.isEvaluationsEnabled()) return;
        String key = intent.getStringExtra(ModuleReminderReceiver.EXTRA_REMINDER_KEY);
        long evaluationId = intent.getLongExtra(ModuleReminderReceiver.EXTRA_EVALUATION_ID, -1L);
        if (key == null || evaluationId <= 0) return;

        try (ModulesRepository repository = new ModulesRepository(context)) {
            Evaluation evaluation = repository.findEvaluationById(evaluationId);
            EvaluationReminder reminder = repository.findEvaluationReminderByKey(key);
            if (evaluation == null || reminder == null || reminder.isFired() || !evaluation.isActive()) return;
            long revision = intent.getLongExtra(ModuleReminderReceiver.EXTRA_REVISION, evaluation.getRevision());
            if (revision != evaluation.getRevision() || reminder.getRevision() != revision) return;

            String title = intent.getStringExtra(ModuleReminderReceiver.EXTRA_TITLE);
            String message = intent.getStringExtra(ModuleReminderReceiver.EXTRA_MESSAGE);
            String type = intent.getStringExtra(ModuleReminderReceiver.EXTRA_EVALUATION_TYPE);
            int daysBefore = intent.getIntExtra(ModuleReminderReceiver.EXTRA_DAYS_BEFORE, 1);
            new ModuleNotifier(context).showEvaluation(
                    evaluationId, key, revision, title, message, type, daysBefore
            );
            repository.markEvaluationReminderFired(key, System.currentTimeMillis());
        }
        ModuleReminderCoordinator.reconcile(context, ReconcileReason.RESUME);
    }
}
