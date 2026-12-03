package com.liroureminder.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.liroureminder.R;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public final class RoutineFormDialog {
    private static final int[] QUICK_MINUTES = {15, 30, 45, 60};
    private static final String[] WEEKDAY_INITIALS = {"S", "T", "Q", "Q", "S", "S", "D"};
    private static final String[] WEEKDAY_DESCRIPTIONS = {
            "Segunda-feira", "Terça-feira", "Quarta-feira", "Quinta-feira",
            "Sexta-feira", "Sábado", "Domingo"
    };

    public interface Listener {
        void onSave(Result result);
    }

    public static final class Result {
        public final String title;
        public final String firstStep;
        public final String rescueStep;
        public final int startMinutes;
        public final int durationMinutes;
        public final int followupMinutes;
        public final List<Integer> weekdays;

        Result(
                String title,
                String firstStep,
                String rescueStep,
                int startMinutes,
                int durationMinutes,
                int followupMinutes,
                List<Integer> weekdays
        ) {
            this.title = title;
            this.firstStep = firstStep;
            this.rescueStep = rescueStep;
            this.startMinutes = startMinutes;
            this.durationMinutes = durationMinutes;
            this.followupMinutes = followupMinutes;
            this.weekdays = weekdays;
        }
    }

    private final Activity activity;
    private final Listener listener;
    private final Result existing;
    private final int initialWeekday;
    private final boolean[] selectedWeekdays = new boolean[7];
    private int startMinutes = 8 * 60;

    public RoutineFormDialog(Activity activity, int initialWeekday, Listener listener) {
        this(activity, initialWeekday, null, listener);
    }

    public RoutineFormDialog(Activity activity, int initialWeekday, Result existing, Listener listener) {
        this.activity = activity;
        this.initialWeekday = Math.max(1, Math.min(7, initialWeekday));
        this.listener = listener;
        this.existing = existing;
        selectedWeekdays[this.initialWeekday - 1] = true;
        if (existing != null) {
            startMinutes = existing.startMinutes;
        }
    }

    public void show() {
        LinearLayout outer = ModuleUi.createDialogShell(
                activity,
                activity.getString(existing == null ? R.string.routine_form_add : R.string.routine_form_edit),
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
                form, R.string.routine_name_label, R.string.routine_name_hint,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        );
        titleInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(120)});

        EditText firstStepInput = ModuleUi.addFormInput(
                form, R.string.routine_first_step_label, R.string.routine_first_step_hint,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        );
        firstStepInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});

        EditText rescueStepInput = ModuleUi.addFormInput(
                form, R.string.routine_rescue_step_label, R.string.routine_rescue_step_hint,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        );
        rescueStepInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(160)});

        if (existing != null) {
            titleInput.setText(existing.title);
            firstStepInput.setText(existing.firstStep == null ? "" : existing.firstStep);
            rescueStepInput.setText(existing.rescueStep == null ? "" : existing.rescueStep);
        }

        ModuleUi.addFormLabel(form, R.string.routine_start_label);
        TextView timePickerField = ModuleUi.createPickerField(activity);
        updateTimeField(timePickerField);
        timePickerField.setOnClickListener(v -> new TimePickerDialog(
                activity,
                (view, hour, minute) -> {
                    startMinutes = hour * 60 + minute;
                    updateTimeField(timePickerField);
                },
                startMinutes / 60,
                startMinutes % 60,
                DateFormat.is24HourFormat(activity)
        ).show());
        form.addView(timePickerField, ModuleUi.bottomMargin(activity, 12));

        EditText durationInput = ModuleUi.addFormInput(
                form, R.string.routine_duration_label, 0, InputType.TYPE_CLASS_NUMBER
        );
        durationInput.setText(existing == null ? "60" : String.valueOf(existing.durationMinutes));
        addQuickMinuteChips(form, durationInput);

        EditText followupInput = ModuleUi.addFormInput(
                form, R.string.routine_followup_label, 0, InputType.TYPE_CLASS_NUMBER
        );
        followupInput.setText(existing == null ? "30" : String.valueOf(existing.followupMinutes));
        addQuickMinuteChips(form, followupInput);

        if (existing == null) {
            ModuleUi.addFormLabel(form, R.string.routine_copy_days_label);
            form.addView(buildCopyDaysRow(), ModuleUi.bottomMargin(activity, 8));
        }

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
                titleInput.setError(activity.getString(R.string.routine_error_name));
                titleInput.requestFocus();
                return;
            }
            Integer durationValue = positive(durationInput, R.string.routine_error_duration);
            Integer followupValue = positive(followupInput, R.string.routine_error_followup);
            if (durationValue == null || followupValue == null) {
                return;
            }
            List<Integer> targetWeekdays = collectSelectedWeekdays();
            listener.onSave(new Result(
                    name,
                    firstStepInput.getText().toString().trim(),
                    rescueStepInput.getText().toString().trim(),
                    startMinutes,
                    durationValue,
                    followupValue,
                    targetWeekdays
            ));
            dialog.dismiss();
        });
        dialog.show();
    }

    private void addQuickMinuteChips(LinearLayout form, EditText targetInput) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView[] chips = new TextView[QUICK_MINUTES.length];

        for (int i = 0; i < QUICK_MINUTES.length; i++) {
            final int minutes = QUICK_MINUTES[i];
            TextView chip = ModuleUi.createChip(
                    activity,
                    activity.getString(R.string.settings_snooze_option, minutes),
                    false
            );
            chip.setPadding(
                    ModuleUi.dp(activity, 6), ModuleUi.dp(activity, 10),
                    ModuleUi.dp(activity, 6), ModuleUi.dp(activity, 10)
            );
            chip.setOnClickListener(v -> {
                targetInput.setText(String.valueOf(minutes));
                targetInput.setSelection(targetInput.getText().length());
                targetInput.setError(null);
            });
            chips[i] = chip;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, ModuleUi.dp(activity, 44), 1f
            );
            if (i > 0) {
                params.setMarginStart(ModuleUi.dp(activity, 6));
            }
            row.addView(chip, params);
        }

        Runnable syncSelection = () -> {
            String raw = targetInput.getText().toString().trim();
            for (int i = 0; i < QUICK_MINUTES.length; i++) {
                ModuleUi.styleChip(chips[i], String.valueOf(QUICK_MINUTES[i]).equals(raw));
            }
        };
        syncSelection.run();
        targetInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                syncSelection.run();
            }
        });

        form.addView(row, ModuleUi.bottomMargin(activity, 12));
    }

    private LinearLayout buildCopyDaysRow() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        TextView[] chips = new TextView[7];
        int height = ModuleUi.dp(activity, 44);
        for (int i = 0; i < 7; i++) {
            final int index = i;
            final boolean isPrimaryDay = (i + 1) == initialWeekday;
            TextView chip = new TextView(activity);
            chip.setText(WEEKDAY_INITIALS[i]);
            chip.setContentDescription(WEEKDAY_DESCRIPTIONS[i]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            chip.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            chip.setGravity(Gravity.CENTER);
            chip.setClickable(true);
            chip.setFocusable(true);
            ModuleUi.styleChip(chip, selectedWeekdays[i]);
            chip.setOnClickListener(v -> {
                if (isPrimaryDay) {
                    return;
                }
                selectedWeekdays[index] = !selectedWeekdays[index];
                ModuleUi.styleChip(chips[index], selectedWeekdays[index]);
            });
            chips[i] = chip;
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, height, 1f);
            if (i > 0) {
                params.setMarginStart(ModuleUi.dp(activity, 4));
            }
            row.addView(chip, params);
        }
        return row;
    }

    private List<Integer> collectSelectedWeekdays() {
        List<Integer> result = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            if (selectedWeekdays[i]) {
                result.add(i + 1);
            }
        }
        if (result.isEmpty()) {
            result.add(initialWeekday);
        }
        return result;
    }

    private Integer positive(EditText input, int errorRes) {
        try {
            int value = Integer.parseInt(input.getText().toString().trim());
            if (value <= 0) {
                throw new NumberFormatException();
            }
            return value;
        } catch (NumberFormatException exception) {
            input.setError(activity.getString(errorRes));
            input.requestFocus();
            return null;
        }
    }

    private void updateTimeField(TextView view) {
        Calendar calendar = Calendar.getInstance();
        calendar.set(Calendar.HOUR_OF_DAY, startMinutes / 60);
        calendar.set(Calendar.MINUTE, startMinutes % 60);
        view.setText(DateFormat.getTimeFormat(activity).format(calendar.getTime()));
    }
}
