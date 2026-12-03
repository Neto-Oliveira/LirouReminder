package com.liroureminder.model;

import java.util.Locale;
import java.util.Objects;

public final class RoutineActivity {
    public static final int DEFAULT_FOLLOWUP_MINUTES = 30;

    private final long id;
    private final int weekday;
    private final String title;
    private final String firstStep;
    private final String rescueStep;
    private final int startMinutes;
    private final int durationMinutes;
    private final int followupMinutes;
    private final boolean active;
    private final long revision;
    private final long createdAt;
    private final boolean archived;
    private final String activityGroupKey;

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
        this(
                id, weekday, title, firstStep, null, startMinutes, durationMinutes,
                followupMinutes, active, revision, 0L, false, null
        );
    }

    public RoutineActivity(
            long id,
            int weekday,
            String title,
            String firstStep,
            String rescueStep,
            int startMinutes,
            int durationMinutes,
            int followupMinutes,
            boolean active,
            long revision,
            long createdAt,
            boolean archived,
            String activityGroupKey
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
        if (createdAt < 0L) {
            throw new IllegalArgumentException("A data de criação não pode ser negativa.");
        }
        this.id = id;
        this.weekday = weekday;
        this.title = requireText(title, "Informe o título da atividade.");
        this.firstStep = normalizeOptional(firstStep);
        this.rescueStep = normalizeOptional(rescueStep);
        this.startMinutes = startMinutes;
        this.durationMinutes = durationMinutes;
        this.followupMinutes = followupMinutes;
        this.active = active;
        this.revision = revision;
        this.createdAt = createdAt;
        this.archived = archived;
        String normalizedGroup = normalizeGroupKey(activityGroupKey);
        this.activityGroupKey = normalizedGroup.isEmpty()
                ? normalizeGroupKey(this.title)
                : normalizedGroup;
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

    public String getRescueStep() {
        return rescueStep;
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

    public long getCreatedAt() {
        return createdAt;
    }

    public boolean isArchived() {
        return archived;
    }

    public String getActivityGroupKey() {
        return activityGroupKey;
    }

    public RoutineActivity withId(long newId) {
        return new RoutineActivity(
                newId, weekday, title, firstStep, rescueStep, startMinutes, durationMinutes,
                followupMinutes, active, revision, createdAt, archived, activityGroupKey
        );
    }

    public RoutineActivity withWeekday(int newWeekday) {
        return new RoutineActivity(
                id, newWeekday, title, firstStep, rescueStep, startMinutes, durationMinutes,
                followupMinutes, active, revision, createdAt, archived, activityGroupKey
        );
    }

    public RoutineActivity withRescueStep(String newRescueStep) {
        return new RoutineActivity(
                id, weekday, title, firstStep, newRescueStep, startMinutes, durationMinutes,
                followupMinutes, active, revision, createdAt, archived, activityGroupKey
        );
    }

    public RoutineActivity withActive(boolean newActive) {
        return new RoutineActivity(
                id, weekday, title, firstStep, rescueStep, startMinutes, durationMinutes,
                followupMinutes, newActive, revision, createdAt, archived, activityGroupKey
        );
    }

    public RoutineActivity withRevision(long newRevision) {
        return new RoutineActivity(
                id, weekday, title, firstStep, rescueStep, startMinutes, durationMinutes,
                followupMinutes, active, newRevision, createdAt, archived, activityGroupKey
        );
    }

    public RoutineActivity withCreatedAt(long newCreatedAt) {
        return new RoutineActivity(
                id, weekday, title, firstStep, rescueStep, startMinutes, durationMinutes,
                followupMinutes, active, revision, newCreatedAt, archived, activityGroupKey
        );
    }

    public RoutineActivity withArchived(boolean newArchived) {
        return new RoutineActivity(
                id, weekday, title, firstStep, rescueStep, startMinutes, durationMinutes,
                followupMinutes, active, revision, createdAt, newArchived, activityGroupKey
        );
    }

    public RoutineActivity withActivityGroupKey(String newGroupKey) {
        return new RoutineActivity(
                id, weekday, title, firstStep, rescueStep, startMinutes, durationMinutes,
                followupMinutes, active, revision, createdAt, archived, newGroupKey
        );
    }

    /** Normaliza o título para agrupar a mesma atividade repetida em vários dias no Histórico. */
    public static String normalizeGroupKey(String rawTitle) {
        if (rawTitle == null) {
            return "";
        }
        String trimmed = rawTitle.trim();
        if (trimmed.isEmpty()) {
            return "";
        }
        String collapsed = trimmed.replaceAll("\\s+", " ");
        return collapsed.toLowerCase(Locale.ROOT);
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
