package com.liroureminder.model;

import java.util.Objects;

public final class RoutineActivity {
    public static final int DEFAULT_FOLLOWUP_MINUTES = 30;

    private final long id;
    private final int weekday;
    private final String title;
    private final String firstStep;
    private final int startMinutes;
    private final int durationMinutes;
    private final int followupMinutes;
    private final boolean active;
    private final long revision;

    public RoutineActivity(
            long id,
            int weekday,
            String title,
            String firstStep,
            int startMinutes,
            int durationMinutes,
            int followupMinutes,
            boolean active,
            long revision
    ) {
        if (id < 0L) {
            throw new IllegalArgumentException("O id não pode ser negativo.");
        }
        if (weekday < 1 || weekday > 7) {
            throw new IllegalArgumentException("O dia da semana deve estar entre 1 e 7.");
        }
        if (startMinutes < 0 || startMinutes > 1439) {
            throw new IllegalArgumentException("O horário deve estar entre 0 e 1439 minutos.");
        }
        if (durationMinutes <= 0) {
            throw new IllegalArgumentException("A duração deve ser maior que zero.");
        }
        if (followupMinutes < 1) {
            throw new IllegalArgumentException("O follow-up deve ser de ao menos 1 minuto.");
        }
        if (revision < 0L) {
            throw new IllegalArgumentException("A revisão não pode ser negativa.");
        }
        this.id = id;
        this.weekday = weekday;
        this.title = requireText(title, "Informe o título da atividade.");
        this.firstStep = normalizeOptional(firstStep);
        this.startMinutes = startMinutes;
        this.durationMinutes = durationMinutes;
        this.followupMinutes = followupMinutes;
        this.active = active;
        this.revision = revision;
    }

    public long getId() {
        return id;
    }

    /** 1 = segunda-feira, 7 = domingo. */
    public int getWeekday() {
        return weekday;
    }

    public String getTitle() {
        return title;
    }

    public String getFirstStep() {
        return firstStep;
    }

    public int getStartMinutes() {
        return startMinutes;
    }

    public int getDurationMinutes() {
        return durationMinutes;
    }

    public int getFollowupMinutes() {
        return followupMinutes;
    }

    public boolean isActive() {
        return active;
    }

    public long getRevision() {
        return revision;
    }

    public RoutineActivity withId(long newId) {
        return new RoutineActivity(
                newId, weekday, title, firstStep, startMinutes, durationMinutes,
                followupMinutes, active, revision
        );
    }

    public RoutineActivity withActive(boolean newActive) {
        return new RoutineActivity(
                id, weekday, title, firstStep, startMinutes, durationMinutes,
                followupMinutes, newActive, revision
        );
    }

    public RoutineActivity withRevision(long newRevision) {
        return new RoutineActivity(
                id, weekday, title, firstStep, startMinutes, durationMinutes,
                followupMinutes, active, newRevision
        );
    }

    private static String requireText(String value, String message) {
        Objects.requireNonNull(value, message);
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return trimmed;
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
