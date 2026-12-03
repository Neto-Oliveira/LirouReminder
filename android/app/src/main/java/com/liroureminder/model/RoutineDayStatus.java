package com.liroureminder.model;

import java.util.Objects;

public final class RoutineDayStatus {
    private final RoutineActivity activity;
    private final String occurrenceDate;
    private final boolean started;
    private final boolean completed;
    private final PendingSnooze pendingSnooze;

    public RoutineDayStatus(
            RoutineActivity activity,
            String occurrenceDate,
            boolean started,
            boolean completed,
            PendingSnooze pendingSnooze
    ) {
        this.activity = Objects.requireNonNull(activity, "Informe a atividade.");
        this.occurrenceDate = requireOccurrenceDate(occurrenceDate);
        if (pendingSnooze != null
                && (pendingSnooze.getActivityId() != activity.getId()
                || !occurrenceDate.equals(pendingSnooze.getOccurrenceDate()))) {
            throw new IllegalArgumentException("O adiamento pertence a outra ocorrência.");
        }
        if (completed && pendingSnooze != null) {
            throw new IllegalArgumentException("Uma atividade concluída não pode ter adiamento pendente.");
        }
        this.started = started;
        this.completed = completed;
        this.pendingSnooze = pendingSnooze;
    }

    public RoutineActivity getActivity() {
        return activity;
    }

    public String getOccurrenceDate() {
        return occurrenceDate;
    }

    public boolean isStarted() {
        return started;
    }

    public boolean isCompleted() {
        return completed;
    }

    public boolean isSnoozed() {
        return pendingSnooze != null;
    }

    public PendingSnooze getPendingSnooze() {
        return pendingSnooze;
    }

    public static final class PendingSnooze {
        private final long activityId;
        private final String occurrenceDate;
        private final long reminderScheduledFor;
        private final long triggerElapsedRealtime;
        private final long bootReference;
        private final int bootCount;
        private final long revision;

        public PendingSnooze(
                long activityId,
                String occurrenceDate,
                long reminderScheduledFor,
                long triggerElapsedRealtime,
                long bootReference,
                int bootCount,
                long revision
        ) {
            if (activityId <= 0L) {
                throw new IllegalArgumentException("Informe uma atividade válida.");
            }
            if (reminderScheduledFor < 0L || triggerElapsedRealtime < 0L) {
                throw new IllegalArgumentException("Os instantes do adiamento não podem ser negativos.");
            }
            if (bootCount < -1) {
                throw new IllegalArgumentException("O contador de inicialização deve ser >= -1.");
            }
            if (revision < 0L) {
                throw new IllegalArgumentException("A revisão não pode ser negativa.");
            }
            this.activityId = activityId;
            this.occurrenceDate = requireOccurrenceDate(occurrenceDate);
            this.reminderScheduledFor = reminderScheduledFor;
            this.triggerElapsedRealtime = triggerElapsedRealtime;
            this.bootReference = bootReference;
            this.bootCount = bootCount;
            this.revision = revision;
        }

        public long getActivityId() {
            return activityId;
        }

        public String getOccurrenceDate() {
            return occurrenceDate;
        }

        public long getReminderScheduledFor() {
            return reminderScheduledFor;
        }

        public long getTriggerElapsedRealtime() {
            return triggerElapsedRealtime;
        }

        public long getBootReference() {
            return bootReference;
        }

        public int getBootCount() {
            return bootCount;
        }

        public long getRevision() {
            return revision;
        }

        public PendingSnooze withTiming(
                long newTriggerElapsedRealtime,
                long newBootReference,
                int newBootCount
        ) {
            return new PendingSnooze(
                    activityId, occurrenceDate, reminderScheduledFor, newTriggerElapsedRealtime,
                    newBootReference, newBootCount, revision
            );
        }
    }

    private static String requireOccurrenceDate(String value) {
        Objects.requireNonNull(value, "Informe a data da ocorrência.");
        if (!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new IllegalArgumentException("A data deve usar o formato YYYY-MM-DD.");
        }
        return value;
    }
}
