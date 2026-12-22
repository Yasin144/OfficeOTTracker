package com.office.ottracker;

import android.content.Context;
import android.content.SharedPreferences;

public class SettingsManager {
    private static final String PREFS_NAME = "office_ot_prefs";

    private static final String KEY_SALARY = "monthly_salary";
    private static final String KEY_WORKING_DAYS = "working_days";
    private static final String KEY_PAID_HOLIDAYS = "paid_holidays";
    private static final String KEY_SHIFT_START_MIN = "shift_start_min";
    private static final String KEY_SHIFT_END_MIN = "shift_end_min";
    private static final String KEY_SHIFT_HOURS = "shift_hours";
    private static final String KEY_OT_MULTIPLIER = "ot_multiplier";
    private static final String KEY_FIXED_OT_RATE = "fixed_ot_rate";
    private static final String KEY_OT_MODE = "ot_mode"; // 0 = total > shiftHours, 1 = after shift end
    private static final String KEY_REQUIRE_BIOMETRIC = "require_biometric";
    private static final String KEY_OTA_URL = "ota_update_url";
    private static final String KEY_OTA_AUTO_CHECK = "ota_auto_check";
    public static final String DEFAULT_OTA_URL = "https://raw.githubusercontent.com/Yasin144/OfficeOTTracker/main/version.json";

    private final SharedPreferences prefs;

    public SettingsManager(Context context) {
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public double getMonthlySalary() {
        return Double.longBitsToDouble(prefs.getLong(KEY_SALARY, Double.doubleToRawLongBits(25000.0)));
    }

    public void setMonthlySalary(double salary) {
        prefs.edit().putLong(KEY_SALARY, Double.doubleToRawLongBits(Math.max(0.0, salary))).apply();
    }

    public int getWorkingDays() {
        return prefs.getInt(KEY_WORKING_DAYS, 28);
    }

    public void setWorkingDays(int days) {
        prefs.edit().putInt(KEY_WORKING_DAYS, Math.max(1, Math.min(31, days))).apply();
    }

    public int getPaidHolidays() {
        return prefs.getInt(KEY_PAID_HOLIDAYS, 2);
    }

    public void setPaidHolidays(int days) {
        prefs.edit().putInt(KEY_PAID_HOLIDAYS, Math.max(0, Math.min(15, days))).apply();
    }

    public int getTotalPaidDays() {
        return getWorkingDays() + getPaidHolidays();
    }

    public int getShiftStartMin() {
        return prefs.getInt(KEY_SHIFT_START_MIN, 10 * 60); // 10:00 AM
    }

    public void setShiftStartMin(int min) {
        prefs.edit().putInt(KEY_SHIFT_START_MIN, min).apply();
    }

    public int getShiftEndMin() {
        return prefs.getInt(KEY_SHIFT_END_MIN, 18 * 60 + 30); // 06:30 PM
    }

    public void setShiftEndMin(int min) {
        prefs.edit().putInt(KEY_SHIFT_END_MIN, min).apply();
    }

    public double getShiftHours() {
        return Double.longBitsToDouble(prefs.getLong(KEY_SHIFT_HOURS, Double.doubleToRawLongBits(8.5)));
    }

    public void setShiftHours(double hours) {
        prefs.edit().putLong(KEY_SHIFT_HOURS, Double.doubleToRawLongBits(Math.max(1.0, Math.min(16.0, hours)))).apply();
    }

    public int getStandardShiftMinutes() {
        return (int) Math.round(getShiftHours() * 60.0);
    }

    public double getOtMultiplier() {
        return Double.longBitsToDouble(prefs.getLong(KEY_OT_MULTIPLIER, Double.doubleToRawLongBits(1.0)));
    }

    public void setOtMultiplier(double mult) {
        prefs.edit().putLong(KEY_OT_MULTIPLIER, Double.doubleToRawLongBits(Math.max(0.5, Math.min(4.0, mult)))).apply();
    }

    public double getFixedOtRate() {
        return Double.longBitsToDouble(prefs.getLong(KEY_FIXED_OT_RATE, Double.doubleToRawLongBits(104.125)));
    }

    public void setFixedOtRate(double rate) {
        prefs.edit().putLong(KEY_FIXED_OT_RATE, Double.doubleToRawLongBits(Math.max(0.0, rate))).apply();
    }

    public int getOtMode() {
        return prefs.getInt(KEY_OT_MODE, 0);
    }

    public void setOtMode(int mode) {
        prefs.edit().putInt(KEY_OT_MODE, mode).apply();
    }

    public boolean isRequireBiometric() {
        return prefs.getBoolean(KEY_REQUIRE_BIOMETRIC, true);
    }

    public void setRequireBiometric(boolean required) {
        prefs.edit().putBoolean(KEY_REQUIRE_BIOMETRIC, required).apply();
    }

    public String getOtaUrl() {
        String saved = prefs.getString(KEY_OTA_URL, "");
        return (saved == null || saved.trim().isEmpty()) ? DEFAULT_OTA_URL : saved.trim();
    }

    public void setOtaUrl(String url) {
        prefs.edit().putString(KEY_OTA_URL, url == null ? "" : url.trim()).apply();
    }

    public boolean isOtaAutoCheck() {
        return prefs.getBoolean(KEY_OTA_AUTO_CHECK, true);
    }

    public void setOtaAutoCheck(boolean enabled) {
        prefs.edit().putBoolean(KEY_OTA_AUTO_CHECK, enabled).apply();
    }

    /**
     * Per day salary = Monthly Salary / (Working Days + Paid Holidays)
     * Default: 25,000 / (28 + 2) = 833.33 / day
     */
    public double getPerDaySalary() {
        int totalDays = getTotalPaidDays();
        if (totalDays <= 0) return 0.0;
        return getMonthlySalary() / totalDays;
    }

    /**
     * Base hourly rate = Per day salary / Standard shift hours
     * Default: 833.33 / 8.5 = 98.04 / hr
     */
    public double getBaseHourlyRate() {
        double hrs = getShiftHours();
        if (hrs <= 0) return 0.0;
        return getPerDaySalary() / hrs;
    }

    /**
     * OT hourly rate: uses fixed OT rate (default ₹104.125/hr) when > 0,
     * otherwise falls back to Base hourly rate * OT multiplier.
     */
    public double getHourlyOtRate() {
        double fixed = getFixedOtRate();
        if (fixed > 0.0) return fixed;
        return getBaseHourlyRate() * getOtMultiplier();
    }

    public String getShiftStartFormatted() {
        return OTCalculator.formatMinutesOfDay(getShiftStartMin());
    }

    public String getShiftEndFormatted() {
        return OTCalculator.formatMinutesOfDay(getShiftEndMin());
    }
}
