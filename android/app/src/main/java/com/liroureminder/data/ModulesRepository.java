package com.liroureminder.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.liroureminder.model.Evaluation;
import com.liroureminder.model.EvaluationReminder;
import com.liroureminder.model.EvaluationType;
import com.liroureminder.model.RoutineActivity;
import com.liroureminder.model.RoutineDayStatus;
import com.liroureminder.model.RoutineLogEntry;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TimeZone;

public final class ModulesRepository implements AutoCloseable {
    private static final String[] ROUTINE_ACTIVITY_COLUMNS = {
            "id", "weekday", "title", "first_step", "start_minutes", "duration_minutes",
            "followup_minutes", "active", "revision"
    };
    private static final String[] ROUTINE_LOG_COLUMNS = {
            "id", "activity_id", "occurrence_date", "action", "reminder_type", "logged_at"
    };
    private static final String[] SNOOZE_COLUMNS = {
            "activity_id", "occurrence_date", "reminder_scheduled_for",
            "trigger_elapsed_realtime", "boot_reference", "boot_count", "revision"
    };
    private static final String[] EVALUATION_COLUMNS = {
            "id", "title", "subject", "type", "scheduled_for", "notes", "active", "revision"
    };
    private static final String[] EVALUATION_REMINDER_COLUMNS = {
            "id", "evaluation_id", "days_before", "scheduled_for", "reminder_key",
            "fired_at", "revision"
    };
    private static final int[] DEFAULT_EVALUATION_DAYS = {7, 5, 3, 1};

    private final ModulesDatabase database;

    public ModulesRepository(Context context) {
        Objects.requireNonNull(context, "Informe o contexto.");
        Context applicationContext = context.getApplicationContext();
        database = new ModulesDatabase(applicationContext == null ? context : applicationContext);
    }

    // Rotina: cadastro e consulta.

    public long insertRoutineActivity(RoutineActivity activity) {
        Objects.requireNonNull(activity, "Informe a atividade.");
        return database.getWritableDatabase().insertOrThrow(
                "routine_activities", null, toValues(activity)
        );
    }

    /** Atualiza a agenda, preserva o histórico e invalida somente adiamentos pendentes. */
    public boolean updateRoutineActivity(RoutineActivity activity) {
        Objects.requireNonNull(activity, "Informe a atividade.");
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            int changed = db.update(
                    "routine_activities", toValues(activity), "id = ?",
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
                    "routine_activities", values, "id = ?", idArgs(activityId)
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

    public boolean deleteRoutineActivity(long activityId) {
        return database.getWritableDatabase().delete(
                "routine_activities", "id = ?", idArgs(activityId)
        ) == 1;
    }

    public RoutineActivity findRoutineActivityById(long activityId) {
        return findRoutineActivityById(database.getReadableDatabase(), activityId);
    }

    public List<RoutineActivity> findRoutineActivities() {
        return findRoutineActivities(
                database.getReadableDatabase(), null, null,
                "active DESC, weekday ASC, start_minutes ASC, title COLLATE NOCASE"
        );
    }

    public List<RoutineActivity> findActiveRoutineActivities() {
        return findRoutineActivities(
                database.getReadableDatabase(), "active = 1", null,
                "weekday ASC, start_minutes ASC, title COLLATE NOCASE"
        );
    }

    public List<RoutineActivity> findRoutineActivitiesByWeekday(int weekday) {
        validateWeekday(weekday);
        return findRoutineActivities(
                database.getReadableDatabase(), "weekday = ?", intArgs(weekday),
                "active DESC, start_minutes ASC, title COLLATE NOCASE"
        );
    }

    public List<RoutineActivity> findActiveRoutineActivitiesByWeekday(int weekday) {
        validateWeekday(weekday);
        return findRoutineActivities(
                database.getReadableDatabase(), "weekday = ? AND active = 1", intArgs(weekday),
                "start_minutes ASC, title COLLATE NOCASE"
        );
    }

    // Rotina: ações idempotentes. Uma ocorrência concluída é definitiva.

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
            RoutineLogEntry existingCompletion = findRoutineCompletion(
                    db, activityId, occurrenceDate
            );
            if (existingCompletion != null) {
                db.setTransactionSuccessful();
                return existingCompletion;
            }
            if (!isRoutineReminderValid(db, activityId, occurrenceDate, revision)) {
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

    /**
     * Registra um único adiamento por tipo de lembrete de origem. Repetir a mesma ação
     * retorna o adiamento já persistido e nunca posterga o alarme uma segunda vez.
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
            if (hasRoutineAction(
                    db, activityId, occurrenceDate, RoutineLogEntry.Action.COMPLETED
            )) {
                db.setTransactionSuccessful();
                return null;
            }
            RoutineLogEntry existingAction = findRoutineLog(
                    db, activityId, occurrenceDate, RoutineLogEntry.Action.SNOOZED,
                    sourceReminderType
            );
            if (existingAction != null) {
                RoutineDayStatus.PendingSnooze pending = readPendingRoutineSnooze(
                        db, activityId, occurrenceDate
                );
                db.setTransactionSuccessful();
                return pending;
            }
            if (!isRoutineReminderValid(db, activityId, occurrenceDate, revision)) {
                return null;
            }

            db.insertOrThrow(
                    "routine_logs", null,
                    logValues(
                            activityId, occurrenceDate, RoutineLogEntry.Action.SNOOZED,
                            sourceReminderType, nowWall
                    )
            );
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

    /** Somente adiamentos ativos, da revisão atual e ainda não concluídos. */
    public List<RoutineDayStatus.PendingSnooze> findPendingRoutineSnoozes() {
        List<RoutineDayStatus.PendingSnooze> result = new ArrayList<>();
        String columns = snoozeColumnsWithPrefix("s");
        try (Cursor cursor = database.getReadableDatabase().rawQuery(
                "SELECT " + columns + " FROM routine_snoozes s "
                        + "INNER JOIN routine_activities a ON a.id = s.activity_id "
                        + "WHERE a.active = 1 AND a.revision = s.revision "
                        + "AND NOT EXISTS (SELECT 1 FROM routine_logs l "
                        + "WHERE l.activity_id = s.activity_id "
                        + "AND l.occurrence_date = s.occurrence_date "
                        + "AND l.action = 'COMPLETED') "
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

    // Rotina: histórico e resumo diário, sem excluir atividades inativas das consultas.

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
                activeOnly ? "weekday = ? AND active = 1" : "weekday = ?",
                intArgs(weekday),
                "active DESC, start_minutes ASC, title COLLATE NOCASE"
        );
        List<RoutineDayStatus> result = new ArrayList<>();
        for (RoutineActivity activity : activities) {
            result.add(readRoutineDayStatus(db, activity, occurrenceDate));
        }
        return result;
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

    // Avaliações: CRUD.

    public long insertEvaluation(Evaluation evaluation) {
        Objects.requireNonNull(evaluation, "Informe a avaliação.");
        return database.getWritableDatabase().insertOrThrow(
                "evaluations", null, toValues(evaluation)
        );
    }

    public boolean updateEvaluation(Evaluation evaluation) {
        Objects.requireNonNull(evaluation, "Informe a avaliação.");
        return database.getWritableDatabase().update(
                "evaluations", toValues(evaluation), "id = ?", idArgs(evaluation.getId())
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
                "evaluations", values, "id = ?", idArgs(evaluationId)
        ) == 1;
    }

    public boolean deleteEvaluation(long evaluationId) {
        return database.getWritableDatabase().delete(
                "evaluations", "id = ?", idArgs(evaluationId)
        ) == 1;
    }

    public Evaluation findEvaluationById(long evaluationId) {
        return findEvaluationById(database.getReadableDatabase(), evaluationId);
    }

    public List<Evaluation> findEvaluations() {
        return findEvaluations(
                database.getReadableDatabase(), null, null,
                "active DESC, scheduled_for ASC, title COLLATE NOCASE"
        );
    }

    public List<Evaluation> findActiveEvaluations() {
        return findEvaluations(
                database.getReadableDatabase(), "active = 1", null,
                "scheduled_for ASC, title COLLATE NOCASE"
        );
    }

    public List<Evaluation> findUpcomingEvaluations(long now) {
        return findEvaluations(
                database.getReadableDatabase(), "active = 1 AND scheduled_for > ?",
                longArgs(now), "scheduled_for ASC, title COLLATE NOCASE"
        );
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
     * Cria, no máximo, um lembrete por antecedência e revisão. As chaves determinísticas
     * e a transação tornam seguro chamar este método novamente durante reconciliações.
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
            if (current == null || !current.isActive()
                    || current.getRevision() != evaluation.getRevision()) {
                db.setTransactionSuccessful();
                return new ArrayList<>();
            }
            for (int days : DEFAULT_EVALUATION_DAYS) {
                if (!requested.contains(days)) {
                    continue;
                }
                long scheduledFor = subtractCalendarDays(current.getScheduledFor(), days);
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

    /** Pendentes estritamente futuros, ativos e pertencentes à revisão atual. */
    public List<EvaluationReminder> findPendingEvaluationReminders(long now) {
        List<EvaluationReminder> result = new ArrayList<>();
        String columns = evaluationReminderColumnsWithPrefix("r");
        try (Cursor cursor = database.getReadableDatabase().rawQuery(
                "SELECT " + columns + " FROM evaluation_reminders r "
                        + "INNER JOIN evaluations e ON e.id = r.evaluation_id "
                        + "WHERE r.fired_at IS NULL AND r.scheduled_for > ? "
                        + "AND e.active = 1 AND e.revision = r.revision "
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
     * Marca o disparo uma única vez. Retorna false para repetição, disparo antecipado,
     * avaliação inativa ou lembrete de uma revisão antiga.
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
            if (reminder.getScheduledFor() > firedAt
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
                cursor.getLong(0), cursor.getInt(1), cursor.getString(2),
                cursor.isNull(3) ? null : cursor.getString(3), cursor.getInt(4),
                cursor.getInt(5), cursor.getInt(6), cursor.getInt(7) == 1, cursor.getLong(8)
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
        values.put("start_minutes", activity.getStartMinutes());
        values.put("duration_minutes", activity.getDurationMinutes());
        values.put("followup_minutes", activity.getFollowupMinutes());
        values.put("active", activity.isActive() ? 1 : 0);
        values.put("revision", activity.getRevision());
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

    private static RoutineLogEntry findRoutineCompletion(
            SQLiteDatabase db,
            long activityId,
            String occurrenceDate
    ) {
        try (Cursor cursor = db.query(
                "routine_logs", ROUTINE_LOG_COLUMNS,
                "activity_id = ? AND occurrence_date = ? AND action = 'COMPLETED'",
                new String[]{String.valueOf(activityId), occurrenceDate},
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

    private static boolean isRoutineReminderValid(
            SQLiteDatabase db,
            long activityId,
            String occurrenceDate,
            long revision
    ) {
        try (Cursor cursor = db.rawQuery(
                "SELECT 1 FROM routine_activities a "
                        + "WHERE a.id = ? AND a.active = 1 AND a.revision = ? "
                        + "AND NOT EXISTS (SELECT 1 FROM routine_logs l "
                        + "WHERE l.activity_id = a.id AND l.occurrence_date = ? "
                        + "AND l.action = 'COMPLETED') LIMIT 1",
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
        RoutineDayStatus.PendingSnooze pending = completed
                ? null
                : readPendingRoutineSnooze(db, activity.getId(), occurrenceDate);
        return new RoutineDayStatus(activity, occurrenceDate, started, completed, pending);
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
                cursor.getLong(0), cursor.getString(1), cursor.getString(2),
                EvaluationType.fromStorageValue(cursor.getString(3)), cursor.getLong(4),
                cursor.getString(5), cursor.getInt(6) == 1, cursor.getLong(7)
        );
    }

    private static ContentValues toValues(Evaluation evaluation) {
        ContentValues values = new ContentValues();
        values.put("title", evaluation.getTitle());
        values.put("subject", evaluation.getSubject());
        values.put("type", evaluation.getType().name());
        values.put("scheduled_for", evaluation.getScheduledFor());
        values.put("notes", evaluation.getNotes());
        values.put("active", evaluation.isActive() ? 1 : 0);
        values.put("revision", evaluation.getRevision());
        return values;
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
                "SELECT 1 FROM evaluations WHERE id = ? AND active = 1 AND revision = ? LIMIT 1",
                new String[]{
                        String.valueOf(reminder.getEvaluationId()),
                        String.valueOf(reminder.getRevision())
                }
        )) {
            return cursor.moveToFirst();
        }
    }

    private static long subtractCalendarDays(long timestamp, int days) {
        Calendar calendar = Calendar.getInstance(TimeZone.getDefault());
        calendar.setTimeInMillis(timestamp);
        calendar.add(Calendar.DAY_OF_YEAR, -days);
        return calendar.getTimeInMillis();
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
