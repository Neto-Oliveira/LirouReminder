package com.liroureminder.model;

import java.util.Objects;

public final class Evaluation {
    private final long id;
    private final String title;
    private final String subject;
    private final EvaluationType type;
    private final long scheduledFor;
    private final String notes;
    private final boolean active;
    private final long revision;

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
        if (id < 0L) {
            throw new IllegalArgumentException("O id não pode ser negativo.");
        }
        if (scheduledFor < 0L) {
            throw new IllegalArgumentException("A data da avaliação não pode ser negativa.");
        }
        if (revision < 0L) {
            throw new IllegalArgumentException("A revisão não pode ser negativa.");
        }
        this.id = id;
        this.title = requireText(title, "Informe o título da avaliação.");
        this.subject = requireText(subject, "Informe a disciplina ou o assunto.");
        this.type = Objects.requireNonNull(type, "Informe o tipo da avaliação.");
        this.scheduledFor = scheduledFor;
        this.notes = notes == null ? "" : notes.trim();
        this.active = active;
        this.revision = revision;
    }

    public long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getSubject() {
        return subject;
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

    public Evaluation withId(long newId) {
        return new Evaluation(
                newId, title, subject, type, scheduledFor, notes, active, revision
        );
    }

    public Evaluation withActive(boolean newActive) {
        return new Evaluation(
                id, title, subject, type, scheduledFor, notes, newActive, revision
        );
    }

    public Evaluation withRevision(long newRevision) {
        return new Evaluation(
                id, title, subject, type, scheduledFor, notes, active, newRevision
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
