package com.liroureminder.reminders;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

import com.liroureminder.model.DoseOccurrence;
import com.liroureminder.model.PendingSnooze;
import com.liroureminder.receivers.ReminderReceiver;

public final class MedicationAlarmScheduler {
    public static final long SNOOZE_DELAY_MILLIS = 10L * 60L * 1000L;

    private final Context context;
    private final AlarmManager alarmManager;

    public MedicationAlarmScheduler(Context context) {
        this.context = context.getApplicationContext();
        alarmManager = (AlarmManager) this.context.getSystemService(Context.ALARM_SERVICE);
    }

    public void scheduleBase(DoseOccurrence occurrence) {
        Intent intent = baseIntent(
                occurrence.getMedicationId(), occurrence.getOccurrenceScheduledFor()
        );
        intent.putExtra(
                ReminderReceiver.EXTRA_SCHEDULE_REVISION, occurrence.getScheduleRevision()
        );
        PendingIntent operation = PendingIntent.getBroadcast(
                context,
                ReminderRequestCodes.baseAlarm(
                        occurrence.getMedicationId(), occurrence.getOccurrenceScheduledFor()
                ),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        setAlarm(
                AlarmManager.RTC_WAKEUP, occurrence.getOccurrenceScheduledFor(), operation
        );
    }

    public void scheduleSnooze(PendingSnooze pending) {
        Intent intent = snoozeIntent(pending.getMedicationId(), pending.getOccurrenceScheduledFor());
        intent.putExtra(ReminderReceiver.EXTRA_REMINDER_KEY, pending.getReminderKey());
        intent.putExtra(ReminderReceiver.EXTRA_REMINDER_SCHEDULED_FOR, pending.getReminderScheduledFor());
        intent.putExtra(ReminderReceiver.EXTRA_SCHEDULE_REVISION, pending.getScheduleRevision());
        PendingIntent operation = PendingIntent.getBroadcast(
                context,
                ReminderRequestCodes.snoozeAlarm(
                        pending.getMedicationId(), pending.getOccurrenceScheduledFor()
                ),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        setAlarm(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                pending.getTriggerElapsedRealtime(),
                operation
        );
    }

    private void setAlarm(int type, long triggerAt, PendingIntent operation) {
        alarmManager.cancel(operation);
        if (canScheduleExactAlarms()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(type, triggerAt, operation);
                return;
            } catch (SecurityException ignored) {
                // A permissão pode ser revogada entre a consulta e o agendamento.
            }
        }
        alarmManager.setAndAllowWhileIdle(type, triggerAt, operation);
    }

    public boolean canScheduleExactAlarms() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms();
    }

    /** Retorna o intervalo de adiamento configurado em {@link ModuleSettings} (padrão 10 min). */
    public long getSnoozeDelayMillis() {
        return snoozeDelayMillis(context);
    }

    public static long snoozeDelayMillis(Context context) {
        if (context == null) {
            return SNOOZE_DELAY_MILLIS;
        }
        return new ModuleSettings(context).getSnoozeDelayMillis();
    }

    public void cancelBase(long medicationId, long occurrenceScheduledFor) {
        cancel(
                baseIntent(medicationId, occurrenceScheduledFor),
                ReminderRequestCodes.baseAlarm(medicationId, occurrenceScheduledFor)
        );
    }

    public void cancelSnooze(long medicationId, long occurrenceScheduledFor) {
        cancel(
                snoozeIntent(medicationId, occurrenceScheduledFor),
                ReminderRequestCodes.snoozeAlarm(medicationId, occurrenceScheduledFor)
        );
    }

    private void cancel(Intent intent, int requestCode) {
        PendingIntent operation = PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
        );
        if (operation != null) {
            alarmManager.cancel(operation);
            operation.cancel();
        }
    }

    private Intent baseIntent(long medicationId, long occurrenceScheduledFor) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ReminderReceiver.ACTION_SHOW_BASE);
        intent.setData(Uri.parse(
                "liroureminder://base/" + medicationId + "/" + occurrenceScheduledFor
        ));
        intent.putExtra(ReminderReceiver.EXTRA_MEDICATION_ID, medicationId);
        intent.putExtra(ReminderReceiver.EXTRA_OCCURRENCE_SCHEDULED_FOR, occurrenceScheduledFor);
        return intent;
    }

    private Intent snoozeIntent(long medicationId, long occurrenceScheduledFor) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(ReminderReceiver.ACTION_SHOW_SNOOZE);
        intent.setData(Uri.parse(
                "liroureminder://snooze/" + medicationId + "/" + occurrenceScheduledFor
        ));
        intent.putExtra(ReminderReceiver.EXTRA_MEDICATION_ID, medicationId);
        intent.putExtra(ReminderReceiver.EXTRA_OCCURRENCE_SCHEDULED_FOR, occurrenceScheduledFor);
        return intent;
    }
}
