package com.liroureminder.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public final class ModulesDatabase extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "lirou_modules.db";
    private static final int DATABASE_VERSION = 1;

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
        db.execSQL(
                "CREATE TABLE routine_activities ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "weekday INTEGER NOT NULL CHECK(weekday BETWEEN 1 AND 7), "
                        + "title TEXT NOT NULL CHECK(length(trim(title)) > 0), "
                        + "first_step TEXT CHECK(first_step IS NULL OR length(trim(first_step)) > 0), "
                        + "start_minutes INTEGER NOT NULL "
                        + "CHECK(start_minutes BETWEEN 0 AND 1439), "
                        + "duration_minutes INTEGER NOT NULL CHECK(duration_minutes > 0), "
                        + "followup_minutes INTEGER NOT NULL DEFAULT 30 "
                        + "CHECK(followup_minutes >= 1), "
                        + "active INTEGER NOT NULL DEFAULT 1 CHECK(active IN (0, 1)), "
                        + "revision INTEGER NOT NULL DEFAULT 0 CHECK(revision >= 0))"
        );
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
                        + "CHECK(action IN ('STARTED', 'COMPLETED', 'SNOOZED')), "
                        + "reminder_type TEXT NOT NULL "
                        + "CHECK(reminder_type IN ('START', 'FOLLOWUP', 'SNOOZE')), "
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
        db.execSQL(
                "CREATE TABLE evaluations ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "title TEXT NOT NULL CHECK(length(trim(title)) > 0), "
                        + "subject TEXT NOT NULL CHECK(length(trim(subject)) > 0), "
                        + "type TEXT NOT NULL "
                        + "CHECK(type IN ('EXAM', 'SEMINAR', 'PRESENTATION', 'WORK')), "
                        + "scheduled_for INTEGER NOT NULL CHECK(scheduled_for >= 0), "
                        + "notes TEXT NOT NULL DEFAULT '', "
                        + "active INTEGER NOT NULL DEFAULT 1 CHECK(active IN (0, 1)), "
                        + "revision INTEGER NOT NULL DEFAULT 0 CHECK(revision >= 0))"
        );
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
                "CREATE INDEX routine_activities_weekday_idx "
                        + "ON routine_activities(weekday, active, start_minutes)"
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
                        + "ON evaluations(active, scheduled_for)"
        );
        db.execSQL(
                "CREATE INDEX evaluation_reminders_pending_idx "
                        + "ON evaluation_reminders(fired_at, scheduled_for, revision)"
        );
        db.execSQL(
                "CREATE INDEX evaluation_reminders_evaluation_idx "
                        + "ON evaluation_reminders(evaluation_id, revision, fired_at)"
        );
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        throw new IllegalStateException(
                "Migração de banco não suportada: " + oldVersion + " -> " + newVersion
        );
    }
}
