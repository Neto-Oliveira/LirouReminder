package com.liroureminder.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.liroureminder.model.DoseLogEntry;
import com.liroureminder.model.DoseOccurrence;
import com.liroureminder.model.DoseUnit;
import com.liroureminder.model.LogSummary;
import com.liroureminder.model.LogType;
import com.liroureminder.model.Medication;
import com.liroureminder.model.MedicationDaySummary;
import com.liroureminder.model.OccurrenceState;
import com.liroureminder.model.PendingSnooze;
import com.liroureminder.model.ScheduleType;
import com.liroureminder.reminders.NextDoseCalculator;
import com.liroureminder.reminders.ReminderKeys;
import com.liroureminder.reminders.RoutineScheduleCalculator;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

public final class MedicationRepository implements AutoCloseable {
    private static final String[] MEDICATION_COLUMNS = {
            "id", "name", "dose", "unit", "interval_hours", "first_dose_at", "active",
            "schedule_revision", "schedule_type", "fixed_times", "days_of_week", "duration_days"
    };
    private static final String[] OCCURRENCE_COLUMNS = {
            "medication_id", "occurrence_scheduled_for", "schedule_revision", "state"
    };
    private static final String[] SNOOZE_COLUMNS = {
            "reminder_key", "medication_id", "occurrence_scheduled_for", "reminder_scheduled_for",
            "schedule_revision", "trigger_elapsed_realtime", "boot_reference", "boot_count"
    };

    private final MedicationDatabase database;

    public MedicationRepository(Context context) {
        database = new MedicationDatabase(context.getApplicationContext());
    }

    public long insert(Medication medication) {
        return database.getWritableDatabase().insertOrThrow(
                "medications", null, toValues(medication)
        );
    }

    public void updateAndInvalidate(Medication medication) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            db.update(
                    "medications", toValues(medication), "id = ?",
                    new String[]{String.valueOf(medication.getId())}
            );
            invalidatePending(db, medication.getId());
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void setActiveAndInvalidate(long medicationId, boolean active, long newRevision) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues values = new ContentValues();
            values.put("active", active ? 1 : 0);
            values.put("schedule_revision", newRevision);
            db.update(
                    "medications", values, "id = ?", new String[]{String.valueOf(medicationId)}
            );
            invalidatePending(db, medicationId);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private static void invalidatePending(SQLiteDatabase db, long medicationId) {
        ContentValues cancelled = new ContentValues();
        cancelled.put("state", OccurrenceState.CANCELLED.name());
        db.update(
                "dose_occurrences", cancelled, "medication_id = ? AND state = 'PENDING'",
                new String[]{String.valueOf(medicationId)}
        );
        db.delete(
                "pending_snoozes", "medication_id = ?",
                new String[]{String.valueOf(medicationId)}
        );
    }

    public void delete(long medicationId) {
        database.getWritableDatabase().delete(
                "medications", "id = ?", new String[]{String.valueOf(medicationId)}
        );
    }

    public Medication findById(long medicationId) {
        try (Cursor cursor = database.getReadableDatabase().query(
                "medications", MEDICATION_COLUMNS, "id = ?",
                new String[]{String.valueOf(medicationId)}, null, null, null, "1"
        )) {
            if (!cursor.moveToFirst()) {
                return null;
            }
            return readMedication(cursor);
        }
    }

    public List<Medication> findAll() {
        return findMedications(null, null, "active DESC, name COLLATE NOCASE");
    }

    private List<Medication> findMedications(String selection, String[] selectionArgs, String orderBy) {
        List<Medication> medications = new ArrayList<>();
        try (Cursor cursor = database.getReadableDatabase().query(
                "medications", MEDICATION_COLUMNS, selection, selectionArgs,
                null, null, orderBy
        )) {
            while (cursor.moveToNext()) {
                medications.add(readMedication(cursor));
            }
        }
        return medications;
    }

    public List<Long> findOccurrenceTimes(long medicationId) {
        List<Long> result = new ArrayList<>();
        try (Cursor cursor = database.getReadableDatabase().query(
                "dose_occurrences", new String[]{"occurrence_scheduled_for"}, "medication_id = ?",
                new String[]{String.valueOf(medicationId)}, null, null, null
        )) {
            while (cursor.moveToNext()) {
                result.add(cursor.getLong(0));
            }
        }
        return result;
    }

    public Set<Long> findTakenOccurrenceTimes(long medicationId, long fromMillis, long toMillis) {
        Set<Long> result = new HashSet<>();
        try (Cursor cursor = database.getReadableDatabase().query(
                "dose_occurrences",
                new String[]{"occurrence_scheduled_for"},
                "medication_id = ? AND state = 'TAKEN' AND occurrence_scheduled_for >= ? "
                        + "AND occurrence_scheduled_for < ?",
                new String[]{
                        String.valueOf(medicationId),
                        String.valueOf(fromMillis),
                        String.valueOf(toMillis)
                },
                null, null, null
        )) {
            while (cursor.moveToNext()) {
                result.add(cursor.getLong(0));
            }
        }
        return result;
    }

    public Map<Long, Set<Long>> findTakenOccurrenceTimesFrom(long fromMillis) {
        Map<Long, Set<Long>> result = new HashMap<>();
        try (Cursor cursor = database.getReadableDatabase().query(
                "dose_occurrences",
                new String[]{"medication_id", "occurrence_scheduled_for"},
                "state = 'TAKEN' AND occurrence_scheduled_for >= ?",
                new String[]{String.valueOf(fromMillis)},
                null, null, null
        )) {
            while (cursor.moveToNext()) {
                long medId = cursor.getLong(0);
                Set<Long> set = result.get(medId);
                if (set == null) {
                    set = new HashSet<>();
                    result.put(medId, set);
                }
                set.add(cursor.getLong(1));
            }
        }
        return result;
    }

    public Map<Long, Long> findEarliestPendingDueOccurrences(long fromMillis, long upToMillis) {
        Map<Long, Long> result = new HashMap<>();
        if (upToMillis < fromMillis) {
            return result;
        }
        try (Cursor cursor = database.getReadableDatabase().rawQuery(
                "SELECT o.medication_id, MIN(o.occurrence_scheduled_for) "
                        + "FROM dose_occurrences o "
                        + "INNER JOIN medications m ON m.id = o.medication_id "
                        + "WHERE m.active = 1 AND o.state = 'PENDING' "
                        + "AND o.schedule_revision = m.schedule_revision "
                        + "AND o.occurrence_scheduled_for >= ? "
                        + "AND o.occurrence_scheduled_for <= ? "
                        + "GROUP BY o.medication_id",
                new String[]{String.valueOf(fromMillis), String.valueOf(upToMillis)}
        )) {
            while (cursor.moveToNext()) {
                result.put(cursor.getLong(0), cursor.getLong(1));
            }
        }
        return result;
    }

    public List<Medication> findActive() {
        return findMedications("active = 1", null, "name COLLATE NOCASE");
    }

    public DoseOccurrence ensureOccurrence(Medication medication, long scheduledFor) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            DoseOccurrence existing = readOccurrence(db, medication.getId(), scheduledFor);
            if (existing == null) {
                ContentValues values = new ContentValues();
                values.put("medication_id", medication.getId());
                values.put("occurrence_scheduled_for", scheduledFor);
                values.put("schedule_revision", medication.getScheduleRevision());
                values.put("state", OccurrenceState.PENDING.name());
                db.insertOrThrow("dose_occurrences", null, values);
                DoseOccurrence created = new DoseOccurrence(
                        medication.getId(), scheduledFor, medication.getScheduleRevision(),
                        OccurrenceState.PENDING
                );
                db.setTransactionSuccessful();
                return created;
            }
            if (existing.getState() == OccurrenceState.TAKEN) {
                db.setTransactionSuccessful();
                return existing;
            }
            if (existing.getScheduleRevision() != medication.getScheduleRevision()
                    || existing.getState() == OccurrenceState.CANCELLED) {
                ContentValues values = new ContentValues();
                values.put("schedule_revision", medication.getScheduleRevision());
                values.put("state", OccurrenceState.PENDING.name());
                db.update(
                        "dose_occurrences", values,
                        "medication_id = ? AND occurrence_scheduled_for = ?",
                        occurrenceArgs(medication.getId(), scheduledFor)
                );
                DoseOccurrence reopened = new DoseOccurrence(
                        medication.getId(), scheduledFor, medication.getScheduleRevision(),
                        OccurrenceState.PENDING
                );
                db.setTransactionSuccessful();
                return reopened;
            }
            db.setTransactionSuccessful();
            return existing;
        } finally {
            db.endTransaction();
        }
    }

    public DoseOccurrence ensureNextOccurrence(
            Medication medication, long now, boolean allowReopenCancelled
    ) {
        SQLiteDatabase db = database.getWritableDatabase();
        TimeZone timeZone = TimeZone.getDefault();
        db.beginTransaction();
        try {
            Long candidate = NextDoseCalculator.nextOccurrence(medication, now, timeZone);
            while (candidate != null) {
                DoseOccurrence existing = readOccurrence(
                        db, medication.getId(), candidate
                );
                if (existing == null) {
                    ContentValues values = new ContentValues();
                    values.put("medication_id", medication.getId());
                    values.put("occurrence_scheduled_for", candidate);
                    values.put("schedule_revision", medication.getScheduleRevision());
                    values.put("state", OccurrenceState.PENDING.name());
                    db.insertOrThrow("dose_occurrences", null, values);
                    DoseOccurrence created = new DoseOccurrence(
                            medication.getId(), candidate, medication.getScheduleRevision(),
                            OccurrenceState.PENDING
                    );
                    db.setTransactionSuccessful();
                    return created;
                }

                boolean sameRevision = existing.getScheduleRevision()
                        == medication.getScheduleRevision();
                if (existing.getState() == OccurrenceState.PENDING && sameRevision) {
                    db.setTransactionSuccessful();
                    return existing;
                }
                if (allowReopenCancelled && !sameRevision
                        && existing.getState() != OccurrenceState.TAKEN) {
                    ContentValues values = new ContentValues();
                    values.put("schedule_revision", medication.getScheduleRevision());
                    values.put("state", OccurrenceState.PENDING.name());
                    db.update(
                            "dose_occurrences", values,
                            "medication_id = ? AND occurrence_scheduled_for = ?",
                            occurrenceArgs(medication.getId(), candidate)
                    );
                    DoseOccurrence reopened = new DoseOccurrence(
                            medication.getId(), candidate, medication.getScheduleRevision(),
                            OccurrenceState.PENDING
                    );
                    db.setTransactionSuccessful();
                    return reopened;
                }
                candidate = NextDoseCalculator.nextOccurrence(medication, candidate, timeZone);
            }
            db.setTransactionSuccessful();
            return null;
        } finally {
            db.endTransaction();
        }
    }

    public boolean isReminderValid(long medicationId, long occurrenceScheduledFor, long revision) {
        return isReminderValid(
                database.getReadableDatabase(), medicationId, occurrenceScheduledFor, revision
        );
    }

    private static boolean isReminderValid(
            SQLiteDatabase db, long medicationId, long occurrenceScheduledFor, long revision
    ) {
        try (Cursor cursor = db.rawQuery(
                "SELECT 1 FROM medications m "
                        + "INNER JOIN dose_occurrences o ON o.medication_id = m.id "
                        + "WHERE m.id = ? AND o.occurrence_scheduled_for = ? "
                        + "AND m.active = 1 AND m.schedule_revision = ? "
                        + "AND o.schedule_revision = ? AND o.state = 'PENDING' LIMIT 1",
                new String[]{
                        String.valueOf(medicationId), String.valueOf(occurrenceScheduledFor),
                        String.valueOf(revision), String.valueOf(revision)
                }
        )) {
            return cursor.moveToFirst();
        }
    }

    public boolean takeOccurrence(
            long medicationId,
            long occurrenceScheduledFor,
            long reminderScheduledFor,
            long revision,
            long loggedAt
    ) {
        String reminderKey = ReminderKeys.create(
                medicationId, occurrenceScheduledFor, reminderScheduledFor, revision
        );
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            if (!isReminderValid(db, medicationId, occurrenceScheduledFor, revision)
                    || reminderKeyExists(db, reminderKey)) {
                return false;
            }
            ContentValues taken = new ContentValues();
            taken.put("state", OccurrenceState.TAKEN.name());
            int changed = db.update(
                    "dose_occurrences", taken,
                    "medication_id = ? AND occurrence_scheduled_for = ? "
                            + "AND schedule_revision = ? AND state = 'PENDING'",
                    new String[]{
                            String.valueOf(medicationId), String.valueOf(occurrenceScheduledFor),
                            String.valueOf(revision)
                    }
            );
            if (changed != 1) {
                return false;
            }
            insertLog(
                    db, medicationId, occurrenceScheduledFor, reminderScheduledFor,
                    LogType.TAKEN, loggedAt, reminderKey
            );
            deletePendingForOccurrence(db, medicationId, occurrenceScheduledFor);
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    public PendingSnooze snoozeOccurrence(
            long medicationId,
            long occurrenceScheduledFor,
            long sourceReminderScheduledFor,
            long revision,
            long nowWall,
            long nowElapsed,
            long delayMillis,
            long bootReference,
            int bootCount
    ) {
        String sourceKey = ReminderKeys.create(
                medicationId, occurrenceScheduledFor, sourceReminderScheduledFor, revision
        );
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            if (!isReminderValid(db, medicationId, occurrenceScheduledFor, revision)
                    || reminderKeyExists(db, sourceKey)) {
                return null;
            }

            long newReminderWall = Math.addExact(nowWall, delayMillis);
            long newTriggerElapsed = Math.addExact(nowElapsed, delayMillis);
            String newKey = ReminderKeys.create(
                    medicationId, occurrenceScheduledFor, newReminderWall, revision
            );
            while (newKey.equals(sourceKey)
                    || reminderKeyExists(db, newKey)
                    || pendingKeyExists(db, newKey)) {
                newReminderWall = Math.addExact(newReminderWall, 1L);
                newKey = ReminderKeys.create(
                        medicationId, occurrenceScheduledFor, newReminderWall, revision
                );
            }

            insertLog(
                    db, medicationId, occurrenceScheduledFor, sourceReminderScheduledFor,
                    LogType.SNOOZED, nowWall, sourceKey
            );
            deletePendingForOccurrence(db, medicationId, occurrenceScheduledFor);
            ContentValues values = new ContentValues();
            values.put("reminder_key", newKey);
            values.put("medication_id", medicationId);
            values.put("occurrence_scheduled_for", occurrenceScheduledFor);
            values.put("reminder_scheduled_for", newReminderWall);
            values.put("schedule_revision", revision);
            values.put("trigger_elapsed_realtime", newTriggerElapsed);
            values.put("boot_reference", bootReference);
            values.put("boot_count", bootCount);
            db.insertOrThrow("pending_snoozes", null, values);
            PendingSnooze created = new PendingSnooze(
                    newKey, medicationId, occurrenceScheduledFor, newReminderWall, revision,
                    newTriggerElapsed, bootReference, bootCount
            );
            db.setTransactionSuccessful();
            return created;
        } finally {
            db.endTransaction();
        }
    }

    public PendingSnooze consumePendingSnooze(
            String reminderKey, long medicationId, long occurrenceScheduledFor, long revision
    ) {
        SQLiteDatabase db = database.getWritableDatabase();
        db.beginTransaction();
        try {
            PendingSnooze pending = readPendingSnooze(db, reminderKey);
            if (pending == null
                    || pending.getMedicationId() != medicationId
                    || pending.getOccurrenceScheduledFor() != occurrenceScheduledFor
                    || pending.getScheduleRevision() != revision
                    || !isReminderValid(db, medicationId, occurrenceScheduledFor, revision)) {
                return null;
            }
            db.delete("pending_snoozes", "reminder_key = ?", new String[]{reminderKey});
            db.setTransactionSuccessful();
            return pending;
        } finally {
            db.endTransaction();
        }
    }

    public List<PendingSnooze> findPendingSnoozes() {
        List<PendingSnooze> result = new ArrayList<>();
        try (Cursor cursor = database.getReadableDatabase().query(
                "pending_snoozes", SNOOZE_COLUMNS, null, null, null, null,
                "reminder_scheduled_for ASC"
        )) {
            while (cursor.moveToNext()) {
                result.add(readPendingSnooze(cursor));
            }
        }
        return result;
    }

    public Map<Long, PendingSnooze> findEarliestPendingSnoozesByMedication() {
        Map<Long, PendingSnooze> map = new HashMap<>();
        for (PendingSnooze pending : findPendingSnoozes()) {
            if (!map.containsKey(pending.getMedicationId())) {
                map.put(pending.getMedicationId(), pending);
            }
        }
        return map;
    }

    public void updatePendingSnoozeTiming(PendingSnooze pending) {
        ContentValues values = new ContentValues();
        values.put("trigger_elapsed_realtime", pending.getTriggerElapsedRealtime());
        values.put("boot_reference", pending.getBootReference());
        values.put("boot_count", pending.getBootCount());
        database.getWritableDatabase().update(
                "pending_snoozes", values, "reminder_key = ?",
                new String[]{pending.getReminderKey()}
        );
    }

    public void deletePendingSnooze(String reminderKey) {
        database.getWritableDatabase().delete(
                "pending_snoozes", "reminder_key = ?", new String[]{reminderKey}
        );
    }

    public LogSummary getLogSummary() {
        int taken = 0;
        int snoozed = 0;
        try (Cursor cursor = database.getReadableDatabase().query(
                "dose_logs", new String[]{"action", "COUNT(*) AS total"},
                null, null, "action", null, null
        )) {
            while (cursor.moveToNext()) {
                String action = cursor.getString(0);
                int total = cursor.getInt(1);
                if (LogType.TAKEN.getStorageValue().equals(action)) {
                    taken = total;
                } else if (LogType.SNOOZED.getStorageValue().equals(action)) {
                    snoozed = total;
                }
            }
        }
        return new LogSummary(taken, snoozed);
    }

    public List<DoseLogEntry> findRecentLogs(int limit) {
        List<DoseLogEntry> entries = new ArrayList<>();
        try (Cursor cursor = database.getReadableDatabase().rawQuery(
                "SELECT l.id, l.medication_id, m.name, l.occurrence_scheduled_for, "
                        + "l.reminder_scheduled_for, l.action, l.logged_at "
                        + "FROM dose_logs l "
                        + "INNER JOIN medications m ON m.id = l.medication_id "
                        + "ORDER BY l.logged_at DESC, l.id DESC LIMIT ?",
                new String[]{String.valueOf(Math.max(1, limit))}
        )) {
            while (cursor.moveToNext()) {
                LogType type = LogType.TAKEN.getStorageValue().equals(cursor.getString(5))
                        ? LogType.TAKEN
                        : LogType.SNOOZED;
                entries.add(new DoseLogEntry(
                        cursor.getLong(0),
                        cursor.getLong(1),
                        cursor.getString(2),
                        cursor.getLong(3),
                        cursor.getLong(4),
                        type,
                        cursor.getLong(6)
                ));
            }
        }
        return entries;
    }

    /**
     * Resumo diário de adesão (doses tomadas e adiadas) no intervalo {@code [fromMillis, toMillis)}
     * agrupado por data local {@code YYYY-MM-DD}, para o Histórico unificado sem culpa.
     */
    public Map<String, MedicationDaySummary> findAdherenceByDateRange(
            long fromMillis,
            long toMillis
    ) {
        return findAdherenceByDateRange(fromMillis, toMillis, TimeZone.getDefault());
    }

    public Map<String, MedicationDaySummary> findAdherenceByDateRange(
            long fromMillis,
            long toMillis,
            TimeZone timeZone
    ) {
        TimeZone zone = timeZone == null ? TimeZone.getDefault() : timeZone;
        Map<String, int[]> countsByDate = new LinkedHashMap<>();
        try (Cursor cursor = database.getReadableDatabase().query(
                "dose_logs",
                new String[]{"occurrence_scheduled_for", "action"},
                "occurrence_scheduled_for >= ? AND occurrence_scheduled_for < ?",
                new String[]{String.valueOf(fromMillis), String.valueOf(toMillis)},
                null, null, "occurrence_scheduled_for ASC"
        )) {
            while (cursor.moveToNext()) {
                String date = RoutineScheduleCalculator.occurrenceDate(cursor.getLong(0), zone);
                String action = cursor.getString(1);
                int[] counts = countsByDate.get(date);
                if (counts == null) {
                    counts = new int[2];
                    countsByDate.put(date, counts);
                }
                if (LogType.TAKEN.getStorageValue().equals(action)) {
                    counts[0]++;
                } else if (LogType.SNOOZED.getStorageValue().equals(action)) {
                    counts[1]++;
                }
            }
        }
        Map<String, MedicationDaySummary> result = new LinkedHashMap<>();
        for (Map.Entry<String, int[]> entry : countsByDate.entrySet()) {
            int[] counts = entry.getValue();
            result.put(entry.getKey(), new MedicationDaySummary(entry.getKey(), counts[0], counts[1]));
        }
        return result;
    }

    private static DoseOccurrence readOccurrence(
            SQLiteDatabase db, long medicationId, long occurrenceScheduledFor
    ) {
        try (Cursor cursor = db.query(
                "dose_occurrences", OCCURRENCE_COLUMNS,
                "medication_id = ? AND occurrence_scheduled_for = ?",
                occurrenceArgs(medicationId, occurrenceScheduledFor), null, null, null, "1"
        )) {
            if (!cursor.moveToFirst()) {
                return null;
            }
            return new DoseOccurrence(
                    cursor.getLong(0), cursor.getLong(1), cursor.getLong(2),
                    OccurrenceState.valueOf(cursor.getString(3))
            );
        }
    }

    private static PendingSnooze readPendingSnooze(SQLiteDatabase db, String reminderKey) {
        try (Cursor cursor = db.query(
                "pending_snoozes", SNOOZE_COLUMNS, "reminder_key = ?",
                new String[]{reminderKey}, null, null, null, "1"
        )) {
            if (!cursor.moveToFirst()) {
                return null;
            }
            return readPendingSnooze(cursor);
        }
    }

    private static PendingSnooze readPendingSnooze(Cursor cursor) {
        return new PendingSnooze(
                cursor.getString(0), cursor.getLong(1), cursor.getLong(2), cursor.getLong(3),
                cursor.getLong(4), cursor.getLong(5), cursor.getLong(6), cursor.getInt(7)
        );
    }

    private static boolean reminderKeyExists(SQLiteDatabase db, String reminderKey) {
        try (Cursor cursor = db.query(
                "dose_logs", new String[]{"1"}, "reminder_key = ?",
                new String[]{reminderKey}, null, null, null, "1"
        )) {
            return cursor.moveToFirst();
        }
    }

    private static boolean pendingKeyExists(SQLiteDatabase db, String reminderKey) {
        try (Cursor cursor = db.query(
                "pending_snoozes", new String[]{"1"}, "reminder_key = ?",
                new String[]{reminderKey}, null, null, null, "1"
        )) {
            return cursor.moveToFirst();
        }
    }

    private static void insertLog(
            SQLiteDatabase db,
            long medicationId,
            long occurrenceScheduledFor,
            long reminderScheduledFor,
            LogType type,
            long loggedAt,
            String reminderKey
    ) {
        ContentValues values = new ContentValues();
        values.put("medication_id", medicationId);
        values.put("occurrence_scheduled_for", occurrenceScheduledFor);
        values.put("reminder_scheduled_for", reminderScheduledFor);
        values.put("action", type.getStorageValue());
        values.put("logged_at", loggedAt);
        values.put("reminder_key", reminderKey);
        db.insertOrThrow("dose_logs", null, values);
    }

    private static void deletePendingForOccurrence(
            SQLiteDatabase db, long medicationId, long occurrenceScheduledFor
    ) {
        db.delete(
                "pending_snoozes", "medication_id = ? AND occurrence_scheduled_for = ?",
                occurrenceArgs(medicationId, occurrenceScheduledFor)
        );
    }

    private static String[] occurrenceArgs(long medicationId, long occurrenceScheduledFor) {
        return new String[]{String.valueOf(medicationId), String.valueOf(occurrenceScheduledFor)};
    }

    private static ContentValues toValues(Medication medication) {
        ContentValues values = new ContentValues();
        values.put("name", medication.getName());
        values.put("dose", medication.getDose());
        values.put("unit", medication.getUnit().getStorageValue());
        values.put("interval_hours", medication.getIntervalHours());
        values.put("first_dose_at", medication.getFirstDoseAt());
        values.put("active", medication.isActive() ? 1 : 0);
        values.put("schedule_revision", medication.getScheduleRevision());
        values.put("schedule_type", medication.getScheduleType().getStorageValue());
        values.put("fixed_times", medication.getFixedTimes());
        values.put("days_of_week", medication.getDaysOfWeekMask());
        if (medication.getDurationDays() == null) {
            values.putNull("duration_days");
        } else {
            values.put("duration_days", medication.getDurationDays());
        }
        return values;
    }

    private static Medication readMedication(Cursor cursor) {
        Integer durationDays = cursor.isNull(11) ? null : cursor.getInt(11);
        return new Medication(
                cursor.getLong(0),
                cursor.getString(1),
                cursor.getDouble(2),
                DoseUnit.fromStorageValue(cursor.getString(3)),
                cursor.getInt(4),
                cursor.getLong(5),
                cursor.getInt(6) == 1,
                cursor.getLong(7),
                ScheduleType.fromStorageValue(cursor.getString(8)),
                cursor.getString(9),
                cursor.getInt(10),
                durationDays
        );
    }

    @Override
    public void close() {
        database.close();
    }
}
