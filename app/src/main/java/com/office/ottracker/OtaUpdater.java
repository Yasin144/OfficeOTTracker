package com.office.ottracker;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.Executors;

public class OtaUpdater {

    /**
     * Checks a hosted JSON file:
     * {
     *   "versionCode": 3,
     *   "versionName": "1.2",
     *   "apkUrl": "https://your-host/OfficeOTTracker.apk",
     *   "releaseNotes": "Bug fixes and improvements"
     * }
     */
    public static void checkForUpdate(Activity activity, String updateUrl, boolean silentIfUpToDate) {
        if (updateUrl == null || updateUrl.trim().isEmpty()) {
            if (!silentIfUpToDate) {
                Toast.makeText(activity, "Please set an OTA Update URL in Settings first.", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        Handler main = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(updateUrl.trim());
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(10000);
                conn.setRequestMethod("GET");

                int code = conn.getResponseCode();
                if (code != HttpURLConnection.HTTP_OK) {
                    throw new Exception("HTTP " + code);
                }

                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                }

                JSONObject json = new JSONObject(sb.toString());
                int remoteCode = json.getInt("versionCode");
                String remoteName = json.optString("versionName", String.valueOf(remoteCode));
                String apkUrl = json.getString("apkUrl");
                String notes = json.optString("releaseNotes", "A newer version is available.");

                PackageInfo pInfo = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
                int currentCode = pInfo.versionCode;

                main.post(() -> {
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    if (remoteCode > currentCode) {
                        new AlertDialog.Builder(activity)
                                .setTitle("Update Available (v" + remoteName + ")")
                                .setMessage(notes + "\n\nDownload and install now?")
                                .setPositiveButton("Update Now", (d, w) -> downloadAndInstall(activity, apkUrl, remoteName))
                                .setNegativeButton("Later", null)
                                .show();
                    } else if (!silentIfUpToDate) {
                        Toast.makeText(activity, "You're up to date! (v" + pInfo.versionName + ")", Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (!silentIfUpToDate && !activity.isFinishing()) {
                        Toast.makeText(activity, "Update check failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }

    @SuppressWarnings("deprecation")
    private static void downloadAndInstall(Activity activity, String apkUrl, String versionName) {
        ProgressDialog pd = new ProgressDialog(activity);
        pd.setTitle("Downloading v" + versionName);
        pd.setMessage("Please wait...");
        pd.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        pd.setIndeterminate(false);
        pd.setMax(100);
        pd.setCancelable(false);
        pd.show();

        Handler main = new Handler(Looper.getMainLooper());
        Executors.newSingleThreadExecutor().execute(() -> {
            HttpURLConnection conn = null;
            try {
                File dir = new File(activity.getCacheDir(), "updates");
                if (!dir.exists()) dir.mkdirs();
                File apkFile = new File(dir, "OfficeOTTracker_update.apk");

                URL url = new URL(apkUrl);
                conn = (HttpURLConnection) url.openConnection();
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                conn.connect();

                int totalLen = conn.getContentLength();
                try (InputStream is = conn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(apkFile)) {
                    byte[] buf = new byte[8192];
                    int read;
                    long downloaded = 0;
                    while ((read = is.read(buf)) != -1) {
                        fos.write(buf, 0, read);
                        downloaded += read;
                        if (totalLen > 0) {
                            int pct = (int) ((downloaded * 100L) / totalLen);
                            main.post(() -> pd.setProgress(pct));
                        }
                    }
                }

                main.post(() -> {
                    pd.dismiss();
                    if (activity.isFinishing()) return;
                    Uri uri = FileProvider.getUriForFile(activity,
                            activity.getPackageName() + ".fileprovider", apkFile);
                    Intent install = new Intent(Intent.ACTION_VIEW);
                    install.setDataAndType(uri, "application/vnd.android.package-archive");
                    install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    activity.startActivity(install);
                });
            } catch (Exception e) {
                main.post(() -> {
                    pd.dismiss();
                    if (!activity.isFinishing()) {
                        Toast.makeText(activity, "Download failed: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }
}
