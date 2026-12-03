package com.liroureminder.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.text.InputFilter;
import android.text.InputType;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.liroureminder.R;
import com.liroureminder.model.Evaluation;
import com.liroureminder.model.EvaluationType;
import com.liroureminder.reminders.EvaluationMessageFactory;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.List;

public final class EvaluationFormDialog {
    private static final EvaluationType[] TYPES = {
            EvaluationType.EXAM,
            EvaluationType.SEMINAR,
            EvaluationType.PRESENTATION,
            EvaluationType.WORK
    };

    private static final int[] TYPE_LABELS = {
            R.string.evaluation_type_exam,
            R.string.evaluation_type_seminar,
            R.string.evaluation_type_presentation,
            R.string.evaluation_type_work
    };

    public interface Listener {
        void onSave(Result result);
    }

    public static final class Result {
        public final String title;
        public final String subject;
        public final EvaluationType type;
        public final long scheduledFor;
        public final int reminderHourMinutes;
        public final String notes;
        public final List<String> milestones;

        Result(
                String title,
                String subject,
                EvaluationType type,
                long scheduledFor,
                int reminderHourMinutes,
                String notes,
                List<String> milestones
        ) {
            this.title = title;
            this.subject = subject;
            this.type = type;
            this.scheduledFor = scheduledFor;
            this.reminderHourMinutes = reminderHourMinutes;
            this.notes = notes;
            this.milestones = milestones == null
                    ? Collections.emptyList()
                    : Collections.unmodifiableList(new ArrayList<>(milestones));
        }
    }

    private final Activity activity;
    private final Listener listener;
    private final Result existing;
    private final Calendar scheduled = Calendar.getInstance();
    private final TextView[] typeChips = new TextView[TYPES.length];

    private EvaluationType selectedType = EvaluationType.EXAM;
    private int reminderHourMinutes = Evaluation.DEFAULT_REMINDER_HOUR_MINUTES;
    private String lastDefaultMilestonesText = "";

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
            selectedType = existing.type;
            reminderHourMinutes = existing.reminderHourMinutes;
        }
        scheduled.set(Calendar.SECOND, 0);
        scheduled.set(Calendar.MILLISECOND, 0);
    }

    public void show() {
        LinearLayout outer = ModuleUi.createDialogShell(
                activity,
                activity.getString(existing == null
                        ? R.string.evaluation_form_add
                        : R.string.evaluation_form_edit),
                null
        );

        ScrollView scrollView = new ScrollView(activity);
        scrollView.setVerticalScrollBarEnabled(false);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(0, ModuleUi.dp(activity, 14), 0, ModuleUi.dp(activity, 8));
        scrollView.addView(form, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        outer.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ));

        EditText titleInput = ModuleUi.addFormInput(
                form, R.string.evaluation_title_label, R.string.evaluation_title_hint,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        );
        titleInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});

        EditText subjectInput = ModuleUi.addFormInput(
                form, R.string.evaluation_subject_optional_label,
                R.string.evaluation_subject_optional_hint,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        );
        subjectInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});

        if (existing != null) {
            titleInput.setText(existing.title);
            subjectInput.setText(existing.subject);
        }

        // Pill selector for EvaluationType (2x2 responsive grid)
        ModuleUi.addFormLabel(form, R.string.evaluation_type_label);
        EditText milestonesInput = new EditText(activity);
        form.addView(buildTypeGrid(milestonesInput), ModuleUi.bottomMargin(activity, 12));

        // Date and time fields + inline error message
        ModuleUi.addFormLabel(form, R.string.evaluation_date_label);
        LinearLayout dateTimeRow = new LinearLayout(activity);
        dateTimeRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView dateField = ModuleUi.createPickerField(activity);
        TextView timeField = ModuleUi.createPickerField(activity);
        LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(
                0, ModuleUi.dp(activity, 48), 1f
        );
        dateParams.setMarginEnd(ModuleUi.dp(activity, 8));
        LinearLayout.LayoutParams timeParams = new LinearLayout.LayoutParams(
                0, ModuleUi.dp(activity, 48), 1f
        );
        dateTimeRow.addView(dateField, dateParams);
        dateTimeRow.addView(timeField, timeParams);
        form.addView(dateTimeRow, ModuleUi.bottomMargin(activity, 6));

        TextView dateErrorView = new TextView(activity);
        dateErrorView.setTextColor(activity.getColor(R.color.color_error));
        dateErrorView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        dateErrorView.setVisibility(View.GONE);
        form.addView(dateErrorView, ModuleUi.bottomMargin(activity, 8));

        updateDateTimeFields(dateField, timeField);
        dateField.setOnClickListener(v -> showDatePicker(dateField, timeField, dateErrorView));
        timeField.setOnClickListener(v -> showTimePicker(dateField, timeField, dateErrorView));

        // Configurable reminder hour
        ModuleUi.addFormLabel(form, R.string.evaluation_reminder_hour_label);
        TextView reminderHourField = ModuleUi.createPickerField(activity);
        updateReminderHourField(reminderHourField);
        reminderHourField.setOnClickListener(v -> new TimePickerDialog(
                activity,
                (view, hour, minute) -> {
                    reminderHourMinutes = hour * 60 + minute;
                    updateReminderHourField(reminderHourField);
                },
                reminderHourMinutes / 60,
                reminderHourMinutes % 60,
                DateFormat.is24HourFormat(activity)
        ).show());
        form.addView(reminderHourField, ModuleUi.bottomMargin(activity, 12));

        // Micro-etapas (Milestones)
        ModuleUi.addFormLabel(form, R.string.evaluation_milestones_label);
        TextView milestonesHint = ModuleUi.text(
                activity, R.style.TextAppearance_Lirou_Secondary,
                activity.getString(R.string.evaluation_milestones_hint)
        );
        form.addView(milestonesHint, ModuleUi.bottomMargin(activity, 6));

        milestonesInput.setId(View.generateViewId());
        milestonesInput.setHint(R.string.evaluation_milestone_add_hint);
        milestonesInput.setHintTextColor(activity.getColor(R.color.color_text_secondary));
        milestonesInput.setTextColor(activity.getColor(R.color.color_text_primary));
        milestonesInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        milestonesInput.setInputType(
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                        | InputType.TYPE_TEXT_FLAG_MULTI_LINE
        );
        milestonesInput.setMinLines(3);
        milestonesInput.setMaxLines(6);
        milestonesInput.setGravity(Gravity.TOP | Gravity.START);
        milestonesInput.setBackgroundResource(R.drawable.bg_input);
        milestonesInput.setPadding(
                ModuleUi.dp(activity, 14), ModuleUi.dp(activity, 12),
                ModuleUi.dp(activity, 14), ModuleUi.dp(activity, 12)
        );
        if (existing == null) {
            lastDefaultMilestonesText = joinLines(EvaluationMessageFactory.defaultMilestones(selectedType));
            milestonesInput.setText(lastDefaultMilestonesText);
        } else {
            milestonesInput.setText(joinLines(existing.milestones));
        }
        form.addView(milestonesInput, ModuleUi.bottomMargin(activity, 12));

        // Optional notes
        EditText notesInput = ModuleUi.addFormInput(
                form, R.string.evaluation_notes_label, 0,
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                        | InputType.TYPE_TEXT_FLAG_MULTI_LINE
        );
        notesInput.setMinLines(2);
        notesInput.setMaxLines(4);
        notesInput.setGravity(Gravity.TOP | Gravity.START);
        if (existing != null) {
            notesInput.setText(existing.notes);
        }

        // Footer
        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, ModuleUi.dp(activity, 12), 0, 0);

        TextView cancelBtn = ModuleUi.createDialogActionButton(
                activity, activity.getString(R.string.cancel), false
        );
        TextView saveBtn = ModuleUi.createDialogActionButton(
                activity, activity.getString(R.string.save), true
        );
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
                0, ModuleUi.dp(activity, 48), 1f
        );
        cancelParams.setMarginEnd(ModuleUi.dp(activity, 6));
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(
                0, ModuleUi.dp(activity, 48), 1f
        );
        saveParams.setMarginStart(ModuleUi.dp(activity, 6));
        footer.addView(cancelBtn, cancelParams);
        footer.addView(saveBtn, saveParams);
        outer.addView(footer, ModuleUi.matchWrap());

        AlertDialog dialog = new AlertDialog.Builder(activity).setView(outer).create();
        ModuleUi.styleDialogWindow(dialog);

        cancelBtn.setOnClickListener(v -> dialog.dismiss());
        saveBtn.setOnClickListener(v -> {
            String name = titleInput.getText().toString().trim();
            if (name.isEmpty()) {
                titleInput.setError(activity.getString(R.string.evaluation_error_title));
                titleInput.requestFocus();
                return;
            }
            if (scheduled.getTimeInMillis() <= System.currentTimeMillis()) {
                dateErrorView.setText(R.string.evaluation_error_date);
                dateErrorView.setVisibility(View.VISIBLE);
                dateField.requestFocus();
                return;
            }
            dateErrorView.setVisibility(View.GONE);
            listener.onSave(new Result(
                    name,
                    subjectInput.getText().toString().trim(),
                    selectedType,
                    scheduled.getTimeInMillis(),
                    reminderHourMinutes,
                    notesInput.getText().toString().trim(),
                    parseLines(milestonesInput.getText().toString())
            ));
            dialog.dismiss();
        });
        dialog.show();
    }

    private LinearLayout buildTypeGrid(EditText milestonesInput) {
        LinearLayout grid = new LinearLayout(activity);
        grid.setOrientation(LinearLayout.VERTICAL);

        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 2; col++) {
                int index = rowIdx * 2 + col;
                final EvaluationType type = TYPES[index];
                TextView chip = ModuleUi.createChip(
                        activity, activity.getString(TYPE_LABELS[index]), type == selectedType
                );
                chip.setOnClickListener(v -> {
                    selectedType = type;
                    refreshTypeChips();
                    if (existing == null) {
                        String currentText = milestonesInput.getText().toString().trim();
                        if (currentText.isEmpty() || currentText.equals(lastDefaultMilestonesText)) {
                            lastDefaultMilestonesText = joinLines(
                                    EvaluationMessageFactory.defaultMilestones(selectedType)
                            );
                            milestonesInput.setText(lastDefaultMilestonesText);
                        }
                    }
                });
                typeChips[index] = chip;
                LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                        0, ModuleUi.dp(activity, 44), 1f
                );
                if (col > 0) {
                    params.setMarginStart(ModuleUi.dp(activity, 8));
                }
                row.addView(chip, params);
            }
            LinearLayout.LayoutParams rowParams = ModuleUi.matchWrap();
            if (rowIdx > 0) {
                rowParams.topMargin = ModuleUi.dp(activity, 8);
            }
            grid.addView(row, rowParams);
        }
        return grid;
    }

    private void refreshTypeChips() {
        for (int i = 0; i < TYPES.length; i++) {
            ModuleUi.styleChip(typeChips[i], TYPES[i] == selectedType);
        }
    }

    private void showDatePicker(TextView dateField, TextView timeField, TextView errorView) {
        new DatePickerDialog(
                activity,
                (view, year, month, day) -> {
                    scheduled.set(Calendar.YEAR, year);
                    scheduled.set(Calendar.MONTH, month);
                    scheduled.set(Calendar.DAY_OF_MONTH, day);
                    errorView.setVisibility(View.GONE);
                    updateDateTimeFields(dateField, timeField);
                },
                scheduled.get(Calendar.YEAR),
                scheduled.get(Calendar.MONTH),
                scheduled.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void showTimePicker(TextView dateField, TextView timeField, TextView errorView) {
        new TimePickerDialog(
                activity,
                (view, hour, minute) -> {
                    scheduled.set(Calendar.HOUR_OF_DAY, hour);
                    scheduled.set(Calendar.MINUTE, minute);
                    errorView.setVisibility(View.GONE);
                    updateDateTimeFields(dateField, timeField);
                },
                scheduled.get(Calendar.HOUR_OF_DAY),
                scheduled.get(Calendar.MINUTE),
                DateFormat.is24HourFormat(activity)
        ).show();
    }

    private void updateDateTimeFields(TextView dateField, TextView timeField) {
        long timestamp = scheduled.getTimeInMillis();
        dateField.setText(DoseFormatter.formatDate(timestamp));
        timeField.setText(DoseFormatter.formatTime(timestamp));
    }

    private void updateReminderHourField(TextView field) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, reminderHourMinutes / 60);
        cal.set(Calendar.MINUTE, reminderHourMinutes % 60);
        field.setText(DateFormat.getTimeFormat(activity).format(cal.getTime()));
    }

    private static String joinLines(List<String> lines) {
        if (lines == null || lines.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (String line : lines) {
            if (line == null || line.trim().isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(line.trim());
        }
        return sb.toString();
    }

    private static List<String> parseLines(String raw) {
        List<String> result = new ArrayList<>();
        if (raw == null || raw.trim().isEmpty()) {
            return result;
        }
        String[] parts = raw.split("\\r?\\n");
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }
}
