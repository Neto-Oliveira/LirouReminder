package com.liroureminder.reminders;

import com.liroureminder.model.Medication;
import com.liroureminder.model.ScheduleType;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.TreeSet;

public final class NextDoseCalculator {
    private static final long MILLIS_PER_HOUR = 60L * 60L * 1000L;
    private static final int MAX_SEARCH_DAYS = 366;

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
        int dayMask = type == ScheduleType.SPECIFIC_DAYS
                ? medication.getDaysOfWeekMask()
                : Medication.ALL_DAYS_MASK;
        if ((dayMask & Medication.ALL_DAYS_MASK) == 0) {
            throw new IllegalArgumentException("Selecione ao menos um dia da semana.");
        }

        long referenceStart = Math.max(now, medication.getFirstDoseAt());
        Calendar cursor = Calendar.getInstance(timeZone);
        cursor.setTimeInMillis(referenceStart);
        cursor.set(Calendar.HOUR_OF_DAY, 0);
        cursor.set(Calendar.MINUTE, 0);
        cursor.set(Calendar.SECOND, 0);
        cursor.set(Calendar.MILLISECOND, 0);

        for (int dayOffset = 0; dayOffset < MAX_SEARCH_DAYS; dayOffset++) {
            int bit = dayBit(cursor.get(Calendar.DAY_OF_WEEK));
            if ((dayMask & bit) != 0) {
                for (int minuteOfDay : minutesOfDay) {
                    Calendar candidateCal = (Calendar) cursor.clone();
                    candidateCal.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60);
                    candidateCal.set(Calendar.MINUTE, minuteOfDay % 60);
                    long candidate = candidateCal.getTimeInMillis();
                    if (candidate < medication.getFirstDoseAt() || candidate <= now) {
                        continue;
                    }
                    if (endAt != null && candidate >= endAt) {
                        return null;
                    }
                    return candidate;
                }
            }
            cursor.add(Calendar.DAY_OF_MONTH, 1);
            if (endAt != null && cursor.getTimeInMillis() >= endAt) {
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
        int dayMask = type == ScheduleType.SPECIFIC_DAYS
                ? medication.getDaysOfWeekMask()
                : Medication.ALL_DAYS_MASK;
        Calendar dayCal = Calendar.getInstance(timeZone);
        dayCal.setTimeInMillis(dayStartMillis);
        dayCal.set(Calendar.HOUR_OF_DAY, 0);
        dayCal.set(Calendar.MINUTE, 0);
        dayCal.set(Calendar.SECOND, 0);
        dayCal.set(Calendar.MILLISECOND, 0);

        if ((dayMask & dayBit(dayCal.get(Calendar.DAY_OF_WEEK))) == 0) {
            return result;
        }
        for (int minuteOfDay : minutesOfDay) {
            Calendar candidateCal = (Calendar) dayCal.clone();
            candidateCal.set(Calendar.HOUR_OF_DAY, minuteOfDay / 60);
            candidateCal.set(Calendar.MINUTE, minuteOfDay % 60);
            long candidate = candidateCal.getTimeInMillis();
            if (candidate >= dayStartMillis
                    && candidate >= medication.getFirstDoseAt()
                    && candidate < effectiveEnd) {
                result.add(candidate);
            }
        }
        return result;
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
