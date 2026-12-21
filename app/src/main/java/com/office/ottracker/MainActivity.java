package com.office.ottracker;

import android.graphics.Color;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.bottomnavigation.BottomNavigationView;

public class MainActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Properly handle Android 15+ edge-to-edge so status bar time NEVER overlaps headings
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.parseColor("#0B1220"));
        getWindow().setNavigationBarColor(Color.parseColor("#151F33"));

        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            controller.setAppearanceLightStatusBars(false);
            controller.setAppearanceLightNavigationBars(false);
        }

        setContentView(R.layout.activity_main);

        View root = findViewById(R.id.root_container);
        BottomNavigationView bottomNav = findViewById(R.id.bottom_nav);

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets sysBars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            int topPad = Math.max(sysBars.top, 0);
            int bottomPad = Math.max(sysBars.bottom, ime.bottom);
            v.setPadding(sysBars.left, topPad, sysBars.right, 0);
            bottomNav.setPadding(0, 0, 0, bottomPad);
            return windowInsets;
        });

        bottomNav.setOnItemSelectedListener(item -> {
            Fragment selected = null;
            int id = item.getItemId();
            if (id == R.id.nav_today) {
                selected = new TodayFragment();
            } else if (id == R.id.nav_history) {
                selected = new HistoryFragment();
            } else if (id == R.id.nav_monthly) {
                selected = new MonthlyFragment();
            } else if (id == R.id.nav_settings) {
                selected = new SettingsFragment();
            }
            if (selected != null) {
                getSupportFragmentManager().beginTransaction()
                        .replace(R.id.fragment_container, selected)
                        .commit();
                return true;
            }
            return false;
        });

        if (savedInstanceState == null) {
            // Seed December 2026 OT hours from user screenshot once on first launch
            AttendanceDbHelper db = new AttendanceDbHelper(this);
            SeedData.seedIfNeeded(this, db);
            LocalBackupManager.autoSaveLocal(this);

            // Auto-check OTA update if user configured an update JSON URL
            SettingsManager settings = new SettingsManager(this);
            if (settings.isOtaAutoCheck() && !settings.getOtaUrl().isEmpty()) {
                OtaUpdater.checkForUpdate(this, settings.getOtaUrl(), true);
            }

            bottomNav.setSelectedItemId(R.id.nav_today);
            showWhatsNewIfUpdated();
        }

        // Handle Back button safely: return to Today tab, or ask before exiting
        getOnBackPressedDispatcher().addCallback(this, new androidx.activity.OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (bottomNav.getSelectedItemId() != R.id.nav_today) {
                    bottomNav.setSelectedItemId(R.id.nav_today);
                    return;
                }
                new android.app.AlertDialog.Builder(MainActivity.this)
                        .setTitle("Exit Office OT Tracker?")
                        .setMessage("All your attendance, OT, and salary data is saved locally on your phone.")
                        .setPositiveButton("Exit", (d, w) -> finish())
                        .setNegativeButton("Stay", null)
                        .show();
            }
        });
    }

    private void showWhatsNewIfUpdated() {
        android.content.SharedPreferences sp = getSharedPreferences("office_ot_meta", MODE_PRIVATE);
        int seenVer = sp.getInt("seen_whats_new_ver", 0);
        int curVer = 5;
        if (seenVer < curVer) {
            sp.edit().putInt("seen_whats_new_ver", curVer).apply();
            showWhatsNewDialog(this);
        }
    }

    public static void showWhatsNewDialog(android.content.Context ctx) {
        new android.app.AlertDialog.Builder(ctx)
                .setTitle("What's New in v1.4")
                .setMessage("• Permanent GitHub OTA Auto-Update: Built-in update URL is now permanently configured (Yasin144/OfficeOTTracker). Future updates download & install automatically on launch!\n\n"
                        + "• Back Button Confirmation (v1.3): Switching back from Calendar/Monthly/Settings returns to Today; pressing Back on Today asks before exiting.\n\n"
                        + "• Full Local Auto-Save & Backup (v1.3): Every punch, edit, and setting auto-saves locally to SQLite + JSON backup. Export/Restore backup anytime in Settings.\n\n"
                        + "• Status Bar Fix (v1.2): Clean Android 15+ edge-to-edge padding so clock & icons never mix with headings.\n\n"
                        + "• Calendar Grid + Dec 1–21 Pre-Loaded (v1.1): Color-coded monthly OT grid with Dec 2026 hours + 2nd/4th Saturday bonus (+₹833.33/day).")
                .setPositiveButton("Got It", null)
                .show();
    }
}
