package com.liroureminder.reminders;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;

import com.liroureminder.R;
import com.liroureminder.receivers.ModuleReminderReceiver;

public final class ModuleNotifier {
    public static final String ROUTINE_CHANNEL = "routine_reminders";
    public static final String EVALUATION_CHANNEL = "evaluation_reminders";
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
        createChannels();
        String key = routineKey(activityId, occurrenceDate);
        String heading;
        String sourceType = snoozed ? "SNOOZE" : (followup ? "FOLLOWUP" : "START");
        if (snoozed) {
            heading = context.getString(R.string.routine_notification_snoozed, title);
        } else if (followup) {
            heading = context.getString(R.string.routine_notification_followup, title);
        } else {
            heading = context.getString(R.string.routine_notification_start, title);
        }
        String text = firstStep == null || firstStep.trim().isEmpty()
                ? context.getString(R.string.routine_notification_progress)
                : context.getString(R.string.routine_notification_first_step, firstStep);

        Notification.Builder builder = baseBuilder(ROUTINE_CHANNEL, key)
                .setContentTitle(heading)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setSmallIcon(R.drawable.ic_notification_routine)
                .setContentIntent(openApp(key, "ROUTINE"));

        addRoutineAction(
                builder, key, ModuleReminderReceiver.ACTION_ROUTINE_STARTED,
                R.string.routine_started, activityId, occurrenceDate, title, firstStep, revision,
                sourceType
        );
        if (followup || snoozed) {
            addRoutineAction(
                    builder, key, ModuleReminderReceiver.ACTION_ROUTINE_COMPLETED,
                    R.string.routine_completed, activityId, occurrenceDate, title, firstStep, revision,
                    sourceType
            );
        }
        addRoutineAction(
                builder, key, ModuleReminderReceiver.ACTION_ROUTINE_SNOOZE,
                R.string.routine_snoozed, activityId, occurrenceDate, title, firstStep, revision,
                sourceType
        );
        if (!followup && !snoozed) {
            builder.setDeleteIntent(null);
        }
        manager.notify(ModuleRequestCodes.notification(key), builder.build());
    }

    private void addRoutineAction(
            Notification.Builder builder,
            String key,
            String action,
            int labelRes,
            long activityId,
            String occurrenceDate,
            String title,
            String firstStep,
            long revision,
            String sourceType
    ) {
        Intent intent = ModuleReminderReceiver.routineIntent(
                context, action, activityId, occurrenceDate, title, firstStep, revision
        );
        intent.putExtra(ModuleReminderReceiver.EXTRA_SOURCE_TYPE, sourceType);
        PendingIntent operation = PendingIntent.getBroadcast(
                context, ModuleRequestCodes.action(key, action), intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
        builder.addAction(new Notification.Action.Builder(
                0, context.getString(labelRes), operation
        ).build());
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
        Intent tap = ModuleReminderReceiver.openAppIntent(context, "EVALUATIONS");
        Notification notification = baseBuilder(EVALUATION_CHANNEL, reminderKey)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new Notification.BigTextStyle().bigText(message))
                .setSmallIcon(R.drawable.ic_notification_evaluation)
                .setContentIntent(PendingIntent.getActivity(
                        context, ModuleRequestCodes.notification(reminderKey), tap,
                        PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
                ))
                .build();
        manager.notify(ModuleRequestCodes.notification(reminderKey), notification);
    }

    private Notification.Builder baseBuilder(String channel, String key) {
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

    public boolean isChannelEnabled(String area) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return true;
        }
        String channel = "ROUTINE".equals(area) ? ROUTINE_CHANNEL : EVALUATION_CHANNEL;
        NotificationChannel item = manager.getNotificationChannel(channel);
        return item == null || item.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    private static String routineKey(long activityId, String occurrenceDate) {
        return "ROUTINE:" + activityId + ":" + occurrenceDate;
    }
}
