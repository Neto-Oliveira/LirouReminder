package com.liroureminder.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Representa uma atividade de rotina agrupada por {@code activityGroupKey} para o Histórico,
 * consolidando os vários dias da semana (ex.: Seg–Sex "Estudar") em um único cartão.
 */
public final class RoutineHistoryGroup {
    private final String groupKey;
    private final String displayTitle;
    private final List<RoutineActivity> activities;
    private final Set<Integer> scheduledWeekdays;
    private final long earliestCreatedAt;
    private final List<RoutineLogEntry> logs;
    private final boolean hasActiveActivity;

    public RoutineHistoryGroup(
            String groupKey,
            String displayTitle,
            List<RoutineActivity> activities,
            Set<Integer> scheduledWeekdays,
            long earliestCreatedAt,
            List<RoutineLogEntry> logs,
            boolean hasActiveActivity
    ) {
        this.groupKey = Objects.requireNonNull(groupKey, "Informe a chave do grupo.");
        this.displayTitle = Objects.requireNonNull(displayTitle, "Informe o título do grupo.");
        this.activities = Collections.unmodifiableList(new ArrayList<>(
                Objects.requireNonNull(activities, "Informe as atividades.")
        ));
        this.scheduledWeekdays = Collections.unmodifiableSet(new LinkedHashSet<>(
                Objects.requireNonNull(scheduledWeekdays, "Informe os dias programados.")
        ));
        this.earliestCreatedAt = Math.max(0L, earliestCreatedAt);
        this.logs = Collections.unmodifiableList(new ArrayList<>(
                Objects.requireNonNull(logs, "Informe os registros.")
        ));
        this.hasActiveActivity = hasActiveActivity;
    }

    public String getGroupKey() {
        return groupKey;
    }

    public String getDisplayTitle() {
        return displayTitle;
    }

    public List<RoutineActivity> getActivities() {
        return activities;
    }

    public Set<Integer> getScheduledWeekdays() {
        return scheduledWeekdays;
    }

    public long getEarliestCreatedAt() {
        return earliestCreatedAt;
    }

    public List<RoutineLogEntry> getLogs() {
        return logs;
    }

    public boolean hasActiveActivity() {
        return hasActiveActivity;
    }
}
