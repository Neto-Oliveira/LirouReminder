package com.liroureminder.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import com.liroureminder.model.Evaluation;
import com.liroureminder.model.RoutineActivity;

public final class ModulesDatabase extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "lirou_modules.db";
    private static final int DATABASE_VERSION = 2;

    public ModulesDatabase(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        createRoutineActivitiesTable(db, "routine_activities");
        createRoutineDependentTables(db);
        createEvaluationsTable(db, "evaluations");
        createEvaluationDependentTables(db);
        createIndexes(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        int version = oldVersion;
        if (version == 1 && newVersion >= 2) {
            migrateVersion1To2(db);
            version = 2;
        }
        if (version != newVersion) {
            throw new IllegalStateException(
                    "Migração de banco não suportada: " + oldVersion + " -> " + newVersion
            );
        }
    }

    private static void migrateVersion1To2(SQLiteDatabase db) {
        long nowMillis = System.currentTimeMillis();
        db.beginTransaction();
        try {
            db.execSQL("CREATE TEMP TABLE routine_logs_v1_backup AS SELECT * FROM routine_logs");
            db.execSQL("CREATE TEMP TABLE routine_snoozes_v1_backup AS SELECT * FROM routine_snoozes");
            db.execSQL(
                    "CREATE TEMP TABLE evaluation_reminders_v1_backup "
                            + "AS SELECT * FROM evaluation_reminders"
            );

            db.execSQL("DROP TABLE routine_logs");
            db.execSQL("DROP TABLE routine_snoozes");
            db.execSQL("DROP TABLE evaluation_reminders");

            createRoutineActivitiesTable(db, "routine_activities_v2");
            db.execSQL(
                    "INSERT INTO routine_activities_v2 ("
                            + "id, weekday, title, first_step, rescue_step, start_minutes, "
                            + "duration_minutes, followup_minutes, active, revision, "
                            + "created_at, archived, activity_group_key"
                            + ") SELECT a.id, a.weekday, a.title, a.first_step, NULL, "
                            + "a.start_minutes, a.duration_minutes, a.followup_minutes, "
                            + "a.active, a.revision, "
                            + "COALESCE((SELECT MIN(l.logged_at) FROM routine_logs_v1_backup l "
                            + "WHERE l.activity_id = a.id), ?), "
                            + "0, '' "
                            + "FROM routine_activities a",
                    new Object[]{nowMillis}
            );
            db.execSQL("DROP TABLE routine_activities");
            db.execSQL("ALTER TABLE routine_activities_v2 RENAME TO routine_activities");
            backfillRoutineGroupKeys(db);

            createEvaluationsTable(db, "evaluations_v2");
            db.execSQL(
                    "INSERT INTO evaluations_v2 ("
                            + "id, title, subject, type, scheduled_for, notes, active, revision, "
                            + "created_at, archived, reminder_hour_minutes, completed_at"
                            + ") SELECT id, title, "
                            + "CASE WHEN subject IS NULL OR length(trim(subject)) = 0 "
                            + "THEN NULL ELSE trim(subject) END, "
                            + "type, scheduled_for, notes, active, revision, ?, 0, ?, NULL "
                            + "FROM evaluations",
                    new Object[]{nowMillis, Evaluation.DEFAULT_REMINDER_HOUR_MINUTES}
            );
            db.execSQL("DROP TABLE evaluations");
            db.execSQL("ALTER TABLE evaluations_v2 RENAME TO evaluations");

            createRoutineDependentTables(db);
            createEvaluationDependentTables(db);

            db.execSQL(
                    "INSERT INTO routine_logs ("
                            + "id, activity_id, occurrence_date, action, reminder_type, logged_at"
                            + ") SELECT id, activity_id, occurrence_date, action, reminder_type, "
                            + "logged_at FROM routine_logs_v1_backup"
            );
            db.execSQL(
                    "INSERT INTO routine_snoozes ("
                            + "activity_id, occurrence_date, reminder_scheduled_for, "
                            + "trigger_elapsed_realtime, boot_reference, boot_count, revision"
                            + ") SELECT activity_id, occurrence_date, reminder_scheduled_for, "
                            + "trigger_elapsed_realtime, boot_reference, boot_count, revision "
                            + "FROM routine_snoozes_v1_backup"
            );
            db.execSQL(
                    "INSERT INTO evaluation_reminders ("
                            + "id, evaluation_id, days_before, scheduled_for, reminder_key, "
                            + "fired_at, revision"
                            + ") SELECT id, evaluation_id, days_before, scheduled_for, "
                            + "reminder_key, fired_at, revision FROM evaluation_reminders_v1_backup"
            );

            db.execSQL("DROP TABLE routine_logs_v1_backup");
            db.execSQL("DROP TABLE routine_snoozes_v1_backup");
            db.execSQL("DROP TABLE evaluation_reminders_v1_backup");

            createIndexes(db);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static void backfillRoutineGroupKeys(SQLiteDatabase db) {
        try (Cursor cursor = db.query(
                "routine_activities", new String[]{"id", "title"},
                null, null, null, null, null
        )) {
            while (cursor.moveToNext()) {
                long id = cursor.getLong(0);
                String title = cursor.getString(1);
                ContentValues values = new ContentValues();
                values.put("activity_group_key", RoutineActivity.normalizeGroupKey(title));
                db.update(
                        "routine_activities", values, "id = ?", new String[]{String.valueOf(id)}
                );
            }
        }
    }

    private static void createRoutineActivitiesTable(SQLiteDatabase db, String tableName) {
        db.execSQL(
                "CREATE TABLE " + tableName + " ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "weekday INTEGER NOT NULL CHECK(weekday BETWEEN 1 AND 7), "
                        + "title TEXT NOT NULL CHECK(length(trim(title)) > 0), "
                        + "first_step TEXT CHECK(first_step IS NULL OR length(trim(first_step)) > 0), "
                        + "rescue_step TEXT CHECK(rescue_step IS NULL OR length(trim(rescue_step)) > 0), "
                        + "start_minutes INTEGER NOT NULL "
                        + "CHECK(start_minutes BETWEEN 0 AND 1439), "
                        + "duration_minutes INTEGER NOT NULL CHECK(duration_minutes > 0), "
                        + "followup_minutes INTEGER NOT NULL DEFAULT 30 "
                        + "CHECK(followup_minutes >= 1), "
                        + "active INTEGER NOT NULL DEFAULT 1 CHECK(active IN (0, 1)), "
                        + "revision INTEGER NOT NULL DEFAULT 0 CHECK(revision >= 0), "
                        + "created_at INTEGER NOT NULL DEFAULT 0 CHECK(created_at >= 0), "
                        + "archived INTEGER NOT NULL DEFAULT 0 CHECK(archived IN (0, 1)), "
                        + "activity_group_key TEXT NOT NULL DEFAULT '')"
        );
    }

    private static void createRoutineDependentTables(SQLiteDatabase db) {
        db.execSQL(
                "CREATE TABLE routine_logs ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "activity_id INTEGER NOT NULL "
                        + "REFERENCES routine_activities(id) ON DELETE CASCADE, "
                        + "occurrence_date TEXT NOT NULL CHECK("
                        + "occurrence_date GLOB "
                        + "'[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]' "
                        + "AND date(occurrence_date) = occurrence_date), "
                        + "action TEXT NOT NULL "
                        + "CHECK(action IN ('STARTED', 'COMPLETED', 'SNOOZED', "
                        + "'SKIPPED', 'PAUSED_BY_USER', 'RESCUE_COMPLETED')), "
                        + "reminder_type TEXT NOT NULL "
                        + "CHECK(reminder_type IN ('START', 'FOLLOWUP', 'SNOOZE', 'IN_APP')), "
                        + "logged_at INTEGER NOT NULL CHECK(logged_at >= 0), "
                        + "UNIQUE(activity_id, occurrence_date, action, reminder_type))"
        );
        db.execSQL(
                "CREATE TABLE routine_snoozes ("
                        + "activity_id INTEGER NOT NULL "
                        + "REFERENCES routine_activities(id) ON DELETE CASCADE, "
                        + "occurrence_date TEXT NOT NULL CHECK("
                        + "occurrence_date GLOB "
                        + "'[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]' "
                        + "AND date(occurrence_date) = occurrence_date), "
                        + "reminder_scheduled_for INTEGER NOT NULL "
                        + "CHECK(reminder_scheduled_for >= 0), "
                        + "trigger_elapsed_realtime INTEGER NOT NULL "
                        + "CHECK(trigger_elapsed_realtime >= 0), "
                        + "boot_reference INTEGER NOT NULL, "
                        + "boot_count INTEGER NOT NULL DEFAULT -1 CHECK(boot_count >= -1), "
                        + "revision INTEGER NOT NULL CHECK(revision >= 0), "
                        + "PRIMARY KEY(activity_id, occurrence_date))"
        );
    }

    private static void createEvaluationsTable(SQLiteDatabase db, String tableName) {
        db.execSQL(
                "CREATE TABLE " + tableName + " ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "title TEXT NOT NULL CHECK(length(trim(title)) > 0), "
                        + "subject TEXT CHECK(subject IS NULL OR length(trim(subject)) > 0), "
                        + "type TEXT NOT NULL "
                        + "CHECK(type IN ('EXAM', 'SEMINAR', 'PRESENTATION', 'WORK')), "
                        + "scheduled_for INTEGER NOT NULL CHECK(scheduled_for >= 0), "
                        + "notes TEXT NOT NULL DEFAULT '', "
                        + "active INTEGER NOT NULL DEFAULT 1 CHECK(active IN (0, 1)), "
                        + "revision INTEGER NOT NULL DEFAULT 0 CHECK(revision >= 0), "
                        + "created_at INTEGER NOT NULL DEFAULT 0 CHECK(created_at >= 0), "
                        + "archived INTEGER NOT NULL DEFAULT 0 CHECK(archived IN (0, 1)), "
                        + "reminder_hour_minutes INTEGER NOT NULL DEFAULT 540 "
                        + "CHECK(reminder_hour_minutes BETWEEN 0 AND 1439), "
                        + "completed_at INTEGER CHECK(completed_at IS NULL OR completed_at >= 0))"
        );
    }

    private static void createEvaluationDependentTables(SQLiteDatabase db) {
        db.execSQL(
                "CREATE TABLE evaluation_reminders ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "evaluation_id INTEGER NOT NULL "
                        + "REFERENCES evaluations(id) ON DELETE CASCADE, "
                        + "days_before INTEGER NOT NULL CHECK(days_before IN (7, 5, 3, 1)), "
                        + "scheduled_for INTEGER NOT NULL CHECK(scheduled_for >= 0), "
                        + "reminder_key TEXT NOT NULL UNIQUE "
                        + "CHECK(length(trim(reminder_key)) > 0), "
                        + "fired_at INTEGER CHECK(fired_at IS NULL OR fired_at >= 0), "
                        + "revision INTEGER NOT NULL CHECK(revision >= 0), "
                        + "UNIQUE(evaluation_id, days_before, revision))"
        );
        db.execSQL(
                "CREATE TABLE evaluation_milestones ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "evaluation_id INTEGER NOT NULL "
                        + "REFERENCES evaluations(id) ON DELETE CASCADE, "
                        + "title TEXT NOT NULL CHECK(length(trim(title)) > 0), "
                        + "sort_order INTEGER NOT NULL DEFAULT 0 CHECK(sort_order >= 0), "
                        + "completed INTEGER NOT NULL DEFAULT 0 CHECK(completed IN (0, 1)), "
                        + "completed_at INTEGER CHECK(completed_at IS NULL OR completed_at >= 0))"
        );
    }

    private static void createIndexes(SQLiteDatabase db) {
        db.execSQL(
                "CREATE INDEX routine_activities_weekday_idx "
                        + "ON routine_activities(weekday, archived, active, start_minutes)"
        );
        db.execSQL(
                "CREATE INDEX routine_activities_group_idx "
                        + "ON routine_activities(activity_group_key, archived)"
        );
        db.execSQL(
                "CREATE INDEX routine_logs_activity_history_idx "
                        + "ON routine_logs(activity_id, logged_at)"
        );
        db.execSQL(
                "CREATE INDEX routine_logs_occurrence_idx "
                        + "ON routine_logs(occurrence_date, action)"
        );
        db.execSQL(
                "CREATE INDEX routine_snoozes_schedule_idx "
                        + "ON routine_snoozes(reminder_scheduled_for, revision)"
        );
        db.execSQL(
                "CREATE INDEX evaluations_schedule_idx "
                        + "ON evaluations(archived, active, scheduled_for)"
        );
        db.execSQL(
                "CREATE INDEX evaluation_reminders_pending_idx "
                        + "ON evaluation_reminders(fired_at, scheduled_for, revision)"
        );
        db.execSQL(
                "CREATE INDEX evaluation_reminders_evaluation_idx "
                        + "ON evaluation_reminders(evaluation_id, revision, fired_at)"
        );
        db.execSQL(
                "CREATE INDEX evaluation_milestones_eval_idx "
                        + "ON evaluation_milestones(evaluation_id, sort_order, id)"
        );
    }
}
