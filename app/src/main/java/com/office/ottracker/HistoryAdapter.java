package com.office.ottracker;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.List;

public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.VH> {

    public interface OnItemClickListener {
        void onItemClick(AttendanceRecord record);
    }

    private List<AttendanceRecord> items = new ArrayList<>();
    private final SettingsManager settings;
    private final OnItemClickListener listener;

    public HistoryAdapter(SettingsManager settings, OnItemClickListener listener) {
        this.settings = settings;
        this.listener = listener;
    }

    public void setItems(List<AttendanceRecord> list) {
        this.items = list == null ? new ArrayList<>() : list;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_day_record, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        AttendanceRecord r = items.get(position);
        long now = System.currentTimeMillis();
        OTCalculator.DayResult dr = OTCalculator.calculateDay(r, settings, now);

        h.tvDate.setText(OTCalculator.formatDisplayDate(r.date));

        if (dr.isPaidHoliday && !r.isCheckedIn()) {
            h.tvBadge.setText(OTCalculator.getPaidSaturdayLabel(r.date) != null ? "Paid Sat" : "Holiday");
            h.tvBadge.setBackgroundResource(R.drawable.bg_pill_purple);
            h.tvBadge.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.accent_purple));
            h.tvTimes.setText(dr.holidayReason + "  •  Paid: " + OTCalculator.formatMoney(dr.daySalary));
            h.tvTotal.setText("--");
            h.tvOt.setText("0h 00m");
            h.tvOtPay.setText("₹0.00");
        } else {
            if (dr.isPaidHoliday) {
                h.tvBadge.setText(dr.otMinutes > 0 ? "Holiday +Day +OT" : "Holiday +Day");
                h.tvBadge.setBackgroundResource(R.drawable.bg_pill_amber);
                h.tvBadge.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.accent_amber));
            } else if (dr.otMinutes > 0) {
                h.tvBadge.setText("+ OT");
                h.tvBadge.setBackgroundResource(R.drawable.bg_pill_amber);
                h.tvBadge.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.accent_amber));
            } else {
                h.tvBadge.setText("Present");
                h.tvBadge.setBackgroundResource(R.drawable.bg_pill_green);
                h.tvBadge.setTextColor(ContextCompat.getColor(h.itemView.getContext(), R.color.accent_green));
            }

            String outStr = r.isCheckedOut() ? OTCalculator.formatTime(r.checkOutMillis) : "Active";
            h.tvTimes.setText("In: " + OTCalculator.formatTime(r.checkInMillis) + "   •   Out: " + outStr);
            h.tvTotal.setText(OTCalculator.formatDuration(dr.workedMinutes));
            h.tvOt.setText(OTCalculator.formatDuration(dr.otMinutes));
            double extraTotal = dr.holidayBonusPay + dr.otPay;
            h.tvOtPay.setText(OTCalculator.formatMoney(extraTotal));
        }

        h.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onItemClick(r);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvDate, tvBadge, tvTimes, tvTotal, tvOt, tvOtPay;

        VH(@NonNull View v) {
            super(v);
            tvDate = v.findViewById(R.id.tv_item_date);
            tvBadge = v.findViewById(R.id.tv_item_badge);
            tvTimes = v.findViewById(R.id.tv_item_times);
            tvTotal = v.findViewById(R.id.tv_item_total);
            tvOt = v.findViewById(R.id.tv_item_ot);
            tvOtPay = v.findViewById(R.id.tv_item_ot_pay);
        }
    }
}
