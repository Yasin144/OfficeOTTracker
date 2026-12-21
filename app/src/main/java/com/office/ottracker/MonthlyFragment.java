package com.office.ottracker;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;

import java.io.File;
import java.io.FileWriter;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MonthlyFragment extends Fragment {
    private AttendanceDbHelper db;
    private SettingsManager settings;
    private Calendar selectedMonthCal;

    private TextView tvMonthSelected, tvGrandTotal, tvPayoutBreakdown;
    private TextView tvDaysWorked, tvPaidHolidays, tvTotalHrs, tvOtHrs;
    private TextView tvHolidayBonus, tvOtPay, tvFormula;
    private LinearLayout containerAllMonths;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_monthly, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        db = new AttendanceDbHelper(requireContext());
        settings = new SettingsManager(requireContext());
        selectedMonthCal = Calendar.getInstance();

        tvMonthSelected = view.findViewById(R.id.tv_m_selected);
        tvGrandTotal = view.findViewById(R.id.tv_m_grand_total);
        tvPayoutBreakdown = view.findViewById(R.id.tv_m_payout_breakdown);
        tvDaysWorked = view.findViewById(R.id.tv_m_days_worked);
        tvPaidHolidays = view.findViewById(R.id.tv_m_paid_holidays);
        tvTotalHrs = view.findViewById(R.id.tv_m_total_hrs);
        tvOtHrs = view.findViewById(R.id.tv_m_ot_hrs);
        tvHolidayBonus = view.findViewById(R.id.tv_m_holiday_bonus);
        tvOtPay = view.findViewById(R.id.tv_m_ot_pay);
        tvFormula = view.findViewById(R.id.tv_m_formula);
        containerAllMonths = view.findViewById(R.id.container_all_months);

        ImageButton btnPrev = view.findViewById(R.id.btn_m_prev);
        ImageButton btnNext = view.findViewById(R.id.btn_m_next);
        MaterialButton btnExport = view.findViewById(R.id.btn_export_csv);

        btnPrev.setOnClickListener(v -> {
            selectedMonthCal.add(Calendar.MONTH, -1);
            refresh();
        });
        btnNext.setOnClickListener(v -> {
            selectedMonthCal.add(Calendar.MONTH, 1);
            refresh();
        });
        btnExport.setOnClickListener(v -> exportMonthCsv());

        refresh();
    }

    @Override
    public void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        if (!isAdded()) return;
        String mk = OTCalculator.formatMonthKey(selectedMonthCal);
        tvMonthSelected.setText(OTCalculator.formatMonthDisplay(mk));

        List<AttendanceRecord> records = db.getByMonth(mk);
        long now = System.currentTimeMillis();
        int workedDays = 0;
        int workedHolidays = 0;
        long totalMin = 0;
        long totalOtMin = 0;
        double totalOtPay = 0;
        double totalHolidayBonus = 0;

        for (AttendanceRecord r : records) {
            if (r.isCheckedIn()) {
                if (OTCalculator.isPaidSaturday(r.date)) {
                    workedHolidays++;
                } else {
                    workedDays++;
                }
                OTCalculator.DayResult dr = OTCalculator.calculateDay(r, settings, now);
                totalMin += dr.workedMinutes;
                totalOtMin += dr.otMinutes;
                totalOtPay += dr.otPay;
                totalHolidayBonus += dr.holidayBonusPay;
            }
        }

        int paidHolidays = settings.getPaidHolidays();
        double perDay = settings.getPerDaySalary();
        double grandTotal = settings.getMonthlySalary() + totalHolidayBonus + totalOtPay;

        tvGrandTotal.setText(OTCalculator.formatMoney(grandTotal));
        tvPayoutBreakdown.setText("Salary: " + OTCalculator.formatMoney(settings.getMonthlySalary())
                + "  +  Sat Bonus: " + OTCalculator.formatMoney(totalHolidayBonus)
                + "  +  OT: " + OTCalculator.formatMoney(totalOtPay));

        tvDaysWorked.setText(workedDays + " / " + settings.getWorkingDays());
        tvPaidHolidays.setText(workedHolidays + " / " + paidHolidays + " worked");
        tvTotalHrs.setText(OTCalculator.formatDuration(totalMin));
        tvOtHrs.setText(OTCalculator.formatDuration(totalOtMin));
        tvHolidayBonus.setText(OTCalculator.formatMoney(totalHolidayBonus));
        tvOtPay.setText(OTCalculator.formatMoney(totalOtPay));

        tvFormula.setText(String.format(Locale.US,
                "Rate: %s / %d paid days = %s / day\nShift: %s–%s (%.1f hrs)  •  OT Rate: %s / hr (×%.1f)",
                OTCalculator.formatMoney(settings.getMonthlySalary()),
                settings.getTotalPaidDays(),
                OTCalculator.formatMoney(perDay),
                settings.getShiftStartFormatted(),
                settings.getShiftEndFormatted(),
                settings.getShiftHours(),
                OTCalculator.formatMoney(settings.getHourlyOtRate()),
                settings.getOtMultiplier()));

        // All months list
        containerAllMonths.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        List<String> allMonths = db.getAllMonthKeysDesc();
        for (String mKey : allMonths) {
            List<AttendanceRecord> mList = db.getByMonth(mKey);
            int mDays = 0;
            long mTotalMin = 0;
            long mOtMin = 0;
            double mOtPay = 0;
            double mBonus = 0;
            for (AttendanceRecord r : mList) {
                if (r.isCheckedIn()) {
                    mDays++;
                    OTCalculator.DayResult dr = OTCalculator.calculateDay(r, settings, now);
                    mTotalMin += dr.workedMinutes;
                    mOtMin += dr.otMinutes;
                    mOtPay += dr.otPay;
                    mBonus += dr.holidayBonusPay;
                }
            }
            View row = inflater.inflate(R.layout.item_month_summary, containerAllMonths, false);
            ((TextView) row.findViewById(R.id.tv_ms_month)).setText(OTCalculator.formatMonthDisplay(mKey));
            ((TextView) row.findViewById(R.id.tv_ms_sub)).setText(
                    mDays + " days  •  " + OTCalculator.formatDuration(mTotalMin)
                            + " total  •  " + OTCalculator.formatDuration(mOtMin) + " OT");
            ((TextView) row.findViewById(R.id.tv_ms_ot_pay)).setText("+" + OTCalculator.formatMoney(mBonus + mOtPay));
            containerAllMonths.addView(row);
        }
    }

    private void exportMonthCsv() {
        try {
            String mk = OTCalculator.formatMonthKey(selectedMonthCal);
            List<AttendanceRecord> records = db.getByMonth(mk);
            long now = System.currentTimeMillis();

            File dir = new File(requireContext().getCacheDir(), "exports");
            if (!dir.exists()) dir.mkdirs();
            File csv = new File(dir, "Office_OT_" + mk + ".csv");

            try (FileWriter fw = new FileWriter(csv)) {
                fw.write("Date,Status,Check In,Check Out,Total Hours,Regular Hours,OT Hours,OT Rate (INR/hr),Holiday Work Bonus (INR),OT Pay (INR),Total Extra (INR)\n");
                long sumTotal = 0, sumOt = 0;
                double sumOtPay = 0, sumBonus = 0;
                for (int i = records.size() - 1; i >= 0; i--) {
                    AttendanceRecord r = records.get(i);
                    OTCalculator.DayResult dr = OTCalculator.calculateDay(r, settings, now);
                    sumTotal += dr.workedMinutes;
                    sumOt += dr.otMinutes;
                    sumOtPay += dr.otPay;
                    sumBonus += dr.holidayBonusPay;
                    fw.write(String.format(Locale.US, "%s,%s,%s,%s,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f,%.2f\n",
                            r.date,
                            dr.isPaidHoliday ? "PAID_HOLIDAY_WORKED" : r.status,
                            OTCalculator.formatTime(r.checkInMillis),
                            r.isCheckedOut() ? OTCalculator.formatTime(r.checkOutMillis) : "Active",
                            dr.workedMinutes / 60.0,
                            dr.regularMinutes / 60.0,
                            dr.otMinutes / 60.0,
                            settings.getHourlyOtRate(),
                            dr.holidayBonusPay,
                            dr.otPay,
                            dr.holidayBonusPay + dr.otPay));
                }
                fw.write(String.format(Locale.US, "\nTOTAL,,,,%.2f,,%.2f,,%.2f,%.2f,%.2f\n",
                        sumTotal / 60.0, sumOt / 60.0, sumBonus, sumOtPay, sumBonus + sumOtPay));
                fw.write(String.format(Locale.US, "Monthly Salary,%.2f,Paid Days,%d,Per Day,%.2f\n",
                        settings.getMonthlySalary(), settings.getTotalPaidDays(), settings.getPerDaySalary()));
            }

            Uri uri = FileProvider.getUriForFile(requireContext(),
                    requireContext().getPackageName() + ".fileprovider", csv);
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/csv");
            share.putExtra(Intent.EXTRA_STREAM, uri);
            share.putExtra(Intent.EXTRA_SUBJECT, "Office OT Report - " + OTCalculator.formatMonthDisplay(mk));
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, "Share OT Report CSV"));
        } catch (Exception e) {
            Toast.makeText(requireContext(), "Export failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }
}
