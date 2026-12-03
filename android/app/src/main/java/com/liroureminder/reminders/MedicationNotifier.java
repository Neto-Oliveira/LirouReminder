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
import com.liroureminder.model.Medication;
import com.liroureminder.receivers.ModuleReminderReceiver;
import com.liroureminder.receivers.ReminderReceiver;
import com.liroureminder.ui.DoseFormatter;
import com.liroureminder.ui.MainActivity;

public final class MedicationNotifier {
    private static final String TAG = "MedicationNotifier";
    private static final long[] VIBRATION_PATTERN = {0L, 180L, 120L, 180L};

    private final Context context;
    private final NotificationManager notificationManager;
    private final ReminderArea area;

    public MedicationNotifier(Context context) {
        this(context, MedicationReminderArea.INSTANCE);
    }

    MedicationNotifier(Context context, ReminderArea area) {
        this.context = context.getApplicationContext();
        this.area = area;
        notificationManager = (NotificationManager) this.context.getSystemService(
                Context.NOTIFICATION_SERVICE
        );
    }

    public void createChannel() {
        NotificationChannel channel = new NotificationChannel(
                area.getChannelId(),
                context.getString(area.getChannelNameRes()),
                NotificationManager.IMPORTANCE_HIGH
        );
        channel.setDescription(context.getString(area.getChannelDescriptionRes()));
        channel.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        channel.enableVibration(true);
        channel.setVibrationPattern(VIBRATION_PATTERN);

        String resourceType = context.getResources().getResourceTypeName(area.getSoundRes());
        String resourceName = context.getResources().getResourceEntryName(area.getSoundRes());
        Uri soundUri = Uri.parse(
                ContentResolver.SCHEME_ANDROID_RESOURCE + "://" + context.getPackageName()
                        + "/" + resourceType + "/" + resourceName
        );
        AudioAttributes audioAttributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();
        channel.setSound(soundUri, audioAttributes);
        notificationManager.createNotificationChannel(channel);
    }

    public void show(
            Medication medication,
            long occurrenceScheduledFor,
            long reminderScheduledFor,
            long revision,
            boolean snoozed
    ) {
        createChannel();
        if (!areNotificationsAllowed()) {
            return;
        }

        String reminderKey = ReminderKeys.create(
                medication.getId(), occurrenceScheduledFor, reminderScheduledFor, revision
        );
        int notificationId = ReminderRequestCodes.notification(
                medication.getId(), occurrenceScheduledFor
        );
        int titleRes = snoozed ? R.string.notification_snoozed_title : R.string.notification_title;
        String title = context.getString(titleRes, medication.getName());
        String dose = DoseFormatter.formatDoseWithUnit(
                context, medication.getDose(), medication.getUnit()
        );
        String text = context.getString(
                R.string.notification_text, dose, DoseFormatter.formatTime(reminderScheduledFor)
        );

        Intent openIntent = new Intent(context, MainActivity.class);
        openIntent.setAction("com.liroureminder.action.OPEN_MEDICATION");
        openIntent.setData(Uri.parse("liroureminder://medication/" + medication.getId() + "/open"));
        openIntent.putExtra(ModuleReminderReceiver.EXTRA_AREA, "MEDICATION");
        openIntent.putExtra(ReminderReceiver.EXTRA_MEDICATION_ID, medication.getId());
        openIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context, notificationId, openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        int snoozeMinutes = new ModuleSettings(context).getSnoozeMinutes();
        String snoozeLabel = context.getString(
                R.string.medication_action_snooze_minutes, snoozeMinutes
        );

        Notification notification = new Notification.Builder(context, area.getChannelId())
                .setSmallIcon(area.getSmallIconRes())
                .setColor(context.getColor(area.getAccentColorRes()))
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(contentIntent)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setWhen(reminderScheduledFor)
                .setShowWhen(true)
                .setAutoCancel(true)
                .addAction(new Notification.Action.Builder(
                        0,
                        context.getString(R.string.notification_action_taken),
                        createActionPendingIntent(
                                medication, occurrenceScheduledFor, reminderScheduledFor, revision,
                                ReminderReceiver.ACTION_TAKE
                        )
                ).build())
                .addAction(new Notification.Action.Builder(
                        0,
                        snoozeLabel,
                        createActionPendingIntent(
                                medication, occurrenceScheduledFor, reminderScheduledFor, revision,
                                ReminderReceiver.ACTION_SNOOZE
                        )
                ).build())
                .build();

        try {
            notificationManager.notify(notificationId, notification);
        } catch (SecurityException exception) {
            Log.w(TAG, "Notificação bloqueada pelas configurações do sistema.", exception);
        }
    }

    public void cancelOccurrence(long medicationId, long occurrenceScheduledFor) {
        notificationManager.cancel(
                ReminderRequestCodes.notification(medicationId, occurrenceScheduledFor)
        );
    }

    public void cancelAll() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            for (android.service.notification.StatusBarNotification item
                    : notificationManager.getActiveNotifications()) {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                        || area.getChannelId().equals(item.getNotification().getChannelId())) {
                    notificationManager.cancel(item.getTag(), item.getId());
                }
            }
        } else {
            notificationManager.cancelAll();
        }
    }

    public String getChannelId() {
        return area.getChannelId();
    }

    public boolean areAppNotificationsEnabled() {
        return notificationManager.areNotificationsEnabled();
    }

    public boolean isChannelEnabled() {
        NotificationChannel channel = notificationManager.getNotificationChannel(area.getChannelId());
        return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    private boolean areNotificationsAllowed() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return false;
        }
        if (!notificationManager.areNotificationsEnabled()) {
            return false;
        }
        return isChannelEnabled();
    }

    private PendingIntent createActionPendingIntent(
            Medication medication,
            long occurrenceScheduledFor,
            long reminderScheduledFor,
            long revision,
            String action
    ) {
        String reminderKey = ReminderKeys.create(
                medication.getId(), occurrenceScheduledFor, reminderScheduledFor, revision
        );
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setAction(action);
        intent.setData(Uri.parse(
                "liroureminder://medication/" + medication.getId() + "/" + action + "/"
                        + occurrenceScheduledFor + "/" + reminderScheduledFor
        ));
        intent.putExtra(ReminderReceiver.EXTRA_MEDICATION_ID, medication.getId());
        intent.putExtra(ReminderReceiver.EXTRA_OCCURRENCE_SCHEDULED_FOR, occurrenceScheduledFor);
        intent.putExtra(ReminderReceiver.EXTRA_REMINDER_SCHEDULED_FOR, reminderScheduledFor);
        intent.putExtra(ReminderReceiver.EXTRA_SCHEDULE_REVISION, revision);
        return PendingIntent.getBroadcast(
                context,
                ReminderRequestCodes.action(reminderKey, action),
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }
}
