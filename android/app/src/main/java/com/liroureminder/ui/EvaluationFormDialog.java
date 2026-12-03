package com.liroureminder.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import com.liroureminder.R;
import com.liroureminder.model.EvaluationType;

import java.util.Calendar;

public final class EvaluationFormDialog {
    private static final EvaluationType[] TYPES = {
            EvaluationType.EXAM,
            EvaluationType.SEMINAR,
            EvaluationType.PRESENTATION,
            EvaluationType.WORK
    };

    public interface Listener {
        void onSave(Result result);
    }

    public static final class Result {
        public final String title;
        public final String subject;
        public final EvaluationType type;
        public final long scheduledFor;
        public final String notes;

        Result(String title, String subject, EvaluationType type, long scheduledFor, String notes) {
            this.title = title;
            this.subject = subject;
            this.type = type;
            this.scheduledFor = scheduledFor;
            this.notes = notes;
        }
    }

    private final Activity activity;
    private final Listener listener;
    private final Result existing;
    private final Calendar scheduled = Calendar.getInstance();

    public EvaluationFormDialog(Activity activity, Listener listener) {
        this(activity, null, listener);
    }

    public EvaluationFormDialog(Activity activity, Result existing, Listener listener) {
        this.activity = activity;
        this.listener = listener;
        this.existing = existing;
        if (existing == null) {
            scheduled.add(Calendar.DAY_OF_MONTH, 7);
            scheduled.set(Calendar.HOUR_OF_DAY, 9);
            scheduled.set(Calendar.MINUTE, 0);
        } else {
            scheduled.setTimeInMillis(existing.scheduledFor);
        }
        scheduled.set(Calendar.SECOND, 0);
        scheduled.set(Calendar.MILLISECOND, 0);
    }

    public void show() {
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = ModuleUi.dp(activity, 20);
        form.setPadding(padding, padding, padding, padding);
        scroll.addView(form, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        EditText title = addField(form, R.string.evaluation_title_label, R.string.evaluation_title_hint);
        EditText subject = addField(form, R.string.evaluation_subject_label, R.string.evaluation_subject_hint);
        if (existing != null) {
            title.setText(existing.title);
            subject.setText(existing.subject);
        }

        TextView typeLabel = new TextView(activity);
        typeLabel.setTextAppearance(R.style.TextAppearance_Lirou_Body);
        typeLabel.setText(R.string.evaluation_type_label);
        form.addView(typeLabel, ModuleUi.matchWrap());
        Spinner type = new Spinner(activity);
        ArrayAdapter<CharSequence> adapter = new ArrayAdapter<>(
                activity,
                android.R.layout.simple_spinner_item,
                new CharSequence[]{
                        activity.getString(R.string.evaluation_type_exam),
                        activity.getString(R.string.evaluation_type_seminar),
                        activity.getString(R.string.evaluation_type_presentation),
                        activity.getString(R.string.evaluation_type_work)
                }
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        type.setAdapter(adapter);
        if (existing != null) {
            for (int i = 0; i < TYPES.length; i++) {
                if (TYPES[i] == existing.type) type.setSelection(i);
            }
        }
        form.addView(type, ModuleUi.matchWrap());

        TextView dateTime = new TextView(activity);
        dateTime.setTextAppearance(R.style.TextAppearance_Lirou_CardTitle);
        dateTime.setPadding(0, ModuleUi.dp(activity, 14), 0, ModuleUi.dp(activity, 14));
        updateDateTime(dateTime);
        dateTime.setOnClickListener(v -> showDatePicker(dateTime));
        form.addView(dateTime, ModuleUi.matchWrap());

        EditText notes = addField(form, R.string.evaluation_notes_label, 0);
        notes.setSingleLine(false);
        notes.setMaxLines(3);
        if (existing != null) notes.setText(existing.notes);

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(existing == null ? R.string.evaluation_form_add : R.string.evaluation_form_edit)
                .setView(scroll)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = title.getText().toString().trim();
            if (name.isEmpty()) {
                title.setError(activity.getString(R.string.evaluation_error_title));
                title.requestFocus();
                return;
            }
            if (scheduled.getTimeInMillis() <= System.currentTimeMillis()) {
                dateTime.setError(activity.getString(R.string.evaluation_error_date));
                return;
            }
            listener.onSave(new Result(
                    name,
                    subject.getText().toString().trim(),
                    TYPES[type.getSelectedItemPosition()],
                    scheduled.getTimeInMillis(),
                    notes.getText().toString().trim()
            ));
            dialog.dismiss();
        }));
        dialog.show();
    }

    private EditText addField(LinearLayout form, int labelRes, int hintRes) {
        TextView label = new TextView(activity);
        label.setTextAppearance(R.style.TextAppearance_Lirou_Body);
        label.setText(labelRes);
        form.addView(label, ModuleUi.matchWrap());
        EditText input = new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_TEXT);
        input.setSingleLine(true);
        if (hintRes != 0) input.setHint(hintRes);
        form.addView(input, ModuleUi.matchWrap());
        return input;
    }

    private void showDatePicker(TextView target) {
        new DatePickerDialog(
                activity,
                (view, year, month, day) -> {
                    scheduled.set(Calendar.YEAR, year);
                    scheduled.set(Calendar.MONTH, month);
                    scheduled.set(Calendar.DAY_OF_MONTH, day);
                    showTimePicker(target);
                },
                scheduled.get(Calendar.YEAR),
                scheduled.get(Calendar.MONTH),
                scheduled.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void showTimePicker(TextView target) {
        new TimePickerDialog(
                activity,
                (view, hour, minute) -> {
                    scheduled.set(Calendar.HOUR_OF_DAY, hour);
                    scheduled.set(Calendar.MINUTE, minute);
                    updateDateTime(target);
                },
                scheduled.get(Calendar.HOUR_OF_DAY),
                scheduled.get(Calendar.MINUTE),
                DateFormat.is24HourFormat(activity)
        ).show();
    }

    private void updateDateTime(TextView target) {
        target.setText(DateFormat.getMediumDateFormat(activity).format(scheduled.getTime())
                + " · " + DateFormat.getTimeFormat(activity).format(scheduled.getTime()));
    }
}
