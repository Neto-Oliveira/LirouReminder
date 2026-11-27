package com.liroureminder.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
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
    private final boolean[] weekdaySelected = new boolean[7];
    private final TextView[] weekdayChips = new TextView[7];
    private final TextView[] unitPills = new TextView[DoseUnit.values().length];
    private final TextView[] schedulePills = new TextView[ScheduleType.values().length];

    private DoseUnit selectedUnit = DoseUnit.TABLET;
    private ScheduleType selectedSchedule = ScheduleType.INTERVAL;

    private EditText nameInput;
    private EditText doseInput;
    private LinearLayout intervalContainer;
    private EditText intervalInput;
    private LinearLayout fixedTimesContainer;
    private EditText fixedTimesInput;
    private LinearLayout daysContainer;
    private TextView daysErrorView;
    private TextView startDateLabel;
    private TextView dateButton;
    private TextView timeButton;
    private EditText durationInput;

    public MedicationFormDialog(Activity activity, Medication existing, Listener listener) {
        this.activity = activity;
        this.existing = existing;
        this.listener = listener;
        for (int i = 0; i < 7; i++) {
            weekdaySelected[i] = true;
        }
        if (existing == null) {
            firstDose.add(Calendar.MINUTE, 5);
            firstDose.set(Calendar.SECOND, 0);
            firstDose.set(Calendar.MILLISECOND, 0);
        } else {
            firstDose.setTimeInMillis(existing.getFirstDoseAt());
            selectedUnit = existing.getUnit();
            selectedSchedule = existing.getScheduleType();
            int mask = existing.getDaysOfWeekMask();
            for (int i = 0; i < 7; i++) {
                weekdaySelected[i] = (mask & NextDoseCalculator.dayBit(Calendar.SUNDAY + i)) != 0;
            }
        }
    }

    public void show() {
        LinearLayout outer = new LinearLayout(activity);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundResource(R.drawable.bg_dialog);
        int pad = dp(20);
        outer.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(activity);
        title.setText(existing == null
                ? R.string.add_medication_title
                : R.string.edit_medication_title);
        title.setTextColor(activity.getColor(R.color.color_text_primary));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        outer.addView(title, matchWrapParams());

        ScrollView scrollView = new ScrollView(activity);
        scrollView.setVerticalScrollBarEnabled(false);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(0, dp(14), 0, dp(8));
        scrollView.addView(form, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        );
        outer.addView(scrollView, scrollParams);

        nameInput = addEditText(
                form, R.string.medication_name_label, R.string.medication_name_hint,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        );
        nameInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});

        doseInput = addEditText(
                form, R.string.dose_label, R.string.dose_hint,
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
        );

        addLabel(form, R.string.unit_label);
        form.addView(buildUnitSelector(), bottomMarginParams(dp(12)));

        addLabel(form, R.string.schedule_type_label);
        form.addView(buildScheduleSelector(), bottomMarginParams(dp(12)));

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
        addLabel(daysContainer, R.string.days_of_week_label);
        daysContainer.addView(buildWeekdayChipsRow(), bottomMarginParams(dp(4)));
        daysErrorView = new TextView(activity);
        daysErrorView.setTextColor(activity.getColor(R.color.color_error));
        daysErrorView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        daysErrorView.setVisibility(View.GONE);
        daysContainer.addView(daysErrorView, bottomMarginParams(dp(8)));
        form.addView(daysContainer, matchWrapParams());

        startDateLabel = addLabel(form, R.string.first_dose_label);
        LinearLayout dateTimeRow = new LinearLayout(activity);
        dateTimeRow.setOrientation(LinearLayout.HORIZONTAL);
        dateButton = createPickerField();
        timeButton = createPickerField();
        LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(
                0, dp(46), 1f
        );
        LinearLayout.LayoutParams timeParams = new LinearLayout.LayoutParams(
                0, dp(46), 1f
        );
        timeParams.setMarginStart(dp(8));
        dateTimeRow.addView(dateButton, dateParams);
        dateTimeRow.addView(timeButton, timeParams);
        form.addView(dateTimeRow, bottomMarginParams(dp(12)));

        durationInput = addEditText(
                form, R.string.duration_label, R.string.duration_hint,
                InputType.TYPE_CLASS_NUMBER
        );

        dateButton.setOnClickListener(view -> showDatePicker());
        timeButton.setOnClickListener(view -> showTimePicker());

        populateExistingValues();
        updateDateTimeButtons();
        refreshUnitPills();
        refreshSchedulePills();
        refreshWeekdayChips();
        updateScheduleFieldsVisibility();

        LinearLayout footer = new LinearLayout(activity);
        footer.setOrientation(LinearLayout.HORIZONTAL);
        footer.setPadding(0, dp(12), 0, 0);
        TextView cancelBtn = createDialogActionButton(
                activity.getString(R.string.cancel), false
        );
        TextView saveBtn = createDialogActionButton(
                activity.getString(R.string.save), true
        );
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
                0, dp(46), 1f
        );
        cancelParams.setMarginEnd(dp(6));
        LinearLayout.LayoutParams saveParams = new LinearLayout.LayoutParams(
                0, dp(46), 1f
        );
        saveParams.setMarginStart(dp(6));
        footer.addView(cancelBtn, cancelParams);
        footer.addView(saveBtn, saveParams);
        outer.addView(footer, matchWrapParams());

        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(outer)
                .create();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
        }
        cancelBtn.setOnClickListener(view -> dialog.dismiss());
        saveBtn.setOnClickListener(view -> {
            Medication medication = validateAndBuild();
            if (medication != null) {
                listener.onSave(medication);
                dialog.dismiss();
            }
        });
        dialog.show();
    }

    private LinearLayout buildUnitSelector() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        String[] entries = activity.getResources().getStringArray(R.array.unit_entries);
        DoseUnit[] units = DoseUnit.values();
        for (int i = 0; i < units.length; i++) {
            final DoseUnit unit = units[i];
            TextView pill = new TextView(activity);
            pill.setText(entries[i]);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            pill.setTypeface(Typeface.DEFAULT_BOLD);
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            pill.setPadding(dp(6), dp(10), dp(6), dp(10));
            pill.setOnClickListener(v -> {
                selectedUnit = unit;
                refreshUnitPills();
            });
            unitPills[i] = pill;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            );
            if (i > 0) {
                params.setMarginStart(dp(6));
            }
            row.addView(pill, params);
        }
        return row;
    }

    private LinearLayout buildScheduleSelector() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int[] labels = {
                R.string.schedule_pill_interval,
                R.string.schedule_pill_fixed,
                R.string.schedule_pill_days
        };
        ScheduleType[] types = ScheduleType.values();
        for (int i = 0; i < types.length; i++) {
            final ScheduleType type = types[i];
            TextView pill = new TextView(activity);
            pill.setText(labels[i]);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            pill.setTypeface(Typeface.DEFAULT_BOLD);
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            pill.setPadding(dp(6), dp(10), dp(6), dp(10));
            pill.setOnClickListener(v -> {
                selectedSchedule = type;
                refreshSchedulePills();
                updateScheduleFieldsVisibility();
            });
            schedulePills[i] = pill;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
            );
            if (i > 0) {
                params.setMarginStart(dp(6));
            }
            row.addView(pill, params);
        }
        return row;
    }

    private LinearLayout buildWeekdayChipsRow() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        String[] initials = activity.getResources().getStringArray(R.array.weekday_initial_labels);
        String[] descriptions = activity.getResources().getStringArray(R.array.weekday_short_labels);
        int size = dp(38);
        for (int i = 0; i < 7; i++) {
            final int index = i;
            TextView chip = new TextView(activity);
            chip.setText(initials[i]);
            chip.setContentDescription(descriptions[i]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setGravity(Gravity.CENTER);
            chip.setOnClickListener(v -> {
                weekdaySelected[index] = !weekdaySelected[index];
                daysErrorView.setVisibility(View.GONE);
                refreshWeekdayChips();
            });
            weekdayChips[i] = chip;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
            if (i > 0) {
                params.setMarginStart(dp(6));
            }
            row.addView(chip, params);
        }
        return row;
    }

    private void refreshUnitPills() {
        DoseUnit[] units = DoseUnit.values();
        for (int i = 0; i < units.length; i++) {
            styleSelectablePill(unitPills[i], units[i] == selectedUnit);
        }
    }

    private void refreshSchedulePills() {
        ScheduleType[] types = ScheduleType.values();
        for (int i = 0; i < types.length; i++) {
            styleSelectablePill(schedulePills[i], types[i] == selectedSchedule);
        }
    }

    private void refreshWeekdayChips() {
        for (int i = 0; i < 7; i++) {
            boolean active = weekdaySelected[i];
            GradientDrawable bg = new GradientDrawable();
            bg.setShape(GradientDrawable.OVAL);
            bg.setColor(activity.getColor(
                    active ? R.color.cornflower : R.color.color_pill_bg
            ));
            weekdayChips[i].setBackground(bg);
            weekdayChips[i].setTextColor(active
                    ? Color.WHITE
                    : activity.getColor(R.color.color_text_secondary));
        }
    }

    private void styleSelectablePill(TextView pill, boolean selected) {
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(999));
        bg.setColor(activity.getColor(
                selected ? R.color.cornflower : R.color.color_pill_bg
        ));
        pill.setBackground(bg);
        pill.setTextColor(selected
                ? Color.WHITE
                : activity.getColor(R.color.color_pill_text));
    }

    private void updateScheduleFieldsVisibility() {
        boolean isInterval = selectedSchedule == ScheduleType.INTERVAL;
        boolean isSpecificDays = selectedSchedule == ScheduleType.SPECIFIC_DAYS;
        intervalContainer.setVisibility(isInterval ? View.VISIBLE : View.GONE);
        fixedTimesContainer.setVisibility(isInterval ? View.GONE : View.VISIBLE);
        daysContainer.setVisibility(isSpecificDays ? View.VISIBLE : View.GONE);
        timeButton.setVisibility(isInterval ? View.VISIBLE : View.GONE);
        startDateLabel.setText(isInterval ? R.string.first_dose_label : R.string.start_date_label);
        daysErrorView.setVisibility(View.GONE);
    }

    private EditText addEditText(LinearLayout form, int labelRes, int hintRes, int inputType) {
        addLabel(form, labelRes);
        EditText input = new EditText(activity);
        input.setId(View.generateViewId());
        input.setHint(hintRes);
        input.setHintTextColor(activity.getColor(R.color.color_text_secondary));
        input.setTextColor(activity.getColor(R.color.color_text_primary));
        input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        input.setInputType(inputType);
        input.setSingleLine(true);
        input.setBackgroundResource(R.drawable.bg_input);
        input.setPadding(dp(14), dp(12), dp(14), dp(12));
        form.addView(input, bottomMarginParams(dp(12)));
        return input;
    }

    private TextView addLabel(LinearLayout form, int textRes) {
        TextView label = new TextView(activity);
        label.setText(textRes);
        label.setTextColor(activity.getColor(R.color.color_text_secondary));
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        label.setTypeface(Typeface.DEFAULT_BOLD);
        form.addView(label, bottomMarginParams(dp(6)));
        return label;
    }

    private TextView createPickerField() {
        TextView view = new TextView(activity);
        view.setBackgroundResource(R.drawable.bg_input);
        view.setGravity(Gravity.CENTER);
        view.setTextColor(activity.getColor(R.color.color_text_primary));
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        view.setTypeface(Typeface.DEFAULT_BOLD);
        view.setClickable(true);
        view.setFocusable(true);
        return view;
    }

    private TextView createDialogActionButton(String text, boolean primary) {
        TextView button = new TextView(activity);
        button.setText(text);
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        button.setTypeface(Typeface.DEFAULT_BOLD);
        button.setClickable(true);
        button.setFocusable(true);
        if (primary) {
            button.setBackgroundResource(R.drawable.bg_hero_btn_orange);
            button.setTextColor(activity.getColor(R.color.hero_on_orange));
        } else {
            button.setBackgroundResource(R.drawable.bg_pill_subtle);
            button.setTextColor(activity.getColor(R.color.color_pill_text));
        }
        return button;
    }

    private void populateExistingValues() {
        if (existing == null) {
            return;
        }
        nameInput.setText(existing.getName());
        doseInput.setText(DoseFormatter.formatDose(existing.getDose()));
        intervalInput.setText(String.valueOf(existing.getIntervalHours()));
        fixedTimesInput.setText(existing.getFixedTimes());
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

        int intervalHours = 24;
        String canonicalFixedTimes = "";
        int daysMask = Medication.ALL_DAYS_MASK;

        if (selectedSchedule == ScheduleType.INTERVAL) {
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
            if (selectedSchedule == ScheduleType.SPECIFIC_DAYS) {
                int selectedMask = 0;
                for (int i = 0; i < 7; i++) {
                    if (weekdaySelected[i]) {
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
        if (selectedSchedule == ScheduleType.INTERVAL) {
            firstDoseAt = firstDose.getTimeInMillis();
        } else {
            Calendar startOfDay = (Calendar) firstDose.clone();
            startOfDay.set(Calendar.HOUR_OF_DAY, 0);
            startOfDay.set(Calendar.MINUTE, 0);
            startOfDay.set(Calendar.SECOND, 0);
            startOfDay.set(Calendar.MILLISECOND, 0);
            firstDoseAt = startOfDay.getTimeInMillis();
        }

        Medication candidate = new Medication(
                existing == null ? 0L : existing.getId(),
                name,
                dose,
                selectedUnit,
                intervalHours,
                firstDoseAt,
                existing == null || existing.isActive(),
                existing == null ? 0L : existing.getScheduleRevision(),
                selectedSchedule,
                canonicalFixedTimes,
                daysMask,
                durationDays
        );

        try {
            NextDoseCalculator.nextOccurrence(
                    candidate, System.currentTimeMillis(), TimeZone.getDefault()
            );
        } catch (ArithmeticException | IllegalArgumentException exception) {
            if (selectedSchedule == ScheduleType.INTERVAL) {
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

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, activity.getResources().getDisplayMetrics()
        ));
    }

    private static LinearLayout.LayoutParams matchWrapParams() {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT
        );
    }

    private static LinearLayout.LayoutParams bottomMarginParams(int bottomMargin) {
        LinearLayout.LayoutParams params = matchWrapParams();
        params.bottomMargin = bottomMargin;
        return params;
    }
}
