package com.liroureminder.reminders;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;

import com.liroureminder.data.ModulesRepository;
import com.liroureminder.model.Evaluation;
import com.liroureminder.model.EvaluationReminder;
import com.liroureminder.model.RoutineActivity;
import com.liroureminder.model.RoutineDayStatus;
import com.liroureminder.model.RoutineLogEntry;
import com.liroureminder.receivers.ModuleReminderReceiver;

import java.util.List;
import java.util.TimeZone;

public final class ModuleReminderCoordinator {
    public static final long ROUTINE_SNOOZE_DELAY = 10L * 60L * 1000L;

    private ModuleReminderCoordinator() {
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
                reconcileRoutine(repository, scheduler, now);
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

    private static void reconcileRoutine(
            ModulesRepository repository,
            ModuleAlarmScheduler scheduler,
            long now
    ) {
        TimeZone zone = TimeZone.getDefault();
        for (RoutineActivity activity : repository.findActiveRoutineActivities()) {
            long start = RoutineScheduleCalculator.nextOccurrence(activity, now, zone);
            String startDate = RoutineScheduleCalculator.occurrenceDate(start, zone);
            if (canNotifyRoutine(repository, activity, startDate)) {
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
            if (canNotifyRoutine(repository, activity, followupDate)) {
                scheduleRoutineAlarm(
                        scheduler, ModuleReminderReceiver.ACTION_ROUTINE_FOLLOWUP,
                        activity, followupDate, followup
                );
            }
        }
    }

    private static boolean canNotifyRoutine(
            ModulesRepository repository,
            RoutineActivity activity,
            String occurrenceDate
    ) {
        RoutineDayStatus status = repository.findRoutineDayStatus(activity.getId(), occurrenceDate);
        return status != null && !status.isStarted() && !status.isCompleted();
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
                activity.getTitle(), activity.getFirstStep(), activity.getRevision()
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
            if (activity != null) {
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
            repository.ensureEvaluationReminders(evaluation);
            for (EvaluationReminder reminder : repository.findEvaluationReminders(evaluation.getId())) {
                Intent intent = evaluationIntent(scheduler, evaluation, reminder);
                if (reminder.isFired() || reminder.getScheduledFor() <= now) {
                    scheduler.cancel(reminder.getReminderKey(), intent);
                    continue;
                }
                scheduler.schedule(reminder.getReminderKey(), reminder.getScheduledFor(), intent);
            }
        }
    }

    private static Intent evaluationIntent(
            ModuleAlarmScheduler scheduler,
            Evaluation evaluation,
            EvaluationReminder reminder
    ) {
        return ModuleReminderReceiver.evaluationIntent(
                scheduler.getContext(), evaluation.getId(), reminder.getReminderKey(),
                evaluation.getRevision(), evaluation.getTitle(),
                EvaluationMessageFactory.create(evaluation, reminder.getDaysBefore()),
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
        cancelRoutineOccurrence(context, scheduler, notifier, activity,
                RoutineScheduleCalculator.occurrenceDate(now, zone));
        long next = RoutineScheduleCalculator.nextOccurrence(activity, now, zone);
        cancelRoutineOccurrence(context, scheduler, notifier, activity,
                RoutineScheduleCalculator.occurrenceDate(next, zone));
        long followup = RoutineScheduleCalculator.nextFollowUpOccurrence(
                activity.getWeekday(), activity.getStartMinutes(),
                activity.getFollowupMinutes(), now, zone
        );
        cancelRoutineOccurrence(context, scheduler, notifier, activity,
                RoutineScheduleCalculator.occurrenceDate(
                        followup - activity.getFollowupMinutes() * 60_000L, zone
                ));
        for (RoutineDayStatus.PendingSnooze pending : repository.findPendingRoutineSnoozes()) {
            if (pending.getActivityId() == activity.getId()) {
                repository.deletePendingRoutineSnooze(activity.getId(), pending.getOccurrenceDate());
            }
        }
    }

    private static void cancelRoutineOccurrence(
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

    public static void cancelEvaluation(
            Context context,
            ModulesRepository repository,
            ModuleAlarmScheduler scheduler,
            ModuleNotifier notifier,
            Evaluation evaluation
    ) {
        for (EvaluationReminder reminder : repository.findEvaluationReminders(evaluation.getId())) {
            scheduler.cancel(reminder.getReminderKey(), evaluationIntent(scheduler, evaluation, reminder));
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
