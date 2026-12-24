package com.office.ottracker;

import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class TodayFragment extends Fragment {
    private AttendanceDbHelper db;
    private SettingsManager settings;

    private TextView tvTodayDate, tvDayBadge, tvLiveClock, tvShiftInfo;
    private TextView tvStatusLabel, tvLiveTimer, tvLiveOtBadge;
    private MaterialButton btnBiometricPunch;
    private TextView tvEditToday;
    private TextView tvInTime, tvOutTime, tvTotalHrs, tvRegHrs, tvOtHrs, tvOtPay;
    private TextView tvRateSummary, tvMonthOtHrs, tvMonthOtPay;

    private final SimpleDateFormat clockFmt = new SimpleDateFormat("hh:mm:ss a", Locale.US);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isAdded()) return;
            updateClockAndLiveTimer();
            handler.postDelayed(this, 1000);
        }
    };

    private AttendanceRecord todayRecord;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_today, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        db = new AttendanceDbHelper(requireContext());
        settings = new SettingsManager(requireContext());

        tvTodayDate = view.findViewById(R.id.tv_today_date);
        tvDayBadge = view.findViewById(R.id.tv_day_badge);
        tvLiveClock = view.findViewById(R.id.tv_live_clock);
        tvShiftInfo = view.findViewById(R.id.tv_shift_info);
        tvStatusLabel = view.findViewById(R.id.tv_status_label);
        tvLiveTimer = view.findViewById(R.id.tv_live_timer);
        tvLiveOtBadge = view.findViewById(R.id.tv_live_ot_badge);
        btnBiometricPunch = view.findViewById(R.id.btn_biometric_punch);
        tvEditToday = view.findViewById(R.id.tv_edit_today);
        tvInTime = view.findViewById(R.id.tv_in_time);
        tvOutTime = view.findViewById(R.id.tv_out_time);
        tvTotalHrs = view.findViewById(R.id.tv_total_hrs);
        tvRegHrs = view.findViewById(R.id.tv_reg_hrs);
        tvOtHrs = view.findViewById(R.id.tv_ot_hrs);
        tvOtPay = view.findViewById(R.id.tv_ot_pay);
        tvRateSummary = view.findViewById(R.id.tv_rate_summary);
        tvMonthOtHrs = view.findViewById(R.id.tv_month_ot_hrs);
        tvMonthOtPay = view.findViewById(R.id.tv_month_ot_pay);

        btnBiometricPunch.setOnClickListener(v -> onPunchClicked());
        tvEditToday.setOnClickListener(v -> DayEditDialog.show(
                requireContext(), db, settings, OTCalculator.todayDateKey(), todayRecord, this::refreshUI));

        refreshUI();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshUI();
        handler.post(tickRunnable);
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacks(tickRunnable);
    }

    private void onPunchClicked() {
        final boolean isCheckIn = (todayRecord == null || !todayRecord.isCheckedIn() || todayRecord.isCheckedOut());
        String title = isCheckIn ? "Biometric Check-In" : "Biometric Check-Out";
        String subtitle = isCheckIn
                ? "Verify fingerprint to start office timer"
                : "Verify fingerprint to stop timer & calculate OT";

        if (!settings.isRequireBiometric()) {
            performPunch(isCheckIn);
            return;
        }

        BiometricHelper.authenticate(requireActivity(), title, subtitle, new BiometricHelper.AuthCallback() {
            @Override
            public void onSuccess() {
                performPunch(isCheckIn);
            }

            @Override
            public void onError(String message) {
                if ("NO_BIOMETRIC".equals(message)) {
                    new AlertDialog.Builder(requireContext())
                            .setTitle("Biometric Not Configured")
                            .setMessage("No fingerprint or screen lock is set on this phone. Continue with punch anyway?")
                            .setPositiveButton("Punch Now", (d, w) -> performPunch(isCheckIn))
                            .setNegativeButton("Cancel", null)
                            .show();
                } else {
                    Toast.makeText(requireContext(), "Auth failed: " + message, Toast.LENGTH_SHORT).show();
                }
            }
        });
    }

    private void performPunch(boolean isCheckIn) {
        long now = System.currentTimeMillis();
        String todayKey = OTCalculator.todayDateKey();
        String status = OTCalculator.isAutoHoliday(todayKey)
                ? AttendanceRecord.STATUS_HOLIDAY
                : AttendanceRecord.STATUS_PRESENT;

        if (isCheckIn) {
            if (todayRecord != null && todayRecord.isCheckedOut()) {
                // Re-checking in today: clear check-out so timer continues from original check-in
                todayRecord.checkOutMillis = 0L;
                db.upsert(todayRecord);
                Toast.makeText(requireContext(), "Resumed shift timer!", Toast.LENGTH_SHORT).show();
            } else {
                todayRecord = new AttendanceRecord(todayKey, now, 0L, status, "");
                db.upsert(todayRecord);
                Toast.makeText(requireContext(), "Checked in at " + OTCalculator.formatTime(now), Toast.LENGTH_SHORT).show();
            }
        } else {
            todayRecord.checkOutMillis = now;
            db.upsert(todayRecord);
            OTCalculator.DayResult dr = OTCalculator.calculateDay(todayRecord, settings, now);
            Toast.makeText(requireContext(),
                    "Checked out! Total " + OTCalculator.formatDuration(dr.workedMinutes)
                            + " • OT " + OTCalculator.formatMoney(dr.otPay),
                    Toast.LENGTH_LONG).show();
        }
        refreshUI();
    }

    private void refreshUI() {
        if (!isAdded()) return;
        String todayKey = OTCalculator.todayDateKey();
        tvTodayDate.setText(OTCalculator.formatDisplayDate(todayKey));

        String holLabel = OTCalculator.getHolidayLabel(todayKey);
        if (holLabel != null || (todayRecord != null && AttendanceRecord.STATUS_HOLIDAY.equals(todayRecord.status))) {
            tvDayBadge.setText("Paid Holiday");
            tvDayBadge.setBackgroundResource(R.drawable.bg_pill_amber);
            tvDayBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_amber));
        } else {
            tvDayBadge.setText("Working Day");
            tvDayBadge.setBackgroundResource(R.drawable.bg_pill_blue);
            tvDayBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_blue));
        }

        tvShiftInfo.setText(String.format(Locale.US, "Shift: %s – %s (%.1f hrs)",
                settings.getShiftStartFormatted(), settings.getShiftEndFormatted(), settings.getShiftHours()));

        tvRateSummary.setText(String.format(Locale.US,
                "Salary: %s / %d days (%d work + %d Sat)\nPer Day Salary: %s / day\nOT Hourly Rate: ₹%.3f / hr",
                OTCalculator.formatMoney(settings.getMonthlySalary()),
                settings.getTotalPaidDays(),
                settings.getWorkingDays(),
                settings.getPaidHolidays(),
                OTCalculator.formatMoney(settings.getPerDaySalary()),
                settings.getHourlyOtRate()));

        todayRecord = db.getByDate(todayKey);

        if (todayRecord == null || !todayRecord.isCheckedIn()) {
            tvStatusLabel.setText("NOT CHECKED IN");
            tvStatusLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_muted));
            btnBiometricPunch.setText("FINGERPRINT CHECK IN");
            btnBiometricPunch.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.accent_green_dark));
        } else if (!todayRecord.isCheckedOut()) {
            tvStatusLabel.setText("ON DUTY • TIMER RUNNING");
            tvStatusLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_green));
            btnBiometricPunch.setText("FINGERPRINT CHECK OUT");
            btnBiometricPunch.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.accent_red_dark));
        } else {
            tvStatusLabel.setText("SHIFT COMPLETED");
            tvStatusLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_blue));
            btnBiometricPunch.setText("RESUME SHIFT (BIOMETRIC)");
            btnBiometricPunch.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.accent_indigo));
        }

        updateClockAndLiveTimer();
        updateMonthQuickCard();
    }

    private void updateClockAndLiveTimer() {
        long now = System.currentTimeMillis();
        tvLiveClock.setText(clockFmt.format(new Date(now)));

        if (todayRecord == null || !todayRecord.isCheckedIn()) {
            tvLiveTimer.setText("00:00:00");
            tvLiveOtBadge.setText("OT: 0h 00m  •  ₹0.00");
            tvInTime.setText("--:--");
            tvOutTime.setText("--:--");
            tvTotalHrs.setText("0h 00m");
            tvRegHrs.setText("0h 00m");
            tvOtHrs.setText("0h 00m");
            tvOtPay.setText("₹0.00");
            return;
        }

        long endMs = todayRecord.isCheckedOut() ? todayRecord.checkOutMillis : now;
        long totalSec = Math.max(0L, (endMs - todayRecord.checkInMillis) / 1000L);
        tvLiveTimer.setText(OTCalculator.formatDurationTimer(totalSec));

        OTCalculator.DayResult dr = OTCalculator.calculateDay(todayRecord, settings, now);
        boolean isLive = !todayRecord.isCheckedOut();
        boolean isOtRunning = isLive && dr.otSeconds > 0;

        if (isOtRunning) {
            tvStatusLabel.setText("OT ACTIVE • LIVE EARNING");
            tvStatusLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_amber));
            tvLiveOtBadge.setBackgroundResource(R.drawable.bg_pill_green);
            tvLiveOtBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_green));
            String otTimer = OTCalculator.formatDurationTimer(dr.otSeconds);
            if (dr.isPaidHoliday) {
                tvLiveOtBadge.setBackgroundResource(R.drawable.bg_pill_amber);
                tvLiveOtBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_amber));
                tvLiveOtBadge.setText("HOL +DAY + OT " + otTimer + "  •  +" + OTCalculator.formatMoneyLive(dr.liveOtPay));
            } else {
                tvLiveOtBadge.setText("LIVE OT " + otTimer + "  •  +" + OTCalculator.formatMoneyLive(dr.liveOtPay));
            }
        } else {
            if (isLive) {
                tvStatusLabel.setText("ON DUTY • TIMER RUNNING");
                tvStatusLabel.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_green));
            }
            tvLiveOtBadge.setBackgroundResource(R.drawable.bg_pill_amber);
            tvLiveOtBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.accent_amber));
            if (dr.isPaidHoliday) {
                tvLiveOtBadge.setText("Sat Bonus: " + OTCalculator.formatMoney(dr.holidayBonusPay)
                        + "  +  OT: " + OTCalculator.formatMoney(dr.otPay));
            } else {
                tvLiveOtBadge.setText("OT: " + OTCalculator.formatDuration(dr.otMinutes)
                        + "  •  " + OTCalculator.formatMoney(dr.otPay));
            }
        }

        tvInTime.setText(OTCalculator.formatTime(todayRecord.checkInMillis));
        tvOutTime.setText(todayRecord.isCheckedOut() ? OTCalculator.formatTime(todayRecord.checkOutMillis) : "Active");
        tvTotalHrs.setText(OTCalculator.formatDuration(dr.workedMinutes));
        tvRegHrs.setText(OTCalculator.formatDuration(dr.regularMinutes));
        tvOtHrs.setText(isOtRunning ? OTCalculator.formatDurationTimer(dr.otSeconds) : OTCalculator.formatDuration(dr.otMinutes));
        tvOtPay.setText(isOtRunning
                ? OTCalculator.formatMoneyLive(dr.holidayBonusPay + dr.liveOtPay)
                : OTCalculator.formatMoney(dr.holidayBonusPay + dr.otPay));
    }

    private void updateMonthQuickCard() {
        String mk = OTCalculator.currentMonthKey();
        List<AttendanceRecord> records = db.getByMonth(mk);
        long totalOtMin = 0;
        double totalExtra = 0;
        long now = System.currentTimeMillis();
        for (AttendanceRecord r : records) {
            OTCalculator.DayResult dr = OTCalculator.calculateDay(r, settings, now);
            totalOtMin += dr.otMinutes;
            totalExtra += dr.otPay + dr.holidayBonusPay;
        }
        tvMonthOtHrs.setText(OTCalculator.formatDuration(totalOtMin));
        tvMonthOtPay.setText(OTCalculator.formatMoney(totalExtra));
    }
}
