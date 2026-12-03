package com.liroureminder.reminders;

import android.content.Context;
import android.os.SystemClock;

import com.liroureminder.data.MedicationRepository;
import com.liroureminder.model.DoseOccurrence;
import com.liroureminder.model.Medication;
import com.liroureminder.model.OccurrenceState;
import com.liroureminder.model.PendingSnooze;

import java.util.Calendar;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

public final class HomeScheduleHelper {
    private HomeScheduleHelper() {
    }

    public static boolean isActionableToday(long occurrenceScheduledFor, long now, TimeZone timeZone) {
        return occurrenceScheduledFor < endOfDayMillis(now, timeZone);
    }

    public static long endOfDayMillis(long now, TimeZone timeZone) {
        Calendar endOfDay = Calendar.getInstance(timeZone);
        endOfDay.setTimeInMillis(now);
        endOfDay.set(Calendar.HOUR_OF_DAY, 0);
        endOfDay.set(Calendar.MINUTE, 0);
        endOfDay.set(Calendar.SECOND, 0);
        endOfDay.set(Calendar.MILLISECOND, 0);
        endOfDay.add(Calendar.DAY_OF_MONTH, 1);
        return endOfDay.getTimeInMillis();
    }

    public static Long nextPendingOccurrence(
            Medication medication,
            long now,
            TimeZone timeZone,
            Set<Long> takenTimes
    ) {
        long cursor = now;
        Long candidate = NextDoseCalculator.nextOccurrence(medication, cursor, timeZone);
        while (candidate != null && takenTimes != null && takenTimes.contains(candidate)) {
            cursor = candidate;
            candidate = NextDoseCalculator.nextOccurrence(medication, cursor, timeZone);
        }
        return candidate;
    }

    public static HeroDose findNextHeroDose(
            List<Medication> medications,
            Map<Long, PendingSnooze> snoozesByMed,
            Map<Long, Set<Long>> takenByMed,
            long now,
            TimeZone timeZone
    ) {
        return findNextHeroDose(
                medications, snoozesByMed, takenByMed, Collections.emptyMap(), now, timeZone
        );
    }

    public static HeroDose findNextHeroDose(
            List<Medication> medications,
            Map<Long, PendingSnooze> snoozesByMed,
            Map<Long, Set<Long>> takenByMed,
            Map<Long, Long> duePendingByMed,
            long now,
            TimeZone timeZone
    ) {
        HeroDose best = null;
        for (Medication medication : medications) {
            if (!medication.isActive()) {
                continue;
            }
            HeroDose candidate = null;
            PendingSnooze snooze = snoozesByMed == null
                    ? null
                    : snoozesByMed.get(medication.getId());
            Set<Long> takenTimes = takenByMed == null
                    ? null
                    : takenByMed.get(medication.getId());
            Long duePending = duePendingByMed == null
                    ? null
                    : duePendingByMed.get(medication.getId());
            if (snooze != null
                    && snooze.getScheduleRevision() == medication.getScheduleRevision()
                    && (takenTimes == null
                    || !takenTimes.contains(snooze.getOccurrenceScheduledFor()))) {
                long displayAt = snooze.getReminderScheduledFor();
                long occAt = snooze.getOccurrenceScheduledFor();
                candidate = new HeroDose(
                        medication,
                        occAt,
                        displayAt,
                        true,
                        isSameDay(displayAt, now, timeZone),
                        isTomorrow(displayAt, now, timeZone),
                        isActionableToday(occAt, now, timeZone)
                );
            } else if (duePending != null
                    && isActionableToday(duePending, now, timeZone)
                    && (takenTimes == null || !takenTimes.contains(duePending))) {
                candidate = new HeroDose(
                        medication,
                        duePending,
                        duePending,
                        false,
                        isSameDay(duePending, now, timeZone),
                        false,
                        true
                );
            } else {
                try {
                    Long next = nextPendingOccurrence(medication, now, timeZone, takenTimes);
                    if (next != null) {
                        candidate = new HeroDose(
                                medication,
                                next,
                                next,
                                false,
                                isSameDay(next, now, timeZone),
                                isTomorrow(next, now, timeZone),
                                isActionableToday(next, now, timeZone)
                        );
                    }
                } catch (RuntimeException ignored) {
                    // Ignora agendamentos com overflow ao montar o destaque.
                }
            }
            if (candidate != null && isBetterCandidate(candidate, best)) {
                best = candidate;
            }
        }
        return best;
    }

    private static boolean isBetterCandidate(HeroDose candidate, HeroDose currentBest) {
        if (currentBest == null) {
            return true;
        }
        if (candidate.actionableToday != currentBest.actionableToday) {
            return candidate.actionableToday;
        }
        return candidate.displayScheduledFor < currentBest.displayScheduledFor;
    }

    public static boolean markTakenFromApp(
            MedicationRepository repository,
            MedicationAlarmScheduler scheduler,
            MedicationNotifier notifier,
            Medication medication,
            long occurrenceScheduledFor,
            long reminderScheduledFor
    ) {
        long now = System.currentTimeMillis();
        if (!isActionableToday(occurrenceScheduledFor, now, TimeZone.getDefault())) {
            return false;
        }
        Medication current = repository.findById(medication.getId());
        if (current == null || !current.isActive()) {
            return false;
        }
        DoseOccurrence occurrence = repository.ensureOccurrence(current, occurrenceScheduledFor);
        if (occurrence == null || occurrence.getState() != OccurrenceState.PENDING) {
            return false;
        }
        boolean changed = repository.takeOccurrence(
                current.getId(),
                occurrenceScheduledFor,
                reminderScheduledFor,
                current.getScheduleRevision(),
                now
        );
        if (!changed) {
            return false;
        }
        scheduler.cancelBase(current.getId(), occurrenceScheduledFor);
        scheduler.cancelSnooze(current.getId(), occurrenceScheduledFor);
        notifier.cancelOccurrence(current.getId(), occurrenceScheduledFor);

        DoseOccurrence next = repository.ensureNextOccurrence(
                current, System.currentTimeMillis(), true
        );
        if (next != null && next.getState() == OccurrenceState.PENDING) {
            scheduler.scheduleBase(next);
        }
        return true;
    }

    public static PendingSnooze snoozeFromApp(
            Context context,
            MedicationRepository repository,
            MedicationAlarmScheduler scheduler,
            MedicationNotifier notifier,
            Medication medication,
            long occurrenceScheduledFor,
            long reminderScheduledFor
    ) {
        long nowWall = System.currentTimeMillis();
        if (!isActionableToday(occurrenceScheduledFor, nowWall, TimeZone.getDefault())) {
            return null;
        }
        Medication current = repository.findById(medication.getId());
        if (current == null || !current.isActive()) {
            return null;
        }
        DoseOccurrence occurrence = repository.ensureOccurrence(current, occurrenceScheduledFor);
        if (occurrence == null || occurrence.getState() != OccurrenceState.PENDING) {
            return null;
        }
        long nowElapsed = SystemClock.elapsedRealtime();
        PendingSnooze pending = repository.snoozeOccurrence(
                current.getId(),
                occurrenceScheduledFor,
                reminderScheduledFor,
                current.getScheduleRevision(),
                nowWall,
                nowElapsed,
                scheduler.getSnoozeDelayMillis(),
                nowWall - nowElapsed,
                BootInfo.currentBootCount(context)
        );
        if (pending == null) {
            return null;
        }
        scheduler.cancelBase(current.getId(), occurrenceScheduledFor);
        notifier.cancelOccurrence(current.getId(), occurrenceScheduledFor);
        scheduler.scheduleSnooze(pending);
        return pending;
    }

    private static boolean isSameDay(long timestamp, long now, TimeZone timeZone) {
        Calendar a = Calendar.getInstance(timeZone);
        a.setTimeInMillis(timestamp);
        Calendar b = Calendar.getInstance(timeZone);
        b.setTimeInMillis(now);
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    private static boolean isTomorrow(long timestamp, long now, TimeZone timeZone) {
        Calendar tomorrow = Calendar.getInstance(timeZone);
        tomorrow.setTimeInMillis(now);
        tomorrow.add(Calendar.DAY_OF_YEAR, 1);
        Calendar target = Calendar.getInstance(timeZone);
        target.setTimeInMillis(timestamp);
        return target.get(Calendar.YEAR) == tomorrow.get(Calendar.YEAR)
                && target.get(Calendar.DAY_OF_YEAR) == tomorrow.get(Calendar.DAY_OF_YEAR);
    }

    public static final class HeroDose {
        public final Medication medication;
        public final long occurrenceScheduledFor;
        public final long displayScheduledFor;
        public final boolean snoozed;
        public final boolean today;
        public final boolean tomorrow;
        public final boolean actionableToday;

        HeroDose(
                Medication medication,
                long occurrenceScheduledFor,
                long displayScheduledFor,
                boolean snoozed,
                boolean today,
                boolean tomorrow,
                boolean actionableToday
        ) {
            this.medication = medication;
            this.occurrenceScheduledFor = occurrenceScheduledFor;
            this.displayScheduledFor = displayScheduledFor;
            this.snoozed = snoozed;
            this.today = today;
            this.tomorrow = tomorrow;
            this.actionableToday = actionableToday;
        }
    }
}
