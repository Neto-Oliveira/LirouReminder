package com.liroureminder.reminders;

import com.liroureminder.model.EvaluationReminder;

import java.util.Calendar;
import java.util.Objects;
import java.util.TimeZone;

/** Cálculo puro e testável do horário e janela de disparo dos lembretes de avaliações. */
public final class EvaluationScheduleCalculator {
    /** Tolerância para despertares adiantados do AlarmManager (RTC_WAKEUP). */
    public static final long EARLY_WAKE_TOLERANCE_MILLIS = 60_000L;

    private EvaluationScheduleCalculator() {
    }

    /**
     * Calcula o timestamp do lembrete {@code daysBefore} dias antes da data da avaliação,
     * disparando no horário configurado em {@code reminderHourMinutes} (ex.: 540 = 09:00).
     */
    public static long reminderTimeMillis(
            long evaluationScheduledFor,
            int daysBefore,
            int reminderHourMinutes,
            TimeZone timeZone
    ) {
        if (evaluationScheduledFor < 0L) {
            throw new IllegalArgumentException("A data da avaliação não pode ser negativa.");
        }
        if (!EvaluationReminder.isAllowedDaysBefore(daysBefore)) {
            throw new IllegalArgumentException("O lembrete deve ser de 7, 5, 3 ou 1 dia antes.");
        }
        if (reminderHourMinutes < 0 || reminderHourMinutes > 1439) {
            throw new IllegalArgumentException("O horário do lembrete deve estar entre 0 e 1439 minutos.");
        }
        Objects.requireNonNull(timeZone, "Informe o fuso horário.");

        Calendar calendar = Calendar.getInstance(timeZone);
        calendar.setTimeInMillis(evaluationScheduledFor);
        calendar.add(Calendar.DAY_OF_YEAR, -daysBefore);
        calendar.set(Calendar.HOUR_OF_DAY, reminderHourMinutes / 60);
        calendar.set(Calendar.MINUTE, reminderHourMinutes % 60);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        return calendar.getTimeInMillis();
    }

    /**
     * Verifica se {@code nowMillis} já está na janela válida de disparo do lembrete,
     * tolerando despertares até {@link #EARLY_WAKE_TOLERANCE_MILLIS} antes do previsto.
     */
    public static boolean isWithinFireWindow(long scheduledFor, long nowMillis) {
        if (scheduledFor < 0L || nowMillis < 0L) {
            throw new IllegalArgumentException("Os instantes não podem ser negativos.");
        }
        return scheduledFor - nowMillis <= EARLY_WAKE_TOLERANCE_MILLIS;
    }
}
