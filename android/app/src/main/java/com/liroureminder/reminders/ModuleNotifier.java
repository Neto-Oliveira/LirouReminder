package com.liroureminder.reminders;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import com.liroureminder.R;
import com.liroureminder.receivers.ModuleReminderReceiver;

public final class ModuleNotifier {
    public static final String ROUTINE_CHANNEL = "routine_reminders";
    public static final String EVALUATION_CHANNEL = "evaluation_reminders";
    private static final String TAG = "ModuleNotifier";
    private static final long[] VIBRATION_PATTERN = {0L, 180L, 120L, 180L};

    private final Context context;
    private final NotificationManager manager;

    public ModuleNotifier(Context context) {
        this.context = context.getApplicationContext();
        manager = (NotificationManager) this.context.getSystemService(Context.NOTIFICATION_SERVICE);
    }

    public void createChannels() {
        createChannel(
                ROUTINE_CHANNEL, R.string.routine_channel_name,
                R.string.routine_channel_description
        );
        createChannel(
                EVALUATION_CHANNEL, R.string.evaluation_channel_name,
                R.string.evaluation_channel_description
        );
    }

    private void createChannel(String id, int nameRes, int descriptionRes) {
        NotificationChannel channel = new NotificationChannel(
                id, context.getString(nameRes), NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription(context.getString(descriptionRes));
        channel.enableVibration(true);
        channel.setVibrationPattern(VIBRATION_PATTERN);
        Uri sound = Uri.parse(
                ContentResolver.SCHEME_ANDROID_RESOURCE + "://" + context.getPackageName()
                        + "/raw/lirou_chime"
        );
        channel.setSound(
                sound,
                new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
        );
        manager.createNotificationChannel(channel);
    }

    public void showRoutine(
            long activityId,
            String occurrenceDate,
            String title,
            String firstStep,
            long revision,
            boolean followup,
            boolean snoozed
    ) {
        showRoutine(
                activityId, occurrenceDate, title, firstStep, null, revision,
                followup, snoozed, false
        );
    }

    public void showRoutine(
            long activityId,
            String occurrenceDate,
            String title,
            String firstStep,
            String rescueStep,
            long revision,
            boolean followup,
            boolean snoozed,
            boolean alreadyStarted
    ) {
        createChannels();
        if (!areNotificationsAllowed(ROUTINE_CHANNEL)) {
            return;
        }
        String key = routineKey(activityId, occurrenceDate);
        String sourceType = snoozed ? "SNOOZE" : (followup ? "FOLLOWUP" : "START");
        String heading;
        if (snoozed) {
            heading = context.getString(R.string.routine_notification_snoozed, title);
        } else if (followup && alreadyStarted) {
            heading = context.getString(R.string.routine_notification_checkin_started, title);
        } else if (followup) {
            heading = context.getString(R.string.routine_notification_followup, title);
        } else {
            heading = context.getString(R.string.routine_notification_start, title);
        }

        String text = buildRoutineBody(firstStep, rescueStep, followup, alreadyStarted);
        int snoozeMinutes = new ModuleSettings(context).getSnoozeMinutes();
        String snoozeLabel = context.getString(
                R.string.routine_action_snooze_minutes, snoozeMinutes
        );

        Notification.Builder builder = baseBuilder(ROUTINE_CHANNEL)
                .setContentTitle(heading)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setSmallIcon(R.drawable.ic_notification_routine)
                .setContentIntent(openApp(key, "ROUTINE"));

        if (followup && !snoozed) {
            if (alreadyStarted) {
                addRoutineAction(
                        builder, key, ModuleReminderReceiver.ACTION_ROUTINE_COMPLETED,
                        context.getString(R.string.routine_completed),
                        activityId, occurrenceDate, title, firstStep, rescueStep, revision, sourceType
                );
                addRoutineAction(
                        builder, key, ModuleReminderReceiver.ACTION_ROUTINE_PAUSE,
                        context.getString(R.string.routine_action_pause_today),
                        activityId, occurrenceDate, title, firstStep, rescueStep, revision, sourceType
                );
                addRoutineAction(
                        builder, key, ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE,
                        snoozeLabel,
                        activityId, occurrenceDate, title, firstStep, rescueStep, revision, sourceType
                );
            } else {
                addRoutineAction(
                        builder, key, ModuleReminderReceiver.ACTION_ROUTINE_STARTED,
                        context.getString(R.string.routine_started),
                        activityId, occurrenceDate, title, firstStep, rescueStep, revision, sourceType
                );
                addRoutineAction(
                        builder, key, ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE,
                        snoozeLabel,
                        activityId, occurrenceDate, title, firstStep, rescueStep, revision, sourceType
                );
                addRoutineAction(
                        builder, key, ModuleReminderReceiver.ACTION_ROUTINE_SKIP,
                        context.getString(R.string.routine_action_skip_today),
                        activityId, occurrenceDate, title, firstStep, rescueStep, revision, sourceType
                );
            }
        } else if (snoozed && alreadyStarted) {
            addRoutineAction(
                    builder, key, ModuleReminderReceiver.ACTION_ROUTINE_COMPLETED,
                    context.getString(R.string.routine_completed),
                    activityId, occurrenceDate, title, firstStep, rescueStep, revision, sourceType
            );
            addRoutineAction(
                    builder, key, ModuleReminderReceiver.ACTION_ROUTINE_PAUSE,
                    context.getString(R.string.routine_action_pause_today),
                    activityId, occurrenceDate, title, firstStep, rescueStep, revision, sourceType
            );
            addRoutineAction(
                    builder, key, ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE,
                    snoozeLabel,
                    activityId, occurrenceDate, title, firstStep, rescueStep, revision, sourceType
            );
        } else {
            addRoutineAction(
                    builder, key, ModuleReminderReceiver.ACTION_ROUTINE_STARTED,
                    context.getString(R.string.routine_started),
                    activityId, occurrenceDate, title, firstStep, rescueStep, revision, sourceType
            );
            addRoutineAction(
                    builder, key, ModuleReminderReceiver.ACTION_ROUTINE_COMPLETED,
                    context.getString(R.string.routine_completed),
                    activityId, occurrenceDate, title, firstStep, rescueStep, revision, sourceType
            );
            addRoutineAction(
                    builder, key, ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE,
                    snoozeLabel,
                    activityId, occurrenceDate, title, firstStep, rescueStep, revision, sourceType
            );
        }

        if (!followup && !snoozed) {
            builder.setDeleteIntent(null);
        }
        notifySafely(ModuleRequestCodes.notification(key), builder.build());
    }

    private String buildRoutineBody(
            String firstStep,
            String rescueStep,
            boolean followup,
            boolean alreadyStarted
    ) {
        boolean hasFirstStep = firstStep != null && !firstStep.trim().isEmpty();
        boolean hasRescueStep = rescueStep != null && !rescueStep.trim().isEmpty();
        if (hasFirstStep && hasRescueStep && followup && !alreadyStarted) {
            return context.getString(R.string.routine_notification_first_step, firstStep.trim())
                    + "\n"
                    + context.getString(R.string.routine_notification_rescue_hint, rescueStep.trim());
        }
        if (hasFirstStep) {
            return context.getString(R.string.routine_notification_first_step, firstStep.trim());
        }
        if (hasRescueStep) {
            return context.getString(R.string.routine_notification_rescue_hint, rescueStep.trim());
        }
        return context.getString(R.string.routine_notification_progress);
    }

    private void addRoutineAction(
            Notification.Builder builder,
            String key,
            String action,
            String label,
            long activityId,
            String occurrenceDate,
            String title,
            String firstStep,
            String rescueStep,
            long revision,
            String sourceType
    ) {
        Intent intent = ModuleReminderReceiver.routineIntent(
                context, action, activityId, occurrenceDate, title, firstStep, rescueStep, revision
        );
        intent.putExtra(ModuleReminderReceiver.EXTRA_SOURCE_TYPE, sourceType);
        PendingIntent operation = PendingIntent.getBroadcast(
                context, ModuleRequestCodes.action(key, action), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        builder.addAction(new Notification.Action.Builder(0, label, operation).build());
    }

    public void showEvaluation(
            long evaluationId,
            String reminderKey,
            long revision,
            String title,
            String message,
            String type,
            int daysBefore
    ) {
        createChannels();
        if (!areNotificationsAllowed(EVALUATION_CHANNEL)) {
            return;
        }
        Intent tap = ModuleReminderReceiver.openAppIntent(context, "EVALUATIONS");
        Notification.Builder builder = baseBuilder(EVALUATION_CHANNEL)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setSmallIcon(R.drawable.ic_notification_evaluation)
                .setContentIntent(PendingIntent.getActivity(
                        context, ModuleRequestCodes.notification(reminderKey), tap,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                ));

        addEvaluationAction(
                builder, reminderKey, ModuleReminderReceiver.ACTION_EVALUATION_STEP_DONE,
                context.getString(R.string.evaluation_action_step_done),
                evaluationId, revision, title, message, type, daysBefore
        );
        addEvaluationAction(
                builder, reminderKey, ModuleReminderReceiver.ACTION_EVALUATION_SNOOZE,
                context.getString(R.string.evaluation_action_remind_later),
                evaluationId, revision, title, message, type, daysBefore
        );

        notifySafely(ModuleRequestCodes.notification(reminderKey), builder.build());
    }

    private void addEvaluationAction(
            Notification.Builder builder,
            String reminderKey,
            String action,
            String label,
            long evaluationId,
            long revision,
            String title,
            String message,
            String type,
            int daysBefore
    ) {
        Intent intent = ModuleReminderReceiver.evaluationActionIntent(
                context, action, evaluationId, reminderKey, revision,
                title, message, type, daysBefore
        );
        PendingIntent operation = PendingIntent.getBroadcast(
                context, ModuleRequestCodes.action(reminderKey, action), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        builder.addAction(new Notification.Action.Builder(0, label, operation).build());
    }

    private Notification.Builder baseBuilder(String channel) {
        return new Notification.Builder(context, channel)
                .setColor(context.getColor(R.color.cornflower))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setShowWhen(true);
    }

    private PendingIntent openApp(String key, String area) {
        Intent intent = ModuleReminderReceiver.openAppIntent(context, area);
        return PendingIntent.getActivity(
                context, ModuleRequestCodes.notification(key), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private void notifySafely(int notificationId, Notification notification) {
        try {
            manager.notify(notificationId, notification);
        } catch (SecurityException exception) {
            Log.w(TAG, "Notificação bloqueada pelas configurações do sistema.", exception);
        }
    }

    private boolean areNotificationsAllowed(String channelId) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        if (!manager.areNotificationsEnabled()) {
            return false;
        }
        return isChannelEnabledById(channelId);
    }

    private boolean isChannelEnabledById(String channelId) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return true;
        }
        NotificationChannel item = manager.getNotificationChannel(channelId);
        return item == null || item.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    public void cancelRoutine(long activityId, String occurrenceDate) {
        manager.cancel(ModuleRequestCodes.notification(routineKey(activityId, occurrenceDate)));
    }

    public void cancelEvaluation(String reminderKey) {
        manager.cancel(ModuleRequestCodes.notification(reminderKey));
    }

    public void cancelArea(String area) {
        String channel = "ROUTINE".equals(area) ? ROUTINE_CHANNEL : EVALUATION_CHANNEL;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            for (android.service.notification.StatusBarNotification item : manager.getActiveNotifications()) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                        || channel.equals(item.getNotification().getChannelId())) {
                    manager.cancel(item.getTag(), item.getId());
                }
            }
        } else {
            manager.cancelAll();
        }
    }

    public boolean areAppNotificationsEnabled() {
        return manager.areNotificationsEnabled();
    }

    public boolean isChannelEnabled(String area) {
        String channel = "ROUTINE".equals(area) ? ROUTINE_CHANNEL : EVALUATION_CHANNEL;
        return isChannelEnabledById(channel);
    }

    public boolean isRoutineChannelEnabled() {
        return isChannelEnabledById(ROUTINE_CHANNEL);
    }

    public boolean isEvaluationChannelEnabled() {
        return isChannelEnabledById(EVALUATION_CHANNEL);
    }

    public static boolean isRoutineChannelEnabled(Context context) {
        return new ModuleNotifier(context).isRoutineChannelEnabled();
    }

    public static boolean isEvaluationChannelEnabled(Context context) {
        return new ModuleNotifier(context).isEvaluationChannelEnabled();
    }

    private static String routineKey(long activityId, String occurrenceDate) {
        return "ROUTINE:" + activityId + ":" + occurrenceDate;
    }
}
