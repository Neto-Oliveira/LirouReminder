package com.liroureminder.model;

import java.util.Objects;

public final class EvaluationReminder {
    private final long id;
    private final long evaluationId;
    private final int daysBefore;
    private final long scheduledFor;
    private final String reminderKey;
    private final Long firedAt;
    private final long revision;

    public EvaluationReminder(
            long id,
            long evaluationId,
            int daysBefore,
            long scheduledFor,
            String reminderKey,
            Long firedAt,
            long revision
    ) {
        if (id < 0L || evaluationId <= 0L) {
            throw new IllegalArgumentException("Ids de lembrete e avaliação inválidos.");
        }
        if (!isAllowedDaysBefore(daysBefore)) {
            throw new IllegalArgumentException("O lembrete deve ser de 7, 5, 3 ou 1 dia antes.");
        }
        if (scheduledFor < 0L || (firedAt != null && firedAt < 0L)) {
            throw new IllegalArgumentException("Os instantes do lembrete não podem ser negativos.");
        }
        if (revision < 0L) {
            throw new IllegalArgumentException("A revisão não pode ser negativa.");
        }
        Objects.requireNonNull(reminderKey, "Informe a chave do lembrete.");
        String normalizedKey = reminderKey.trim();
        if (normalizedKey.isEmpty()) {
            throw new IllegalArgumentException("Informe a chave do lembrete.");
        }
        this.id = id;
        this.evaluationId = evaluationId;
        this.daysBefore = daysBefore;
        this.scheduledFor = scheduledFor;
        this.reminderKey = normalizedKey;
        this.firedAt = firedAt;
        this.revision = revision;
    }

    public long getId() {
        return id;
    }

    public long getEvaluationId() {
        return evaluationId;
    }

    public int getDaysBefore() {
        return daysBefore;
    }

    public long getScheduledFor() {
        return scheduledFor;
    }

    public String getReminderKey() {
        return reminderKey;
    }

    public Long getFiredAt() {
        return firedAt;
    }

    public boolean isFired() {
        return firedAt != null;
    }

    public long getRevision() {
        return revision;
    }

    public EvaluationReminder withId(long newId) {
        return new EvaluationReminder(
                newId, evaluationId, daysBefore, scheduledFor, reminderKey, firedAt, revision
        );
    }

    public EvaluationReminder markFired(long newFiredAt) {
        return new EvaluationReminder(
                id, evaluationId, daysBefore, scheduledFor, reminderKey, newFiredAt, revision
        );
    }

    public static boolean isAllowedDaysBefore(int daysBefore) {
        return daysBefore == 7 || daysBefore == 5 || daysBefore == 3 || daysBefore == 1;
    }
}
