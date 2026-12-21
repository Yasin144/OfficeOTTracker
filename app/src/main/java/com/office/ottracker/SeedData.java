package com.office.ottracker;

import android.content.Context;
import android.content.SharedPreferences;

public class SeedData {
    private static final String PREF_NAME = "office_ot_seed_prefs";
    private static final String KEY_DEC_2026_SEEDED = "dec_2026_seeded_v1";

    /**
     * Seeds December 2026 OT hours from the user's screenshot once on first launch.
     * Standard shift: 10:00 AM - 06:30 PM (8.5 hrs).
     * Check-in = 10:00 AM, Check-out = 06:30 PM + OT minutes.
     */
    public static void seedIfNeeded(Context context, AttendanceDbHelper db) {
        SharedPreferences prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        if (prefs.getBoolean(KEY_DEC_2026_SEEDED, false)) {
            return;
        }

        // {dayOfMonth, otHours, otMinutes}
        int[][] data = new int[][]{
                {1,  3, 29},
                {2,  3, 16},
                {3,  3, 52},
                {4,  3, 14},
                {5,  3, 10},
                {6,  0,  0}, // Sunday - Saved Present
                {7,  3, 36},
                {8,  3, 50},
                {9,  3, 53},
                {10, 4,  5},
                {11, 3,  5},
                {12, 4,  3}, // 2nd Saturday (Paid Holiday Worked + Bonus)
                {13, 0,  0}, // Sunday - Saved Present
                {14, 4, 13},
                {15, 4, 43},
                {16, 2, 38},
                {17, 3, 31},
                {18, 4, 42},
                {19, 4, 40},
                {20, 0, 18}, // Sunday - 18m OT
                {21, 3, 10}
        };

        for (int[] row : data) {
            int day = row[0];
            int otH = row[1];
            int otM = row[2];
            String dateKey = String.format(java.util.Locale.US, "2026-12-%02d", day);

            long inMs = OTCalculator.buildMillisForDateAndTime(dateKey, 10, 0);
            int outTotalMin = (18 * 60 + 30) + (otH * 60 + otM);
            int outH = outTotalMin / 60;
            int outM = outTotalMin % 60;
            long outMs = OTCalculator.buildMillisForDateAndTime(dateKey, outH, outM);

            String status = OTCalculator.isPaidSaturday(dateKey)
                    ? AttendanceRecord.STATUS_HOLIDAY
                    : AttendanceRecord.STATUS_PRESENT;

            db.upsert(new AttendanceRecord(dateKey, inMs, outMs, status, "Imported from calendar"));
        }

        prefs.edit().putBoolean(KEY_DEC_2026_SEEDED, true).apply();
    }
}
