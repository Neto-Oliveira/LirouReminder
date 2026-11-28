package com.liroureminder.reminders;

import com.liroureminder.model.Medication;
import com.liroureminder.model.ScheduleType;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.TreeSet;

public final class NextDoseCalculator {
    private static final long MILLIS_PER_HOUR = 60L * 60L * 1000L;
    private static final int MAX_SEARCH_DAYS = 366;
    private static final int MAX_SEARCH_MONTHS = 24;

    private NextDoseCalculator() {
    }

    /**
     * Retorna a primeira ocorrência estritamente posterior a {@code now}, sempre ancorada
     * na primeira dose e em múltiplos inteiros do intervalo.
     */
    public static long nextOccurrence(long firstDoseAt, int intervalHours, long now) {
        if (intervalHours <= 0) {
            throw new IllegalArgumentException("O intervalo deve ser maior que zero.");
        }

        long intervalMillis = Math.multiplyExact((long) intervalHours, MILLIS_PER_HOUR);
        if (firstDoseAt > now) {
            return firstDoseAt;
        }

        long elapsedMillis = Math.subtractExact(now, firstDoseAt);
        long elapsedIntervals = elapsedMillis / intervalMillis;
        long nextInterval = Math.addExact(elapsedIntervals, 1L);
        long offsetMillis = Math.multiplyExact(nextInterval, intervalMillis);
        return Math.addExact(firstDoseAt, offsetMillis);
    }

    /**
     * Calcula a próxima ocorrência estritamente posterior a {@code now} considerando tipo de
     * frequência, data/hora de referência e duração opcional. Retorna {@code null} quando a
     * duração do tratamento já terminou.
     */
    public static Long nextOccurrence(Medication medication, long now, TimeZone timeZone) {
        Long endAt = medication.getEndAt();
        if (endAt != null && now >= endAt) {
            return null;
        }

        ScheduleType type = medication.getScheduleType();
        if (type == ScheduleType.INTERVAL) {
            long candidate = nextOccurrence(
                    medication.getFirstDoseAt(), medication.getIntervalHours(), now
            );
            return (endAt != null && candidate >= endAt) ? null : candidate;
        }

        int[] minutesOfDay = parseFixedTimes(medication.getFixedTimes());

        if (type == ScheduleType.MONTHLY) {
            return nextMonthlyOccurrence(medication, minutesOfDay, now, endAt, timeZone);
        }

        if (type == ScheduleType.BIWEEKLY) {
            return nextBiweeklyOccurrence(medication, minutesOfDay, now, endAt, timeZone);
        }

        int dayMask = type == ScheduleType.SPECIFIC_DAYS
                ? medication.getDaysOfWeekMask()
                : Medication.ALL_DAYS_MASK;
        if ((dayMask & Medication.ALL_DAYS_MASK) == 0) {
            throw new IllegalArgumentException("Selecione ao menos um dia da semana.");
        }

        long referenceStart = Math.max(now, medication.getFirstDoseAt());
        LocalDate cursorDate = toLocalDate(referenceStart, timeZone);

        for (int dayOffset = 0; dayOffset < MAX_SEARCH_DAYS; dayOffset++) {
            LocalDate date = cursorDate.plusDays(dayOffset);
            if ((dayMask & dayBit(toCalendarDayOfWeek(date.getDayOfWeek()))) != 0) {
                for (int minuteOfDay : minutesOfDay) {
                    long candidate = toMillis(date, minuteOfDay, timeZone);
                    if (candidate < medication.getFirstDoseAt() || candidate <= now) {
                        continue;
                    }
                    if (endAt != null && candidate >= endAt) {
                        return null;
                    }
                    return candidate;
                }
            }
            if (endAt != null && toMillis(date.plusDays(1), 0, timeZone) >= endAt) {
                return null;
            }
        }
        return null;
    }

    private static Long nextBiweeklyOccurrence(
            Medication medication,
            int[] minutesOfDay,
            long now,
            Long endAt,
            TimeZone timeZone
    ) {
        int dayMask = effectiveBiweeklyMask(medication, timeZone);
        LocalDate anchorWeekSunday = biweeklyAnchorWeekSunday(
                medication.getFirstDoseAt(), dayMask, minutesOfDay, timeZone
        );

        long referenceStart = Math.max(now, medication.getFirstDoseAt());
        LocalDate cursorDate = toLocalDate(referenceStart, timeZone);

        for (int dayOffset = 0; dayOffset < MAX_SEARCH_DAYS; dayOffset++) {
            LocalDate date = cursorDate.plusDays(dayOffset);
            if (isBiweeklyMatchDate(date, anchorWeekSunday, dayMask)) {
                for (int minuteOfDay : minutesOfDay) {
                    long candidate = toMillis(date, minuteOfDay, timeZone);
                    if (candidate < medication.getFirstDoseAt() || candidate <= now) {
                        continue;
                    }
                    if (endAt != null && candidate >= endAt) {
                        return null;
                    }
                    return candidate;
                }
            }
            if (endAt != null && toMillis(date.plusDays(1), 0, timeZone) >= endAt) {
                return null;
            }
        }
        return null;
    }

    private static Long nextMonthlyOccurrence(
            Medication medication,
            int[] minutesOfDay,
            long now,
            Long endAt,
            TimeZone timeZone
    ) {
        LocalDate anchorDate = toLocalDate(medication.getFirstDoseAt(), timeZone);
        int anchorDay = anchorDate.getDayOfMonth();

        long referenceStart = Math.max(now, medication.getFirstDoseAt());
        LocalDate refDate = toLocalDate(referenceStart, timeZone);
        YearMonth startMonth = YearMonth.from(refDate);

        for (int monthOffset = 0; monthOffset < MAX_SEARCH_MONTHS; monthOffset++) {
            YearMonth ym = startMonth.plusMonths(monthOffset);
            int targetDay = Math.min(anchorDay, ym.lengthOfMonth());
            LocalDate date = ym.atDay(targetDay);
            for (int minuteOfDay : minutesOfDay) {
                long candidate = toMillis(date, minuteOfDay, timeZone);
                if (candidate < medication.getFirstDoseAt() || candidate <= now) {
                    continue;
                }
                if (endAt != null && candidate >= endAt) {
                    return null;
                }
                return candidate;
            }
            if (endAt != null
                    && toMillis(ym.plusMonths(1).atDay(1), 0, timeZone) >= endAt) {
                return null;
            }
        }
        return null;
    }

    /**
     * Retorna todas as ocorrências programadas para {@code medication} no intervalo
     * {@code [dayStartMillis, dayEndMillis)}.
     */
    public static List<Long> occurrencesForDay(
            Medication medication, long dayStartMillis, long dayEndMillis, TimeZone timeZone
    ) {
        List<Long> result = new ArrayList<>();
        if (!medication.isActive() || dayEndMillis <= dayStartMillis) {
            return result;
        }

        Long endAt = medication.getEndAt();
        long effectiveEnd = endAt == null ? dayEndMillis : Math.min(dayEndMillis, endAt);
        if (effectiveEnd <= dayStartMillis || medication.getFirstDoseAt() >= effectiveEnd) {
            return result;
        }

        ScheduleType type = medication.getScheduleType();
        if (type == ScheduleType.INTERVAL) {
            long first = medication.getFirstDoseAt();
            long intervalMillis = Math.multiplyExact((long) medication.getIntervalHours(), MILLIS_PER_HOUR);
            long candidate;
            if (first >= dayStartMillis) {
                candidate = first;
            } else {
                long elapsed = Math.subtractExact(dayStartMillis - 1L, first);
                long steps = (elapsed / intervalMillis) + 1L;
                candidate = Math.addExact(first, Math.multiplyExact(steps, intervalMillis));
            }
            while (candidate < effectiveEnd) {
                if (candidate >= dayStartMillis && candidate >= first) {
                    result.add(candidate);
                }
                candidate = Math.addExact(candidate, intervalMillis);
            }
            return result;
        }

        int[] minutesOfDay = parseFixedTimes(medication.getFixedTimes());
        LocalDate dayDate = toLocalDate(dayStartMillis, timeZone);

        if (type == ScheduleType.MONTHLY) {
            int anchorDay = toLocalDate(medication.getFirstDoseAt(), timeZone).getDayOfMonth();
            int targetDay = Math.min(anchorDay, YearMonth.from(dayDate).lengthOfMonth());
            if (dayDate.getDayOfMonth() != targetDay) {
                return result;
            }
        } else if (type == ScheduleType.BIWEEKLY) {
            int dayMask = effectiveBiweeklyMask(medication, timeZone);
            LocalDate anchorWeekSunday = biweeklyAnchorWeekSunday(
                    medication.getFirstDoseAt(), dayMask, minutesOfDay, timeZone
            );
            if (!isBiweeklyMatchDate(dayDate, anchorWeekSunday, dayMask)) {
                return result;
            }
        } else {
            int dayMask = type == ScheduleType.SPECIFIC_DAYS
                    ? medication.getDaysOfWeekMask()
                    : Medication.ALL_DAYS_MASK;
            if ((dayMask & dayBit(toCalendarDayOfWeek(dayDate.getDayOfWeek()))) == 0) {
                return result;
            }
        }

        for (int minuteOfDay : minutesOfDay) {
            long candidate = toMillis(dayDate, minuteOfDay, timeZone);
            if (candidate >= dayStartMillis
                    && candidate >= medication.getFirstDoseAt()
                    && candidate < effectiveEnd) {
                result.add(candidate);
            }
        }
        return result;
    }

    private static int effectiveBiweeklyMask(Medication medication, TimeZone timeZone) {
        int mask = medication.getDaysOfWeekMask() & Medication.ALL_DAYS_MASK;
        if (mask != 0) {
            return mask;
        }
        LocalDate anchor = toLocalDate(medication.getFirstDoseAt(), timeZone);
        return dayBit(toCalendarDayOfWeek(anchor.getDayOfWeek()));
    }

    private static LocalDate biweeklyAnchorWeekSunday(
            long firstDoseAt, int dayMask, int[] minutesOfDay, TimeZone timeZone
    ) {
        LocalDate startDate = toLocalDate(firstDoseAt, timeZone);
        for (int offset = 0; offset < 14; offset++) {
            LocalDate date = startDate.plusDays(offset);
            if ((dayMask & dayBit(toCalendarDayOfWeek(date.getDayOfWeek()))) == 0) {
                continue;
            }
            for (int minuteOfDay : minutesOfDay) {
                if (toMillis(date, minuteOfDay, timeZone) >= firstDoseAt) {
                    return startOfSundayWeek(date);
                }
            }
        }
        return startOfSundayWeek(startDate);
    }

    private static boolean isBiweeklyMatchDate(
            LocalDate date, LocalDate anchorWeekSunday, int dayMask
    ) {
        if ((dayMask & dayBit(toCalendarDayOfWeek(date.getDayOfWeek()))) == 0) {
            return false;
        }
        LocalDate candidateWeekSunday = startOfSundayWeek(date);
        long daysDiff = ChronoUnit.DAYS.between(anchorWeekSunday, candidateWeekSunday);
        if (daysDiff < 0L) {
            return false;
        }
        long weeksDiff = daysDiff / 7L;
        return (weeksDiff % 2L) == 0L;
    }

    private static LocalDate startOfSundayWeek(LocalDate date) {
        int daysSinceSunday = date.getDayOfWeek().getValue() % 7;
        return date.minusDays(daysSinceSunday);
    }

    private static LocalDate toLocalDate(long timestamp, TimeZone timeZone) {
        Calendar cal = Calendar.getInstance(timeZone);
        cal.setTimeInMillis(timestamp);
        return LocalDate.of(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH)
        );
    }

    private static long toMillis(LocalDate date, int minuteOfDay, TimeZone timeZone) {
        Calendar cal = Calendar.getInstance(timeZone);
        cal.set(Calendar.YEAR, date.getYear());
        cal.set(Calendar.MONTH, date.getMonthValue() - 1);
        cal.set(Calendar.DAY_OF_MONTH, date.getDayOfMonth());
        cal.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60);
        cal.set(Calendar.MINUTE, minuteOfDay % 60);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    private static int toCalendarDayOfWeek(DayOfWeek dayOfWeek) {
        return dayOfWeek == DayOfWeek.SUNDAY
                ? Calendar.SUNDAY
                : dayOfWeek.getValue() + 1;
    }

    public static int dayBit(int calendarDayOfWeek) {
        if (calendarDayOfWeek < Calendar.SUNDAY || calendarDayOfWeek > Calendar.SATURDAY) {
            throw new IllegalArgumentException("Dia da semana inválido: " + calendarDayOfWeek);
        }
        return 1 << (calendarDayOfWeek - 1);
    }

    public static int[] parseFixedTimes(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException("Informe ao menos um horário no formato HH:mm.");
        }
        String[] parts = raw.split("[,;\\s]+");
        TreeSet<Integer> sorted = new TreeSet<>();
        for (String part : parts) {
            String token = part.trim();
            if (token.isEmpty()) {
                continue;
            }
            String[] hm = token.split(":");
            if (hm.length != 2) {
                throw new IllegalArgumentException("Horário inválido: " + token);
            }
            int hour;
            int minute;
            try {
                hour = Integer.parseInt(hm[0]);
                minute = Integer.parseInt(hm[1]);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException("Horário inválido: " + token, exception);
            }
            if (hour < 0 || hour > 23 || minute < 0 || minute > 59) {
                throw new IllegalArgumentException("Horário fora do intervalo: " + token);
            }
            sorted.add(hour * 60 + minute);
        }
        if (sorted.isEmpty()) {
            throw new IllegalArgumentException("Informe ao menos um horário no formato HH:mm.");
        }
        int[] minutes = new int[sorted.size()];
        int i = 0;
        for (Integer value : sorted) {
            minutes[i++] = value;
        }
        return minutes;
    }

    public static String formatFixedTimes(int[] minutesOfDay) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < minutesOfDay.length; i++) {
            if (i > 0) {
                builder.append(", ");
            }
            int hour = minutesOfDay[i] / 60;
            int minute = minutesOfDay[i] % 60;
            builder.append(String.format(Locale.US, "%02d:%02d", hour, minute));
        }
        return builder.toString();
    }
}
