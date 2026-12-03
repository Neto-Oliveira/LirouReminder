package com.liroureminder.reminders;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import com.liroureminder.data.ModulesRepository;
import com.liroureminder.model.Evaluation;
import com.liroureminder.model.EvaluationMilestone;
import com.liroureminder.model.EvaluationReminder;
import com.liroureminder.model.RoutineActivity;
import com.liroureminder.model.RoutineDayStatus;
import com.liroureminder.model.RoutineLogEntry;
import com.liroureminder.receivers.ModuleReminderReceiver;

import java.util.TimeZone;

public final class ModuleReminderCoordinator {
    public static final long ROUTINE_SNOOZE_DELAY = 10L * 60L * 1000L;
    public static final long EVALUATION_SNOOZE_DELAY = 2L * 60L * 60L * 1000L;

    private ModuleReminderCoordinator() {
    }

    public static long routineSnoozeDelayMillis(Context context) {
        if (context == null) {
            return ROUTINE_SNOOZE_DELAY;
        }
        return new ModuleSettings(context).getSnoozeDelayMillis();
    }

    public static void reconcile(Context context, ReconcileReason reason) {
        Context app = context.getApplicationContext();
        ModuleSettings settings = new ModuleSettings(app);
        long now = System.currentTimeMillis();
        long elapsed = SystemClock.elapsedRealtime();
        int bootCount = BootInfo.currentBootCount(app);
        boolean newBoot = reason == ReconcileReason.BOOT;
        boolean sameBoot = reason == ReconcileReason.TIME_SET
                || reason == ReconcileReason.TIMEZONE_CHANGED
                || reason == ReconcileReason.EXACT_PERMISSION_CHANGED;

        try (ModulesRepository repository = new ModulesRepository(app)) {
            ModuleAlarmScheduler scheduler = new ModuleAlarmScheduler(app);
            ModuleNotifier notifier = new ModuleNotifier(app);
            notifier.createChannels();

            if (settings.isRoutineEnabled()) {
                reconcileRoutine(
                        repository, scheduler, now, settings.isRoutineFollowupAfterStartEnabled()
                );
                reconcileRoutineSnoozes(
                        repository, scheduler, now, elapsed, bootCount, sameBoot, newBoot
                );
            } else {
                cancelAllRoutine(repository, scheduler, notifier);
            }

            if (settings.isEvaluationsEnabled()) {
                reconcileEvaluations(repository, scheduler, now);
            } else {
                cancelAllEvaluations(repository, scheduler, notifier);
            }
        }
    }

    // Helpers in-app para Rotina: atualizam banco + alarmes/notificações + reconciliação.

    public static RoutineLogEntry markRoutineStarted(
            Context context,
            ModulesRepository repository,
            long activityId,
            String occurrenceDate
    ) {
        Context app = context.getApplicationContext();
        RoutineActivity activity = repository.findRoutineActivityById(activityId);
        if (activity == null || activity.isArchived() || !activity.isActive()) {
            return null;
        }
        RoutineLogEntry entry = repository.startRoutine(
                activityId, occurrenceDate, RoutineLogEntry.ReminderType.IN_APP,
                activity.getRevision(), System.currentTimeMillis()
        );
        if (entry != null) {
            ModuleSettings settings = new ModuleSettings(app);
            ModuleAlarmScheduler scheduler = new ModuleAlarmScheduler(app);
            ModuleNotifier notifier = new ModuleNotifier(app);
            cancelRoutineOccurrenceAlarms(
                    app, scheduler, notifier, activity, occurrenceDate,
                    settings.isRoutineFollowupAfterStartEnabled()
            );
            reconcile(app, ReconcileReason.RESUME);
        }
        return entry;
    }

    public static RoutineLogEntry markRoutineCompleted(
            Context context,
            ModulesRepository repository,
            long activityId,
            String occurrenceDate
    ) {
        Context app = context.getApplicationContext();
        RoutineActivity activity = repository.findRoutineActivityById(activityId);
        if (activity == null || activity.isArchived() || !activity.isActive()) {
            return null;
        }
        RoutineLogEntry entry = repository.completeRoutine(
                activityId, occurrenceDate, RoutineLogEntry.ReminderType.IN_APP,
                activity.getRevision(), System.currentTimeMillis()
        );
        if (entry != null) {
            cancelRoutineOccurrenceAlarms(
                    app, new ModuleAlarmScheduler(app), new ModuleNotifier(app),
                    activity, occurrenceDate, false
            );
            reconcile(app, ReconcileReason.RESUME);
        }
        return entry;
    }

    public static RoutineLogEntry markRoutineRescueCompleted(
            Context context,
            ModulesRepository repository,
            long activityId,
            String occurrenceDate
    ) {
        Context app = context.getApplicationContext();
        RoutineActivity activity = repository.findRoutineActivityById(activityId);
        if (activity == null || activity.isArchived() || !activity.isActive()) {
            return null;
        }
        RoutineLogEntry entry = repository.completeRoutineRescue(
                activityId, occurrenceDate, RoutineLogEntry.ReminderType.IN_APP,
                activity.getRevision(), System.currentTimeMillis()
        );
        if (entry != null) {
            cancelRoutineOccurrenceAlarms(
                    app, new ModuleAlarmScheduler(app), new ModuleNotifier(app),
                    activity, occurrenceDate, false
            );
            reconcile(app, ReconcileReason.RESUME);
        }
        return entry;
    }

    public static RoutineLogEntry markRoutineSkipped(
            Context context,
            ModulesRepository repository,
            long activityId,
            String occurrenceDate
    ) {
        Context app = context.getApplicationContext();
        RoutineActivity activity = repository.findRoutineActivityById(activityId);
        if (activity == null || activity.isArchived() || !activity.isActive()) {
            return null;
        }
        RoutineLogEntry entry = repository.skipRoutine(
                activityId, occurrenceDate, RoutineLogEntry.ReminderType.IN_APP,
                activity.getRevision(), System.currentTimeMillis()
        );
        if (entry != null) {
            cancelRoutineOccurrenceAlarms(
                    app, new ModuleAlarmScheduler(app), new ModuleNotifier(app),
                    activity, occurrenceDate, false
            );
            reconcile(app, ReconcileReason.RESUME);
        }
        return entry;
    }

    public static RoutineLogEntry markRoutinePausedToday(
            Context context,
            ModulesRepository repository,
            long activityId,
            String occurrenceDate
    ) {
        Context app = context.getApplicationContext();
        RoutineActivity activity = repository.findRoutineActivityById(activityId);
        if (activity == null || activity.isArchived() || !activity.isActive()) {
            return null;
        }
        RoutineLogEntry entry = repository.pauseRoutineForDay(
                activityId, occurrenceDate, RoutineLogEntry.ReminderType.IN_APP,
                activity.getRevision(), System.currentTimeMillis()
        );
        if (entry != null) {
            cancelRoutineOccurrenceAlarms(
                    app, new ModuleAlarmScheduler(app), new ModuleNotifier(app),
                    activity, occurrenceDate, false
            );
            reconcile(app, ReconcileReason.RESUME);
        }
        return entry;
    }

    public static RoutineDayStatus.PendingSnooze snoozeRoutine(
            Context context,
            ModulesRepository repository,
            long activityId,
            String occurrenceDate
    ) {
        Context app = context.getApplicationContext();
        RoutineActivity activity = repository.findRoutineActivityById(activityId);
        if (activity == null || activity.isArchived() || !activity.isActive()) {
            return null;
        }
        long nowWall = System.currentTimeMillis();
        long nowElapsed = SystemClock.elapsedRealtime();
        long delayMillis = routineSnoozeDelayMillis(app);
        RoutineDayStatus.PendingSnooze pending = repository.snoozeRoutine(
                activityId, occurrenceDate, RoutineLogEntry.ReminderType.IN_APP,
                activity.getRevision(), nowWall, nowElapsed, delayMillis,
                nowWall - nowElapsed, BootInfo.currentBootCount(app)
        );
        if (pending != null) {
            ModuleAlarmScheduler scheduler = new ModuleAlarmScheduler(app);
            ModuleNotifier notifier = new ModuleNotifier(app);
            scheduleRoutineAlarm(
                    scheduler, ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE_ALARM,
                    activity, occurrenceDate, pending.getTriggerElapsedRealtime()
            );
            notifier.cancelRoutine(activityId, occurrenceDate);
        }
        return pending;
    }

    public static void cancelRoutineOccurrenceAlarms(
            Context context,
            ModuleAlarmScheduler scheduler,
            ModuleNotifier notifier,
            RoutineActivity activity,
            String occurrenceDate,
            boolean keepFollowup
    ) {
        String[] actions = keepFollowup
                ? new String[]{
                        ModuleReminderReceiver.ACTION_ROUTINE_START,
                        ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE_ALARM
                }
                : new String[]{
                        ModuleReminderReceiver.ACTION_ROUTINE_START,
                        ModuleReminderReceiver.ACTION_ROUTINE_FOLLOWUP,
                        ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE_ALARM
                };
        for (String action : actions) {
            Intent intent = ModuleReminderReceiver.routineIntent(
                    context, action, activity.getId(), occurrenceDate,
                    activity.getTitle(), activity.getFirstStep(), activity.getRescueStep(),
                    activity.getRevision()
            );
            scheduler.cancel(action + ":" + activity.getId() + ":" + occurrenceDate, intent);
        }
        notifier.cancelRoutine(activity.getId(), occurrenceDate);
    }

    private static void reconcileRoutine(
            ModulesRepository repository,
            ModuleAlarmScheduler scheduler,
            long now,
            boolean followupAfterStartEnabled
    ) {
        TimeZone zone = TimeZone.getDefault();
        for (RoutineActivity activity : repository.findActiveRoutineActivities()) {
            long start = RoutineScheduleCalculator.nextOccurrence(activity, now, zone);
            String startDate = RoutineScheduleCalculator.occurrenceDate(start, zone);
            if (canNotifyRoutineStart(repository, activity, startDate)) {
                scheduleRoutineAlarm(
                        scheduler, ModuleReminderReceiver.ACTION_ROUTINE_START,
                        activity, startDate, start
                );
            }

            long followup = RoutineScheduleCalculator.nextFollowUpOccurrence(
                    activity.getWeekday(), activity.getStartMinutes(),
                    activity.getFollowupMinutes(), now, zone
            );
            long followupStart = followup - activity.getFollowupMinutes() * 60_000L;
            String followupDate = RoutineScheduleCalculator.occurrenceDate(followupStart, zone);
            if (canNotifyRoutineFollowup(
                    repository, activity, followupDate, followupAfterStartEnabled
            )) {
                scheduleRoutineAlarm(
                        scheduler, ModuleReminderReceiver.ACTION_ROUTINE_FOLLOWUP,
                        activity, followupDate, followup
                );
            }
        }
    }

    private static boolean canNotifyRoutineStart(
            ModulesRepository repository,
            RoutineActivity activity,
            String occurrenceDate
    ) {
        RoutineDayStatus status = repository.findRoutineDayStatus(activity.getId(), occurrenceDate);
        return status != null && status.canNotifyStart();
    }

    private static boolean canNotifyRoutineFollowup(
            ModulesRepository repository,
            RoutineActivity activity,
            String occurrenceDate,
            boolean followupAfterStartEnabled
    ) {
        RoutineDayStatus status = repository.findRoutineDayStatus(activity.getId(), occurrenceDate);
        return status != null && status.canNotifyFollowup(followupAfterStartEnabled);
    }

    private static void scheduleRoutineAlarm(
            ModuleAlarmScheduler scheduler,
            String action,
            RoutineActivity activity,
            String occurrenceDate,
            long triggerAt
    ) {
        Intent intent = ModuleReminderReceiver.routineIntent(
                scheduler.getContext(), action, activity.getId(), occurrenceDate,
                activity.getTitle(), activity.getFirstStep(), activity.getRescueStep(),
                activity.getRevision()
        );
        String key = action + ":" + activity.getId() + ":" + occurrenceDate;
        if (ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE_ALARM.equals(action)) {
            scheduler.scheduleElapsed(key, triggerAt, intent);
        } else {
            scheduler.schedule(key, triggerAt, intent);
        }
    }

    private static void reconcileRoutineSnoozes(
            ModulesRepository repository,
            ModuleAlarmScheduler scheduler,
            long now,
            long elapsed,
            int bootCount,
            boolean sameBoot,
            boolean newBoot
    ) {
        for (RoutineDayStatus.PendingSnooze original : repository.findPendingRoutineSnoozes()) {
            RoutineDayStatus.PendingSnooze pending = original;
            SnoozeTiming.Result timing = SnoozeTiming.reconcile(
                    pending.getTriggerElapsedRealtime(), pending.getReminderScheduledFor(),
                    pending.getBootReference(), pending.getBootCount(), now, elapsed,
                    bootCount, sameBoot, newBoot
            );
            if (timing.getTriggerElapsedRealtime() != pending.getTriggerElapsedRealtime()
                    || timing.getBootReference() != pending.getBootReference()
                    || timing.getBootCount() != pending.getBootCount()) {
                pending = pending.withTiming(
                        timing.getTriggerElapsedRealtime(), timing.getBootReference(),
                        timing.getBootCount()
                );
                repository.updatePendingRoutineSnoozeTiming(pending);
            }
            RoutineActivity activity = repository.findRoutineActivityById(pending.getActivityId());
            if (activity != null && !activity.isArchived() && activity.isActive()) {
                scheduleRoutineAlarm(
                        scheduler, ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE_ALARM,
                        activity, pending.getOccurrenceDate(), pending.getTriggerElapsedRealtime()
                );
            }
        }
    }

    private static void reconcileEvaluations(
            ModulesRepository repository,
            ModuleAlarmScheduler scheduler,
            long now
    ) {
        for (Evaluation evaluation : repository.findActiveEvaluations()) {
            if (evaluation.isCompleted()) {
                for (EvaluationReminder reminder : repository.findEvaluationReminders(evaluation.getId())) {
                    scheduler.cancel(
                            reminder.getReminderKey(),
                            evaluationIntent(scheduler, repository, evaluation, reminder)
                    );
                }
                continue;
            }
            repository.ensureEvaluationReminders(evaluation);
            for (EvaluationReminder reminder : repository.findEvaluationReminders(evaluation.getId())) {
                Intent intent = evaluationIntent(scheduler, repository, evaluation, reminder);
                if (reminder.isFired()
                        || reminder.getRevision() != evaluation.getRevision()
                        || reminder.getScheduledFor() <= now) {
                    scheduler.cancel(reminder.getReminderKey(), intent);
                    continue;
                }
                scheduler.schedule(reminder.getReminderKey(), reminder.getScheduledFor(), intent);
            }
        }
    }

    private static Intent evaluationIntent(
            ModuleAlarmScheduler scheduler,
            ModulesRepository repository,
            Evaluation evaluation,
            EvaluationReminder reminder
    ) {
        EvaluationMilestone nextStep = repository.findNextPendingMilestone(evaluation.getId());
        String nextStepTitle = nextStep == null ? null : nextStep.getTitle();
        return ModuleReminderReceiver.evaluationIntent(
                scheduler.getContext(), evaluation.getId(), reminder.getReminderKey(),
                evaluation.getRevision(), evaluation.getTitle(),
                EvaluationMessageFactory.create(evaluation, reminder.getDaysBefore(), nextStepTitle),
                evaluation.getType().name(), reminder.getDaysBefore()
        );
    }

    public static void cancelRoutineActivity(
            Context context,
            ModulesRepository repository,
            ModuleAlarmScheduler scheduler,
            ModuleNotifier notifier,
            RoutineActivity activity
    ) {
        TimeZone zone = TimeZone.getDefault();
        long now = System.currentTimeMillis();
        cancelRoutineOccurrenceAlarms(context, scheduler, notifier, activity,
                RoutineScheduleCalculator.occurrenceDate(now, zone), false);
        long next = RoutineScheduleCalculator.nextOccurrence(activity, now, zone);
        cancelRoutineOccurrenceAlarms(context, scheduler, notifier, activity,
                RoutineScheduleCalculator.occurrenceDate(next, zone), false);
        long followup = RoutineScheduleCalculator.nextFollowUpOccurrence(
                activity.getWeekday(), activity.getStartMinutes(),
                activity.getFollowupMinutes(), now, zone
        );
        cancelRoutineOccurrenceAlarms(context, scheduler, notifier, activity,
                RoutineScheduleCalculator.occurrenceDate(
                        followup - activity.getFollowupMinutes() * 60_000L, zone
                ), false);
        for (RoutineDayStatus.PendingSnooze pending : repository.findPendingRoutineSnoozes()) {
            if (pending.getActivityId() == activity.getId()) {
                cancelRoutineOccurrenceAlarms(
                        context, scheduler, notifier, activity, pending.getOccurrenceDate(), false
                );
                repository.deletePendingRoutineSnooze(activity.getId(), pending.getOccurrenceDate());
            }
        }
    }

    public static void cancelEvaluation(
            Context context,
            ModulesRepository repository,
            ModuleAlarmScheduler scheduler,
            ModuleNotifier notifier,
            Evaluation evaluation
    ) {
        for (EvaluationReminder reminder : repository.findEvaluationReminders(evaluation.getId())) {
            Intent intent = evaluationIntent(scheduler, repository, evaluation, reminder);
            scheduler.cancel(reminder.getReminderKey(), intent);
            Intent snoozeIntent = ModuleReminderReceiver.evaluationActionIntent(
                    context, ModuleReminderReceiver.ACTION_EVALUATION_SNOOZE_ALARM,
                    evaluation.getId(), reminder.getReminderKey(), evaluation.getRevision(),
                    evaluation.getTitle(), "", evaluation.getType().name(), reminder.getDaysBefore()
            );
            scheduler.cancel("eval_snooze:" + reminder.getReminderKey(), snoozeIntent);
            notifier.cancelEvaluation(reminder.getReminderKey());
        }
    }

    private static void cancelAllRoutine(
            ModulesRepository repository,
            ModuleAlarmScheduler scheduler,
            ModuleNotifier notifier
    ) {
        for (RoutineActivity activity : repository.findRoutineActivities()) {
            cancelRoutineActivity(scheduler.getContext(), repository, scheduler, notifier, activity);
        }
        notifier.cancelArea("ROUTINE");
    }

    private static void cancelAllEvaluations(
            ModulesRepository repository,
            ModuleAlarmScheduler scheduler,
            ModuleNotifier notifier
    ) {
        for (Evaluation evaluation : repository.findEvaluations()) {
            cancelEvaluation(scheduler.getContext(), repository, scheduler, notifier, evaluation);
        }
        notifier.cancelArea("EVALUATIONS");
    }
}
