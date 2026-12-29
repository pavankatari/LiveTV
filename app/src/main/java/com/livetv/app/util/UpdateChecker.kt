package com.livetv.app.util

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import com.livetv.app.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

object UpdateChecker {
    private const val API_URL = "https://api.github.com/repos/pavankatari/LiveTV/releases/latest"

    data class Release(
        val versionName: String,
        val notes: String,
        val downloadUrl: String,
        val assetName: String
    )

    fun fetchLatestBlocking(): Release? {
        val connection = URL(API_URL).openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 10000
            connection.readTimeout = 15000
            connection.setRequestProperty("User-Agent", "LiveTV/${BuildConfig.VERSION_NAME}")
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            val code = connection.responseCode
            val input = if (code == 200) connection.inputStream else connection.errorStream
            val body = readText(input, 512 * 1024)
            if (code != 200) throw Exception("HTTP $code")
            val root = org.json.JSONObject(body)
            val tag = root.optString("tag_name", "").trim()
            val version = if (tag.startsWith("v")) tag.substring(1) else tag
            val notes = root.optString("body", "").trim()
            val abi = Build.SUPPORTED_ABIS.firstOrNull() ?: ""
            val want = if (abi.contains("arm64")) "arm64" else if (abi.contains("armeabi")) "armv7" else ""
            var url = ""
            var assetName = ""
            val assets = root.optJSONArray("assets")
            if (assets != null) {
                for (pass in 0 until 2) {
                    if (url.isNotEmpty()) break
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (!name.lowercase().endsWith(".apk")) continue
                        if (pass == 0 && want.isNotEmpty() && !name.contains(want)) continue
                        url = asset.optString("browser_download_url", "")
                        assetName = name
                        if (url.isNotEmpty()) break
                    }
                }
            }
            if (url.isEmpty()) return null
            Release(version, notes, url, assetName)
        } finally {
            connection.disconnect()
        }
    }

    fun isNewerVersion(latest: String): Boolean {
        return try {
            val latestParts = latest.split("-")[0].split("\\.")
            val currentParts = BuildConfig.VERSION_NAME.split("-")[0].split("\\.")
            val count = maxOf(latestParts.size, currentParts.size)
            for (i in 0 until count) {
                val latestValue = if (i < latestParts.size) parsePart(latestParts[i]) else 0
                val currentValue = if (i < currentParts.size) parsePart(currentParts[i]) else 0
                if (latestValue != currentValue) return latestValue > currentValue
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun parsePart(part: String): Int {
        val digits = StringBuilder()
        for (c in part) if (c.isDigit()) digits.append(c)
        return if (digits.isEmpty()) 0 else digits.toString().toInt()
    }

    fun showUpdateDialog(activity: Activity, release: Release) {
        if (activity == null || activity.isFinishing || release == null) return
        var notes = release.notes
        if (notes.length > 1800) notes = notes.substring(0, 1800) + "…"
        val message = "Current version: ${BuildConfig.VERSION_NAME}\nNew version: ${release.versionName}" +
            (if (notes.isEmpty()) "" else "\n\n$notes")
        AlertDialog.Builder(activity)
            .setTitle("Update available")
            .setMessage(message)
            .setNegativeButton("Later", null)
            .setPositiveButton("Download & Install") { _, _ -> downloadUpdate(activity, release) }
            .show()
    }

    fun downloadUpdate(activity: Activity, release: Release) {
        val context = activity.applicationContext
        val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager?
        if (manager == null) {
            Toast.makeText(activity, "Download service unavailable", Toast.LENGTH_LONG).show()
            return
        }
        val fileName = "LiveTV-update-${release.versionName}.apk"
        val request = DownloadManager.Request(Uri.parse(release.downloadUrl))
        request.setTitle("LiveTV ${release.versionName} update")
        request.setDescription("Downloading update...")
        request.setMimeType("application/vnd.android.package-archive")
        request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
        request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        val downloadId = manager.enqueue(request)
        val density = activity.resources.displayMetrics.density
        val panel = LinearLayout(activity)
        panel.orientation = LinearLayout.VERTICAL
        val pad = Math.round(20 * density)
        panel.setPadding(pad, pad, pad, pad)
        val statusText = TextView(activity)
        statusText.text = "Downloading ${release.assetName}…"
        statusText.textSize = 16f
        val progress = ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal)
        progress.max = 100
        val progressParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        progressParams.topMargin = Math.round(12 * density)
        panel.addView(statusText)
        panel.addView(progress, progressParams)
        val cancelled = AtomicBoolean(false)
        val dialog = AlertDialog.Builder(activity)
            .setTitle("Downloading update ${release.versionName}")
            .setView(panel)
            .setNegativeButton("Cancel") { _, _ ->
                cancelled.set(true)
                manager.remove(downloadId)
            }
            .setCancelable(false)
            .show()
        val handler = Handler(Looper.getMainLooper())
        var poll: Runnable? = null
        poll = Runnable {
            if (cancelled.get()) return@Runnable
            var cursor: Cursor? = null
            try {
                cursor = manager.query(DownloadManager.Query().setFilterById(downloadId))
                if (cursor != null && cursor.moveToFirst()) {
                    val status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                    val doneBytes = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val totalBytes = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    if (status == DownloadManager.STATUS_SUCCESSFUL) {
                        dialog.dismiss()
                        val uri = manager.getUriForDownloadedFile(downloadId)
                        if (uri != null) installDownloadedApk(activity, uri)
                        return@Runnable
                    }
                    if (status == DownloadManager.STATUS_FAILED) {
                        val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                        dialog.dismiss()
                        Toast.makeText(activity, "Download failed ($reason)", Toast.LENGTH_LONG).show()
                        return@Runnable
                    }
                    if (totalBytes > 0) {
                        val percent = (doneBytes * 100 / totalBytes).toInt()
                        progress.progress = percent
                        statusText.text = "Downloading… $percent%  (${doneBytes / 1048576} / ${totalBytes / 1048576} MB)"
                    } else {
                        statusText.text = "Downloading… ${doneBytes / 1048576} MB"
                    }
                }
            } catch (_: Exception) {
            } finally {
                cursor?.close()
            }
            handler.postDelayed(poll!!, 700)
        }
        handler.post(poll!!)
    }

    fun installDownloadedApk(context: Context, uri: Uri) {
        if (uri == null) return
        val intent = Intent(Intent.ACTION_VIEW)
        intent.setDataAndType(uri, "application/vnd.android.package-archive")
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (ignored: Exception) {}
    }

    private fun readText(input: InputStream?, maxBytes: Int): String {
        if (input == null) return ""
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var read = input.read(buffer)
        var total = 0
        while (read != -1) {
            total += read
            if (total > maxBytes) break
            output.write(buffer, 0, read)
            read = input.read(buffer)
        }
        input.close()
        return String(output.toByteArray(), StandardCharsets.UTF_8)
    }
}
