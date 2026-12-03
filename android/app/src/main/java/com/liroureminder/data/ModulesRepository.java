package com.liroureminder.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.liroureminder.model.Evaluation;
import com.liroureminder.model.EvaluationMilestone;
import com.liroureminder.model.EvaluationReminder;
import com.liroureminder.model.EvaluationType;
import com.liroureminder.model.RoutineActivity;
import com.liroureminder.model.RoutineDayStatus;
import com.liroureminder.model.RoutineHistoryGroup;
import com.liroureminder.model.RoutineLogEntry;
import com.liroureminder.reminders.EvaluationScheduleCalculator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TimeZone;

public final class ModulesRepository implements AutoCloseable {
    private static final String[] ROUTINE_ACTIVITY_COLUMNS = {
            "id", "weekday", "title", "first_step", "rescue_step", "start_minutes",
            "duration_minutes", "followup_minutes", "active", "revision",
            "created_at", "archived", "activity_group_key"
    };
    private static final String[] ROUTINE_LOG_COLUMNS = {
            "id", "activity_id", "occurrence_date", "action", "reminder_type", "logged_at"
    };
    private static final String[] SNOOZE_COLUMNS = {
            "activity_id", "occurrence_date", "reminder_scheduled_for",
            "trigger_elapsed_realtime", "boot_reference", "boot_count", "revision"
    };
    private static final String[] EVALUATION_COLUMNS = {
            "id", "title", "subject", "type", "scheduled_for", "notes", "active", "revision",
            "created_at", "archived", "reminder_hour_minutes", "completed_at"
    };
    private static final String[] EVALUATION_REMINDER_COLUMNS = {
            "id", "evaluation_id", "days_before", "scheduled_for", "reminder_key",
            "fired_at", "revision"
    };
    private static final String[] EVALUATION_MILESTONE_COLUMNS = {
            "id", "evaluation_id", "title", "sort_order", "completed", "completed_at"
    };
    private static final int[] DEFAULT_EVALUATION_DAYS = {7, 5, 3, 1};
    private static final String TERMINAL_ACTIONS_SQL =
            "('COMPLETED', 'RESCUE_COMPLETED', 'SKIPPED', 'PAUSED_BY_USER')";

    private final ModulesDatabase database;

    public ModulesRepository(Context context) {
        Objects.requireNonNull(context, "Informe o contexto.");
        Context applicationContext = context.getApplicationContext();
        database = new ModulesDatabase(applicationContext == null ? context : applicationContext);
    }

    // Rotina: cadastro e consulta.

    public long insertRoutineActivity(RoutineActivity activity) {
        Objects.requireNonNull(activity, "Informe a atividade.");
        RoutineActivity prepared = activity.getCreatedAt() > 0L
                ? activity
                : activity.withCreatedAt(System.currentTimeMillis());
        return database.getWritableDatabase().insertOrThrow(
                "routine_activities", null, toValues(prepared)
        );
    }

    /**
     * Insere cópias independentes da mesma atividade para múltiplos dias da semana,
     * compartilhando a mesma {@code activityGroupKey} para agrupamento no Histórico.
     */
    public List<RoutineActivity> insertRoutineActivitiesForWeekdays(
            RoutineActivity template,
            List<Integer> weekdays
    ) {
        Objects.requireNonNull(template, "Informe a atividade modelo.");
        Objects.requireNonNull(weekdays, "Informe os dias da semana.");
        Set<Integer> uniqueDays = new LinkedHashSet<>();
        for (Integer day : weekdays) {
            if (day == null) {
                throw new IllegalArgumentException("O dia da semana não pode ser nulo.");
            }
            validateWeekday(day);
            uniqueDays.add(day);
        }
        if (uniqueDays.isEmpty()) {
            throw new IllegalArgumentException("Selecione ao menos um dia da semana.");
        }

        long createdAt = template.getCreatedAt() > 0L
                ? template.getCreatedAt()
                : System.currentTimeMillis();
        String groupKey = template.getActivityGroupKey();
        List<RoutineActivity> inserted = new ArrayList<>();
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            for (int weekday : uniqueDays) {
                RoutineActivity perDay = template
                        .withId(0L)
                        .withWeekday(weekday)
                        .withCreatedAt(createdAt)
                        .withArchived(false)
                        .withActivityGroupKey(groupKey);
                long id = db.insertOrThrow("routine_activities", null, toValues(perDay));
                inserted.add(perDay.withId(id));
            }
            db.setTransactionSuccessful();
            return inserted;
        } finally {
            db.endTransaction();
        }
    }

    /** Atualiza a agenda, preserva o histórico e invalida somente adiamentos pendentes. */
    public boolean updateRoutineActivity(RoutineActivity activity) {
        Objects.requireNonNull(activity, "Informe a atividade.");
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            RoutineActivity existing = findRoutineActivityById(db, activity.getId());
            if (existing == null) {
                return false;
            }
            RoutineActivity prepared = activity.getCreatedAt() > 0L
                    ? activity
                    : activity.withCreatedAt(existing.getCreatedAt());
            int changed = db.update(
                    "routine_activities", toValues(prepared), "id = ?",
                    idArgs(activity.getId())
            );
            if (changed != 1) {
                return false;
            }
            deletePendingRoutineSnooze(db, activity.getId(), null);
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    public boolean setRoutineActivityActive(long activityId, boolean active, long newRevision) {
        if (newRevision < 0L) {
            throw new IllegalArgumentException("A revisão não pode ser negativa.");
        }
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("active", active ? 1 : 0);
            values.put("revision", newRevision);
            int changed = db.update(
                    "routine_activities", values, "id = ? AND archived = 0", idArgs(activityId)
            );
            if (changed != 1) {
                return false;
            }
            deletePendingRoutineSnooze(db, activityId, null);
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    /**
     * Arquiva (soft-delete) a atividade em vez de remover fisicamente, preservando o histórico
     * em {@code routine_logs} e cancelando adiamentos pendentes.
     */
    public boolean deleteRoutineActivity(long activityId) {
        return archiveRoutineActivity(activityId);
    }

    public boolean archiveRoutineActivity(long activityId) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            RoutineActivity existing = findRoutineActivityById(db, activityId);
            if (existing == null || existing.isArchived()) {
                return false;
            }
            ContentValues values = new ContentValues();
            values.put("archived", 1);
            values.put("active", 0);
            values.put("revision", existing.getRevision() + 1L);
            int changed = db.update(
                    "routine_activities", values, "id = ? AND archived = 0", idArgs(activityId)
            );
            if (changed != 1) {
                return false;
            }
            deletePendingRoutineSnooze(db, activityId, null);
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    public RoutineActivity findRoutineActivityById(long activityId) {
        return findRoutineActivityById(database.getReadableDatabase(), activityId);
    }

    public List<RoutineActivity> findRoutineActivities() {
        return findRoutineActivities(
                database.getReadableDatabase(), "archived = 0", null,
                "active DESC, weekday ASC, start_minutes ASC, title COLLATE NOCASE"
        );
    }

    public List<RoutineActivity> findAllRoutineActivitiesIncludingArchived() {
        return findRoutineActivities(
                database.getReadableDatabase(), null, null,
                "archived ASC, active DESC, weekday ASC, start_minutes ASC, title COLLATE NOCASE"
        );
    }

    public List<RoutineActivity> findActiveRoutineActivities() {
        return findRoutineActivities(
                database.getReadableDatabase(), "archived = 0 AND active = 1", null,
                "weekday ASC, start_minutes ASC, title COLLATE NOCASE"
        );
    }

    public List<RoutineActivity> findRoutineActivitiesByWeekday(int weekday) {
        validateWeekday(weekday);
        return findRoutineActivities(
                database.getReadableDatabase(), "weekday = ? AND archived = 0", intArgs(weekday),
                "active DESC, start_minutes ASC, title COLLATE NOCASE"
        );
    }

    public List<RoutineActivity> findActiveRoutineActivitiesByWeekday(int weekday) {
        validateWeekday(weekday);
        return findRoutineActivities(
                database.getReadableDatabase(),
                "weekday = ? AND archived = 0 AND active = 1",
                intArgs(weekday),
                "start_minutes ASC, title COLLATE NOCASE"
        );
    }

    // Rotina: ações idempotentes (notificações e in-app).

    public RoutineLogEntry startRoutine(
            long activityId,
            String occurrenceDate,
            RoutineLogEntry.ReminderType reminderType,
            long revision,
            long loggedAt
    ) {
        Objects.requireNonNull(reminderType, "Informe o tipo de lembrete.");
        validateOccurrenceDate(occurrenceDate);
        validateLoggedAt(loggedAt);
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            if (!isRoutineReminderValid(db, activityId, occurrenceDate, revision)) {
                return null;
            }
            RoutineLogEntry entry = findRoutineLog(
                    db, activityId, occurrenceDate, RoutineLogEntry.Action.STARTED, reminderType
            );
            if (entry == null) {
                ContentValues values = logValues(
                        activityId, occurrenceDate, RoutineLogEntry.Action.STARTED,
                        reminderType, loggedAt
                );
                long id = db.insertOrThrow("routine_logs", null, values);
                entry = new RoutineLogEntry(
                        id, activityId, occurrenceDate, RoutineLogEntry.Action.STARTED,
                        reminderType, loggedAt
                );
                deletePendingRoutineSnooze(db, activityId, occurrenceDate);
            }
            db.setTransactionSuccessful();
            return entry;
        } finally {
            db.endTransaction();
        }
    }

    public RoutineLogEntry completeRoutine(
            long activityId,
            String occurrenceDate,
            RoutineLogEntry.ReminderType reminderType,
            long revision,
            long loggedAt
    ) {
        Objects.requireNonNull(reminderType, "Informe o tipo de lembrete.");
        validateOccurrenceDate(occurrenceDate);
        validateLoggedAt(loggedAt);
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            RoutineLogEntry existingCompletion = findRoutineActionEntry(
                    db, activityId, occurrenceDate, RoutineLogEntry.Action.COMPLETED
            );
            if (existingCompletion != null) {
                db.setTransactionSuccessful();
                return existingCompletion;
            }
            if (!isRoutineActivityActiveRevision(db, activityId, revision)) {
                return null;
            }
            ContentValues values = logValues(
                    activityId, occurrenceDate, RoutineLogEntry.Action.COMPLETED,
                    reminderType, loggedAt
            );
            long id = db.insertOrThrow("routine_logs", null, values);
            RoutineLogEntry created = new RoutineLogEntry(
                    id, activityId, occurrenceDate, RoutineLogEntry.Action.COMPLETED,
                    reminderType, loggedAt
            );
            deletePendingRoutineSnooze(db, activityId, occurrenceDate);
            db.setTransactionSuccessful();
            return created;
        } finally {
            db.endTransaction();
        }
    }

    public RoutineLogEntry completeRoutineRescue(
            long activityId,
            String occurrenceDate,
            RoutineLogEntry.ReminderType reminderType,
            long revision,
            long loggedAt
    ) {
        return recordTerminalRoutineAction(
                activityId, occurrenceDate, RoutineLogEntry.Action.RESCUE_COMPLETED,
                reminderType, revision, loggedAt
        );
    }

    public RoutineLogEntry skipRoutine(
            long activityId,
            String occurrenceDate,
            RoutineLogEntry.ReminderType reminderType,
            long revision,
            long loggedAt
    ) {
        return recordTerminalRoutineAction(
                activityId, occurrenceDate, RoutineLogEntry.Action.SKIPPED,
                reminderType, revision, loggedAt
        );
    }

    public RoutineLogEntry pauseRoutineForDay(
            long activityId,
            String occurrenceDate,
            RoutineLogEntry.ReminderType reminderType,
            long revision,
            long loggedAt
    ) {
        return recordTerminalRoutineAction(
                activityId, occurrenceDate, RoutineLogEntry.Action.PAUSED_BY_USER,
                reminderType, revision, loggedAt
        );
    }

    // Conveniências in-app (usam a revisão atual da atividade e ReminderType.IN_APP).

    public RoutineLogEntry markRoutineStarted(long activityId, String occurrenceDate) {
        RoutineActivity activity = findRoutineActivityById(activityId);
        if (activity == null || activity.isArchived() || !activity.isActive()) {
            return null;
        }
        return startRoutine(
                activityId, occurrenceDate, RoutineLogEntry.ReminderType.IN_APP,
                activity.getRevision(), System.currentTimeMillis()
        );
    }

    public RoutineLogEntry markRoutineCompleted(long activityId, String occurrenceDate) {
        RoutineActivity activity = findRoutineActivityById(activityId);
        if (activity == null || activity.isArchived() || !activity.isActive()) {
            return null;
        }
        return completeRoutine(
                activityId, occurrenceDate, RoutineLogEntry.ReminderType.IN_APP,
                activity.getRevision(), System.currentTimeMillis()
        );
    }

    public RoutineLogEntry markRoutineRescueCompleted(long activityId, String occurrenceDate) {
        RoutineActivity activity = findRoutineActivityById(activityId);
        if (activity == null || activity.isArchived() || !activity.isActive()) {
            return null;
        }
        return completeRoutineRescue(
                activityId, occurrenceDate, RoutineLogEntry.ReminderType.IN_APP,
                activity.getRevision(), System.currentTimeMillis()
        );
    }

    public RoutineLogEntry markRoutineSkipped(long activityId, String occurrenceDate) {
        RoutineActivity activity = findRoutineActivityById(activityId);
        if (activity == null || activity.isArchived() || !activity.isActive()) {
            return null;
        }
        return skipRoutine(
                activityId, occurrenceDate, RoutineLogEntry.ReminderType.IN_APP,
                activity.getRevision(), System.currentTimeMillis()
        );
    }

    public RoutineLogEntry markRoutinePausedToday(long activityId, String occurrenceDate) {
        RoutineActivity activity = findRoutineActivityById(activityId);
        if (activity == null || activity.isArchived() || !activity.isActive()) {
            return null;
        }
        return pauseRoutineForDay(
                activityId, occurrenceDate, RoutineLogEntry.ReminderType.IN_APP,
                activity.getRevision(), System.currentTimeMillis()
        );
    }

    /**
     * Registra adiamento de forma idempotente enquanto houver um adiamento pendente ativo
     * para a mesma ocorrência/origem; caso o adiamento anterior já tenha sido consumido,
     * permite agendar um novo adiamento.
     */
    public RoutineDayStatus.PendingSnooze snoozeRoutine(
            long activityId,
            String occurrenceDate,
            RoutineLogEntry.ReminderType sourceReminderType,
            long revision,
            long nowWall,
            long nowElapsed,
            long delayMillis,
            long bootReference,
            int bootCount
    ) {
        Objects.requireNonNull(sourceReminderType, "Informe o tipo de lembrete de origem.");
        validateOccurrenceDate(occurrenceDate);
        if (nowWall < 0L || nowElapsed < 0L || delayMillis <= 0L || bootCount < -1) {
            throw new IllegalArgumentException("Parâmetros de adiamento inválidos.");
        }
        long reminderScheduledFor = Math.addExact(nowWall, delayMillis);
        long triggerElapsedRealtime = Math.addExact(nowElapsed, delayMillis);

        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            if (hasTerminalRoutineAction(db, activityId, occurrenceDate)) {
                db.setTransactionSuccessful();
                return null;
            }
            RoutineLogEntry existingAction = findRoutineLog(
                    db, activityId, occurrenceDate, RoutineLogEntry.Action.SNOOZED,
                    sourceReminderType
            );
            RoutineDayStatus.PendingSnooze existingPending = readPendingRoutineSnooze(
                    db, activityId, occurrenceDate
            );
            if (existingAction != null && existingPending != null) {
                db.setTransactionSuccessful();
                return existingPending;
            }
            if (!isRoutineReminderValid(db, activityId, occurrenceDate, revision)) {
                return null;
            }

            if (existingAction == null) {
                db.insertOrThrow(
                        "routine_logs", null,
                        logValues(
                                activityId, occurrenceDate, RoutineLogEntry.Action.SNOOZED,
                                sourceReminderType, nowWall
                        )
                );
            } else {
                ContentValues updatedLog = new ContentValues();
                updatedLog.put("logged_at", nowWall);
                db.update("routine_logs", updatedLog, "id = ?", idArgs(existingAction.getId()));
            }
            deletePendingRoutineSnooze(db, activityId, occurrenceDate);
            RoutineDayStatus.PendingSnooze created = new RoutineDayStatus.PendingSnooze(
                    activityId, occurrenceDate, reminderScheduledFor, triggerElapsedRealtime,
                    bootReference, bootCount, revision
            );
            db.insertOrThrow("routine_snoozes", null, toValues(created));
            db.setTransactionSuccessful();
            return created;
        } finally {
            db.endTransaction();
        }
    }

    public RoutineDayStatus.PendingSnooze findPendingRoutineSnooze(
            long activityId,
            String occurrenceDate
    ) {
        validateOccurrenceDate(occurrenceDate);
        return readPendingRoutineSnooze(
                database.getReadableDatabase(), activityId, occurrenceDate
        );
    }

    /** Somente adiamentos ativos, não arquivados, da revisão atual e ainda não encerrados no dia. */
    public List<RoutineDayStatus.PendingSnooze> findPendingRoutineSnoozes() {
        List<RoutineDayStatus.PendingSnooze> result = new ArrayList<>();
        String columns = snoozeColumnsWithPrefix("s");
        try (Cursor cursor = database.getReadableDatabase().rawQuery(
                "SELECT " + columns + " FROM routine_snoozes s "
                        + "INNER JOIN routine_activities a ON a.id = s.activity_id "
                        + "WHERE a.archived = 0 AND a.active = 1 AND a.revision = s.revision "
                        + "AND NOT EXISTS (SELECT 1 FROM routine_logs l "
                        + "WHERE l.activity_id = s.activity_id "
                        + "AND l.occurrence_date = s.occurrence_date "
                        + "AND l.action IN " + TERMINAL_ACTIONS_SQL + ") "
                        + "ORDER BY s.reminder_scheduled_for ASC, s.activity_id ASC",
                null
        )) {
            while (cursor.moveToNext()) {
                result.add(readPendingRoutineSnooze(cursor));
            }
        }
        return result;
    }

    public RoutineDayStatus.PendingSnooze consumePendingRoutineSnooze(
            long activityId,
            String occurrenceDate,
            long revision
    ) {
        validateOccurrenceDate(occurrenceDate);
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            RoutineDayStatus.PendingSnooze pending = readPendingRoutineSnooze(
                    db, activityId, occurrenceDate
            );
            if (pending == null
                    || pending.getRevision() != revision
                    || !isRoutineReminderValid(db, activityId, occurrenceDate, revision)) {
                return null;
            }
            deletePendingRoutineSnooze(db, activityId, occurrenceDate);
            db.setTransactionSuccessful();
            return pending;
        } finally {
            db.endTransaction();
        }
    }

    public boolean updatePendingRoutineSnoozeTiming(RoutineDayStatus.PendingSnooze pending) {
        Objects.requireNonNull(pending, "Informe o adiamento.");
        ContentValues values = new ContentValues();
        values.put("trigger_elapsed_realtime", pending.getTriggerElapsedRealtime());
        values.put("boot_reference", pending.getBootReference());
        values.put("boot_count", pending.getBootCount());
        return database.getWritableDatabase().update(
                "routine_snoozes", values,
                "activity_id = ? AND occurrence_date = ? AND revision = ?",
                new String[]{
                        String.valueOf(pending.getActivityId()), pending.getOccurrenceDate(),
                        String.valueOf(pending.getRevision())
                }
        ) == 1;
    }

    public boolean deletePendingRoutineSnooze(long activityId, String occurrenceDate) {
        validateOccurrenceDate(occurrenceDate);
        return deletePendingRoutineSnooze(
                database.getWritableDatabase(), activityId, occurrenceDate
        ) == 1;
    }

    // Rotina: histórico e resumo diário.

    public RoutineDayStatus findRoutineDayStatus(long activityId, String occurrenceDate) {
        validateOccurrenceDate(occurrenceDate);
        SQLiteDatabase db = database.getReadableDatabase();
        RoutineActivity activity = findRoutineActivityById(db, activityId);
        return activity == null ? null : readRoutineDayStatus(db, activity, occurrenceDate);
    }

    public List<RoutineDayStatus> findRoutineDayStatuses(
            int weekday,
            String occurrenceDate,
            boolean activeOnly
    ) {
        validateWeekday(weekday);
        validateOccurrenceDate(occurrenceDate);
        SQLiteDatabase db = database.getReadableDatabase();
        List<RoutineActivity> activities = findRoutineActivities(
                db,
                activeOnly
                        ? "weekday = ? AND archived = 0 AND active = 1"
                        : "weekday = ? AND archived = 0",
                intArgs(weekday),
                "active DESC, start_minutes ASC, title COLLATE NOCASE"
        );
        List<RoutineDayStatus> result = new ArrayList<>();
        for (RoutineActivity activity : activities) {
            result.add(readRoutineDayStatus(db, activity, occurrenceDate));
        }
        return result;
    }

    /** Mapa de {@code activityId -> RoutineDayStatus} para o dia informado. */
    public Map<Long, RoutineDayStatus> findRoutineDayStatusMap(
            int weekday,
            String occurrenceDate,
            boolean activeOnly
    ) {
        List<RoutineDayStatus> statuses = findRoutineDayStatuses(weekday, occurrenceDate, activeOnly);
        Map<Long, RoutineDayStatus> map = new LinkedHashMap<>();
        for (RoutineDayStatus status : statuses) {
            map.put(status.getActivity().getId(), status);
        }
        return map;
    }

    public List<RoutineLogEntry> findRoutineHistory(long activityId) {
        List<RoutineLogEntry> result = new ArrayList<>();
        try (Cursor cursor = database.getReadableDatabase().query(
                "routine_logs", ROUTINE_LOG_COLUMNS, "activity_id = ?", idArgs(activityId),
                null, null, "logged_at DESC, id DESC"
        )) {
            while (cursor.moveToNext()) {
                result.add(readRoutineLog(cursor));
            }
        }
        return result;
    }

    public List<RoutineLogEntry> findRecentRoutineLogs(int limit) {
        List<RoutineLogEntry> result = new ArrayList<>();
        try (Cursor cursor = database.getReadableDatabase().query(
                "routine_logs", ROUTINE_LOG_COLUMNS, null, null, null, null,
                "logged_at DESC, id DESC", String.valueOf(Math.max(1, limit))
        )) {
            while (cursor.moveToNext()) {
                result.add(readRoutineLog(cursor));
            }
        }
        return result;
    }

    /**
     * Retorna as atividades da rotina agrupadas por {@code activityGroupKey} para o Histórico,
     * preservando registros de itens arquivados que possuem histórico real.
     */
    public List<RoutineHistoryGroup> findRoutineHistoryGroups() {
        SQLiteDatabase db = database.getReadableDatabase();
        List<RoutineActivity> allActivities = findRoutineActivities(
                db, null, null,
                "archived ASC, active DESC, weekday ASC, start_minutes ASC, id ASC"
        );
        Map<Long, List<RoutineLogEntry>> logsByActivity = new HashMap<>();
        try (Cursor cursor = db.query(
                "routine_logs", ROUTINE_LOG_COLUMNS, null, null,
                null, null, "logged_at DESC, id DESC"
        )) {
            while (cursor.moveToNext()) {
                RoutineLogEntry entry = readRoutineLog(cursor);
                List<RoutineLogEntry> bucket = logsByActivity.get(entry.getActivityId());
                if (bucket == null) {
                    bucket = new ArrayList<>();
                    logsByActivity.put(entry.getActivityId(), bucket);
                }
                bucket.add(entry);
            }
        }

        Map<String, List<RoutineActivity>> grouped = new LinkedHashMap<>();
        for (RoutineActivity activity : allActivities) {
            String key = activity.getActivityGroupKey();
            if (key.isEmpty()) {
                key = RoutineActivity.normalizeGroupKey(activity.getTitle());
            }
            List<RoutineActivity> list = grouped.get(key);
            if (list == null) {
                list = new ArrayList<>();
                grouped.put(key, list);
            }
            list.add(activity);
        }

        List<RoutineHistoryGroup> groups = new ArrayList<>();
        for (Map.Entry<String, List<RoutineActivity>> entry : grouped.entrySet()) {
            String key = entry.getKey();
            List<RoutineActivity> groupActivities = entry.getValue();
            List<RoutineLogEntry> groupLogs = new ArrayList<>();
            Set<Integer> scheduledWeekdays = new LinkedHashSet<>();
            boolean hasNonArchived = false;
            boolean hasActive = false;
            String displayTitle = null;
            long earliestCreatedAt = Long.MAX_VALUE;

            for (RoutineActivity activity : groupActivities) {
                if (!activity.isArchived()) {
                    hasNonArchived = true;
                    if (activity.isActive()) {
                        hasActive = true;
                        scheduledWeekdays.add(activity.getWeekday());
                        if (displayTitle == null) {
                            displayTitle = activity.getTitle();
                        }
                    }
                }
                if (activity.getCreatedAt() > 0L && activity.getCreatedAt() < earliestCreatedAt) {
                    earliestCreatedAt = activity.getCreatedAt();
                }
                List<RoutineLogEntry> activityLogs = logsByActivity.get(activity.getId());
                if (activityLogs != null) {
                    groupLogs.addAll(activityLogs);
                }
            }

            if (!hasNonArchived && groupLogs.isEmpty()) {
                continue;
            }
            if (displayTitle == null) {
                displayTitle = groupActivities.get(0).getTitle();
            }
            for (RoutineLogEntry log : groupLogs) {
                if (log.getLoggedAt() > 0L && log.getLoggedAt() < earliestCreatedAt) {
                    earliestCreatedAt = log.getLoggedAt();
                }
            }
            if (earliestCreatedAt == Long.MAX_VALUE) {
                earliestCreatedAt = 0L;
            }
            Collections.sort(groupLogs, new Comparator<RoutineLogEntry>() {
                @Override
                public int compare(RoutineLogEntry a, RoutineLogEntry b) {
                    int byTime = Long.compare(b.getLoggedAt(), a.getLoggedAt());
                    return byTime != 0 ? byTime : Long.compare(b.getId(), a.getId());
                }
            });

            groups.add(new RoutineHistoryGroup(
                    key, displayTitle, groupActivities, scheduledWeekdays,
                    earliestCreatedAt, groupLogs, hasActive
            ));
        }

        Collections.sort(groups, new Comparator<RoutineHistoryGroup>() {
            @Override
            public int compare(RoutineHistoryGroup a, RoutineHistoryGroup b) {
                if (a.hasActiveActivity() != b.hasActiveActivity()) {
                    return a.hasActiveActivity() ? -1 : 1;
                }
                return a.getDisplayTitle().compareToIgnoreCase(b.getDisplayTitle());
            }
        });
        return groups;
    }

    // Avaliações: CRUD.

    public long insertEvaluation(Evaluation evaluation) {
        Objects.requireNonNull(evaluation, "Informe a avaliação.");
        Evaluation prepared = evaluation.getCreatedAt() > 0L
                ? evaluation
                : evaluation.withCreatedAt(System.currentTimeMillis());
        return database.getWritableDatabase().insertOrThrow(
                "evaluations", null, toValues(prepared)
        );
    }

    public boolean updateEvaluation(Evaluation evaluation) {
        Objects.requireNonNull(evaluation, "Informe a avaliação.");
        SQLiteDatabase db = database.getWritableDatabase();
        Evaluation existing = findEvaluationById(db, evaluation.getId());
        if (existing == null) {
            return false;
        }
        Evaluation prepared = evaluation.getCreatedAt() > 0L
                ? evaluation
                : evaluation.withCreatedAt(existing.getCreatedAt());
        return db.update(
                "evaluations", toValues(prepared), "id = ?", idArgs(evaluation.getId())
        ) == 1;
    }

    public boolean setEvaluationActive(long evaluationId, boolean active, long newRevision) {
        if (newRevision < 0L) {
            throw new IllegalArgumentException("A revisão não pode ser negativa.");
        }
        ContentValues values = new ContentValues();
        values.put("active", active ? 1 : 0);
        values.put("revision", newRevision);
        return database.getWritableDatabase().update(
                "evaluations", values, "id = ? AND archived = 0", idArgs(evaluationId)
        ) == 1;
    }

    public boolean setEvaluationCompleted(long evaluationId, Long completedAt) {
        if (completedAt != null && completedAt < 0L) {
            throw new IllegalArgumentException("A data de conclusão não pode ser negativa.");
        }
        ContentValues values = new ContentValues();
        if (completedAt == null) {
            values.putNull("completed_at");
        } else {
            values.put("completed_at", completedAt);
        }
        return database.getWritableDatabase().update(
                "evaluations", values, "id = ? AND archived = 0", idArgs(evaluationId)
        ) == 1;
    }

    /** Arquiva (soft-delete) a avaliação em vez de remover fisicamente. */
    public boolean deleteEvaluation(long evaluationId) {
        return archiveEvaluation(evaluationId);
    }

    public boolean archiveEvaluation(long evaluationId) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            Evaluation existing = findEvaluationById(db, evaluationId);
            if (existing == null || existing.isArchived()) {
                return false;
            }
            ContentValues values = new ContentValues();
            values.put("archived", 1);
            values.put("active", 0);
            values.put("revision", existing.getRevision() + 1L);
            int changed = db.update(
                    "evaluations", values, "id = ? AND archived = 0", idArgs(evaluationId)
            );
            if (changed != 1) {
                return false;
            }
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    public Evaluation findEvaluationById(long evaluationId) {
        return findEvaluationById(database.getReadableDatabase(), evaluationId);
    }

    public List<Evaluation> findEvaluations() {
        return findEvaluations(
                database.getReadableDatabase(), "archived = 0", null,
                "active DESC, scheduled_for ASC, title COLLATE NOCASE"
        );
    }

    public List<Evaluation> findActiveEvaluations() {
        return findEvaluations(
                database.getReadableDatabase(), "archived = 0 AND active = 1", null,
                "scheduled_for ASC, title COLLATE NOCASE"
        );
    }

    public List<Evaluation> findUpcomingEvaluations(long now) {
        return findEvaluations(
                database.getReadableDatabase(),
                "archived = 0 AND active = 1 AND scheduled_for > ?",
                longArgs(now), "scheduled_for ASC, title COLLATE NOCASE"
        );
    }

    // Avaliações: micro-etapas (milestones).

    public List<EvaluationMilestone> listMilestones(long evaluationId) {
        return listMilestones(database.getReadableDatabase(), evaluationId);
    }

    public EvaluationMilestone findNextPendingMilestone(long evaluationId) {
        return findNextPendingMilestone(database.getReadableDatabase(), evaluationId);
    }

    /**
     * Substitui a lista de etapas da avaliação preservando o estado de conclusão das etapas
     * cujo título (case-insensitive) já existia.
     */
    public List<EvaluationMilestone> replaceMilestones(long evaluationId, List<String> titles) {
        if (evaluationId <= 0L) {
            throw new IllegalArgumentException("Informe uma avaliação válida.");
        }
        Objects.requireNonNull(titles, "Informe a lista de etapas.");
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            List<EvaluationMilestone> previous = listMilestones(db, evaluationId);
            Map<String, EvaluationMilestone> previousByTitle = new HashMap<>();
            for (EvaluationMilestone item : previous) {
                String normalized = item.getTitle().toLowerCase(Locale.ROOT);
                if (!previousByTitle.containsKey(normalized)) {
                    previousByTitle.put(normalized, item);
                }
            }

            db.delete("evaluation_milestones", "evaluation_id = ?", idArgs(evaluationId));
            int order = 0;
            for (String rawTitle : titles) {
                if (rawTitle == null) {
                    continue;
                }
                String trimmed = rawTitle.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                EvaluationMilestone prev = previousByTitle.get(trimmed.toLowerCase(Locale.ROOT));
                ContentValues values = new ContentValues();
                values.put("evaluation_id", evaluationId);
                values.put("title", trimmed);
                values.put("sort_order", order++);
                if (prev != null && prev.isCompleted()) {
                    values.put("completed", 1);
                    if (prev.getCompletedAt() == null) {
                        values.putNull("completed_at");
                    } else {
                        values.put("completed_at", prev.getCompletedAt());
                    }
                } else {
                    values.put("completed", 0);
                    values.putNull("completed_at");
                }
                db.insertOrThrow("evaluation_milestones", null, values);
            }
            List<EvaluationMilestone> result = listMilestones(db, evaluationId);
            db.setTransactionSuccessful();
            return result;
        } finally {
            db.endTransaction();
        }
    }

    public boolean toggleMilestone(long milestoneId, boolean completed, long nowMillis) {
        if (milestoneId <= 0L) {
            throw new IllegalArgumentException("Informe uma etapa válida.");
        }
        if (nowMillis < 0L) {
            throw new IllegalArgumentException("O instante não pode ser negativo.");
        }
        ContentValues values = new ContentValues();
        values.put("completed", completed ? 1 : 0);
        if (completed) {
            values.put("completed_at", nowMillis);
        } else {
            values.putNull("completed_at");
        }
        return database.getWritableDatabase().update(
                "evaluation_milestones", values, "id = ?", idArgs(milestoneId)
        ) == 1;
    }

    /** Marca a próxima etapa pendente como concluída e a retorna, ou null se não houver pendente. */
    public EvaluationMilestone completeNextMilestone(long evaluationId, long nowMillis) {
        if (evaluationId <= 0L) {
            throw new IllegalArgumentException("Informe uma avaliação válida.");
        }
        if (nowMillis < 0L) {
            throw new IllegalArgumentException("O instante não pode ser negativo.");
        }
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            EvaluationMilestone next = findNextPendingMilestone(db, evaluationId);
            if (next == null) {
                db.setTransactionSuccessful();
                return null;
            }
            ContentValues values = new ContentValues();
            values.put("completed", 1);
            values.put("completed_at", nowMillis);
            db.update("evaluation_milestones", values, "id = ?", idArgs(next.getId()));
            EvaluationMilestone done = next.withCompleted(true, nowMillis);
            db.setTransactionSuccessful();
            return done;
        } finally {
            db.endTransaction();
        }
    }

    // Avaliações: lembretes persistidos e disparo idempotente.

    public long insertEvaluationReminder(EvaluationReminder reminder) {
        Objects.requireNonNull(reminder, "Informe o lembrete.");
        return database.getWritableDatabase().insertOrThrow(
                "evaluation_reminders", null, toValues(reminder)
        );
    }

    /** Atualiza o agendamento; fired_at só muda pelo disparo idempotente. */
    public boolean updateEvaluationReminder(EvaluationReminder reminder) {
        Objects.requireNonNull(reminder, "Informe o lembrete.");
        ContentValues values = toValues(reminder);
        values.remove("fired_at");
        return database.getWritableDatabase().update(
                "evaluation_reminders", values, "id = ?", idArgs(reminder.getId())
        ) == 1;
    }

    public boolean deleteEvaluationReminder(long reminderId) {
        return database.getWritableDatabase().delete(
                "evaluation_reminders", "id = ?", idArgs(reminderId)
        ) == 1;
    }

    public EvaluationReminder findEvaluationReminderById(long reminderId) {
        return findEvaluationReminderById(database.getReadableDatabase(), reminderId);
    }

    public EvaluationReminder findEvaluationReminderByKey(String reminderKey) {
        return findEvaluationReminderByKey(database.getReadableDatabase(), reminderKey);
    }

    public List<EvaluationReminder> findEvaluationReminders(long evaluationId) {
        List<EvaluationReminder> result = new ArrayList<>();
        try (Cursor cursor = database.getReadableDatabase().query(
                "evaluation_reminders", EVALUATION_REMINDER_COLUMNS, "evaluation_id = ?",
                idArgs(evaluationId), null, null, "revision DESC, days_before DESC, id ASC"
        )) {
            while (cursor.moveToNext()) {
                result.add(readEvaluationReminder(cursor));
            }
        }
        return result;
    }

    public List<EvaluationReminder> ensureEvaluationReminders(Evaluation evaluation) {
        return ensureEvaluationReminders(evaluation, DEFAULT_EVALUATION_DAYS);
    }

    /**
     * Cria, no máximo, um lembrete por antecedência e revisão, usando o horário configurado
     * em {@link Evaluation#getReminderHourMinutes()} (padrão 09:00).
     */
    public List<EvaluationReminder> ensureEvaluationReminders(
            Evaluation evaluation,
            int... daysBefore
    ) {
        Objects.requireNonNull(evaluation, "Informe a avaliação.");
        Objects.requireNonNull(daysBefore, "Informe as antecedências.");
        Set<Integer> requested = new LinkedHashSet<>();
        for (int days : daysBefore) {
            if (!EvaluationReminder.isAllowedDaysBefore(days)) {
                throw new IllegalArgumentException("O lembrete deve ser de 7, 5, 3 ou 1 dia antes.");
            }
            requested.add(days);
        }

        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            Evaluation current = findEvaluationById(db, evaluation.getId());
            if (current == null || current.isArchived() || !current.isActive()
                    || current.isCompleted()
                    || current.getRevision() != evaluation.getRevision()) {
                db.setTransactionSuccessful();
                return new ArrayList<>();
            }
            TimeZone zone = TimeZone.getDefault();
            for (int days : DEFAULT_EVALUATION_DAYS) {
                if (!requested.contains(days)) {
                    continue;
                }
                long scheduledFor = EvaluationScheduleCalculator.reminderTimeMillis(
                        current.getScheduledFor(), days, current.getReminderHourMinutes(), zone
                );
                String key = evaluationReminderKey(current.getId(), current.getRevision(), days);
                ContentValues values = new ContentValues();
                values.put("evaluation_id", current.getId());
                values.put("days_before", days);
                values.put("scheduled_for", scheduledFor);
                values.put("reminder_key", key);
                values.putNull("fired_at");
                values.put("revision", current.getRevision());
                db.insertWithOnConflict(
                        "evaluation_reminders", null, values, SQLiteDatabase.CONFLICT_IGNORE
                );
            }
            List<EvaluationReminder> result = findEvaluationRemindersForRevision(
                    db, current.getId(), current.getRevision()
            );
            db.setTransactionSuccessful();
            return result;
        } finally {
            db.endTransaction();
        }
    }

    /** Pendentes estritamente futuros, ativos, não arquivados e pertencentes à revisão atual. */
    public List<EvaluationReminder> findPendingEvaluationReminders(long now) {
        List<EvaluationReminder> result = new ArrayList<>();
        String columns = evaluationReminderColumnsWithPrefix("r");
        try (Cursor cursor = database.getReadableDatabase().rawQuery(
                "SELECT " + columns + " FROM evaluation_reminders r "
                        + "INNER JOIN evaluations e ON e.id = r.evaluation_id "
                        + "WHERE r.fired_at IS NULL AND r.scheduled_for > ? "
                        + "AND e.archived = 0 AND e.active = 1 AND e.completed_at IS NULL "
                        + "AND e.revision = r.revision "
                        + "ORDER BY r.scheduled_for ASC, r.id ASC",
                longArgs(now)
        )) {
            while (cursor.moveToNext()) {
                result.add(readEvaluationReminder(cursor));
            }
        }
        return result;
    }

    /**
     * Marca o disparo uma única vez (idempotente), tolerando despertares adiantados do RTC
     * em até {@link EvaluationScheduleCalculator#EARLY_WAKE_TOLERANCE_MILLIS}.
     */
    public boolean markEvaluationReminderFired(String reminderKey, long firedAt) {
        Objects.requireNonNull(reminderKey, "Informe a chave do lembrete.");
        if (firedAt < 0L) {
            throw new IllegalArgumentException("O instante de disparo não pode ser negativo.");
        }
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            EvaluationReminder reminder = findEvaluationReminderByKey(db, reminderKey);
            if (reminder == null || reminder.isFired()) {
                db.setTransactionSuccessful();
                return false;
            }
            if (!EvaluationScheduleCalculator.isWithinFireWindow(reminder.getScheduledFor(), firedAt)
                    || !isEvaluationReminderValid(db, reminder)) {
                return false;
            }
            ContentValues values = new ContentValues();
            values.put("fired_at", firedAt);
            int changed = db.update(
                    "evaluation_reminders", values, "id = ? AND fired_at IS NULL",
                    idArgs(reminder.getId())
            );
            if (changed != 1) {
                return false;
            }
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    @Override
    public void close() {
        database.close();
    }

    // Leitura e persistência interna.

    private RoutineLogEntry recordTerminalRoutineAction(
            long activityId,
            String occurrenceDate,
            RoutineLogEntry.Action action,
            RoutineLogEntry.ReminderType reminderType,
            long revision,
            long loggedAt
    ) {
        Objects.requireNonNull(reminderType, "Informe o tipo de lembrete.");
        validateOccurrenceDate(occurrenceDate);
        validateLoggedAt(loggedAt);
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            RoutineLogEntry existing = findRoutineActionEntry(db, activityId, occurrenceDate, action);
            if (existing != null) {
                db.setTransactionSuccessful();
                return existing;
            }
            if (!isRoutineActivityActiveRevision(db, activityId, revision)) {
                return null;
            }
            ContentValues values = logValues(
                    activityId, occurrenceDate, action, reminderType, loggedAt
            );
            long id = db.insertOrThrow("routine_logs", null, values);
            RoutineLogEntry created = new RoutineLogEntry(
                    id, activityId, occurrenceDate, action, reminderType, loggedAt
            );
            deletePendingRoutineSnooze(db, activityId, occurrenceDate);
            db.setTransactionSuccessful();
            return created;
        } finally {
            db.endTransaction();
        }
    }

    private static RoutineActivity findRoutineActivityById(SQLiteDatabase db, long activityId) {
        try (Cursor cursor = db.query(
                "routine_activities", ROUTINE_ACTIVITY_COLUMNS, "id = ?", idArgs(activityId),
                null, null, null, "1"
        )) {
            return cursor.moveToFirst() ? readRoutineActivity(cursor) : null;
        }
    }

    private static List<RoutineActivity> findRoutineActivities(
            SQLiteDatabase db,
            String selection,
            String[] selectionArgs,
            String orderBy
    ) {
        List<RoutineActivity> result = new ArrayList<>();
        try (Cursor cursor = db.query(
                "routine_activities", ROUTINE_ACTIVITY_COLUMNS, selection, selectionArgs,
                null, null, orderBy
        )) {
            while (cursor.moveToNext()) {
                result.add(readRoutineActivity(cursor));
            }
        }
        return result;
    }

    private static RoutineActivity readRoutineActivity(Cursor cursor) {
        return new RoutineActivity(
                cursor.getLong(0),
                cursor.getInt(1),
                cursor.getString(2),
                cursor.isNull(3) ? null : cursor.getString(3),
                cursor.isNull(4) ? null : cursor.getString(4),
                cursor.getInt(5),
                cursor.getInt(6),
                cursor.getInt(7),
                cursor.getInt(8) == 1,
                cursor.getLong(9),
                cursor.getLong(10),
                cursor.getInt(11) == 1,
                cursor.getString(12)
        );
    }

    private static ContentValues toValues(RoutineActivity activity) {
        ContentValues values = new ContentValues();
        values.put("weekday", activity.getWeekday());
        values.put("title", activity.getTitle());
        if (activity.getFirstStep() == null) {
            values.putNull("first_step");
        } else {
            values.put("first_step", activity.getFirstStep());
        }
        if (activity.getRescueStep() == null) {
            values.putNull("rescue_step");
        } else {
            values.put("rescue_step", activity.getRescueStep());
        }
        values.put("start_minutes", activity.getStartMinutes());
        values.put("duration_minutes", activity.getDurationMinutes());
        values.put("followup_minutes", activity.getFollowupMinutes());
        values.put("active", activity.isActive() ? 1 : 0);
        values.put("revision", activity.getRevision());
        values.put("created_at", activity.getCreatedAt());
        values.put("archived", activity.isArchived() ? 1 : 0);
        values.put("activity_group_key", activity.getActivityGroupKey());
        return values;
    }

    private static ContentValues logValues(
            long activityId,
            String occurrenceDate,
            RoutineLogEntry.Action action,
            RoutineLogEntry.ReminderType reminderType,
            long loggedAt
    ) {
        ContentValues values = new ContentValues();
        values.put("activity_id", activityId);
        values.put("occurrence_date", occurrenceDate);
        values.put("action", action.name());
        values.put("reminder_type", reminderType.name());
        values.put("logged_at", loggedAt);
        return values;
    }

    private static RoutineLogEntry readRoutineLog(Cursor cursor) {
        return new RoutineLogEntry(
                cursor.getLong(0), cursor.getLong(1), cursor.getString(2),
                RoutineLogEntry.Action.fromStorageValue(cursor.getString(3)),
                RoutineLogEntry.ReminderType.fromStorageValue(cursor.getString(4)),
                cursor.getLong(5)
        );
    }

    private static RoutineLogEntry findRoutineLog(
            SQLiteDatabase db,
            long activityId,
            String occurrenceDate,
            RoutineLogEntry.Action action,
            RoutineLogEntry.ReminderType reminderType
    ) {
        try (Cursor cursor = db.query(
                "routine_logs", ROUTINE_LOG_COLUMNS,
                "activity_id = ? AND occurrence_date = ? AND action = ? AND reminder_type = ?",
                new String[]{
                        String.valueOf(activityId), occurrenceDate, action.name(), reminderType.name()
                },
                null, null, null, "1"
        )) {
            return cursor.moveToFirst() ? readRoutineLog(cursor) : null;
        }
    }

    private static RoutineLogEntry findRoutineActionEntry(
            SQLiteDatabase db,
            long activityId,
            String occurrenceDate,
            RoutineLogEntry.Action action
    ) {
        try (Cursor cursor = db.query(
                "routine_logs", ROUTINE_LOG_COLUMNS,
                "activity_id = ? AND occurrence_date = ? AND action = ?",
                new String[]{String.valueOf(activityId), occurrenceDate, action.name()},
                null, null, "id ASC", "1"
        )) {
            return cursor.moveToFirst() ? readRoutineLog(cursor) : null;
        }
    }

    private static boolean hasRoutineAction(
            SQLiteDatabase db,
            long activityId,
            String occurrenceDate,
            RoutineLogEntry.Action action
    ) {
        try (Cursor cursor = db.query(
                "routine_logs", new String[]{"1"},
                "activity_id = ? AND occurrence_date = ? AND action = ?",
                new String[]{String.valueOf(activityId), occurrenceDate, action.name()},
                null, null, null, "1"
        )) {
            return cursor.moveToFirst();
        }
    }

    private static boolean hasTerminalRoutineAction(
            SQLiteDatabase db,
            long activityId,
            String occurrenceDate
    ) {
        try (Cursor cursor = db.rawQuery(
                "SELECT 1 FROM routine_logs WHERE activity_id = ? AND occurrence_date = ? "
                        + "AND action IN " + TERMINAL_ACTIONS_SQL + " LIMIT 1",
                new String[]{String.valueOf(activityId), occurrenceDate}
        )) {
            return cursor.moveToFirst();
        }
    }

    private static boolean isRoutineActivityActiveRevision(
            SQLiteDatabase db,
            long activityId,
            long revision
    ) {
        try (Cursor cursor = db.rawQuery(
                "SELECT 1 FROM routine_activities WHERE id = ? AND archived = 0 "
                        + "AND active = 1 AND revision = ? LIMIT 1",
                new String[]{String.valueOf(activityId), String.valueOf(revision)}
        )) {
            return cursor.moveToFirst();
        }
    }

    private static boolean isRoutineReminderValid(
            SQLiteDatabase db,
            long activityId,
            String occurrenceDate,
            long revision
    ) {
        try (Cursor cursor = db.rawQuery(
                "SELECT 1 FROM routine_activities a "
                        + "WHERE a.id = ? AND a.archived = 0 AND a.active = 1 AND a.revision = ? "
                        + "AND NOT EXISTS (SELECT 1 FROM routine_logs l "
                        + "WHERE l.activity_id = a.id AND l.occurrence_date = ? "
                        + "AND l.action IN " + TERMINAL_ACTIONS_SQL + ") LIMIT 1",
                new String[]{String.valueOf(activityId), String.valueOf(revision), occurrenceDate}
        )) {
            return cursor.moveToFirst();
        }
    }

    private static RoutineDayStatus readRoutineDayStatus(
            SQLiteDatabase db,
            RoutineActivity activity,
            String occurrenceDate
    ) {
        boolean started = hasRoutineAction(
                db, activity.getId(), occurrenceDate, RoutineLogEntry.Action.STARTED
        );
        boolean completed = hasRoutineAction(
                db, activity.getId(), occurrenceDate, RoutineLogEntry.Action.COMPLETED
        );
        boolean rescueCompleted = hasRoutineAction(
                db, activity.getId(), occurrenceDate, RoutineLogEntry.Action.RESCUE_COMPLETED
        );
        boolean skipped = hasRoutineAction(
                db, activity.getId(), occurrenceDate, RoutineLogEntry.Action.SKIPPED
        );
        boolean pausedByUser = hasRoutineAction(
                db, activity.getId(), occurrenceDate, RoutineLogEntry.Action.PAUSED_BY_USER
        );
        boolean terminal = completed || rescueCompleted || skipped || pausedByUser;
        RoutineDayStatus.PendingSnooze pending = terminal
                ? null
                : readPendingRoutineSnooze(db, activity.getId(), occurrenceDate);
        return new RoutineDayStatus(
                activity, occurrenceDate, started, completed, rescueCompleted,
                skipped, pausedByUser, pending
        );
    }

    private static RoutineDayStatus.PendingSnooze readPendingRoutineSnooze(
            SQLiteDatabase db,
            long activityId,
            String occurrenceDate
    ) {
        try (Cursor cursor = db.query(
                "routine_snoozes", SNOOZE_COLUMNS,
                "activity_id = ? AND occurrence_date = ?",
                new String[]{String.valueOf(activityId), occurrenceDate},
                null, null, null, "1"
        )) {
            return cursor.moveToFirst() ? readPendingRoutineSnooze(cursor) : null;
        }
    }

    private static RoutineDayStatus.PendingSnooze readPendingRoutineSnooze(Cursor cursor) {
        return new RoutineDayStatus.PendingSnooze(
                cursor.getLong(0), cursor.getString(1), cursor.getLong(2), cursor.getLong(3),
                cursor.getLong(4), cursor.getInt(5), cursor.getLong(6)
        );
    }

    private static ContentValues toValues(RoutineDayStatus.PendingSnooze pending) {
        ContentValues values = new ContentValues();
        values.put("activity_id", pending.getActivityId());
        values.put("occurrence_date", pending.getOccurrenceDate());
        values.put("reminder_scheduled_for", pending.getReminderScheduledFor());
        values.put("trigger_elapsed_realtime", pending.getTriggerElapsedRealtime());
        values.put("boot_reference", pending.getBootReference());
        values.put("boot_count", pending.getBootCount());
        values.put("revision", pending.getRevision());
        return values;
    }

    private static int deletePendingRoutineSnooze(
            SQLiteDatabase db,
            long activityId,
            String occurrenceDate
    ) {
        if (occurrenceDate == null) {
            return db.delete("routine_snoozes", "activity_id = ?", idArgs(activityId));
        }
        return db.delete(
                "routine_snoozes", "activity_id = ? AND occurrence_date = ?",
                new String[]{String.valueOf(activityId), occurrenceDate}
        );
    }

    private static Evaluation findEvaluationById(SQLiteDatabase db, long evaluationId) {
        try (Cursor cursor = db.query(
                "evaluations", EVALUATION_COLUMNS, "id = ?", idArgs(evaluationId),
                null, null, null, "1"
        )) {
            return cursor.moveToFirst() ? readEvaluation(cursor) : null;
        }
    }

    private static List<Evaluation> findEvaluations(
            SQLiteDatabase db,
            String selection,
            String[] selectionArgs,
            String orderBy
    ) {
        List<Evaluation> result = new ArrayList<>();
        try (Cursor cursor = db.query(
                "evaluations", EVALUATION_COLUMNS, selection, selectionArgs,
                null, null, orderBy
        )) {
            while (cursor.moveToNext()) {
                result.add(readEvaluation(cursor));
            }
        }
        return result;
    }

    private static Evaluation readEvaluation(Cursor cursor) {
        return new Evaluation(
                cursor.getLong(0),
                cursor.getString(1),
                cursor.isNull(2) ? "" : cursor.getString(2),
                EvaluationType.fromStorageValue(cursor.getString(3)),
                cursor.getLong(4),
                cursor.getString(5),
                cursor.getInt(6) == 1,
                cursor.getLong(7),
                cursor.getLong(8),
                cursor.getInt(9) == 1,
                cursor.getInt(10),
                cursor.isNull(11) ? null : cursor.getLong(11)
        );
    }

    private static ContentValues toValues(Evaluation evaluation) {
        ContentValues values = new ContentValues();
        values.put("title", evaluation.getTitle());
        if (!evaluation.hasSubject()) {
            values.putNull("subject");
        } else {
            values.put("subject", evaluation.getSubject());
        }
        values.put("type", evaluation.getType().name());
        values.put("scheduled_for", evaluation.getScheduledFor());
        values.put("notes", evaluation.getNotes());
        values.put("active", evaluation.isActive() ? 1 : 0);
        values.put("revision", evaluation.getRevision());
        values.put("created_at", evaluation.getCreatedAt());
        values.put("archived", evaluation.isArchived() ? 1 : 0);
        values.put("reminder_hour_minutes", evaluation.getReminderHourMinutes());
        if (evaluation.getCompletedAt() == null) {
            values.putNull("completed_at");
        } else {
            values.put("completed_at", evaluation.getCompletedAt());
        }
        return values;
    }

    private static List<EvaluationMilestone> listMilestones(SQLiteDatabase db, long evaluationId) {
        List<EvaluationMilestone> result = new ArrayList<>();
        try (Cursor cursor = db.query(
                "evaluation_milestones", EVALUATION_MILESTONE_COLUMNS,
                "evaluation_id = ?", idArgs(evaluationId),
                null, null, "sort_order ASC, id ASC"
        )) {
            while (cursor.moveToNext()) {
                result.add(readMilestone(cursor));
            }
        }
        return result;
    }

    private static EvaluationMilestone findNextPendingMilestone(
            SQLiteDatabase db,
            long evaluationId
    ) {
        try (Cursor cursor = db.query(
                "evaluation_milestones", EVALUATION_MILESTONE_COLUMNS,
                "evaluation_id = ? AND completed = 0", idArgs(evaluationId),
                null, null, "sort_order ASC, id ASC", "1"
        )) {
            return cursor.moveToFirst() ? readMilestone(cursor) : null;
        }
    }

    private static EvaluationMilestone readMilestone(Cursor cursor) {
        return new EvaluationMilestone(
                cursor.getLong(0),
                cursor.getLong(1),
                cursor.getString(2),
                cursor.getInt(3),
                cursor.getInt(4) == 1,
                cursor.isNull(5) ? null : cursor.getLong(5)
        );
    }

    private static EvaluationReminder findEvaluationReminderById(
            SQLiteDatabase db,
            long reminderId
    ) {
        try (Cursor cursor = db.query(
                "evaluation_reminders", EVALUATION_REMINDER_COLUMNS, "id = ?", idArgs(reminderId),
                null, null, null, "1"
        )) {
            return cursor.moveToFirst() ? readEvaluationReminder(cursor) : null;
        }
    }

    private static EvaluationReminder findEvaluationReminderByKey(
            SQLiteDatabase db,
            String reminderKey
    ) {
        Objects.requireNonNull(reminderKey, "Informe a chave do lembrete.");
        try (Cursor cursor = db.query(
                "evaluation_reminders", EVALUATION_REMINDER_COLUMNS, "reminder_key = ?",
                new String[]{reminderKey}, null, null, null, "1"
        )) {
            return cursor.moveToFirst() ? readEvaluationReminder(cursor) : null;
        }
    }

    private static List<EvaluationReminder> findEvaluationRemindersForRevision(
            SQLiteDatabase db,
            long evaluationId,
            long revision
    ) {
        List<EvaluationReminder> result = new ArrayList<>();
        try (Cursor cursor = db.query(
                "evaluation_reminders", EVALUATION_REMINDER_COLUMNS,
                "evaluation_id = ? AND revision = ?",
                new String[]{String.valueOf(evaluationId), String.valueOf(revision)},
                null, null, "days_before DESC, id ASC"
        )) {
            while (cursor.moveToNext()) {
                result.add(readEvaluationReminder(cursor));
            }
        }
        return result;
    }

    private static EvaluationReminder readEvaluationReminder(Cursor cursor) {
        return new EvaluationReminder(
                cursor.getLong(0), cursor.getLong(1), cursor.getInt(2), cursor.getLong(3),
                cursor.getString(4), cursor.isNull(5) ? null : cursor.getLong(5), cursor.getLong(6)
        );
    }

    private static ContentValues toValues(EvaluationReminder reminder) {
        ContentValues values = new ContentValues();
        values.put("evaluation_id", reminder.getEvaluationId());
        values.put("days_before", reminder.getDaysBefore());
        values.put("scheduled_for", reminder.getScheduledFor());
        values.put("reminder_key", reminder.getReminderKey());
        if (reminder.getFiredAt() == null) {
            values.putNull("fired_at");
        } else {
            values.put("fired_at", reminder.getFiredAt());
        }
        values.put("revision", reminder.getRevision());
        return values;
    }

    private static boolean isEvaluationReminderValid(
            SQLiteDatabase db,
            EvaluationReminder reminder
    ) {
        try (Cursor cursor = db.rawQuery(
                "SELECT 1 FROM evaluations WHERE id = ? AND archived = 0 "
                        + "AND active = 1 AND completed_at IS NULL AND revision = ? LIMIT 1",
                new String[]{
                        String.valueOf(reminder.getEvaluationId()),
                        String.valueOf(reminder.getRevision())
                }
        )) {
            return cursor.moveToFirst();
        }
    }

    private static String evaluationReminderKey(long evaluationId, long revision, int daysBefore) {
        return "evaluation:" + evaluationId + ":revision:" + revision + ":days:" + daysBefore;
    }

    private static String snoozeColumnsWithPrefix(String prefix) {
        return prefix + ".activity_id, " + prefix + ".occurrence_date, "
                + prefix + ".reminder_scheduled_for, " + prefix + ".trigger_elapsed_realtime, "
                + prefix + ".boot_reference, " + prefix + ".boot_count, " + prefix + ".revision";
    }

    private static String evaluationReminderColumnsWithPrefix(String prefix) {
        return prefix + ".id, " + prefix + ".evaluation_id, " + prefix + ".days_before, "
                + prefix + ".scheduled_for, " + prefix + ".reminder_key, "
                + prefix + ".fired_at, " + prefix + ".revision";
    }

    private static void validateWeekday(int weekday) {
        if (weekday < 1 || weekday > 7) {
            throw new IllegalArgumentException("O dia da semana deve estar entre 1 e 7.");
        }
    }

    private static void validateOccurrenceDate(String occurrenceDate) {
        Objects.requireNonNull(occurrenceDate, "Informe a data da ocorrência.");
        if (!occurrenceDate.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new IllegalArgumentException("A data deve usar o formato YYYY-MM-DD.");
        }
    }

    private static void validateLoggedAt(long loggedAt) {
        if (loggedAt < 0L) {
            throw new IllegalArgumentException("O instante do log não pode ser negativo.");
        }
    }

    private static String[] idArgs(long id) {
        return longArgs(id);
    }

    private static String[] longArgs(long value) {
        return new String[]{String.valueOf(value)};
    }

    private static String[] intArgs(int value) {
        return new String[]{String.valueOf(value)};
    }
}
