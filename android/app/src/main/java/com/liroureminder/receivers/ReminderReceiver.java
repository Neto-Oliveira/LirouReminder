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
import com.liroureminder.reminders.MedicationNotifier;
import com.liroureminder.reminders.ModuleSettings;
import com.liroureminder.reminders.ReminderExecution;

public final class ReminderReceiver extends BroadcastReceiver {
    public static final String ACTION_SHOW_BASE = "com.liroureminder.action.SHOW_BASE";
    public static final String ACTION_SHOW_SNOOZE = "com.liroureminder.action.SHOW_SNOOZE";
    public static final String ACTION_TAKE = "com.liroureminder.action.TAKE";
    public static final String ACTION_SNOOZE = "com.liroureminder.action.SNOOZE";

    public static final String EXTRA_MEDICATION_ID = "medication_id";
    public static final String EXTRA_OCCURRENCE_SCHEDULED_FOR = "occurrence_scheduled_for";
    public static final String EXTRA_REMINDER_SCHEDULED_FOR = "reminder_scheduled_for";
    public static final String EXTRA_SCHEDULE_REVISION = "schedule_revision";
    public static final String EXTRA_REMINDER_KEY = "reminder_key";

    private static final String TAG = "ReminderReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        BroadcastReceiver.PendingResult pendingResult = goAsync();
        ReminderExecution.execute(() -> {
            try {
                synchronized (ReminderExecution.LOCK) {
                    handle(context.getApplicationContext(), intent);
                }
            } catch (RuntimeException exception) {
                Log.e(TAG, "Falha ao processar a ação do lembrete.", exception);
            } finally {
                pendingResult.finish();
            }
        });
    }

    private static void handle(Context context, Intent intent) {
        long medicationId = intent.getLongExtra(EXTRA_MEDICATION_ID, -1L);
        if (medicationId <= 0L) {
            return;
        }

        long occurrenceScheduledFor = intent.getLongExtra(
                EXTRA_OCCURRENCE_SCHEDULED_FOR,
                intent.getLongExtra(EXTRA_REMINDER_SCHEDULED_FOR, System.currentTimeMillis())
        );
        long reminderScheduledFor = intent.getLongExtra(
                EXTRA_REMINDER_SCHEDULED_FOR, occurrenceScheduledFor
        );

        MedicationAlarmScheduler scheduler = new MedicationAlarmScheduler(context);
        MedicationNotifier notifier = new MedicationNotifier(context);
        if (!new ModuleSettings(context).isMedicationEnabled()) {
            scheduler.cancelBase(medicationId, occurrenceScheduledFor);
            scheduler.cancelSnooze(medicationId, occurrenceScheduledFor);
            notifier.cancelOccurrence(medicationId, occurrenceScheduledFor);
            return;
        }
        try (MedicationRepository repository = new MedicationRepository(context)) {
            Medication medication = repository.findById(medicationId);
            if (medication == null || !medication.isActive()) {
                scheduler.cancelBase(medicationId, occurrenceScheduledFor);
                scheduler.cancelSnooze(medicationId, occurrenceScheduledFor);
                notifier.cancelOccurrence(medicationId, occurrenceScheduledFor);
                return;
            }

            String action = intent.getAction();
            long revision = intent.getLongExtra(EXTRA_SCHEDULE_REVISION, medication.getScheduleRevision());
            if (revision != medication.getScheduleRevision()) {
                notifier.cancelOccurrence(medicationId, occurrenceScheduledFor);
                return;
            }

            if (ACTION_SHOW_BASE.equals(action)) {
                showBase(repository, scheduler, notifier, medication, occurrenceScheduledFor, revision);
            } else if (ACTION_SHOW_SNOOZE.equals(action)) {
                showSnooze(
                        repository, scheduler, notifier, medication, occurrenceScheduledFor,
                        revision, intent.getStringExtra(EXTRA_REMINDER_KEY)
                );
            } else if (ACTION_TAKE.equals(action)) {
                take(
                        repository, scheduler, notifier, medication, occurrenceScheduledFor,
                        reminderScheduledFor, revision
                );
            } else if (ACTION_SNOOZE.equals(action)) {
                snooze(
                        context, repository, scheduler, notifier, medication, occurrenceScheduledFor,
                        reminderScheduledFor, revision
                );
            }
        }
    }

    private static void showBase(
            MedicationRepository repository,
            MedicationAlarmScheduler scheduler,
            MedicationNotifier notifier,
            Medication medication,
            long occurrenceScheduledFor,
            long revision
    ) {
        DoseOccurrence occurrence = repository.ensureOccurrence(medication, occurrenceScheduledFor);
        if (occurrence == null || occurrence.getState() != OccurrenceState.PENDING) {
            scheduler.cancelBase(medication.getId(), occurrenceScheduledFor);
            scheduler.cancelSnooze(medication.getId(), occurrenceScheduledFor);
            notifier.cancelOccurrence(medication.getId(), occurrenceScheduledFor);
            return;
        }
        notifier.show(medication, occurrenceScheduledFor, occurrenceScheduledFor, revision, false);
        scheduleNext(repository, scheduler, medication);
    }

    private static void showSnooze(
            MedicationRepository repository,
            MedicationAlarmScheduler scheduler,
            MedicationNotifier notifier,
            Medication medication,
            long occurrenceScheduledFor,
            long revision,
            String reminderKey
    ) {
        if (reminderKey == null) {
            return;
        }
        PendingSnooze pending = repository.consumePendingSnooze(
                reminderKey, medication.getId(), occurrenceScheduledFor, revision
        );
        if (pending == null) {
            return;
        }
        notifier.show(
                medication, occurrenceScheduledFor, pending.getReminderScheduledFor(), revision, true
        );
        scheduleNext(repository, scheduler, medication);
    }

    private static void take(
            MedicationRepository repository,
            MedicationAlarmScheduler scheduler,
            MedicationNotifier notifier,
            Medication medication,
            long occurrenceScheduledFor,
            long reminderScheduledFor,
            long revision
    ) {
        boolean changed = repository.takeOccurrence(
                medication.getId(), occurrenceScheduledFor, reminderScheduledFor, revision,
                System.currentTimeMillis()
        );
        if (!changed) {
            notifier.cancelOccurrence(medication.getId(), occurrenceScheduledFor);
            return;
        }
        scheduler.cancelBase(medication.getId(), occurrenceScheduledFor);
        scheduler.cancelSnooze(medication.getId(), occurrenceScheduledFor);
        notifier.cancelOccurrence(medication.getId(), occurrenceScheduledFor);
        scheduleNext(repository, scheduler, medication);
    }

    private static void snooze(
            Context context,
            MedicationRepository repository,
            MedicationAlarmScheduler scheduler,
            MedicationNotifier notifier,
            Medication medication,
            long occurrenceScheduledFor,
            long reminderScheduledFor,
            long revision
    ) {
        long nowWall = System.currentTimeMillis();
        long nowElapsed = SystemClock.elapsedRealtime();
        PendingSnooze pending = repository.snoozeOccurrence(
                medication.getId(), occurrenceScheduledFor, reminderScheduledFor, revision,
                nowWall, nowElapsed, MedicationAlarmScheduler.SNOOZE_DELAY_MILLIS,
                nowWall - nowElapsed, BootInfo.currentBootCount(context)
        );
        if (pending == null) {
            return;
        }
        notifier.cancelOccurrence(medication.getId(), occurrenceScheduledFor);
        scheduler.scheduleSnooze(pending);
    }

    private static void scheduleNext(
            MedicationRepository repository,
            MedicationAlarmScheduler scheduler,
            Medication medication
    ) {
        DoseOccurrence next = repository.ensureNextOccurrence(
                medication, System.currentTimeMillis(), true
        );
        if (next != null && next.getState() == OccurrenceState.PENDING) {
            scheduler.scheduleBase(next);
        }
    }
}
