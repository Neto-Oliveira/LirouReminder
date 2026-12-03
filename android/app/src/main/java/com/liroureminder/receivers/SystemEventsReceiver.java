package com.liroureminder.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.util.Log;

import com.liroureminder.data.MedicationRepository;
import com.liroureminder.model.DoseOccurrence;
import com.liroureminder.model.Medication;
import com.liroureminder.model.OccurrenceState;
import com.liroureminder.model.PendingSnooze;
import com.liroureminder.reminders.BootInfo;
import com.liroureminder.reminders.MedicationAlarmScheduler;
import com.liroureminder.reminders.ModuleReminderCoordinator;
import com.liroureminder.reminders.ModuleSettings;
import com.liroureminder.reminders.ReconcileReason;
import com.liroureminder.reminders.ReminderExecution;
import com.liroureminder.reminders.SnoozeTiming;

public final class SystemEventsReceiver extends BroadcastReceiver {
    private static final String TAG = "SystemEventsReceiver";
    private static final String ACTION_EXACT_PERMISSION_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED";

    @Override
    public void onReceive(Context context, Intent intent) {
        ReconcileReason reason = reasonForAction(intent == null ? null : intent.getAction());
        if (reason == null) {
            return;
        }

        BroadcastReceiver.PendingResult pendingResult = goAsync();
        ReminderExecution.execute(() -> {
            try {
                synchronized (ReminderExecution.LOCK) {
                    reconcile(context.getApplicationContext(), reason);
                }
            } catch (RuntimeException exception) {
                Log.e(TAG, "Falha ao reagendar os lembretes.", exception);
            } finally {
                pendingResult.finish();
            }
        });
    }

    private static ReconcileReason reasonForAction(String action) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            return ReconcileReason.BOOT;
        }
        if (Intent.ACTION_TIME_CHANGED.equals(action)) {
            return ReconcileReason.TIME_SET;
        }
        if (Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            return ReconcileReason.TIMEZONE_CHANGED;
        }
        if (ACTION_EXACT_PERMISSION_CHANGED.equals(action)) {
            return ReconcileReason.EXACT_PERMISSION_CHANGED;
        }
        return null;
    }

    public static void reconcile(Context context, ReconcileReason reason) {
        long nowWall = System.currentTimeMillis();
        long nowElapsed = SystemClock.elapsedRealtime();
        int currentBootCount = BootInfo.currentBootCount(context);
        boolean definitelyNewBoot = reason == ReconcileReason.BOOT;
        boolean definitelySameBoot = reason == ReconcileReason.TIME_SET
                || reason == ReconcileReason.TIMEZONE_CHANGED
                || reason == ReconcileReason.EXACT_PERMISSION_CHANGED;

        try (MedicationRepository repository = new MedicationRepository(context)) {
            MedicationAlarmScheduler scheduler = new MedicationAlarmScheduler(context);
            ModuleSettings moduleSettings = new ModuleSettings(context);
            if (!moduleSettings.isMedicationEnabled()) {
                for (Medication medication : repository.findAll()) {
                    for (long occurrence : repository.findOccurrenceTimes(medication.getId())) {
                        scheduler.cancelBase(medication.getId(), occurrence);
                        scheduler.cancelSnooze(medication.getId(), occurrence);
                    }
                }
                for (PendingSnooze pending : repository.findPendingSnoozes()) {
                    scheduler.cancelSnooze(
                            pending.getMedicationId(), pending.getOccurrenceScheduledFor()
                    );
                    repository.deletePendingSnooze(pending.getReminderKey());
                }
                new com.liroureminder.reminders.MedicationNotifier(context).cancelAll();
                ModuleReminderCoordinator.reconcile(context, reason);
                return;
            }

            for (Medication medication : repository.findActive()) {
                try {
                    DoseOccurrence next = repository.ensureNextOccurrence(medication, nowWall, true);
                    if (next != null && next.getState() == OccurrenceState.PENDING) {
                        scheduler.scheduleBase(next);
                    }
                } catch (RuntimeException exception) {
                    Log.e(TAG, "Falha ao reagendar " + medication.getId(), exception);
                }
            }

            for (PendingSnooze original : repository.findPendingSnoozes()) {
                PendingSnooze pending = original;
                try {
                    if (!repository.isReminderValid(
                            pending.getMedicationId(), pending.getOccurrenceScheduledFor(),
                            pending.getScheduleRevision()
                    )) {
                        repository.deletePendingSnooze(pending.getReminderKey());
                        continue;
                    }

                    SnoozeTiming.Result timing = SnoozeTiming.reconcile(
                            pending.getTriggerElapsedRealtime(),
                            pending.getReminderScheduledFor(),
                            pending.getBootReference(),
                            pending.getBootCount(),
                            nowWall,
                            nowElapsed,
                            currentBootCount,
                            definitelySameBoot,
                            definitelyNewBoot
                    );
                    if (timing.getTriggerElapsedRealtime() != pending.getTriggerElapsedRealtime()
                            || timing.getBootReference() != pending.getBootReference()
                            || timing.getBootCount() != pending.getBootCount()) {
                        pending = pending.withTiming(
                                timing.getTriggerElapsedRealtime(),
                                timing.getBootReference(),
                                timing.getBootCount()
                        );
                        repository.updatePendingSnoozeTiming(pending);
                    }
                    scheduler.scheduleSnooze(pending);
                } catch (RuntimeException exception) {
                    Log.e(TAG, "Falha ao restaurar adiamento " + pending.getReminderKey(), exception);
                }
            }
            ModuleReminderCoordinator.reconcile(context, reason);
        }
    }
}
