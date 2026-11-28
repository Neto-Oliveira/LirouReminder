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
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.liroureminder.R;
import com.liroureminder.model.DoseUnit;
import com.liroureminder.model.Medication;
import com.liroureminder.model.ScheduleType;
import com.liroureminder.reminders.NextDoseCalculator;

import java.time.YearMonth;
import java.util.Calendar;
import java.util.TimeZone;

public final class MedicationFormDialog {
    public interface Listener {
        void onSave(Medication medication);
    }

    private enum TopMode {
        INTERVAL,
        FIXED_TIMES,
        BY_DAYS
    }

    private enum DaysFilter {
        WEEKLY,
        ONCE_A_WEEK,
        BIWEEKLY,
        MONTHLY
    }

    private final Activity activity;
    private final Medication existing;
    private final Listener listener;
    private final Calendar firstDose = Calendar.getInstance();
    private final boolean[] weekdaySelected = new boolean[7];
    private final TextView[] weekdayChips = new TextView[7];
    private final TextView[] unitPills = new TextView[DoseUnit.values().length];
    private final TextView[] topModePills = new TextView[TopMode.values().length];
    private final TextView[] daysFilterPills = new TextView[DaysFilter.values().length];

    private DoseUnit selectedUnit = DoseUnit.TABLET;
    private TopMode selectedTopMode = TopMode.INTERVAL;
    private DaysFilter selectedDaysFilter = DaysFilter.WEEKLY;
    private int monthlyDayOfMonth;

    private EditText nameInput;
    private EditText doseInput;
    private LinearLayout intervalContainer;
    private EditText intervalInput;
    private LinearLayout fixedTimesContainer;
    private EditText fixedTimesInput;
    private LinearLayout daysContainer;
    private LinearLayout weekdayChipsSection;
    private TextView biweeklyHintView;
    private LinearLayout monthlySection;
    private TextView monthlyLabelView;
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
            monthlyDayOfMonth = firstDose.get(Calendar.DAY_OF_MONTH);
        } else {
            firstDose.setTimeInMillis(existing.getFirstDoseAt());
            monthlyDayOfMonth = firstDose.get(Calendar.DAY_OF_MONTH);
            selectedUnit = existing.getUnit();
            int mask = existing.getDaysOfWeekMask() & Medication.ALL_DAYS_MASK;
            for (int i = 0; i < 7; i++) {
                weekdaySelected[i] = (mask & NextDoseCalculator.dayBit(Calendar.SUNDAY + i)) != 0;
            }
            ScheduleType type = existing.getScheduleType();
            if (type == ScheduleType.INTERVAL) {
                selectedTopMode = TopMode.INTERVAL;
            } else if (type == ScheduleType.FIXED_TIMES) {
                selectedTopMode = TopMode.FIXED_TIMES;
            } else {
                selectedTopMode = TopMode.BY_DAYS;
                if (type == ScheduleType.BIWEEKLY) {
                    selectedDaysFilter = DaysFilter.BIWEEKLY;
                } else if (type == ScheduleType.MONTHLY) {
                    selectedDaysFilter = DaysFilter.MONTHLY;
                } else if (Integer.bitCount(mask) == 1) {
                    selectedDaysFilter = DaysFilter.ONCE_A_WEEK;
                } else {
                    selectedDaysFilter = DaysFilter.WEEKLY;
                }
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
        form.addView(buildTopModeSelector(), bottomMarginParams(dp(12)));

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

        daysContainer = buildDaysSection();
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
        refreshTopModePills();
        refreshDaysFilterPills();
        refreshWeekdayChips();
        refreshMonthlyLabel();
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

    private LinearLayout buildDaysSection() {
        LinearLayout section = new LinearLayout(activity);
        section.setOrientation(LinearLayout.VERTICAL);

        addLabel(section, R.string.days_of_week_label);
        section.addView(buildDaysFilterBar(), bottomMarginParams(dp(10)));

        weekdayChipsSection = new LinearLayout(activity);
        weekdayChipsSection.setOrientation(LinearLayout.VERTICAL);
        weekdayChipsSection.addView(buildWeekdayChipsRow(), bottomMarginParams(dp(6)));

        biweeklyHintView = new TextView(activity);
        biweeklyHintView.setText(R.string.days_biweekly_hint);
        biweeklyHintView.setTextColor(activity.getColor(R.color.color_text_secondary));
        biweeklyHintView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        biweeklyHintView.setGravity(Gravity.CENTER);
        biweeklyHintView.setVisibility(View.GONE);
        weekdayChipsSection.addView(biweeklyHintView, bottomMarginParams(dp(4)));
        section.addView(weekdayChipsSection, matchWrapParams());

        monthlySection = buildMonthlySelector();
        section.addView(monthlySection, bottomMarginParams(dp(8)));

        daysErrorView = new TextView(activity);
        daysErrorView.setTextColor(activity.getColor(R.color.color_error));
        daysErrorView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        daysErrorView.setVisibility(View.GONE);
        section.addView(daysErrorView, bottomMarginParams(dp(8)));
        return section;
    }

    private HorizontalScrollView buildDaysFilterBar() {
        HorizontalScrollView scroll = new HorizontalScrollView(activity);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int[] labels = {
                R.string.days_filter_weekly,
                R.string.days_filter_once_week,
                R.string.days_filter_biweekly,
                R.string.days_filter_monthly
        };
        DaysFilter[] filters = DaysFilter.values();
        for (int i = 0; i < filters.length; i++) {
            final DaysFilter filter = filters[i];
            TextView pill = new TextView(activity);
            pill.setText(labels[i]);
            pill.setAllCaps(false);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            pill.setTypeface(Typeface.DEFAULT_BOLD);
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            pill.setPadding(dp(13), dp(9), dp(13), dp(9));
            pill.setOnClickListener(v -> onSelectDaysFilter(filter));
            daysFilterPills[i] = pill;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
            );
            if (i > 0) {
                params.setMarginStart(dp(6));
            }
            row.addView(pill, params);
        }
        scroll.addView(row, new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT
        ));
        return scroll;
    }

    private LinearLayout buildMonthlySelector() {
        LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setBackgroundResource(R.drawable.bg_input);
        container.setPadding(dp(14), dp(12), dp(14), dp(12));

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView decBtn = createStepCircleButton("-", R.string.days_monthly_dec);
        decBtn.setOnClickListener(v -> adjustMonthlyDay(-1));

        monthlyLabelView = new TextView(activity);
        monthlyLabelView.setTextColor(activity.getColor(R.color.color_text_primary));
        monthlyLabelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        monthlyLabelView.setTypeface(Typeface.DEFAULT_BOLD);
        monthlyLabelView.setGravity(Gravity.CENTER);

        TextView incBtn = createStepCircleButton("+", R.string.days_monthly_inc);
        incBtn.setOnClickListener(v -> adjustMonthlyDay(1));

        row.addView(decBtn, new LinearLayout.LayoutParams(dp(36), dp(36)));
        row.addView(monthlyLabelView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f
        ));
        row.addView(incBtn, new LinearLayout.LayoutParams(dp(36), dp(36)));
        container.addView(row, matchWrapParams());

        TextView hint = new TextView(activity);
        hint.setText(R.string.days_monthly_hint);
        hint.setTextColor(activity.getColor(R.color.color_text_secondary));
        hint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        hint.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams hintParams = matchWrapParams();
        hintParams.topMargin = dp(6);
        container.addView(hint, hintParams);
        return container;
    }

    private TextView createStepCircleButton(String symbol, int descRes) {
        TextView btn = new TextView(activity);
        btn.setText(symbol);
        btn.setContentDescription(activity.getString(descRes));
        btn.setGravity(Gravity.CENTER);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        btn.setTypeface(Typeface.DEFAULT_BOLD);
        btn.setTextColor(activity.getColor(R.color.color_pill_text));
        btn.setClickable(true);
        btn.setFocusable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(activity.getColor(R.color.color_pill_bg));
        btn.setBackground(bg);
        return btn;
    }

    private void onSelectDaysFilter(DaysFilter filter) {
        selectedDaysFilter = filter;
        daysErrorView.setVisibility(View.GONE);
        if (filter == DaysFilter.ONCE_A_WEEK) {
            if (countSelectedWeekdays() != 1) {
                selectSingleWeekday(firstDose.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY);
            }
        } else if (filter == DaysFilter.BIWEEKLY) {
            if (countSelectedWeekdays() == 7 || countSelectedWeekdays() == 0) {
                selectSingleWeekday(firstDose.get(Calendar.DAY_OF_WEEK) - Calendar.SUNDAY);
            }
        } else if (filter == DaysFilter.MONTHLY) {
            monthlyDayOfMonth = firstDose.get(Calendar.DAY_OF_MONTH);
            refreshMonthlyLabel();
        }
        refreshDaysFilterPills();
        refreshWeekdayChips();
        updateScheduleFieldsVisibility();
    }

    private void adjustMonthlyDay(int delta) {
        int next = monthlyDayOfMonth + delta;
        if (next < 1) {
            next = 31;
        } else if (next > 31) {
            next = 1;
        }
        monthlyDayOfMonth = next;
        syncFirstDoseToMonthlyDay(next);
        refreshMonthlyLabel();
        updateDateTimeButtons();
    }

    private void syncFirstDoseToMonthlyDay(int targetDay) {
        int year = firstDose.get(Calendar.YEAR);
        int monthOneBased = firstDose.get(Calendar.MONTH) + 1;
        YearMonth ym = YearMonth.of(year, monthOneBased);
        int guard = 0;
        while (ym.lengthOfMonth() < targetDay && guard < 12) {
            ym = ym.plusMonths(1);
            guard++;
        }
        firstDose.set(Calendar.YEAR, ym.getYear());
        firstDose.set(Calendar.MONTH, ym.getMonthValue() - 1);
        firstDose.set(Calendar.DAY_OF_MONTH, Math.min(targetDay, ym.lengthOfMonth()));
    }

    private void selectSingleWeekday(int dayIndex) {
        for (int i = 0; i < 7; i++) {
            weekdaySelected[i] = (i == dayIndex);
        }
    }

    private int countSelectedWeekdays() {
        int count = 0;
        for (boolean selected : weekdaySelected) {
            if (selected) {
                count++;
            }
        }
        return count;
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
            pill.setAllCaps(false);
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

    private LinearLayout buildTopModeSelector() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        int[] labels = {
                R.string.schedule_pill_interval,
                R.string.schedule_pill_fixed,
                R.string.schedule_pill_days
        };
        TopMode[] modes = TopMode.values();
        for (int i = 0; i < modes.length; i++) {
            final TopMode mode = modes[i];
            TextView pill = new TextView(activity);
            pill.setText(labels[i]);
            pill.setAllCaps(false);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            pill.setTypeface(Typeface.DEFAULT_BOLD);
            pill.setGravity(Gravity.CENTER);
            pill.setSingleLine(true);
            pill.setPadding(dp(6), dp(10), dp(6), dp(10));
            pill.setOnClickListener(v -> {
                selectedTopMode = mode;
                refreshTopModePills();
                updateScheduleFieldsVisibility();
            });
            topModePills[i] = pill;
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
                if (selectedDaysFilter == DaysFilter.ONCE_A_WEEK) {
                    selectSingleWeekday(index);
                } else {
                    weekdaySelected[index] = !weekdaySelected[index];
                }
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

    private void refreshTopModePills() {
        TopMode[] modes = TopMode.values();
        for (int i = 0; i < modes.length; i++) {
            styleSelectablePill(topModePills[i], modes[i] == selectedTopMode);
        }
    }

    private void refreshDaysFilterPills() {
        DaysFilter[] filters = DaysFilter.values();
        for (int i = 0; i < filters.length; i++) {
            styleSelectablePill(daysFilterPills[i], filters[i] == selectedDaysFilter);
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

    private void refreshMonthlyLabel() {
        monthlyLabelView.setText(activity.getString(R.string.days_monthly_label, monthlyDayOfMonth));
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
        boolean isInterval = selectedTopMode == TopMode.INTERVAL;
        boolean isByDays = selectedTopMode == TopMode.BY_DAYS;
        boolean isMonthly = isByDays && selectedDaysFilter == DaysFilter.MONTHLY;
        boolean isBiweekly = isByDays && selectedDaysFilter == DaysFilter.BIWEEKLY;

        intervalContainer.setVisibility(isInterval ? View.VISIBLE : View.GONE);
        fixedTimesContainer.setVisibility(isInterval ? View.GONE : View.VISIBLE);
        daysContainer.setVisibility(isByDays ? View.VISIBLE : View.GONE);
        weekdayChipsSection.setVisibility(isMonthly ? View.GONE : View.VISIBLE);
        biweeklyHintView.setVisibility(isBiweekly ? View.VISIBLE : View.GONE);
        monthlySection.setVisibility(isMonthly ? View.VISIBLE : View.GONE);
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
                    monthlyDayOfMonth = dayOfMonth;
                    refreshMonthlyLabel();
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

        ScheduleType scheduleType = resolveScheduleType();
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
            if (scheduleType == ScheduleType.SPECIFIC_DAYS || scheduleType == ScheduleType.BIWEEKLY) {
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

        Medication candidate = new Medication(
                existing == null ? 0L : existing.getId(),
                name,
                dose,
                selectedUnit,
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

    private ScheduleType resolveScheduleType() {
        if (selectedTopMode == TopMode.INTERVAL) {
            return ScheduleType.INTERVAL;
        }
        if (selectedTopMode == TopMode.FIXED_TIMES) {
            return ScheduleType.FIXED_TIMES;
        }
        if (selectedDaysFilter == DaysFilter.BIWEEKLY) {
            return ScheduleType.BIWEEKLY;
        }
        if (selectedDaysFilter == DaysFilter.MONTHLY) {
            return ScheduleType.MONTHLY;
        }
        return ScheduleType.SPECIFIC_DAYS;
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
