package com.office.ottracker;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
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

    private static final String USER_AGENT = "OfficeOTTracker-Android-OTA/1.9";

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
                String bustUrl = updateUrl.trim();
                bustUrl += (bustUrl.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis();

                conn = openWithRedirects(bustUrl, 12000, 12000);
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
                                .setMessage(notes + "\n\nCurrent: v" + pInfo.versionName + " → New: v" + remoteName)
                                .setPositiveButton("Update Now", (d, w) -> {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                                            && !activity.getPackageManager().canRequestPackageInstalls()) {
                                        new AlertDialog.Builder(activity)
                                                .setTitle("Allow App Install")
                                                .setMessage("Please turn ON 'Allow from this source' for Office OT Tracker, then return and tap Update Now.")
                                                .setPositiveButton("Open Settings", (d2, w2) -> {
                                                    Intent perm = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                                            Uri.parse("package:" + activity.getPackageName()));
                                                    activity.startActivity(perm);
                                                })
                                                .setNegativeButton("Download in Browser", (d2, w2) -> openInBrowser(activity, apkUrl))
                                                .show();
                                    } else {
                                        downloadAndInstall(activity, apkUrl, remoteName);
                                    }
                                })
                                .setNeutralButton("Browser", (d, w) -> openInBrowser(activity, apkUrl))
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

    /**
     * Follows multi-hop HTTP 301/302/303/307/308 redirects (required for GitHub Releases -> objects.githubusercontent.com).
     */
    private static HttpURLConnection openWithRedirects(String urlStr, int connectTimeout, int readTimeout) throws Exception {
        String current = urlStr;
        for (int i = 0; i < 8; i++) {
            URL url = new URL(current);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(connectTimeout);
            conn.setReadTimeout(readTimeout);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Cache-Control", "no-cache");
            conn.setRequestProperty("Pragma", "no-cache");
            conn.setUseCaches(false);
            conn.connect();

            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307
                    || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) {
                    throw new Exception("Redirect missing Location header");
                }
                current = new URL(url, loc).toString();
                continue;
            }
            return conn;
        }
        throw new Exception("Too many redirects");
    }

    private static void openInBrowser(Activity activity, String url) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            activity.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(activity, "Could not open browser: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @SuppressWarnings("deprecation")
    private static void downloadAndInstall(Activity activity, String apkUrl, String versionName) {
        ProgressDialog pd = new ProgressDialog(activity);
        pd.setTitle("Downloading v" + versionName);
        pd.setMessage("Connecting to GitHub...");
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
                if (apkFile.exists()) apkFile.delete();

                conn = openWithRedirects(apkUrl, 15000, 45000);
                int code = conn.getResponseCode();
                if (code != HttpURLConnection.HTTP_OK) {
                    throw new Exception("Download failed (HTTP " + code + ")");
                }

                int totalLen = conn.getContentLength();
                main.post(() -> pd.setMessage("Downloading APK..."));

                try (InputStream is = conn.getInputStream();
                     FileOutputStream fos = new FileOutputStream(apkFile)) {
                    byte[] buf = new byte[16384];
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
                    fos.flush();
                }

                if (apkFile.length() < 100_000L) {
                    throw new Exception("Downloaded file is incomplete (" + apkFile.length() + " bytes)");
                }

                main.post(() -> {
                    pd.dismiss();
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    try {
                        Uri uri = FileProvider.getUriForFile(activity,
                                activity.getPackageName() + ".fileprovider", apkFile);
                        Intent install = new Intent(Intent.ACTION_VIEW);
                        install.setDataAndType(uri, "application/vnd.android.package-archive");
                        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                        activity.startActivity(install);
                    } catch (Exception ex) {
                        Toast.makeText(activity, "Install launch failed: " + ex.getMessage(), Toast.LENGTH_LONG).show();
                        openInBrowser(activity, apkUrl);
                    }
                });
            } catch (Exception e) {
                main.post(() -> {
                    pd.dismiss();
                    if (!activity.isFinishing()) {
                        new AlertDialog.Builder(activity)
                                .setTitle("OTA Download Failed")
                                .setMessage(e.getMessage() + "\n\nWould you like to download the APK directly in your browser?")
                                .setPositiveButton("Open Browser", (d, w) -> openInBrowser(activity, apkUrl))
                                .setNegativeButton("Close", null)
                                .show();
                    }
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        });
    }
}
