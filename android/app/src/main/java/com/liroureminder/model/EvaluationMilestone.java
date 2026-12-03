package com.liroureminder.model;

import java.util.Objects;

public final class EvaluationMilestone {
    private final long id;
    private final long evaluationId;
    private final String title;
    private final int sortOrder;
    private final boolean completed;
    private final Long completedAt;

    public EvaluationMilestone(
            long id,
            long evaluationId,
            String title,
            int sortOrder,
            boolean completed,
            Long completedAt
    ) {
        if (id < 0L || evaluationId < 0L) {
            throw new IllegalArgumentException("Ids de etapa e avaliação não podem ser negativos.");
        }
        if (sortOrder < 0) {
            throw new IllegalArgumentException("A ordem da etapa não pode ser negativa.");
        }
        if (completedAt != null && completedAt < 0L) {
            throw new IllegalArgumentException("A data de conclusão não pode ser negativa.");
        }
        this.id = id;
        this.evaluationId = evaluationId;
        this.title = requireText(title, "Informe o título da etapa.");
        this.sortOrder = sortOrder;
        this.completed = completed;
        this.completedAt = completed ? completedAt : null;
    }

    public long getId() {
        return id;
    }

    public long getEvaluationId() {
        return evaluationId;
    }

    public String getTitle() {
        return title;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public boolean isCompleted() {
        return completed;
    }

    public Long getCompletedAt() {
        return completedAt;
    }

    public EvaluationMilestone withId(long newId) {
        return new EvaluationMilestone(
                newId, evaluationId, title, sortOrder, completed, completedAt
        );
    }

    public EvaluationMilestone withCompleted(boolean newCompleted, Long newCompletedAt) {
        return new EvaluationMilestone(
                id, evaluationId, title, sortOrder, newCompleted, newCompleted ? newCompletedAt : null
        );
    }

    public EvaluationMilestone withSortOrder(int newSortOrder) {
        return new EvaluationMilestone(
                id, evaluationId, title, newSortOrder, completed, completedAt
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
