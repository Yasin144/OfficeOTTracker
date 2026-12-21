package com.office.ottracker;

public class AttendanceRecord {
    public static final String STATUS_PRESENT = "PRESENT";
    public static final String STATUS_HOLIDAY = "PAID_HOLIDAY";
    public static final String STATUS_LEAVE = "LEAVE";

    public String date; // yyyy-MM-dd
    public long checkInMillis; // 0 if not set
    public long checkOutMillis; // 0 if not set
    public String status;
    public String note;

    public AttendanceRecord(String date, long checkInMillis, long checkOutMillis, String status, String note) {
        this.date = date;
        this.checkInMillis = checkInMillis;
        this.checkOutMillis = checkOutMillis;
        this.status = status == null ? STATUS_PRESENT : status;
        this.note = note == null ? "" : note;
    }

    public boolean isCheckedIn() {
        return checkInMillis > 0;
    }

    public boolean isCheckedOut() {
        return checkOutMillis > 0 && checkOutMillis >= checkInMillis;
    }
}
