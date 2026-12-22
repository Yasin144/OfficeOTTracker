package com.office.ottracker;

import android.app.Activity;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.switchmaterial.SwitchMaterial;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

public class SettingsFragment extends Fragment {
    private SettingsManager settings;

    private TextView tvPreview, tvBackupStatus;
    private EditText etSalary, etWorkingDays, etPaidHolidays, etShiftHours, etFixedOtRate, etOtMultiplier, etOtaUrl;
    private MaterialButton btnStart, btnEnd, btnSave, btnCheckUpdate, btnSaveBackup, btnRestoreBackup, btnWhatsNew;
    private RadioGroup rgOtMode;
    private RadioButton rbOtTotal, rbOtAfterEnd;
    private SwitchMaterial swBiometric, swOtaAuto;

    private int startMin, endMin;

    private ActivityResultLauncher<Intent> createBackupLauncher;
    private ActivityResultLauncher<Intent> openBackupLauncher;

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        createBackupLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) {
                            try (OutputStream os = requireContext().getContentResolver().openOutputStream(uri)) {
                                if (os != null) {
                                    LocalBackupManager.writeToStream(requireContext(), os);
                                    Toast.makeText(requireContext(), "Full local backup saved!", Toast.LENGTH_SHORT).show();
                                    updateBackupStatus();
                                }
                            } catch (Exception e) {
                                Toast.makeText(requireContext(), "Backup failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        }
                    }
                });

        openBackupLauncher = registerForActivityResult(
                new ActivityResultContracts.StartActivityForResult(), result -> {
                    if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                        Uri uri = result.getData().getData();
                        if (uri != null) {
                            try (InputStream is = requireContext().getContentResolver().openInputStream(uri)) {
                                if (is != null) {
                                    int count = LocalBackupManager.restoreFromStream(requireContext(), is);
                                    loadFields();
                                    updateBackupStatus();
                                    Toast.makeText(requireContext(), "Restored " + count + " days & settings!", Toast.LENGTH_LONG).show();
                                }
                            } catch (Exception e) {
                                Toast.makeText(requireContext(), "Restore failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                            }
                        }
                    }
                });
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_settings, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        settings = new SettingsManager(requireContext());

        tvPreview = view.findViewById(R.id.tv_settings_preview);
        TextView tvOtaTitle = view.findViewById(R.id.tv_ota_title);
        try {
            String ver = requireContext().getPackageManager()
                    .getPackageInfo(requireContext().getPackageName(), 0).versionName;
            tvOtaTitle.setText("Auto OTA Update (v" + ver + ")");
        } catch (Exception ignored) {}
        etSalary = view.findViewById(R.id.et_salary);
        etWorkingDays = view.findViewById(R.id.et_working_days);
        etPaidHolidays = view.findViewById(R.id.et_paid_holidays);
        etShiftHours = view.findViewById(R.id.et_shift_hours);
        etFixedOtRate = view.findViewById(R.id.et_fixed_ot_rate);
        etOtMultiplier = view.findViewById(R.id.et_ot_multiplier);
        btnStart = view.findViewById(R.id.btn_pick_start);
        btnEnd = view.findViewById(R.id.btn_pick_end);
        btnSave = view.findViewById(R.id.btn_save_settings);
        etOtaUrl = view.findViewById(R.id.et_ota_url);
        swOtaAuto = view.findViewById(R.id.sw_ota_auto);
        btnCheckUpdate = view.findViewById(R.id.btn_check_update);
        tvBackupStatus = view.findViewById(R.id.tv_backup_status);
        btnSaveBackup = view.findViewById(R.id.btn_save_backup);
        btnRestoreBackup = view.findViewById(R.id.btn_restore_backup);
        btnWhatsNew = view.findViewById(R.id.btn_whats_new);
        rgOtMode = view.findViewById(R.id.rg_ot_mode);
        rbOtTotal = view.findViewById(R.id.rb_ot_total);
        rbOtAfterEnd = view.findViewById(R.id.rb_ot_after_end);
        swBiometric = view.findViewById(R.id.sw_require_biometric);

        loadFields();

        btnStart.setOnClickListener(v -> new TimePickerDialog(requireContext(), (tp, h, m) -> {
            startMin = h * 60 + m;
            btnStart.setText(OTCalculator.formatMinutesOfDay(startMin));
            autoUpdateShiftHours();
        }, startMin / 60, startMin % 60, false).show());

        btnEnd.setOnClickListener(v -> new TimePickerDialog(requireContext(), (tp, h, m) -> {
            endMin = h * 60 + m;
            btnEnd.setText(OTCalculator.formatMinutesOfDay(endMin));
            autoUpdateShiftHours();
        }, endMin / 60, endMin % 60, false).show());

        btnSave.setOnClickListener(v -> saveFields());
        btnCheckUpdate.setOnClickListener(v -> {
            String url = etOtaUrl.getText().toString().trim();
            settings.setOtaUrl(url);
            settings.setOtaAutoCheck(swOtaAuto.isChecked());
            OtaUpdater.checkForUpdate(requireActivity(), url, false);
        });
        btnSaveBackup.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            intent.putExtra(Intent.EXTRA_TITLE, "OfficeOT_Backup_" + OTCalculator.todayDateKey() + ".json");
            createBackupLauncher.launch(intent);
        });
        btnRestoreBackup.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("application/json");
            openBackupLauncher.launch(intent);
        });
        btnWhatsNew.setOnClickListener(v -> MainActivity.showWhatsNewDialog(requireContext()));
        updateBackupStatus();
    }

    private void loadFields() {
        etSalary.setText(String.format(Locale.US, "%.0f", settings.getMonthlySalary()));
        etWorkingDays.setText(String.valueOf(settings.getWorkingDays()));
        etPaidHolidays.setText(String.valueOf(settings.getPaidHolidays()));
        startMin = settings.getShiftStartMin();
        endMin = settings.getShiftEndMin();
        btnStart.setText(OTCalculator.formatMinutesOfDay(startMin));
        btnEnd.setText(OTCalculator.formatMinutesOfDay(endMin));
        etShiftHours.setText(String.format(Locale.US, "%.2f", settings.getShiftHours()));
        etFixedOtRate.setText(String.format(Locale.US, "%.3f", settings.getFixedOtRate()));
        etOtMultiplier.setText(String.format(Locale.US, "%.2f", settings.getOtMultiplier()));
        if (settings.getOtMode() == 1) {
            rbOtAfterEnd.setChecked(true);
        } else {
            rbOtTotal.setChecked(true);
        }
        swBiometric.setChecked(settings.isRequireBiometric());
        etOtaUrl.setText(settings.getOtaUrl());
        swOtaAuto.setChecked(settings.isOtaAutoCheck());
        updatePreview();
    }

    private void autoUpdateShiftHours() {
        int diff = endMin - startMin;
        if (diff <= 0) diff += 24 * 60;
        etShiftHours.setText(String.format(Locale.US, "%.2f", diff / 60.0));
    }

    private void saveFields() {
        try {
            double salary = Double.parseDouble(etSalary.getText().toString().trim());
            int workDays = Integer.parseInt(etWorkingDays.getText().toString().trim());
            int paidHol = Integer.parseInt(etPaidHolidays.getText().toString().trim());
            double shiftHrs = Double.parseDouble(etShiftHours.getText().toString().trim());
            String fixedStr = etFixedOtRate.getText().toString().trim();
            double fixedOtRate = fixedStr.isEmpty() ? 0.0 : Double.parseDouble(fixedStr);
            double otMult = Double.parseDouble(etOtMultiplier.getText().toString().trim());

            settings.setMonthlySalary(salary);
            settings.setWorkingDays(workDays);
            settings.setPaidHolidays(paidHol);
            settings.setShiftStartMin(startMin);
            settings.setShiftEndMin(endMin);
            settings.setShiftHours(shiftHrs);
            settings.setFixedOtRate(fixedOtRate);
            settings.setOtMultiplier(otMult);
            settings.setOtMode(rbOtAfterEnd.isChecked() ? 1 : 0);
            settings.setRequireBiometric(swBiometric.isChecked());
            settings.setOtaUrl(etOtaUrl.getText().toString().trim());
            settings.setOtaAutoCheck(swOtaAuto.isChecked());
            LocalBackupManager.autoSaveLocal(requireContext());

            updatePreview();
            updateBackupStatus();
            Toast.makeText(requireContext(), "Settings saved locally!", Toast.LENGTH_SHORT).show();
        } catch (NumberFormatException e) {
            Toast.makeText(requireContext(), "Please enter valid numbers", Toast.LENGTH_SHORT).show();
        }
    }

    private void updatePreview() {
        tvPreview.setText(String.format(Locale.US,
                "Per Day Salary: %s / day\nOT Rate / Hour: ₹%.3f / hr\nTotal Paid Days: %d (%d work + %d Sat)",
                OTCalculator.formatMoney(settings.getPerDaySalary()),
                settings.getHourlyOtRate(),
                settings.getTotalPaidDays(),
                settings.getWorkingDays(),
                settings.getPaidHolidays()));
    }

    private void updateBackupStatus() {
        if (tvBackupStatus == null) return;
        java.io.File f = LocalBackupManager.getAutoBackupFile(requireContext());
        if (f.exists()) {
            long kb = Math.max(1, f.length() / 1024);
            tvBackupStatus.setText("Auto-saved locally (" + kb + " KB) • Tap Save Backup to copy to Downloads/Drive.");
        } else {
            tvBackupStatus.setText("All attendance, OT & salary settings auto-save locally on this phone.");
        }
    }
}
