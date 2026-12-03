package com.liroureminder.model;

public enum EvaluationType {
    EXAM,
    SEMINAR,
    PRESENTATION,
    WORK;

    public static EvaluationType fromStorageValue(String value) {
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException("Informe o tipo da avaliação.");
        }
        return valueOf(value);
    }
}
