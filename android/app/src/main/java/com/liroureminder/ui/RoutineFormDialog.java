package com.liroureminder.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.liroureminder.R;

import java.util.Calendar;
import java.util.Locale;

public final class RoutineFormDialog {
    public interface Listener {
        void onSave(Result result);
    }

    public static final class Result {
        public final String title;
        public final String firstStep;
        public final int startMinutes;
        public final int durationMinutes;
        public final int followupMinutes;

        Result(String title, String firstStep, int startMinutes, int durationMinutes, int followupMinutes) {
            this.title = title;
            this.firstStep = firstStep;
            this.startMinutes = startMinutes;
            this.durationMinutes = durationMinutes;
            this.followupMinutes = followupMinutes;
        }
    }

    private final Activity activity;
    private final Listener listener;
    private final Result existing;
    private int startMinutes = 8 * 60;

    public RoutineFormDialog(Activity activity, Listener listener) {
        this(activity, null, listener);
    }

    public RoutineFormDialog(Activity activity, Result existing, Listener listener) {
        this.activity = activity;
        this.listener = listener;
        this.existing = existing;
        if (existing != null) startMinutes = existing.startMinutes;
    }

    public void show() {
        ScrollView scroll = createForm();
        LinearLayout form = (LinearLayout) scroll.getChildAt(0);
        EditText title = addField(form, R.string.routine_name_label, R.string.routine_name_hint, InputType.TYPE_CLASS_TEXT);
        EditText firstStep = addField(form, R.string.routine_first_step_label, R.string.routine_first_step_hint, InputType.TYPE_CLASS_TEXT);
        if (existing != null) {
            title.setText(existing.title);
            firstStep.setText(existing.firstStep);
        }
        TextView time = new TextView(activity);
        time.setTextAppearance(R.style.TextAppearance_Lirou_CardTitle);
        time.setPadding(0, ModuleUi.dp(activity, 12), 0, ModuleUi.dp(activity, 12));
        updateTime(time);
        form.addView(time, ModuleUi.matchWrap());
        time.setOnClickListener(v -> new TimePickerDialog(
                activity,
                (view, hour, minute) -> {
                    startMinutes = hour * 60 + minute;
                    updateTime(time);
                },
                startMinutes / 60,
                startMinutes % 60,
                DateFormat.is24HourFormat(activity)
        ).show());

        EditText duration = addField(form, R.string.routine_duration_label, 0, InputType.TYPE_CLASS_NUMBER);
        duration.setText(existing == null ? "60" : String.valueOf(existing.durationMinutes));
        EditText followup = addField(form, R.string.routine_followup_label, 0, InputType.TYPE_CLASS_NUMBER);
        followup.setText(existing == null ? "30" : String.valueOf(existing.followupMinutes));

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(existing == null ? R.string.routine_form_add : R.string.routine_form_edit)
                .setView(scroll)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = title.getText().toString().trim();
            if (name.isEmpty()) {
                title.setError(activity.getString(R.string.routine_error_name));
                title.requestFocus();
                return;
            }
            Integer durationValue = positive(duration, R.string.routine_error_duration);
            Integer followupValue = positive(followup, R.string.routine_error_followup);
            if (durationValue == null || followupValue == null) return;
            listener.onSave(new Result(
                    name,
                    firstStep.getText().toString().trim(),
                    startMinutes,
                    durationValue,
                    followupValue
            ));
            dialog.dismiss();
        }));
        dialog.show();
    }

    private Integer positive(EditText input, int errorRes) {
        try {
            int value = Integer.parseInt(input.getText().toString().trim());
            if (value <= 0) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException exception) {
            input.setError(activity.getString(errorRes));
            input.requestFocus();
            return null;
        }
    }

    private ScrollView createForm() {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = ModuleUi.dp(activity, 20);
        form.setPadding(padding, padding, padding, padding);
        scroll.addView(form, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        return scroll;
    }

    private EditText addField(LinearLayout form, int labelRes, int hintRes, int inputType) {
        TextView label = new TextView(activity);
        label.setTextAppearance(R.style.TextAppearance_Lirou_Body);
        label.setText(labelRes);
        form.addView(label, ModuleUi.matchWrap());
        EditText input = new EditText(activity);
        input.setInputType(inputType);
        input.setSingleLine(true);
        if (hintRes != 0) input.setHint(hintRes);
        form.addView(input, ModuleUi.matchWrap());
        return input;
    }

    private void updateTime(TextView view) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, startMinutes / 60);
        calendar.set(Calendar.MINUTE, startMinutes % 60);
        view.setText(String.format(
                Locale.getDefault(), "%s: %s",
                activity.getString(R.string.routine_start_label),
                DateFormat.getTimeFormat(activity).format(calendar.getTime())
        ));
    }
}
