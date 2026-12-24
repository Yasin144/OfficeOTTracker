package com.office.ottracker;

import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class HistoryFragment extends Fragment {
    private AttendanceDbHelper db;
    private SettingsManager settings;
    private HistoryAdapter adapter;
    private Calendar selectedMonthCal;

    private TextView tvSelectedMonth, tvEmpty, tvCalMonthTotal;
    private LinearLayout cardCalendarGrid, containerCalendarRows;
    private MaterialButton btnToggleGrid;
    private boolean gridVisible = true;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_history, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        db = new AttendanceDbHelper(requireContext());
        settings = new SettingsManager(requireContext());
        selectedMonthCal = Calendar.getInstance();

        tvSelectedMonth = view.findViewById(R.id.tv_selected_month);
        tvEmpty = view.findViewById(R.id.tv_empty_history);
        tvCalMonthTotal = view.findViewById(R.id.tv_cal_month_total);
        cardCalendarGrid = view.findViewById(R.id.card_calendar_grid);
        containerCalendarRows = view.findViewById(R.id.container_calendar_rows);
        btnToggleGrid = view.findViewById(R.id.btn_toggle_grid);
        RecyclerView rvHistory = view.findViewById(R.id.rv_history);
        ImageButton btnPrev = view.findViewById(R.id.btn_prev_month);
        ImageButton btnNext = view.findViewById(R.id.btn_next_month);
        FloatingActionButton fabAdd = view.findViewById(R.id.fab_add_day);

        rvHistory.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new HistoryAdapter(settings, record -> {
            AttendanceRecord existing = record.isCheckedIn() ? record : null;
            DayEditDialog.show(requireContext(), db, settings, record.date, existing, this::loadMonth);
        });
        rvHistory.setAdapter(adapter);

        btnToggleGrid.setOnClickListener(v -> {
            gridVisible = !gridVisible;
            cardCalendarGrid.setVisibility(gridVisible ? View.VISIBLE : View.GONE);
            btnToggleGrid.setText(gridVisible ? "Hide Grid" : "Show Grid");
        });

        btnPrev.setOnClickListener(v -> {
            selectedMonthCal.add(Calendar.MONTH, -1);
            loadMonth();
        });
        btnNext.setOnClickListener(v -> {
            selectedMonthCal.add(Calendar.MONTH, 1);
            loadMonth();
        });
        fabAdd.setOnClickListener(v -> DayEditDialog.show(
                requireContext(), db, settings, OTCalculator.todayDateKey(), null, this::loadMonth));

        loadMonth();
    }

    @Override
    public void onResume() {
        super.onResume();
        loadMonth();
    }

    private void loadMonth() {
        if (!isAdded()) return;
        String mk = OTCalculator.formatMonthKey(selectedMonthCal);
        tvSelectedMonth.setText(OTCalculator.formatMonthDisplay(mk));

        List<AttendanceRecord> dbList = db.getByMonth(mk);
        Map<String, AttendanceRecord> map = new HashMap<>();
        for (AttendanceRecord r : dbList) {
            map.put(r.date, r);
        }

        buildCalendarGrid(mk, map);

        // Auto-include 2nd/4th Saturdays & Dec 25 Christmas in day-wise list even if not worked yet
        String[] autoHolidays = OTCalculator.getAutoHolidaysInMonth(mk);
        for (String hDate : autoHolidays) {
            if (!map.containsKey(hDate)) {
                map.put(hDate, new AttendanceRecord(hDate, 0L, 0L, AttendanceRecord.STATUS_HOLIDAY, ""));
            }
        }

        List<AttendanceRecord> merged = new ArrayList<>(map.values());
        Collections.sort(merged, (a, b) -> b.date.compareTo(a.date));

        adapter.setItems(merged);
        tvEmpty.setVisibility(merged.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void buildCalendarGrid(String monthKey, Map<String, AttendanceRecord> recordMap) {
        containerCalendarRows.removeAllViews();

        Calendar cal = Calendar.getInstance();
        String[] parts = monthKey.split("-");
        int year = Integer.parseInt(parts[0]);
        int month = Integer.parseInt(parts[1]) - 1;
        cal.set(year, month, 1, 0, 0, 0);
        cal.set(Calendar.MILLISECOND, 0);

        int firstDayOfWeek = cal.get(Calendar.DAY_OF_WEEK); // 1=Sun .. 7=Sat
        int maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH);
        int startOffset = firstDayOfWeek - 1;
        String todayKey = OTCalculator.todayDateKey();
        long now = System.currentTimeMillis();

        long sumOtMin = 0;
        double sumOtPay = 0;
        double sumBonus = 0;

        int day = 1;
        int cellPad = dp(2);
        int cellHeight = dp(50);

        while (day <= maxDay) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(4);
            row.setLayoutParams(rlp);

            for (int col = 0; col < 7; col++) {
                LinearLayout cell = new LinearLayout(requireContext());
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, cellHeight, 1f);
                clp.setMargins(cellPad, 0, cellPad, 0);
                cell.setLayoutParams(clp);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER);
                cell.setPadding(dp(2), dp(2), dp(2), dp(2));

                boolean isBlank = (containerCalendarRows.getChildCount() == 0 && col < startOffset)
                        || (day > maxDay);

                if (isBlank) {
                    cell.setBackgroundColor(Color.TRANSPARENT);
                } else {
                    final int dNum = day;
                    final String dateKey = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dNum);
                    final AttendanceRecord rec = recordMap.get(dateKey);
                    boolean isSun = (col == 0);
                    boolean isPaidSat = OTCalculator.isPaidSaturday(dateKey);
                    boolean isFixedHol = OTCalculator.getFixedHolidayLabel(dateKey) != null;
                    boolean isHoliday = isPaidSat || isFixedHol || (rec != null && AttendanceRecord.STATUS_HOLIDAY.equals(rec.status));
                    boolean isToday = dateKey.equals(todayKey);

                    TextView tvDay = new TextView(requireContext());
                    tvDay.setText(String.valueOf(dNum));
                    tvDay.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                    tvDay.setTypeface(null, Typeface.BOLD);
                    tvDay.setGravity(Gravity.CENTER);
                    tvDay.setIncludeFontPadding(false);

                    TextView tvSub = new TextView(requireContext());
                    tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
                    tvSub.setGravity(Gravity.CENTER);
                    tvSub.setIncludeFontPadding(false);
                    tvSub.setPadding(0, dp(2), 0, 0);

                    if (rec != null && rec.isCheckedIn()) {
                        OTCalculator.DayResult dr = OTCalculator.calculateDay(rec, settings, now);
                        sumOtMin += dr.otMinutes;
                        sumOtPay += dr.otPay;
                        sumBonus += dr.holidayBonusPay;

                        String subTxt;
                        int stdShiftMins = settings.getStandardShiftMinutes();
                        boolean showWorkedOnSun = isSun && dr.workedMinutes < stdShiftMins;
                        if (isHoliday) {
                            subTxt = "★" + String.format(Locale.US, "%02d:%02d", dr.otMinutes / 60, dr.otMinutes % 60);
                        } else if (showWorkedOnSun) {
                            subTxt = String.format(Locale.US, "%02d:%02d", dr.workedMinutes / 60, dr.workedMinutes % 60);
                        } else {
                            subTxt = String.format(Locale.US, "%02d:%02d", dr.otMinutes / 60, dr.otMinutes % 60);
                        }
                        tvSub.setText(subTxt);

                        if (isHoliday) {
                            // Gold/Amber highlight for Holiday Worked (Extra Day +₹833.33 + OT)
                            cell.setBackgroundResource(R.drawable.bg_cal_holiday_ot);
                            tvDay.setTextColor(Color.parseColor("#FDE68A"));
                            tvSub.setTextColor(Color.parseColor("#FBBF24"));
                        } else if (isToday) {
                            cell.setBackgroundResource(R.drawable.bg_cal_today);
                            tvDay.setTextColor(Color.WHITE);
                            tvSub.setTextColor(Color.parseColor("#6EE7B7"));
                        } else if (isSun && dr.workedMinutes >= stdShiftMins && dr.otMinutes > 0) {
                            cell.setBackgroundResource(R.drawable.bg_cal_ot);
                            tvDay.setTextColor(Color.parseColor("#FCA5A5"));
                            tvSub.setTextColor(Color.parseColor("#34D399"));
                        } else if (isSun && dr.workedMinutes < stdShiftMins) {
                            cell.setBackgroundResource(R.drawable.bg_cal_present);
                            tvDay.setTextColor(Color.parseColor("#FCA5A5"));
                            tvSub.setTextColor(Color.parseColor("#60A5FA"));
                        } else if (dr.otMinutes > 0) {
                            cell.setBackgroundResource(R.drawable.bg_cal_ot);
                            tvDay.setTextColor(isSun ? Color.parseColor("#FCA5A5") : Color.WHITE);
                            tvSub.setTextColor(Color.parseColor("#34D399"));
                        } else {
                            cell.setBackgroundResource(R.drawable.bg_cal_present);
                            tvDay.setTextColor(isSun ? Color.parseColor("#FCA5A5") : Color.WHITE);
                            tvSub.setTextColor(Color.parseColor("#60A5FA"));
                        }
                    } else if (isHoliday) {
                        cell.setBackgroundResource(R.drawable.bg_cal_holiday);
                        tvDay.setTextColor(Color.parseColor("#D8B4FE"));
                        tvSub.setText(isPaidSat ? "SAT" : "HOL");
                        tvSub.setTextColor(Color.parseColor("#A855F7"));
                    } else {
                        cell.setBackgroundResource(R.drawable.bg_cal_empty);
                        tvDay.setTextColor(isSun ? Color.parseColor("#F87171") : Color.parseColor("#CBD5E1"));
                        tvSub.setText("");
                    }

                    cell.addView(tvDay);
                    if (tvSub.getText().length() > 0) {
                        cell.addView(tvSub);
                    }

                    cell.setOnClickListener(v -> {
                        AttendanceRecord existing = (rec != null && rec.isCheckedIn()) ? rec : null;
                        DayEditDialog.show(requireContext(), db, settings, dateKey, existing, this::loadMonth);
                    });

                    day++;
                }

                row.addView(cell);
            }

            containerCalendarRows.addView(row);
        }

        tvCalMonthTotal.setText(String.format(Locale.US,
                "Total OT: %s  •  OT Pay: %s  •  Holiday Bonus: %s",
                OTCalculator.formatDuration(sumOtMin),
                OTCalculator.formatMoney(sumOtPay),
                OTCalculator.formatMoney(sumBonus)));
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
