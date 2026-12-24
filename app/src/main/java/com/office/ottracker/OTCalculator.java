package com.office.ottracker;

import java.text.DecimalFormat;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class OTCalculator {
    private static final SimpleDateFormat DATE_FMT = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
    private static final SimpleDateFormat DISPLAY_DATE_FMT = new SimpleDateFormat("EEE, dd MMM yyyy", Locale.US);
    private static final SimpleDateFormat SHORT_DATE_FMT = new SimpleDateFormat("EEE, dd MMM", Locale.US);
    private static final SimpleDateFormat TIME_FMT = new SimpleDateFormat("hh:mm a", Locale.US);
    private static final SimpleDateFormat MONTH_DISPLAY_FMT = new SimpleDateFormat("MMMM yyyy", Locale.US);
    private static final SimpleDateFormat MONTH_KEY_FMT = new SimpleDateFormat("yyyy-MM", Locale.US);
    private static final DecimalFormat MONEY_FMT = new DecimalFormat("#,##0.00");

    public static class DayResult {
        public long workedMinutes;
        public long regularMinutes;
        public long otMinutes;
        public long otSeconds;
        public double otPay;
        public double liveOtPay; // Exact per-second OT earnings for live ticker
        public double holidayBonusPay; // Extra full day salary (₹833.33) when working on a 2nd/4th Saturday
        public double daySalary;
        public boolean isPaidHoliday;
        public String holidayReason;
    }

    public static String todayDateKey() {
        return DATE_FMT.format(new Date());
    }

    public static String currentMonthKey() {
        return MONTH_KEY_FMT.format(new Date());
    }

    public static String formatDateKey(Calendar cal) {
        return DATE_FMT.format(cal.getTime());
    }

    public static String formatMonthKey(Calendar cal) {
        return MONTH_KEY_FMT.format(cal.getTime());
    }

    public static String formatMonthDisplay(String monthKey) {
        try {
            Date d = MONTH_KEY_FMT.parse(monthKey);
            if (d != null) return MONTH_DISPLAY_FMT.format(d);
        } catch (ParseException ignored) {}
        return monthKey;
    }

    public static String formatDisplayDate(String dateKey) {
        try {
            Date d = DATE_FMT.parse(dateKey);
            if (d != null) return DISPLAY_DATE_FMT.format(d);
        } catch (ParseException ignored) {}
        return dateKey;
    }

    public static String formatShortDate(String dateKey) {
        try {
            Date d = DATE_FMT.parse(dateKey);
            if (d != null) return SHORT_DATE_FMT.format(d);
        } catch (ParseException ignored) {}
        return dateKey;
    }

    public static String formatTime(long millis) {
        if (millis <= 0) return "--:--";
        return TIME_FMT.format(new Date(millis));
    }

    public static String formatMinutesOfDay(int totalMinutes) {
        int h = (totalMinutes / 60) % 24;
        int m = totalMinutes % 60;
        String amPm = h >= 12 ? "PM" : "AM";
        int h12 = h % 12;
        if (h12 == 0) h12 = 12;
        return String.format(Locale.US, "%02d:%02d %s", h12, m, amPm);
    }

    public static String formatDuration(long minutes) {
        if (minutes <= 0) return "0h 00m";
        long h = minutes / 60;
        long m = minutes % 60;
        return String.format(Locale.US, "%dh %02dm", h, m);
    }

    public static String formatDurationTimer(long totalSeconds) {
        if (totalSeconds < 0) totalSeconds = 0;
        long h = totalSeconds / 3600;
        long m = (totalSeconds % 3600) / 60;
        long s = totalSeconds % 60;
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s);
    }

    public static String formatHoursDecimal(long minutes) {
        double hrs = minutes / 60.0;
        return String.format(Locale.US, "%.2f hrs", hrs);
    }

    public static String formatMoney(double amount) {
        return "₹" + MONEY_FMT.format(amount);
    }

    public static String formatMoneyLive(double amount) {
        return String.format(Locale.US, "₹%.4f", amount);
    }

    public static Calendar parseDate(String dateKey) {
        Calendar cal = Calendar.getInstance();
        try {
            Date d = DATE_FMT.parse(dateKey);
            if (d != null) cal.setTime(d);
        } catch (ParseException ignored) {}
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal;
    }

    /**
     * Checks if the given date is the 2nd or 4th Saturday of its month.
     * Returns "2nd Saturday" / "4th Saturday" / null.
     */
    public static String getPaidSaturdayLabel(String dateKey) {
        Calendar cal = parseDate(dateKey);
        if (cal.get(Calendar.DAY_OF_WEEK) != Calendar.SATURDAY) return null;
        int dayOfMonth = cal.get(Calendar.DAY_OF_MONTH);
        int nth = ((dayOfMonth - 1) / 7) + 1;
        if (nth == 2) return "2nd Saturday (Paid Holiday)";
        if (nth == 4) return "4th Saturday (Paid Holiday)";
        return null;
    }

    public static boolean isPaidSaturday(String dateKey) {
        return getPaidSaturdayLabel(dateKey) != null;
    }

    public static String getFixedHolidayLabel(String dateKey) {
        if (dateKey != null && dateKey.endsWith("-12-25")) {
            return "Christmas (Paid Holiday)";
        }
        return null;
    }

    public static String getHolidayLabel(String dateKey) {
        String fixed = getFixedHolidayLabel(dateKey);
        if (fixed != null) return fixed;
        return getPaidSaturdayLabel(dateKey);
    }

    public static boolean isAutoHoliday(String dateKey) {
        return getHolidayLabel(dateKey) != null;
    }

    public static DayResult calculateDay(AttendanceRecord record, SettingsManager settings, long nowMillis) {
        DayResult res = new DayResult();
        String dateKey = record != null ? record.date : todayDateKey();
        String autoHolLabel = getHolidayLabel(dateKey);
        res.isPaidHoliday = autoHolLabel != null || (record != null && AttendanceRecord.STATUS_HOLIDAY.equals(record.status));
        res.holidayReason = autoHolLabel != null ? autoHolLabel : (res.isPaidHoliday ? "Paid Holiday" : "");

        if (res.isPaidHoliday) {
            res.daySalary = settings.getPerDaySalary();
        }

        if (record == null || !record.isCheckedIn()) {
            return res;
        }

        if (AttendanceRecord.STATUS_LEAVE.equals(record.status)) {
            res.daySalary = 0.0;
            return res;
        }

        long endMillis = record.isCheckedOut() ? record.checkOutMillis : Math.max(nowMillis, record.checkInMillis);
        long workedMs = Math.max(0L, endMillis - record.checkInMillis);
        res.workedMinutes = workedMs / 60000L;

        if (res.isPaidHoliday) {
            // Came to office on a paid holiday (2nd/4th Saturday):
            // Earn extra full-day payment (₹833.33) + OT for hours beyond standard shift!
            res.holidayBonusPay = settings.getPerDaySalary();
            res.daySalary = settings.getPerDaySalary();
            int stdShiftMins = settings.getStandardShiftMinutes();
            if (res.workedMinutes > stdShiftMins) {
                res.regularMinutes = stdShiftMins;
                res.otMinutes = res.workedMinutes - stdShiftMins;
            } else {
                res.regularMinutes = res.workedMinutes;
                res.otMinutes = 0;
            }
        } else {
            res.daySalary = settings.getPerDaySalary();
            int stdShiftMins = settings.getStandardShiftMinutes();
            if (settings.getOtMode() == 1) {
                // OT only after configured shift end time (e.g., after 06:30 PM)
                Calendar endCal = Calendar.getInstance();
                endCal.setTimeInMillis(endMillis);
                int endMinOfDay = endCal.get(Calendar.HOUR_OF_DAY) * 60 + endCal.get(Calendar.MINUTE);
                int shiftEndMin = settings.getShiftEndMin();
                long afterShift = Math.max(0L, endMinOfDay - shiftEndMin);
                // Ensure we don't exceed actual worked time
                res.otMinutes = Math.min(res.workedMinutes, afterShift);
                res.regularMinutes = Math.max(0L, res.workedMinutes - res.otMinutes);
            } else {
                // Default: Total worked hours beyond standard shift hours (8.5 hrs for 10:00–6:30)
                if (res.workedMinutes > stdShiftMins) {
                    res.regularMinutes = stdShiftMins;
                    res.otMinutes = res.workedMinutes - stdShiftMins;
                } else {
                    res.regularMinutes = res.workedMinutes;
                    res.otMinutes = 0;
                }
            }
        }

        res.otPay = (res.otMinutes / 60.0) * settings.getHourlyOtRate();

        // Exact per-second OT calculation for smooth live ticking money counter
        long workedSeconds = workedMs / 1000L;
        long stdShiftSecs = settings.getStandardShiftMinutes() * 60L;
        if (res.isPaidHoliday) {
            res.otSeconds = Math.max(0L, workedSeconds - stdShiftSecs);
        } else if (settings.getOtMode() == 1) {
            Calendar endCal = Calendar.getInstance();
            endCal.setTimeInMillis(endMillis);
            long endSecOfDay = endCal.get(Calendar.HOUR_OF_DAY) * 3600L
                    + endCal.get(Calendar.MINUTE) * 60L
                    + endCal.get(Calendar.SECOND);
            long shiftEndSec = settings.getShiftEndMin() * 60L;
            long afterShiftSec = Math.max(0L, endSecOfDay - shiftEndSec);
            res.otSeconds = Math.min(workedSeconds, afterShiftSec);
        } else {
            res.otSeconds = Math.max(0L, workedSeconds - stdShiftSecs);
        }
        res.liveOtPay = (res.otSeconds / 3600.0) * settings.getHourlyOtRate();
        return res;
    }

    public static long buildMillisForDateAndTime(String dateKey, int hourOfDay, int minute) {
        Calendar cal = parseDate(dateKey);
        cal.set(Calendar.HOUR_OF_DAY, hourOfDay);
        cal.set(Calendar.MINUTE, minute);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    public static String[] getAutoHolidaysInMonth(String monthKey) {
        java.util.List<String> list = new java.util.ArrayList<>();
        for (String s : getPaidSaturdaysInMonth(monthKey)) {
            list.add(s);
        }
        if (monthKey != null && monthKey.endsWith("-12")) {
            String xmas = monthKey + "-25";
            if (!list.contains(xmas)) list.add(xmas);
        }
        return list.toArray(new String[0]);
    }

    public static String[] getPaidSaturdaysInMonth(String monthKey) {
        Calendar cal = Calendar.getInstance();
        try {
            Date d = MONTH_KEY_FMT.parse(monthKey);
            if (d != null) cal.setTime(d);
        } catch (ParseException ignored) {}
        cal.set(Calendar.DAY_OF_MONTH, 1);
        int maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        int satCount = 0;
        java.util.List<String> list = new java.util.ArrayList<>();
        for (int day = 1; day <= maxDay; day++) {
            cal.set(Calendar.DAY_OF_MONTH, day);
            if (cal.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY) {
                satCount++;
                if (satCount == 2 || satCount == 4) {
                    list.add(DATE_FMT.format(cal.getTime()));
                }
            }
        }
        return list.toArray(new String[0]);
    }
}
