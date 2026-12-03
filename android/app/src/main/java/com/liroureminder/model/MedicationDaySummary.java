package com.liroureminder.model;

import java.util.Objects;

/** Resumo diário de registros de medicação para o Histórico unificado sem culpa. */
public final class MedicationDaySummary {
    private final String occurrenceDate;
    private final int takenCount;
    private final int snoozedCount;

    public MedicationDaySummary(String occurrenceDate, int takenCount, int snoozedCount) {
        Objects.requireNonNull(occurrenceDate, "Informe a data.");
        if (!occurrenceDate.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new IllegalArgumentException("A data deve usar o formato YYYY-MM-DD.");
        }
        if (takenCount < 0 || snoozedCount < 0) {
            throw new IllegalArgumentException("As contagens não podem ser negativas.");
        }
        this.occurrenceDate = occurrenceDate;
        this.takenCount = takenCount;
        this.snoozedCount = snoozedCount;
    }

    public String getOccurrenceDate() {
        return occurrenceDate;
    }

    public int getTakenCount() {
        return takenCount;
    }

    public int getSnoozedCount() {
        return snoozedCount;
    }

    public boolean hasTaken() {
        return takenCount > 0;
    }

    public boolean hasAnyRecord() {
        return takenCount > 0 || snoozedCount > 0;
    }
}
