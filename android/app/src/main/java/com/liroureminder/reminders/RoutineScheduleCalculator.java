package com.liroureminder.reminders;

import com.liroureminder.model.RoutineActivity;

import java.util.Calendar;
import java.util.Locale;
import java.util.Objects;
import java.util.TimeZone;

public final class RoutineScheduleCalculator {
    private static final long MILLIS_PER_MINUTE = 60_000L;

    private RoutineScheduleCalculator() {
    }

    /**
     * Retorna o início semanal estritamente posterior a {@code now}. O weekday usa
     * 1 = segunda-feira e 7 = domingo.
     */
    public static long nextOccurrence(
            int weekday,
            int startMinutes,
            long now,
            TimeZone timeZone
    ) {
        Calendar candidate = occurrenceInCurrentWeek(weekday, startMinutes, now, timeZone);
        if (candidate.getTimeInMillis() <= now) {
            candidate.add(Calendar.DAY_OF_YEAR, 7);
        }
        return candidate.getTimeInMillis();
    }

    public static long nextOccurrence(RoutineActivity activity, long now, TimeZone timeZone) {
        Objects.requireNonNull(activity, "Informe a atividade.");
        return nextOccurrence(activity.getWeekday(), activity.getStartMinutes(), now, timeZone);
    }

    /** Formata a data civil local usada como chave das ocorrências e dos logs. */
    public static String occurrenceDate(long timestamp, TimeZone timeZone) {
        Objects.requireNonNull(timeZone, "Informe o fuso horário.");
        Calendar calendar = Calendar.getInstance(timeZone);
        calendar.setTimeInMillis(timestamp);
        return String.format(
                Locale.ROOT,
                "%04d-%02d-%02d",
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH) + 1,
                calendar.get(Calendar.DAY_OF_MONTH)
        );
    }

    /** Converte uma data local YYYY-MM-DD e um horário para epoch millis sem java.time. */
    public static long occurrenceStartMillis(
            String occurrenceDate,
            int startMinutes,
            TimeZone timeZone
    ) {
        Objects.requireNonNull(occurrenceDate, "Informe a data da ocorrência.");
        Objects.requireNonNull(timeZone, "Informe o fuso horário.");
        validateStartMinutes(startMinutes);
        if (!occurrenceDate.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new IllegalArgumentException("A data deve usar o formato YYYY-MM-DD.");
        }
        int year = parseDatePart(occurrenceDate, 0, 4);
        int month = parseDatePart(occurrenceDate, 5, 7);
        int day = parseDatePart(occurrenceDate, 8, 10);

        Calendar calendar = Calendar.getInstance(timeZone);
        calendar.clear();
        calendar.setLenient(false);
        calendar.set(year, month - 1, day, startMinutes / 60, startMinutes % 60, 0);
        try {
            return calendar.getTimeInMillis();
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("Data ou horário local inválido: " + occurrenceDate, exception);
        }
    }

    /** Soma o follow-up ao início informado; não agenda nem altera um aviso no passado. */
    public static long followUpAt(long occurrenceStartMillis, int followupMinutes) {
        if (followupMinutes < 1) {
            throw new IllegalArgumentException("O follow-up deve ser de ao menos 1 minuto.");
        }
        return Math.addExact(
                occurrenceStartMillis,
                Math.multiplyExact((long) followupMinutes, MILLIS_PER_MINUTE)
        );
    }

    /**
     * Retorna o próximo follow-up estritamente futuro. Se o follow-up desta semana já
     * passou, avança uma semana em vez de disparar um aviso retroativo.
     */
    public static long nextFollowUpOccurrence(
            int weekday,
            int startMinutes,
            int followupMinutes,
            long now,
            TimeZone timeZone
    ) {
        if (followupMinutes < 1) {
            throw new IllegalArgumentException("O follow-up deve ser de ao menos 1 minuto.");
        }
        Calendar candidate = occurrenceInCurrentWeek(weekday, startMinutes, now, timeZone);
        long followup = followUpAt(candidate.getTimeInMillis(), followupMinutes);
        if (followup <= now) {
            candidate.add(Calendar.DAY_OF_YEAR, 7);
            followup = followUpAt(candidate.getTimeInMillis(), followupMinutes);
        }
        return followup;
    }

    private static Calendar occurrenceInCurrentWeek(
            int weekday,
            int startMinutes,
            long now,
            TimeZone timeZone
    ) {
        Objects.requireNonNull(timeZone, "Informe o fuso horário.");
        validateStartMinutes(startMinutes);
        int calendarWeekday = toCalendarWeekday(weekday);
        Calendar candidate = Calendar.getInstance(timeZone);
        candidate.setTimeInMillis(now);
        int daysUntilWeekday = calendarWeekday - candidate.get(Calendar.DAY_OF_WEEK);
        candidate.add(Calendar.DAY_OF_YEAR, daysUntilWeekday);
        candidate.set(Calendar.HOUR_OF_DAY, startMinutes / 60);
        candidate.set(Calendar.MINUTE, startMinutes % 60);
        candidate.set(Calendar.SECOND, 0);
        candidate.set(Calendar.MILLISECOND, 0);
        return candidate;
    }

    private static int toCalendarWeekday(int weekday) {
        if (weekday < 1 || weekday > 7) {
            throw new IllegalArgumentException("O dia da semana deve estar entre 1 e 7.");
        }
        return weekday == 7 ? Calendar.SUNDAY : weekday + 1;
    }

    private static void validateStartMinutes(int startMinutes) {
        if (startMinutes < 0 || startMinutes > 1439) {
            throw new IllegalArgumentException("O horário deve estar entre 0 e 1439 minutos.");
        }
    }

    private static int parseDatePart(String value, int start, int end) {
        try {
            return Integer.parseInt(value.substring(start, end));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Data inválida: " + value, exception);
        }
    }
}
