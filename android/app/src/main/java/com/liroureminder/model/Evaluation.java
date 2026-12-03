package com.liroureminder.model;

import java.util.Objects;

public final class Evaluation {
    public static final int DEFAULT_REMINDER_HOUR_MINUTES = 9 * 60;

    private final long id;
    private final String title;
    private final String subject;
    private final EvaluationType type;
    private final long scheduledFor;
    private final String notes;
    private final boolean active;
    private final long revision;
    private final long createdAt;
    private final boolean archived;
    private final int reminderHourMinutes;
    private final Long completedAt;

    public Evaluation(
            long id,
            String title,
            String subject,
            EvaluationType type,
            long scheduledFor,
            String notes,
            boolean active,
            long revision
    ) {
        this(
                id, title, subject, type, scheduledFor, notes, active, revision,
                0L, false, DEFAULT_REMINDER_HOUR_MINUTES, null
        );
    }

    public Evaluation(
            long id,
            String title,
            String subject,
            EvaluationType type,
            long scheduledFor,
            String notes,
            boolean active,
            long revision,
            long createdAt,
            boolean archived,
            int reminderHourMinutes,
            Long completedAt
    ) {
        if (id < 0L) {
            throw new IllegalArgumentException("O id não pode ser negativo.");
        }
        if (scheduledFor < 0L) {
            throw new IllegalArgumentException("A data da avaliação não pode ser negativa.");
        }
        if (revision < 0L) {
            throw new IllegalArgumentException("A revisão não pode ser negativa.");
        }
        if (createdAt < 0L) {
            throw new IllegalArgumentException("A data de criação não pode ser negativa.");
        }
        if (reminderHourMinutes < 0 || reminderHourMinutes > 1439) {
            throw new IllegalArgumentException("O horário do lembrete deve estar entre 0 e 1439 minutos.");
        }
        if (completedAt != null && completedAt < 0L) {
            throw new IllegalArgumentException("A data de conclusão não pode ser negativa.");
        }
        this.id = id;
        this.title = requireText(title, "Informe o título da avaliação.");
        this.subject = subject == null ? "" : subject.trim();
        this.type = Objects.requireNonNull(type, "Informe o tipo da avaliação.");
        this.scheduledFor = scheduledFor;
        this.notes = notes == null ? "" : notes.trim();
        this.active = active;
        this.revision = revision;
        this.createdAt = createdAt;
        this.archived = archived;
        this.reminderHourMinutes = reminderHourMinutes;
        this.completedAt = completedAt;
    }

    public long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    /** Opcional; retorna string vazia quando não informado para evitar NullPointerException. */
    public String getSubject() {
        return subject;
    }

    public boolean hasSubject() {
        return !subject.isEmpty();
    }

    public EvaluationType getType() {
        return type;
    }

    public long getScheduledFor() {
        return scheduledFor;
    }

    public String getNotes() {
        return notes;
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

    public int getReminderHourMinutes() {
        return reminderHourMinutes;
    }

    public Long getCompletedAt() {
        return completedAt;
    }

    public boolean isCompleted() {
        return completedAt != null;
    }

    public Evaluation withId(long newId) {
        return new Evaluation(
                newId, title, subject, type, scheduledFor, notes, active, revision,
                createdAt, archived, reminderHourMinutes, completedAt
        );
    }

    public Evaluation withActive(boolean newActive) {
        return new Evaluation(
                id, title, subject, type, scheduledFor, notes, newActive, revision,
                createdAt, archived, reminderHourMinutes, completedAt
        );
    }

    public Evaluation withRevision(long newRevision) {
        return new Evaluation(
                id, title, subject, type, scheduledFor, notes, active, newRevision,
                createdAt, archived, reminderHourMinutes, completedAt
        );
    }

    public Evaluation withCreatedAt(long newCreatedAt) {
        return new Evaluation(
                id, title, subject, type, scheduledFor, notes, active, revision,
                newCreatedAt, archived, reminderHourMinutes, completedAt
        );
    }

    public Evaluation withArchived(boolean newArchived) {
        return new Evaluation(
                id, title, subject, type, scheduledFor, notes, active, revision,
                createdAt, newArchived, reminderHourMinutes, completedAt
        );
    }

    public Evaluation withReminderHourMinutes(int newReminderHourMinutes) {
        return new Evaluation(
                id, title, subject, type, scheduledFor, notes, active, revision,
                createdAt, archived, newReminderHourMinutes, completedAt
        );
    }

    public Evaluation withCompletedAt(Long newCompletedAt) {
        return new Evaluation(
                id, title, subject, type, scheduledFor, notes, active, revision,
                createdAt, archived, reminderHourMinutes, newCompletedAt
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
}
