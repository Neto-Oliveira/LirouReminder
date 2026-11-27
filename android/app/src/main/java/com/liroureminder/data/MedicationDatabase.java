package com.liroureminder.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

public final class MedicationDatabase extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "lirou_reminder.db";
    private static final int DATABASE_VERSION = 3;

    public MedicationDatabase(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        createMedicationsTable(db, "medications");
        createDependentTables(db);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        int version = oldVersion;
        if (version == 1 && newVersion >= 2) {
            migrateVersion1To2(db);
            version = 2;
        }
        if (version == 2 && newVersion >= 3) {
            migrateVersion2To3(db);
            version = 3;
        }
        if (version != newVersion) {
            throw new IllegalStateException("Migração de banco não suportada: " + oldVersion);
        }
    }

    private static void migrateVersion1To2(SQLiteDatabase db) {
        db.execSQL(
                "CREATE TABLE dose_logs_v1_backup ("
                        + "id INTEGER, medication_id INTEGER NOT NULL, action TEXT NOT NULL, "
                        + "scheduled_for INTEGER NOT NULL, logged_at INTEGER NOT NULL)"
        );
        db.execSQL("INSERT INTO dose_logs_v1_backup SELECT * FROM dose_logs");
        db.execSQL("DROP TABLE dose_logs");

        createMedicationsTableV2(db, "medications_v2");
        db.execSQL(
                "INSERT INTO medications_v2 ("
                        + "id, name, dose, unit, interval_hours, first_dose_at, active, schedule_revision"
                        + ") SELECT id, name, dose, unit, interval_hours, first_dose_at, active, 0 "
                        + "FROM medications"
        );
        db.execSQL("DROP TABLE medications");
        db.execSQL("ALTER TABLE medications_v2 RENAME TO medications");
        createDependentTables(db);

        db.execSQL(
                "INSERT INTO dose_logs ("
                        + "medication_id, occurrence_scheduled_for, reminder_scheduled_for, "
                        + "action, logged_at, reminder_key) "
                        + "SELECT old.medication_id, old.scheduled_for, old.scheduled_for, "
                        + "old.action, old.logged_at, 'legacy-' || old.id "
                        + "FROM dose_logs_v1_backup old "
                        + "INNER JOIN medications current ON current.id = old.medication_id "
                        + "WHERE old.action IN ('TAKEN', 'SNOOZED')"
        );
        db.execSQL("DROP TABLE dose_logs_v1_backup");
    }

    private static void migrateVersion2To3(SQLiteDatabase db) {
        db.execSQL(
                "ALTER TABLE medications ADD COLUMN schedule_type TEXT NOT NULL DEFAULT 'INTERVAL'"
        );
        db.execSQL(
                "ALTER TABLE medications ADD COLUMN fixed_times TEXT NOT NULL DEFAULT ''"
        );
        db.execSQL(
                "ALTER TABLE medications ADD COLUMN days_of_week INTEGER NOT NULL DEFAULT 127"
        );
        db.execSQL(
                "ALTER TABLE medications ADD COLUMN duration_days INTEGER"
        );
    }

    private static void createMedicationsTableV2(SQLiteDatabase db, String tableName) {
        db.execSQL(
                "CREATE TABLE " + tableName + " ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "name TEXT NOT NULL CHECK(length(trim(name)) > 0), "
                        + "dose REAL NOT NULL CHECK(dose > 0), "
                        + "unit TEXT NOT NULL CHECK(unit IN "
                        + "('TABLET', 'CAPSULE', 'MILLILITER', 'DROPS')), "
                        + "interval_hours INTEGER NOT NULL CHECK(interval_hours > 0), "
                        + "first_dose_at INTEGER NOT NULL, "
                        + "active INTEGER NOT NULL DEFAULT 1 CHECK(active IN (0, 1)), "
                        + "schedule_revision INTEGER NOT NULL DEFAULT 0 "
                        + "CHECK(schedule_revision >= 0))"
        );
    }

    private static void createMedicationsTable(SQLiteDatabase db, String tableName) {
        db.execSQL(
                "CREATE TABLE " + tableName + " ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "name TEXT NOT NULL CHECK(length(trim(name)) > 0), "
                        + "dose REAL NOT NULL CHECK(dose > 0), "
                        + "unit TEXT NOT NULL CHECK(unit IN "
                        + "('TABLET', 'CAPSULE', 'MILLILITER', 'DROPS')), "
                        + "interval_hours INTEGER NOT NULL CHECK(interval_hours > 0), "
                        + "first_dose_at INTEGER NOT NULL, "
                        + "active INTEGER NOT NULL DEFAULT 1 CHECK(active IN (0, 1)), "
                        + "schedule_revision INTEGER NOT NULL DEFAULT 0 "
                        + "CHECK(schedule_revision >= 0), "
                        + "schedule_type TEXT NOT NULL DEFAULT 'INTERVAL' "
                        + "CHECK(schedule_type IN ('INTERVAL', 'FIXED_TIMES', 'SPECIFIC_DAYS')), "
                        + "fixed_times TEXT NOT NULL DEFAULT '', "
                        + "days_of_week INTEGER NOT NULL DEFAULT 127 "
                        + "CHECK(days_of_week >= 1 AND days_of_week <= 127), "
                        + "duration_days INTEGER CHECK(duration_days IS NULL OR duration_days > 0))"
        );
    }

    private static void createDependentTables(SQLiteDatabase db) {
        db.execSQL(
                "CREATE TABLE dose_occurrences ("
                        + "medication_id INTEGER NOT NULL "
                        + "REFERENCES medications(id) ON DELETE CASCADE, "
                        + "occurrence_scheduled_for INTEGER NOT NULL, "
                        + "schedule_revision INTEGER NOT NULL CHECK(schedule_revision >= 0), "
                        + "state TEXT NOT NULL CHECK(state IN ('PENDING', 'TAKEN', 'CANCELLED')), "
                        + "PRIMARY KEY(medication_id, occurrence_scheduled_for))"
        );
        db.execSQL(
                "CREATE TABLE pending_snoozes ("
                        + "reminder_key TEXT PRIMARY KEY CHECK(length(reminder_key) > 0), "
                        + "medication_id INTEGER NOT NULL, "
                        + "occurrence_scheduled_for INTEGER NOT NULL, "
                        + "reminder_scheduled_for INTEGER NOT NULL, "
                        + "schedule_revision INTEGER NOT NULL CHECK(schedule_revision >= 0), "
                        + "trigger_elapsed_realtime INTEGER NOT NULL "
                        + "CHECK(trigger_elapsed_realtime >= 0), "
                        + "boot_reference INTEGER NOT NULL, "
                        + "boot_count INTEGER NOT NULL DEFAULT -1 CHECK(boot_count >= -1), "
                        + "UNIQUE(medication_id, occurrence_scheduled_for), "
                        + "FOREIGN KEY(medication_id, occurrence_scheduled_for) "
                        + "REFERENCES dose_occurrences(medication_id, occurrence_scheduled_for) "
                        + "ON DELETE CASCADE)"
        );
        db.execSQL(
                "CREATE TABLE dose_logs ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "medication_id INTEGER NOT NULL "
                        + "REFERENCES medications(id) ON DELETE CASCADE, "
                        + "occurrence_scheduled_for INTEGER NOT NULL, "
                        + "reminder_scheduled_for INTEGER NOT NULL, "
                        + "action TEXT NOT NULL CHECK(action IN ('TAKEN', 'SNOOZED')), "
                        + "logged_at INTEGER NOT NULL, "
                        + "reminder_key TEXT NOT NULL UNIQUE CHECK(length(reminder_key) > 0))"
        );
        db.execSQL("CREATE INDEX dose_logs_medication_idx ON dose_logs(medication_id)");
        db.execSQL(
                "CREATE INDEX dose_logs_occurrence_idx "
                        + "ON dose_logs(medication_id, occurrence_scheduled_for)"
        );
        db.execSQL(
                "CREATE INDEX occurrences_revision_idx "
                        + "ON dose_occurrences(medication_id, schedule_revision, state)"
        );
    }
}
