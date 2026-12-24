package com.office.ottracker;

import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.button.MaterialButton;

import java.util.Calendar;

public class DayEditDialog {

    public interface OnSavedListener {
        void onSaved();
    }

    public static void show(Context context, AttendanceDbHelper db, SettingsManager settings,
                            String initialDateKey, AttendanceRecord existing, OnSavedListener listener) {
        final String[] selectedDate = {existing != null ? existing.date : initialDateKey};
        final int[] inHour = {settings.getShiftStartMin() / 60};
        final int[] inMin = {settings.getShiftStartMin() % 60};
        final int[] outHour = {settings.getShiftEndMin() / 60};
        final int[] outMin = {settings.getShiftEndMin() % 60};
        final boolean[] hasOut = {false};

        if (existing != null && existing.isCheckedIn()) {
            Calendar ci = Calendar.getInstance();
            ci.setTimeInMillis(existing.checkInMillis);
            inHour[0] = ci.get(Calendar.HOUR_OF_DAY);
            inMin[0] = ci.get(Calendar.MINUTE);
        }
        if (existing != null && existing.isCheckedOut()) {
            Calendar co = Calendar.getInstance();
            co.setTimeInMillis(existing.checkOutMillis);
            outHour[0] = co.get(Calendar.HOUR_OF_DAY);
            outMin[0] = co.get(Calendar.MINUTE);
            hasOut[0] = true;
        } else if (existing == null) {
            hasOut[0] = true;
        }

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(52, 32, 52, 16);
        root.setBackgroundColor(context.getColor(R.color.surface_card));

        TextView tvTitle = new TextView(context);
        tvTitle.setText(existing == null ? "Add Attendance Day" : "Edit Attendance Day");
        tvTitle.setTextColor(context.getColor(R.color.text_primary));
        tvTitle.setTextSize(18f);
        tvTitle.setPadding(0, 0, 0, 16);
        root.addView(tvTitle);

        MaterialButton btnDate = makeButton(context, "Date: " + OTCalculator.formatDisplayDate(selectedDate[0]));
        root.addView(btnDate);

        MaterialButton btnIn = makeButton(context, "Check In: " + OTCalculator.formatMinutesOfDay(inHour[0] * 60 + inMin[0]));
        root.addView(btnIn);

        MaterialButton btnOut = makeButton(context,
                hasOut[0] ? "Check Out: " + OTCalculator.formatMinutesOfDay(outHour[0] * 60 + outMin[0]) : "Check Out: Not set (tap to set)");
        root.addView(btnOut);

        final android.widget.CheckBox cbHoliday = new android.widget.CheckBox(context);
        boolean isInitiallyHoliday = OTCalculator.isAutoHoliday(selectedDate[0])
                || (existing != null && AttendanceRecord.STATUS_HOLIDAY.equals(existing.status));
        cbHoliday.setText("Paid Holiday (+₹" + Math.round(settings.getPerDaySalary()) + " Extra Day + OT)");
        cbHoliday.setTextColor(context.getColor(R.color.accent_amber));
        cbHoliday.setChecked(isInitiallyHoliday);
        cbHoliday.setPadding(0, 8, 0, 12);
        root.addView(cbHoliday);

        final TextView tvPreview = new TextView(context);
        tvPreview.setTextColor(context.getColor(R.color.text_secondary));
        tvPreview.setTextSize(12.5f);
        tvPreview.setPadding(4, 0, 4, 8);
        root.addView(tvPreview);

        final Runnable updatePreview = () -> {
            if (!hasOut[0]) {
                tvPreview.setText("Set Check Out time to preview OT & extra pay.");
                return;
            }
            long inMs = OTCalculator.buildMillisForDateAndTime(selectedDate[0], inHour[0], inMin[0]);
            long outMs = OTCalculator.buildMillisForDateAndTime(selectedDate[0], outHour[0], outMin[0]);
            if (outMs < inMs) outMs += 24L * 60L * 60L * 1000L;
            String st = cbHoliday.isChecked() ? AttendanceRecord.STATUS_HOLIDAY : AttendanceRecord.STATUS_PRESENT;
            AttendanceRecord tmp = new AttendanceRecord(selectedDate[0], inMs, outMs, st, "");
            OTCalculator.DayResult dr = OTCalculator.calculateDay(tmp, settings, outMs);
            if (cbHoliday.isChecked()) {
                tvPreview.setText("Worked: " + OTCalculator.formatDuration(dr.workedMinutes)
                        + "  •  OT: " + OTCalculator.formatDuration(dr.otMinutes)
                        + "\nExtra Day: " + OTCalculator.formatMoney(dr.holidayBonusPay)
                        + "  +  OT Pay: " + OTCalculator.formatMoney(dr.otPay));
            } else {
                tvPreview.setText("Worked: " + OTCalculator.formatDuration(dr.workedMinutes)
                        + "  •  OT: " + OTCalculator.formatDuration(dr.otMinutes)
                        + "  •  OT Pay: " + OTCalculator.formatMoney(dr.otPay));
            }
        };
        updatePreview.run();

        cbHoliday.setOnCheckedChangeListener((b, checked) -> updatePreview.run());

        btnDate.setOnClickListener(v -> {
            Calendar c = OTCalculator.parseDate(selectedDate[0]);
            new DatePickerDialog(context, (view, y, m, d) -> {
                Calendar nc = Calendar.getInstance();
                nc.set(y, m, d);
                selectedDate[0] = OTCalculator.formatDateKey(nc);
                btnDate.setText("Date: " + OTCalculator.formatDisplayDate(selectedDate[0]));
                cbHoliday.setChecked(OTCalculator.isAutoHoliday(selectedDate[0]));
                updatePreview.run();
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });

        btnIn.setOnClickListener(v -> new TimePickerDialog(context, (view, h, m) -> {
            inHour[0] = h;
            inMin[0] = m;
            btnIn.setText("Check In: " + OTCalculator.formatMinutesOfDay(h * 60 + m));
            updatePreview.run();
        }, inHour[0], inMin[0], false).show());

        btnOut.setOnClickListener(v -> new TimePickerDialog(context, (view, h, m) -> {
            outHour[0] = h;
            outMin[0] = m;
            hasOut[0] = true;
            btnOut.setText("Check Out: " + OTCalculator.formatMinutesOfDay(h * 60 + m));
            updatePreview.run();
        }, outHour[0], outMin[0], false).show());

        AlertDialog.Builder builder = new AlertDialog.Builder(context)
                .setView(root)
                .setPositiveButton("Save", (dialog, which) -> {
                    long inMs = OTCalculator.buildMillisForDateAndTime(selectedDate[0], inHour[0], inMin[0]);
                    long outMs = hasOut[0] ? OTCalculator.buildMillisForDateAndTime(selectedDate[0], outHour[0], outMin[0]) : 0L;
                    if (outMs > 0 && outMs < inMs) {
                        // Overnight shift support: add 1 day
                        outMs += 24L * 60L * 60L * 1000L;
                    }
                    String status = (cbHoliday.isChecked() || OTCalculator.isAutoHoliday(selectedDate[0]))
                            ? AttendanceRecord.STATUS_HOLIDAY
                            : AttendanceRecord.STATUS_PRESENT;
                    AttendanceRecord r = new AttendanceRecord(selectedDate[0], inMs, outMs, status, "");
                    db.upsert(r);
                    Toast.makeText(context, "Saved " + OTCalculator.formatShortDate(selectedDate[0]), Toast.LENGTH_SHORT).show();
                    if (listener != null) listener.onSaved();
                })
                .setNegativeButton("Cancel", null);

        if (existing != null) {
            builder.setNeutralButton("Delete", (dialog, which) -> {
                db.delete(existing.date);
                Toast.makeText(context, "Deleted " + OTCalculator.formatShortDate(existing.date), Toast.LENGTH_SHORT).show();
                if (listener != null) listener.onSaved();
            });
        }

        builder.show();
    }

    private static MaterialButton makeButton(Context context, String text) {
        MaterialButton btn = new MaterialButton(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = 16;
        btn.setLayoutParams(lp);
        btn.setText(text);
        btn.setTextColor(context.getColor(R.color.text_primary));
        btn.setBackgroundColor(context.getColor(R.color.surface_card_elevated));
        return btn;
    }
}
