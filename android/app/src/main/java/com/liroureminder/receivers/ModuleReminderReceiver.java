package com.liroureminder.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

import com.liroureminder.ui.MainActivity;

public final class ModuleReminderReceiver extends BroadcastReceiver {
    public static final String ACTION_ROUTINE_START = "com.liroureminder.action.ROUTINE_START";
    public static final String ACTION_ROUTINE_FOLLOWUP = "com.liroureminder.action.ROUTINE_FOLLOWUP";
    public static final String ACTION_ROUTINE_STARTED = "com.liroureminder.action.ROUTINE_STARTED";
    public static final String ACTION_ROUTINE_COMPLETED = "com.liroureminder.action.ROUTINE_COMPLETED";
    public static final String ACTION_ROUTINE_SNOOZE = "com.liroureminder.action.ROUTINE_SNOOZE";
    public static final String ACTION_ROUTINE_SNOOZE_ALARM = "com.liroureminder.action.ROUTINE_SNOOZE_ALARM";
    public static final String ACTION_ROUTINE_SKIP = "com.liroureminder.action.ROUTINE_SKIP";
    public static final String ACTION_ROUTINE_PAUSE = "com.liroureminder.action.ROUTINE_PAUSE";
    public static final String ACTION_ROUTINE_RESCUE = "com.liroureminder.action.ROUTINE_RESCUE";

    public static final String ACTION_EVALUATION = "com.liroureminder.action.EVALUATION";
    public static final String ACTION_EVALUATION_STEP_DONE = "com.liroureminder.action.EVALUATION_STEP_DONE";
    public static final String ACTION_EVALUATION_SNOOZE = "com.liroureminder.action.EVALUATION_SNOOZE";
    public static final String ACTION_EVALUATION_SNOOZE_ALARM = "com.liroureminder.action.EVALUATION_SNOOZE_ALARM";

    public static final String EXTRA_AREA = "module_area";
    public static final String EXTRA_ACTIVITY_ID = "activity_id";
    public static final String EXTRA_EVALUATION_ID = "evaluation_id";
    public static final String EXTRA_OCCURRENCE_DATE = "occurrence_date";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_FIRST_STEP = "first_step";
    public static final String EXTRA_RESCUE_STEP = "rescue_step";
    public static final String EXTRA_REVISION = "revision";
    public static final String EXTRA_REMINDER_KEY = "module_reminder_key";
    public static final String EXTRA_DAYS_BEFORE = "days_before";
    public static final String EXTRA_MESSAGE = "message";
    public static final String EXTRA_EVALUATION_TYPE = "evaluation_type";
    public static final String EXTRA_SOURCE_TYPE = "source_type";

    @Override
    public void onReceive(Context context, Intent intent) {
        ModuleReminderHandler.handle(context, intent, goAsync());
    }

    public static Intent routineIntent(
            Context context,
            String action,
            long activityId,
            String occurrenceDate,
            String title,
            String firstStep,
            long revision
    ) {
        return routineIntent(
                context, action, activityId, occurrenceDate, title, firstStep, null, revision
        );
    }

    public static Intent routineIntent(
            Context context,
            String action,
            long activityId,
            String occurrenceDate,
            String title,
            String firstStep,
            String rescueStep,
            long revision
    ) {
        Intent intent = new Intent(context, ModuleReminderReceiver.class);
        intent.setAction(action);
        intent.setData(Uri.parse(
                "liroureminder://routine/" + activityId + "/" + occurrenceDate + "/" + action
        ));
        intent.putExtra(EXTRA_AREA, "ROUTINE");
        intent.putExtra(EXTRA_ACTIVITY_ID, activityId);
        intent.putExtra(EXTRA_OCCURRENCE_DATE, occurrenceDate);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_FIRST_STEP, firstStep);
        intent.putExtra(EXTRA_RESCUE_STEP, rescueStep);
        intent.putExtra(EXTRA_REVISION, revision);
        return intent;
    }

    public static Intent evaluationIntent(
            Context context,
            long evaluationId,
            String reminderKey,
            long revision,
            String title,
            String message,
            String type,
            int daysBefore
    ) {
        return evaluationActionIntent(
                context, ACTION_EVALUATION, evaluationId, reminderKey, revision,
                title, message, type, daysBefore
        );
    }

    public static Intent evaluationActionIntent(
            Context context,
            String action,
            long evaluationId,
            String reminderKey,
            long revision,
            String title,
            String message,
            String type,
            int daysBefore
    ) {
        Intent intent = new Intent(context, ModuleReminderReceiver.class);
        intent.setAction(action);
        intent.setData(Uri.parse(
                "liroureminder://evaluation/" + evaluationId + "/" + reminderKey + "/" + action
        ));
        intent.putExtra(EXTRA_AREA, "EVALUATIONS");
        intent.putExtra(EXTRA_EVALUATION_ID, evaluationId);
        intent.putExtra(EXTRA_REMINDER_KEY, reminderKey);
        intent.putExtra(EXTRA_REVISION, revision);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_MESSAGE, message);
        intent.putExtra(EXTRA_EVALUATION_TYPE, type);
        intent.putExtra(EXTRA_DAYS_BEFORE, daysBefore);
        return intent;
    }

    public static Intent openAppIntent(Context context, String area) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.setAction("com.liroureminder.action.OPEN_" + area);
        intent.putExtra(EXTRA_AREA, area);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return intent;
    }
}
