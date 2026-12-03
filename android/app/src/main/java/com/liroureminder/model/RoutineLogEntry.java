package com.liroureminder.model;

import java.util.Objects;

public final class RoutineLogEntry {
    public enum Action {
        STARTED,
        COMPLETED,
        SNOOZED,
        SKIPPED,
        PAUSED_BY_USER,
        RESCUE_COMPLETED;

        public boolean isTerminalForDay() {
            return this == COMPLETED
                    || this == RESCUE_COMPLETED
                    || this == SKIPPED
                    || this == PAUSED_BY_USER;
        }

        public boolean countsAsShowedUp() {
            return this == STARTED || this == COMPLETED || this == RESCUE_COMPLETED;
        }

        public static Action fromStorageValue(String value) {
            return valueOf(value);
        }
    }

    public enum ReminderType {
        START,
        FOLLOWUP,
        SNOOZE,
        IN_APP;

        public static ReminderType fromStorageValue(String value) {
            return valueOf(value);
        }
    }

    private final long id;
    private final long activityId;
    private final String occurrenceDate;
    private final Action action;
    private final ReminderType reminderType;
    private final long loggedAt;

    public RoutineLogEntry(
            long id,
            long activityId,
            String occurrenceDate,
            Action action,
            ReminderType reminderType,
            long loggedAt
    ) {
        if (id < 0L || activityId <= 0L) {
            throw new IllegalArgumentException("Ids de log e atividade inválidos.");
        }
        if (loggedAt < 0L) {
            throw new IllegalArgumentException("O instante do log não pode ser negativo.");
        }
        this.id = id;
        this.activityId = activityId;
        this.occurrenceDate = requireOccurrenceDate(occurrenceDate);
        this.action = Objects.requireNonNull(action, "Informe a ação do log.");
        this.reminderType = Objects.requireNonNull(reminderType, "Informe o tipo de lembrete.");
        this.loggedAt = loggedAt;
    }

    public long getId() {
        return id;
    }

    public long getActivityId() {
        return activityId;
    }

    public String getOccurrenceDate() {
        return occurrenceDate;
    }

    public Action getAction() {
        return action;
    }

    public ReminderType getReminderType() {
        return reminderType;
    }

    public long getLoggedAt() {
        return loggedAt;
    }

    public RoutineLogEntry withId(long newId) {
        return new RoutineLogEntry(
                newId, activityId, occurrenceDate, action, reminderType, loggedAt
        );
    }

    private static String requireOccurrenceDate(String value) {
        Objects.requireNonNull(value, "Informe a data da ocorrência.");
        if (!value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new IllegalArgumentException("A data deve usar o formato YYYY-MM-DD.");
        }
        return value;
    }
}
