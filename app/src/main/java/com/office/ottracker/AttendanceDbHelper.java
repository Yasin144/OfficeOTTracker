package com.office.ottracker;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class AttendanceDbHelper extends SQLiteOpenHelper {
    private static final String DB_NAME = "office_ot_tracker.db";
    private static final int DB_VERSION = 1;

    private static final String TABLE = "attendance";
    private static final String COL_DATE = "date";
    private static final String COL_IN = "check_in";
    private static final String COL_OUT = "check_out";
    private static final String COL_STATUS = "status";
    private static final String COL_NOTE = "note";

    private final Context appContext;

    public AttendanceDbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
        this.appContext = context.getApplicationContext();
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE " + TABLE + " ("
                + COL_DATE + " TEXT PRIMARY KEY, "
                + COL_IN + " INTEGER DEFAULT 0, "
                + COL_OUT + " INTEGER DEFAULT 0, "
                + COL_STATUS + " TEXT DEFAULT 'PRESENT', "
                + COL_NOTE + " TEXT DEFAULT '')");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE);
        onCreate(db);
    }

    public void upsert(AttendanceRecord r) {
        upsertNoBackup(r);
        LocalBackupManager.autoSaveLocal(appContext);
    }

    public void upsertNoBackup(AttendanceRecord r) {
        SQLiteDatabase db = getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(COL_DATE, r.date);
        cv.put(COL_IN, r.checkInMillis);
        cv.put(COL_OUT, r.checkOutMillis);
        cv.put(COL_STATUS, r.status);
        cv.put(COL_NOTE, r.note == null ? "" : r.note);
        db.insertWithOnConflict(TABLE, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void delete(String date) {
        SQLiteDatabase db = getWritableDatabase();
        db.delete(TABLE, COL_DATE + "=?", new String[]{date});
        LocalBackupManager.autoSaveLocal(appContext);
    }

    public List<AttendanceRecord> getAll() {
        List<AttendanceRecord> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(TABLE, null, null, null, null, null, COL_DATE + " ASC")) {
            while (c.moveToNext()) {
                list.add(readRow(c));
            }
        }
        return list;
    }

    public AttendanceRecord getByDate(String date) {
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(TABLE, null, COL_DATE + "=?", new String[]{date}, null, null, null)) {
            if (c.moveToFirst()) {
                return readRow(c);
            }
        }
        return null;
    }

    public List<AttendanceRecord> getByMonth(String monthKey) {
        List<AttendanceRecord> list = new ArrayList<>();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.query(TABLE, null, COL_DATE + " LIKE ?", new String[]{monthKey + "-%"},
                null, null, COL_DATE + " DESC")) {
            while (c.moveToNext()) {
                list.add(readRow(c));
            }
        }
        return list;
    }

    public List<String> getAllMonthKeysDesc() {
        Set<String> set = new LinkedHashSet<>();
        set.add(OTCalculator.currentMonthKey());
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT DISTINCT substr(" + COL_DATE + ", 1, 7) AS mk FROM "
                + TABLE + " ORDER BY mk DESC", null)) {
            while (c.moveToNext()) {
                String mk = c.getString(0);
                if (mk != null && !mk.isEmpty()) set.add(mk);
            }
        }
        return new ArrayList<>(set);
    }

    private AttendanceRecord readRow(Cursor c) {
        return new AttendanceRecord(
                c.getString(c.getColumnIndexOrThrow(COL_DATE)),
                c.getLong(c.getColumnIndexOrThrow(COL_IN)),
                c.getLong(c.getColumnIndexOrThrow(COL_OUT)),
                c.getString(c.getColumnIndexOrThrow(COL_STATUS)),
                c.getString(c.getColumnIndexOrThrow(COL_NOTE))
        );
    }
}
