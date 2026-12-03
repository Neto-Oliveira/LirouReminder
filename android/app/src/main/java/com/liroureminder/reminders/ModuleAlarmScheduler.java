package com.liroureminder.reminders;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public final class ModuleAlarmScheduler {
    private final Context context;
    private final AlarmManager alarmManager;

    public ModuleAlarmScheduler(Context context) {
        this.context = context.getApplicationContext();
        alarmManager = (AlarmManager) this.context.getSystemService(Context.ALARM_SERVICE);
    }

    public void schedule(String key, long triggerAt, Intent intent) {
        scheduleAt(AlarmManager.RTC_WAKEUP, key, triggerAt, intent);
    }

    public void scheduleElapsed(String key, long triggerElapsed, Intent intent) {
        scheduleAt(AlarmManager.ELAPSED_REALTIME_WAKEUP, key, triggerElapsed, intent);
    }

    private void scheduleAt(int type, String key, long triggerAt, Intent intent) {
        PendingIntent operation = PendingIntent.getBroadcast(
                context, ModuleRequestCodes.alarm(key), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        alarmManager.cancel(operation);
        if (canScheduleExactAlarms()) {
            try {
                alarmManager.setExactAndAllowWhileIdle(type, triggerAt, operation);
                return;
            } catch (SecurityException ignored) {
                // A permissão pode mudar entre a verificação e o agendamento.
            }
        }
        alarmManager.setAndAllowWhileIdle(type, triggerAt, operation);
    }

    public void cancel(String key, Intent intent) {
        PendingIntent operation = PendingIntent.getBroadcast(
                context, ModuleRequestCodes.alarm(key), intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE
        );
        if (operation != null) {
            alarmManager.cancel(operation);
            operation.cancel();
        }
    }

    public boolean canScheduleExactAlarms() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms();
    }

    public Context getContext() {
        return context;
    }
}
