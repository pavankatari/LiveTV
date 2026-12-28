package com.livetv.app.util;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.database.Cursor;
import android.os.Handler;
import android.os.Looper;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.atomic.AtomicBoolean;

import com.livetv.app.BuildConfig;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Checks the public GitHub repo's latest release for a newer LiveTV build,
 * shows its release notes, and downloads/installs the matching APK.
 */
public final class UpdateChecker {
    private static final String API_URL =
            "https://api.github.com/repos/pavankatari/LiveTV/releases/latest";

    private UpdateChecker() {}

    public static final class Release {
        public final String versionName;
        public final String notes;
        public final String downloadUrl;
        public final String assetName;

        Release(String versionName, String notes, String downloadUrl, String assetName) {
            this.versionName = versionName;
            this.notes = notes;
            this.downloadUrl = downloadUrl;
            this.assetName = assetName;
        }
    }

    public static Release fetchLatestBlocking() throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(API_URL).openConnection();
        try {
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("User-Agent", "LiveTV/" + BuildConfig.VERSION_NAME);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            int code = connection.getResponseCode();
            InputStream input = code == 200 ? connection.getInputStream() : connection.getErrorStream();
            String body = readText(input, 512 * 1024);
            if (code != 200) throw new Exception("HTTP " + code);
            JSONObject root = new JSONObject(body);
            String tag = root.optString("tag_name", "").trim();
            String version = tag.startsWith("v") ? tag.substring(1) : tag;
            String notes = root.optString("body", "").trim();
            String abi = Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "";
            String want = abi.contains("arm64") ? "arm64" : abi.contains("armeabi") ? "armv7" : "";
            String url = "";
            String assetName = "";
            JSONArray assets = root.optJSONArray("assets");
            if (assets != null) {
                for (int pass = 0; pass < 2 && url.isEmpty(); pass++) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.optJSONObject(i);
                        if (asset == null) continue;
                        String name = asset.optString("name", "");
                        if (!name.toLowerCase().endsWith(".apk")) continue;
                        if (pass == 0 && !want.isEmpty() && !name.contains(want)) continue;
                        url = asset.optString("browser_download_url", "");
                        assetName = name;
                        if (!url.isEmpty()) break;
                    }
                }
            }
            if (url.isEmpty()) return null;
            return new Release(version, notes, url, assetName);
        } finally {
            connection.disconnect();
        }
    }

    public static boolean isNewerVersion(String latest) {
        try {
            String[] latestParts = latest.split("-")[0].split("\\.");
            String[] currentParts = BuildConfig.VERSION_NAME.split("-")[0].split("\\.");
            int count = Math.max(latestParts.length, currentParts.length);
            for (int i = 0; i < count; i++) {
                int latestValue = i < latestParts.length ? parsePart(latestParts[i]) : 0;
                int currentValue = i < currentParts.length ? parsePart(currentParts[i]) : 0;
                if (latestValue != currentValue) return latestValue > currentValue;
            }
            return false;
        } catch (Exception ignored) {
            return false;
        }
    }

    private static int parsePart(String part) {
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < part.length(); i++) {
            char c = part.charAt(i);
            if (Character.isDigit(c)) digits.append(c);
        }
        return digits.length() == 0 ? 0 : Integer.parseInt(digits.toString());
    }

    public static void showUpdateDialog(Activity activity, Release release) {
        if (activity == null || activity.isFinishing() || release == null) return;
        String notes = release.notes;
        if (notes.length() > 1800) notes = notes.substring(0, 1800) + "…";
        String message = "Current version: " + BuildConfig.VERSION_NAME
                + "\nNew version: " + release.versionName
                + (notes.isEmpty() ? "" : "\n\n" + notes);
        new AlertDialog.Builder(activity)
                .setTitle("Update available")
                .setMessage(message)
                .setNegativeButton("Later", null)
                .setPositiveButton("Download & Install", (dialog, which) ->
                        downloadUpdate(activity, release))
                .show();
    }

    public static void downloadUpdate(Activity activity, Release release) {
        Context context = activity.getApplicationContext();
        DownloadManager manager = (DownloadManager)
                context.getSystemService(Context.DOWNLOAD_SERVICE);
        if (manager == null) {
            Toast.makeText(activity, "Download service unavailable", Toast.LENGTH_LONG).show();
            return;
        }
        String fileName = "LiveTV-update-" + release.versionName + ".apk";
        DownloadManager.Request request = new DownloadManager.Request(Uri.parse(release.downloadUrl));
        request.setTitle("LiveTV " + release.versionName + " update");
        request.setDescription("Downloading update...");
        request.setMimeType("application/vnd.android.package-archive");
        request.setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
        final long downloadId = manager.enqueue(request);
        float density = activity.getResources().getDisplayMetrics().density;
        LinearLayout panel = new LinearLayout(activity);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * density);
        panel.setPadding(pad, pad, pad, pad);
        TextView statusText = new TextView(activity);
        statusText.setText("Downloading " + release.assetName + "…");
        statusText.setTextSize(16);
        ProgressBar progress = new ProgressBar(activity, null,
                android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        progressParams.topMargin = Math.round(12 * density);
        panel.addView(statusText);
        panel.addView(progress, progressParams);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Downloading update " + release.versionName)
                .setView(panel)
                .setNegativeButton("Cancel", (d, w) -> {
                    cancelled.set(true);
                    manager.remove(downloadId);
                })
                .setCancelable(false)
                .show();
        Handler handler = new Handler(Looper.getMainLooper());
        Runnable poll = new Runnable() {
            @Override
            public void run() {
                if (cancelled.get()) return;
                Cursor cursor = null;
                try {
                    cursor = manager.query(
                            new DownloadManager.Query().setFilterById(downloadId));
                    if (cursor != null && cursor.moveToFirst()) {
                        int status = cursor.getInt(cursor.getColumnIndexOrThrow(
                                DownloadManager.COLUMN_STATUS));
                        long doneBytes = cursor.getLong(cursor.getColumnIndexOrThrow(
                                DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                        long totalBytes = cursor.getLong(cursor.getColumnIndexOrThrow(
                                DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                        if (status == DownloadManager.STATUS_SUCCESSFUL) {
                            dialog.dismiss();
                            Uri uri = manager.getUriForDownloadedFile(downloadId);
                            if (uri != null) showInstallDialog(activity, release, uri);
                            return;
                        }
                        if (status == DownloadManager.STATUS_FAILED) {
                            int reason = cursor.getInt(cursor.getColumnIndexOrThrow(
                                    DownloadManager.COLUMN_REASON));
                            dialog.dismiss();
                            Toast.makeText(activity, "Download failed (" + reason + ")",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (totalBytes > 0) {
                            int percent = (int) (doneBytes * 100 / totalBytes);
                            progress.setProgress(percent);
                            statusText.setText("Downloading… " + percent + "%  ("
                                    + (doneBytes / 1048576) + " / "
                                    + (totalBytes / 1048576) + " MB)");
                        } else {
                            statusText.setText("Downloading… "
                                    + (doneBytes / 1048576) + " MB");
                        }
                    }
                } catch (Exception ignored) {
                } finally {
                    if (cursor != null) cursor.close();
                }
                handler.postDelayed(this, 700);
            }
        };
        handler.post(poll);
    }

    private static void showInstallDialog(Activity activity, Release release, Uri uri) {
        if (activity.isFinishing()) return;
        new AlertDialog.Builder(activity)
                .setTitle("Update downloaded")
                .setMessage("LiveTV " + release.versionName + " ready to install.")
                .setNegativeButton("Later", null)
                .setPositiveButton("Install now", (d, w) -> installDownloadedApk(activity, uri))
                .show();
    }

    public static void installDownloadedApk(Context context, Uri uri) {
        if (uri == null) return;
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, "application/vnd.android.package-archive");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            context.startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    private static String readText(InputStream input, int maxBytes) throws Exception {
        if (input == null) return "";
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        int total = 0;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) break;
            output.write(buffer, 0, read);
        }
        input.close();
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }
}
