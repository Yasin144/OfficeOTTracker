package com.office.ottracker;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class LocalBackupManager {
    private static final String BACKUP_FILENAME = "office_ot_local_backup.json";

    public static JSONObject buildBackupJson(Context context, AttendanceDbHelper db, SettingsManager settings) throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", "OfficeOTTracker");
        root.put("savedAt", System.currentTimeMillis());

        JSONObject s = new JSONObject();
        s.put("monthlySalary", settings.getMonthlySalary());
        s.put("workingDays", settings.getWorkingDays());
        s.put("paidHolidays", settings.getPaidHolidays());
        s.put("shiftStartMin", settings.getShiftStartMin());
        s.put("shiftEndMin", settings.getShiftEndMin());
        s.put("shiftHours", settings.getShiftHours());
        s.put("otMultiplier", settings.getOtMultiplier());
        s.put("fixedOtRate", settings.getFixedOtRate());
        s.put("otMode", settings.getOtMode());
        s.put("requireBiometric", settings.isRequireBiometric());
        s.put("otaUrl", settings.getOtaUrl());
        s.put("otaAutoCheck", settings.isOtaAutoCheck());
        root.put("settings", s);

        JSONArray arr = new JSONArray();
        List<AttendanceRecord> all = db.getAll();
        for (AttendanceRecord r : all) {
            JSONObject obj = new JSONObject();
            obj.put("date", r.date);
            obj.put("checkIn", r.checkInMillis);
            obj.put("checkOut", r.checkOutMillis);
            obj.put("status", r.status);
            obj.put("note", r.note == null ? "" : r.note);
            arr.put(obj);
        }
        root.put("records", arr);
        return root;
    }

    /**
     * Automatically saves a full local JSON snapshot inside app storage on every change.
     */
    public static void autoSaveLocal(Context context) {
        try {
            AttendanceDbHelper db = new AttendanceDbHelper(context);
            SettingsManager settings = new SettingsManager(context);
            JSONObject json = buildBackupJson(context, db, settings);
            File file = new File(context.getFilesDir(), BACKUP_FILENAME);
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(json.toString(2).getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {}
    }

    public static void writeToStream(Context context, OutputStream os) throws Exception {
        AttendanceDbHelper db = new AttendanceDbHelper(context);
        SettingsManager settings = new SettingsManager(context);
        JSONObject json = buildBackupJson(context, db, settings);
        os.write(json.toString(2).getBytes(StandardCharsets.UTF_8));
        os.flush();
    }

    public static int restoreFromStream(Context context, InputStream is) throws Exception {
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = br.readLine()) != null) sb.append(line);
        }
        return restoreFromJson(context, new JSONObject(sb.toString()));
    }

    public static int restoreFromAutoLocal(Context context) throws Exception {
        File file = new File(context.getFilesDir(), BACKUP_FILENAME);
        if (!file.exists()) return -1;
        try (FileInputStream fis = new FileInputStream(file)) {
            return restoreFromStream(context, fis);
        }
    }

    private static int restoreFromJson(Context context, JSONObject root) throws Exception {
        SettingsManager settings = new SettingsManager(context);
        AttendanceDbHelper db = new AttendanceDbHelper(context);

        if (root.has("settings")) {
            JSONObject s = root.getJSONObject("settings");
            settings.setMonthlySalary(s.optDouble("monthlySalary", settings.getMonthlySalary()));
            settings.setWorkingDays(s.optInt("workingDays", settings.getWorkingDays()));
            settings.setPaidHolidays(s.optInt("paidHolidays", settings.getPaidHolidays()));
            settings.setShiftStartMin(s.optInt("shiftStartMin", settings.getShiftStartMin()));
            settings.setShiftEndMin(s.optInt("shiftEndMin", settings.getShiftEndMin()));
            settings.setShiftHours(s.optDouble("shiftHours", settings.getShiftHours()));
            settings.setOtMultiplier(s.optDouble("otMultiplier", settings.getOtMultiplier()));
            settings.setFixedOtRate(s.optDouble("fixedOtRate", settings.getFixedOtRate()));
            settings.setOtMode(s.optInt("otMode", settings.getOtMode()));
            settings.setRequireBiometric(s.optBoolean("requireBiometric", settings.isRequireBiometric()));
            settings.setOtaUrl(s.optString("otaUrl", settings.getOtaUrl()));
            settings.setOtaAutoCheck(s.optBoolean("otaAutoCheck", settings.isOtaAutoCheck()));
        }

        int count = 0;
        if (root.has("records")) {
            JSONArray arr = root.getJSONArray("records");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                AttendanceRecord r = new AttendanceRecord(
                        o.getString("date"),
                        o.optLong("checkIn", 0L),
                        o.optLong("checkOut", 0L),
                        o.optString("status", AttendanceRecord.STATUS_PRESENT),
                        o.optString("note", "")
                );
                db.upsertNoBackup(r);
                count++;
            }
        }
        autoSaveLocal(context);
        return count;
    }

    public static File getAutoBackupFile(Context context) {
        return new File(context.getFilesDir(), BACKUP_FILENAME);
    }
}
