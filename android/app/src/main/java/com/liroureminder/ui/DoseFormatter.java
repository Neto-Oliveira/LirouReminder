package com.liroureminder.ui;

import android.content.Context;

import com.liroureminder.R;
import com.liroureminder.model.DoseUnit;
import com.liroureminder.model.Medication;
import com.liroureminder.model.ScheduleType;
import com.liroureminder.reminders.NextDoseCalculator;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public final class DoseFormatter {
    private static final Locale PT_BR = new Locale("pt", "BR");
    private static final String[] PT_WEEKDAYS = {
            "Dom", "Seg", "Ter", "Qua", "Qui", "Sex", "Sáb"
    };
    private static final int WEEKDAYS_MASK =
            NextDoseCalculator.dayBit(Calendar.MONDAY)
                    | NextDoseCalculator.dayBit(Calendar.TUESDAY)
                    | NextDoseCalculator.dayBit(Calendar.WEDNESDAY)
                    | NextDoseCalculator.dayBit(Calendar.THURSDAY)
                    | NextDoseCalculator.dayBit(Calendar.FRIDAY);
    private static final int WEEKEND_MASK =
            NextDoseCalculator.dayBit(Calendar.SATURDAY)
                    | NextDoseCalculator.dayBit(Calendar.SUNDAY);

    private DoseFormatter() {
    }

    public static String formatDose(double dose) {
        BigDecimal decimal = BigDecimal.valueOf(dose).stripTrailingZeros();
        NumberFormat format = NumberFormat.getNumberInstance(PT_BR);
        format.setGroupingUsed(false);
        format.setMinimumFractionDigits(0);
        format.setMaximumFractionDigits(Math.max(0, decimal.scale()));
        return format.format(decimal);
    }

    public static double parseDose(String value) {
        String trimmed = value == null ? "" : value.trim();
        if (trimmed.isEmpty()) {
            throw new NumberFormatException("Quantidade vazia.");
        }
        NumberFormat ptFormat = NumberFormat.getNumberInstance(PT_BR);
        ptFormat.setGroupingUsed(false);
        ParsePosition ptPos = new ParsePosition(0);
        Number ptParsed = ptFormat.parse(trimmed, ptPos);
        if (ptParsed != null && ptPos.getIndex() == trimmed.length()) {
            return ptParsed.doubleValue();
        }
        NumberFormat defaultFormat = NumberFormat.getNumberInstance(Locale.getDefault());
        defaultFormat.setGroupingUsed(false);
        ParsePosition defaultPos = new ParsePosition(0);
        Number defaultParsed = defaultFormat.parse(trimmed, defaultPos);
        if (defaultParsed != null && defaultPos.getIndex() == trimmed.length()) {
            return defaultParsed.doubleValue();
        }
        return Double.parseDouble(trimmed.replace(',', '.'));
    }

    public static String formatDoseWithUnit(Context context, double dose, DoseUnit unit) {
        return context.getString(
                R.string.dose_with_unit,
                formatDose(dose),
                context.getString(unit.getLabelRes(dose))
        );
    }

    public static String formatDateTime(long timestamp) {
        return new SimpleDateFormat("dd/MM/yyyy HH:mm", PT_BR).format(new Date(timestamp));
    }

    public static String formatShortDateTime(long timestamp) {
        return new SimpleDateFormat("dd/MM 'às' HH:mm", PT_BR).format(new Date(timestamp));
    }

    public static String formatShortDate(long timestamp) {
        return new SimpleDateFormat("dd/MM", PT_BR).format(new Date(timestamp));
    }

    public static String formatShortWeekdayDate(long timestamp) {
        return formatShortWeekdayDate(timestamp, TimeZone.getDefault());
    }

    public static String formatShortWeekdayDate(long timestamp, TimeZone timeZone) {
        Calendar cal = Calendar.getInstance(timeZone);
        cal.setTimeInMillis(timestamp);
        int dow = cal.get(Calendar.DAY_OF_WEEK);
        String weekday = PT_WEEKDAYS[dow - Calendar.SUNDAY];
        SimpleDateFormat dateFormat = new SimpleDateFormat("dd/MM", PT_BR);
        dateFormat.setTimeZone(timeZone);
        return weekday + ", " + dateFormat.format(new Date(timestamp));
    }

    public static String formatDate(long timestamp) {
        return new SimpleDateFormat("dd/MM/yyyy", PT_BR).format(new Date(timestamp));
    }

    public static String formatTime(long timestamp) {
        return new SimpleDateFormat("HH:mm", PT_BR).format(new Date(timestamp));
    }

    public static String formatDaysMask(Context context, int daysMask) {
        int cleanMask = daysMask & Medication.ALL_DAYS_MASK;
        if (cleanMask == Medication.ALL_DAYS_MASK) {
            return context.getString(R.string.days_everyday);
        }
        if (cleanMask == WEEKDAYS_MASK) {
            return context.getString(R.string.days_weekdays);
        }
        if (cleanMask == WEEKEND_MASK) {
            return context.getString(R.string.days_weekend);
        }
        String[] labels = context.getResources().getStringArray(R.array.weekday_short_labels);
        return joinWeekdayLabels(cleanMask, labels);
    }

    public static String formatScheduleSummary(Medication medication, TimeZone timeZone) {
        ScheduleType type = medication.getScheduleType();
        if (type == ScheduleType.FIXED_TIMES) {
            return "Diariamente às " + medication.getFixedTimes();
        }
        if (type == ScheduleType.MONTHLY) {
            Calendar cal = Calendar.getInstance(timeZone);
            cal.setTimeInMillis(medication.getFirstDoseAt());
            int day = cal.get(Calendar.DAY_OF_MONTH);
            return "Mensal · Dia " + day + " às " + medication.getFixedTimes();
        }
        if (type == ScheduleType.BIWEEKLY) {
            int cleanMask = medication.getDaysOfWeekMask() & Medication.ALL_DAYS_MASK;
            String daysText = formatDaysMaskPure(cleanMask);
            return "Quinzenal · " + daysText + " às " + medication.getFixedTimes();
        }
        if (type == ScheduleType.SPECIFIC_DAYS) {
            int cleanMask = medication.getDaysOfWeekMask() & Medication.ALL_DAYS_MASK;
            String daysText = formatDaysMaskPure(cleanMask);
            if (Integer.bitCount(cleanMask) == 1) {
                return "1x/semana · " + daysText + " às " + medication.getFixedTimes();
            }
            return daysText + " às " + medication.getFixedTimes();
        }
        return "A cada " + medication.getIntervalHours() + " h";
    }

    public static String formatDaysMaskPure(int daysMask) {
        int cleanMask = daysMask & Medication.ALL_DAYS_MASK;
        if (cleanMask == Medication.ALL_DAYS_MASK) {
            return "Todos os dias";
        }
        if (cleanMask == WEEKDAYS_MASK) {
            return "Seg a Sex";
        }
        if (cleanMask == WEEKEND_MASK) {
            return "Sáb e Dom";
        }
        return joinWeekdayLabels(cleanMask, PT_WEEKDAYS);
    }

    private static String joinWeekdayLabels(int cleanMask, String[] labels) {
        StringBuilder builder = new StringBuilder();
        for (int day = Calendar.SUNDAY; day <= Calendar.SATURDAY; day++) {
            if ((cleanMask & NextDoseCalculator.dayBit(day)) != 0) {
                if (builder.length() > 0) {
                    builder.append(", ");
                }
                builder.append(labels[day - Calendar.SUNDAY]);
            }
        }
        return builder.toString();
    }
}
