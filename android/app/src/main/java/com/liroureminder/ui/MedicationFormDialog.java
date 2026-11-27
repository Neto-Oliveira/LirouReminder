package com.liroureminder.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.text.InputFilter;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import com.liroureminder.R;
import com.liroureminder.model.DoseUnit;
import com.liroureminder.model.Medication;
import com.liroureminder.model.ScheduleType;
import com.liroureminder.reminders.NextDoseCalculator;

import java.util.Calendar;
import java.util.TimeZone;

public final class MedicationFormDialog {
    public interface Listener {
        void onSave(Medication medication);
    }

    private final Activity activity;
    private final Medication existing;
    private final Listener listener;
    private final Calendar firstDose = Calendar.getInstance();
    private final CheckBox[] weekdayChecks = new CheckBox[7];

    private EditText nameInput;
    private EditText doseInput;
    private Spinner unitInput;
    private Spinner scheduleTypeInput;
    private LinearLayout intervalContainer;
    private EditText intervalInput;
    private LinearLayout fixedTimesContainer;
    private EditText fixedTimesInput;
    private LinearLayout daysContainer;
    private TextView daysErrorView;
    private TextView startDateLabel;
    private Button dateButton;
    private Button timeButton;
    private EditText durationInput;

    public MedicationFormDialog(Activity activity, Medication existing, Listener listener) {
        this.activity = activity;
        this.existing = existing;
        this.listener = listener;
        if (existing == null) {
            firstDose.add(Calendar.MINUTE, 5);
            firstDose.set(Calendar.SECOND, 0);
            firstDose.set(Calendar.MILLISECOND, 0);
        } else {
            firstDose.setTimeInMillis(existing.getFirstDoseAt());
        }
    }

    public void show() {
        ScrollView scrollView = new ScrollView(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = activity.getResources().getDimensionPixelSize(R.dimen.space_m);
        form.setPadding(padding, padding, padding, padding);
        scrollView.addView(form, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));

        nameInput = addEditText(
                form, R.string.medication_name_label, R.string.medication_name_hint,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        );
        nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});
        doseInput = addEditText(
                form, R.string.dose_label, R.string.dose_hint,
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
        );
        unitInput = addSpinner(form, R.string.unit_label, R.array.unit_entries);
        scheduleTypeInput = addSpinner(
                form, R.string.schedule_type_label, R.array.schedule_type_entries
        );

        intervalContainer = new LinearLayout(activity);
        intervalContainer.setOrientation(LinearLayout.VERTICAL);
        intervalInput = addEditText(
                intervalContainer, R.string.interval_label, R.string.interval_hint,
                InputType.TYPE_CLASS_NUMBER
        );
        form.addView(intervalContainer, matchWrapParams());

        fixedTimesContainer = new LinearLayout(activity);
        fixedTimesContainer.setOrientation(LinearLayout.VERTICAL);
        fixedTimesInput = addEditText(
                fixedTimesContainer, R.string.fixed_times_label, R.string.fixed_times_hint,
                InputType.TYPE_CLASS_TEXT
        );
        form.addView(fixedTimesContainer, matchWrapParams());

        daysContainer = new LinearLayout(activity);
        daysContainer.setOrientation(LinearLayout.VERTICAL);
        addLabel(daysContainer, R.string.days_of_week_label, null);
        String[] dayLabels = activity.getResources().getStringArray(R.array.weekday_short_labels);
        LinearLayout row1 = createDaysRow(dayLabels, 0, 4);
        LinearLayout row2 = createDaysRow(dayLabels, 4, 7);
        daysContainer.addView(row1, matchWrapParams());
        daysContainer.addView(row2, matchWrapParams());
        daysErrorView = new TextView(activity);
        daysErrorView.setTextAppearance(R.style.TextAppearance_Lirou_Secondary);
        daysErrorView.setTextColor(activity.getColor(R.color.color_error));
        daysErrorView.setVisibility(View.GONE);
        daysContainer.addView(daysErrorView, matchWrapParams());
        form.addView(daysContainer, matchWrapParams());

        startDateLabel = addLabel(form, R.string.first_dose_label, null);
        LinearLayout dateTimeRow = new LinearLayout(activity);
        dateTimeRow.setOrientation(LinearLayout.HORIZONTAL);
        dateButton = new Button(activity);
        timeButton = new Button(activity);
        LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        LinearLayout.LayoutParams timeParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        );
        timeParams.setMargins(
                activity.getResources().getDimensionPixelSize(R.dimen.space_s), 0, 0, 0
        );
        dateTimeRow.addView(dateButton, dateParams);
        dateTimeRow.addView(timeButton, timeParams);
        LinearLayout.LayoutParams rowParams = matchWrapParams();
        rowParams.bottomMargin = activity.getResources().getDimensionPixelSize(R.dimen.space_s);
        form.addView(dateTimeRow, rowParams);

        durationInput = addEditText(
                form, R.string.duration_label, R.string.duration_hint,
                InputType.TYPE_CLASS_NUMBER
        );

        dateButton.setOnClickListener(view -> showDatePicker());
        timeButton.setOnClickListener(view -> showTimePicker());
        scheduleTypeInput.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                updateScheduleFieldsVisibility(ScheduleType.values()[position]);
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
                updateScheduleFieldsVisibility(ScheduleType.INTERVAL);
            }
        });

        updateDateTimeButtons();
        populateExistingValues();
        updateScheduleFieldsVisibility(
                ScheduleType.values()[scheduleTypeInput.getSelectedItemPosition()]
        );

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle(existing == null
                        ? R.string.add_medication_title
                        : R.string.edit_medication_title)
                .setView(scrollView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null)
                .create();
        dialog.setOnShowListener(ignored ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
                    Medication medication = validateAndBuild();
                    if (medication != null) {
                        listener.onSave(medication);
                        dialog.dismiss();
                    }
                })
        );
        dialog.show();
    }

    private LinearLayout createDaysRow(String[] labels, int start, int end) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = start; i < end; i++) {
            CheckBox box = new CheckBox(activity);
            box.setText(labels[i]);
            box.setChecked(true);
            weekdayChecks[i] = box;
            row.addView(box, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            ));
        }
        return row;
    }

    private void updateScheduleFieldsVisibility(ScheduleType type) {
        boolean isInterval = type == ScheduleType.INTERVAL;
        boolean isSpecificDays = type == ScheduleType.SPECIFIC_DAYS;
        intervalContainer.setVisibility(isInterval ? View.VISIBLE : View.GONE);
        fixedTimesContainer.setVisibility(isInterval ? View.GONE : View.VISIBLE);
        daysContainer.setVisibility(isSpecificDays ? View.VISIBLE : View.GONE);
        timeButton.setVisibility(isInterval ? View.VISIBLE : View.GONE);
        startDateLabel.setText(isInterval ? R.string.first_dose_label : R.string.start_date_label);
        daysErrorView.setVisibility(View.GONE);
    }

    private EditText addEditText(LinearLayout form, int labelRes, int hintRes, int inputType) {
        EditText input = new EditText(activity);
        input.setId(View.generateViewId());
        input.setHint(hintRes);
        input.setInputType(inputType);
        input.setSingleLine(true);
        addLabel(form, labelRes, input);
        LinearLayout.LayoutParams params = matchWrapParams();
        params.bottomMargin = activity.getResources().getDimensionPixelSize(R.dimen.space_s);
        form.addView(input, params);
        return input;
    }

    private Spinner addSpinner(LinearLayout form, int labelRes, int arrayRes) {
        Spinner spinner = new Spinner(activity);
        spinner.setId(View.generateViewId());
        ArrayAdapter<CharSequence> adapter = ArrayAdapter.createFromResource(
                activity, arrayRes, android.R.layout.simple_spinner_item
        );
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        addLabel(form, labelRes, spinner);
        LinearLayout.LayoutParams params = matchWrapParams();
        params.bottomMargin = activity.getResources().getDimensionPixelSize(R.dimen.space_s);
        form.addView(spinner, params);
        return spinner;
    }

    private TextView addLabel(LinearLayout form, int textRes, View target) {
        TextView label = new TextView(activity);
        label.setTextAppearance(R.style.TextAppearance_Lirou_Body);
        label.setText(textRes);
        if (target != null) {
            label.setLabelFor(target.getId());
        }
        form.addView(label, matchWrapParams());
        return label;
    }

    private void populateExistingValues() {
        if (existing == null) {
            return;
        }
        nameInput.setText(existing.getName());
        doseInput.setText(DoseFormatter.formatDose(existing.getDose()));
        unitInput.setSelection(existing.getUnit().ordinal());
        scheduleTypeInput.setSelection(existing.getScheduleType().ordinal());
        intervalInput.setText(String.valueOf(existing.getIntervalHours()));
        fixedTimesInput.setText(existing.getFixedTimes());
        int mask = existing.getDaysOfWeekMask();
        for (int i = 0; i < 7; i++) {
            weekdayChecks[i].setChecked((mask & NextDoseCalculator.dayBit(Calendar.SUNDAY + i)) != 0);
        }
        if (existing.getDurationDays() != null) {
            durationInput.setText(String.valueOf(existing.getDurationDays()));
        }
    }

    private void showDatePicker() {
        new DatePickerDialog(
                activity,
                (view, year, month, dayOfMonth) -> {
                    firstDose.set(Calendar.YEAR, year);
                    firstDose.set(Calendar.MONTH, month);
                    firstDose.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                    updateDateTimeButtons();
                },
                firstDose.get(Calendar.YEAR),
                firstDose.get(Calendar.MONTH),
                firstDose.get(Calendar.DAY_OF_MONTH)
        ).show();
    }

    private void showTimePicker() {
        new TimePickerDialog(
                activity,
                (view, hourOfDay, minute) -> {
                    firstDose.set(Calendar.HOUR_OF_DAY, hourOfDay);
                    firstDose.set(Calendar.MINUTE, minute);
                    firstDose.set(Calendar.SECOND, 0);
                    firstDose.set(Calendar.MILLISECOND, 0);
                    updateDateTimeButtons();
                },
                firstDose.get(Calendar.HOUR_OF_DAY),
                firstDose.get(Calendar.MINUTE),
                DateFormat.is24HourFormat(activity)
        ).show();
    }

    private void updateDateTimeButtons() {
        long timestamp = firstDose.getTimeInMillis();
        dateButton.setText(DoseFormatter.formatDate(timestamp));
        timeButton.setText(DoseFormatter.formatTime(timestamp));
    }

    private Medication validateAndBuild() {
        String name = nameInput.getText().toString().trim();
        if (name.isEmpty()) {
            nameInput.setError(activity.getString(R.string.error_name_required));
            nameInput.requestFocus();
            return null;
        }

        double dose;
        try {
            dose = DoseFormatter.parseDose(doseInput.getText().toString());
            if (dose <= 0.0d || Double.isNaN(dose) || Double.isInfinite(dose)) {
                throw new NumberFormatException();
            }
        } catch (NumberFormatException exception) {
            doseInput.setError(activity.getString(R.string.error_dose_positive));
            doseInput.requestFocus();
            return null;
        }

        ScheduleType scheduleType = ScheduleType.values()[scheduleTypeInput.getSelectedItemPosition()];
        int intervalHours = 24;
        String canonicalFixedTimes = "";
        int daysMask = Medication.ALL_DAYS_MASK;

        if (scheduleType == ScheduleType.INTERVAL) {
            try {
                intervalHours = Integer.parseInt(intervalInput.getText().toString().trim());
                if (intervalHours <= 0) {
                    throw new NumberFormatException();
                }
            } catch (NumberFormatException exception) {
                intervalInput.setError(activity.getString(R.string.error_interval_positive));
                intervalInput.requestFocus();
                return null;
            }
        } else {
            try {
                int[] parsedMinutes = NextDoseCalculator.parseFixedTimes(
                        fixedTimesInput.getText().toString()
                );
                canonicalFixedTimes = NextDoseCalculator.formatFixedTimes(parsedMinutes);
            } catch (IllegalArgumentException exception) {
                fixedTimesInput.setError(activity.getString(R.string.error_fixed_times_invalid));
                fixedTimesInput.requestFocus();
                return null;
            }
            if (scheduleType == ScheduleType.SPECIFIC_DAYS) {
                int selectedMask = 0;
                for (int i = 0; i < 7; i++) {
                    if (weekdayChecks[i].isChecked()) {
                        selectedMask |= NextDoseCalculator.dayBit(Calendar.SUNDAY + i);
                    }
                }
                if (selectedMask == 0) {
                    daysErrorView.setText(R.string.error_days_required);
                    daysErrorView.setVisibility(View.VISIBLE);
                    return null;
                }
                daysMask = selectedMask;
            }
        }

        Integer durationDays = null;
        String durationRaw = durationInput.getText().toString().trim();
        if (!durationRaw.isEmpty()) {
            try {
                int parsedDuration = Integer.parseInt(durationRaw);
                if (parsedDuration <= 0) {
                    throw new NumberFormatException();
                }
                durationDays = parsedDuration;
            } catch (NumberFormatException exception) {
                durationInput.setError(activity.getString(R.string.error_duration_positive));
                durationInput.requestFocus();
                return null;
            }
        }

        long firstDoseAt;
        if (scheduleType == ScheduleType.INTERVAL) {
            firstDoseAt = firstDose.getTimeInMillis();
        } else {
            Calendar startOfDay = (Calendar) firstDose.clone();
            startOfDay.set(Calendar.HOUR_OF_DAY, 0);
            startOfDay.set(Calendar.MINUTE, 0);
            startOfDay.set(Calendar.SECOND, 0);
            startOfDay.set(Calendar.MILLISECOND, 0);
            firstDoseAt = startOfDay.getTimeInMillis();
        }

        DoseUnit unit = DoseUnit.values()[unitInput.getSelectedItemPosition()];
        Medication candidate = new Medication(
                existing == null ? 0L : existing.getId(),
                name,
                dose,
                unit,
                intervalHours,
                firstDoseAt,
                existing == null || existing.isActive(),
                existing == null ? 0L : existing.getScheduleRevision(),
                scheduleType,
                canonicalFixedTimes,
                daysMask,
                durationDays
        );

        try {
            NextDoseCalculator.nextOccurrence(
                    candidate, System.currentTimeMillis(), TimeZone.getDefault()
            );
        } catch (ArithmeticException | IllegalArgumentException exception) {
            if (scheduleType == ScheduleType.INTERVAL) {
                intervalInput.setError(activity.getString(R.string.error_schedule_overflow));
                intervalInput.requestFocus();
            } else {
                fixedTimesInput.setError(activity.getString(R.string.error_schedule_overflow));
                fixedTimesInput.requestFocus();
            }
            return null;
        }

        return candidate;
    }

    private static LinearLayout.LayoutParams matchWrapParams() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }
}
