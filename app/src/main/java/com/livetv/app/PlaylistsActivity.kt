package com.livetv.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ActivityInfo
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.data.EpgStore
import com.livetv.app.data.PlaylistStore
import com.livetv.app.data.Prefs
import com.livetv.app.model.PlaylistSource
import java.io.IOException
import java.io.InputStream

class PlaylistsActivity : Activity() {
    companion object {
        private const val REQUEST_M3U_FILE = 4102
    }
    private lateinit var nameInput: EditText
    private lateinit var urlInput: EditText
    private lateinit var epgInput: EditText
    private lateinit var status: TextView
    private lateinit var rows: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.activity_playlists)
        nameInput = findViewById(R.id.playlistNameInput)
        urlInput = findViewById(R.id.playlistUrlInput)
        epgInput = findViewById(R.id.playlistEpgInput)
        status = findViewById(R.id.playlistManagerStatus)
        rows = findViewById(R.id.playlistRows)
        findViewById<Button>(R.id.btnAddPlaylist).setOnClickListener { addPlaylist() }
        findViewById<Button>(R.id.btnXtreamPlaylist).setOnClickListener { showXtreamDialog() }
        findViewById<Button>(R.id.btnImportPlaylist).setOnClickListener { chooseM3uFile() }
        renderSources()
    }

    private fun chooseM3uFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
        intent.addCategory(Intent.CATEGORY_OPENABLE)
        intent.type = "*/*"
        intent.putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
            "audio/x-mpegurl", "audio/mpegurl",
            "application/vnd.apple.mpegurl", "application/x-mpegURL", "text/plain"))
        startActivityForResult(intent, REQUEST_M3U_FILE)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_M3U_FILE || resultCode != RESULT_OK || data == null || data.data == null) return
        val uri = data.data!!
        val name = displayName(uri)
        status.text = "Importing $name…"
        Thread {
            try {
                val input = contentResolver.openInputStream(uri) ?: throw IOException("Could not open the selected file.")
                input.use {
                    val count = PlaylistStore.importLocalM3u(this, name, uri.toString(), input)
                    runOnUiThread {
                        if (isFinishing) return@runOnUiThread
                        EpgStore.getInstance().reset()
                        status.text = "$name imported · $count channels"
                        renderSources()
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (!isFinishing) status.text = "Import failed: " + (error.message ?: "Could not read playlist")
                }
            }
        }.start()
    }

    private fun displayName(uri: Uri): String {
        try {
            val cursor = contentResolver.query(uri,
                arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val value = cursor.getString(0)
                if (value != null && value.trim().isNotEmpty()) return value
            }
        } catch (_: Exception) {}
        return "Local Playlist"
    }

    private fun showXtreamDialog() {
        val form = LinearLayout(this)
        form.orientation = LinearLayout.VERTICAL
        form.setPadding(dp(20), dp(8), dp(20), 0)
        val name = field("Playlist name (optional)", false)
        val server = field("Server URL (https://example.com:8080)", false)
        val username = field("Username", false)
        val password = field("Password", true)
        form.addView(name); form.addView(server); form.addView(username); form.addView(password)
        AlertDialog.Builder(this).setTitle("Xtream Codes login")
            .setMessage("Use provider credentials you already have. LiveTV creates the playlist and EPG links on this device.")
            .setView(form)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Connect") { _, _ ->
                try {
                    val source = PlaylistStore.addXtreamSource(this,
                        name.text.toString(), server.text.toString(),
                        username.text.toString(), password.text.toString())
                    EpgStore.getInstance().reset()
                    status.text = "Loading ${source.name}…"
                    renderSources()
                    PlaylistStore.downloadToFile(this, source.url, object : PlaylistStore.Callback {
                        override fun onSuccess(count: Int) {
                            if (isFinishing()) return
                            status.text = "${source.name} loaded · $count channels"
                            renderSources()
                        }
                        override fun onError(message: String) {
                            if (!isFinishing()) status.text = "Could not load provider playlist: $message"
                        }
                    })
                } catch (error: Exception) {
                    status.text = error.message ?: "Could not add provider"
                }
            }.show()
    }

    private fun field(hint: String, password: Boolean): EditText {
        val input = EditText(this)
        input.isSingleLine = true
        input.hint = hint
        input.setTextColor(0xFFF5F6F8.toInt())
        input.setHintTextColor(0xFFA3A9B4.toInt())
        input.setBackgroundResource(R.drawable.bg_input)
        input.setPadding(dp(12), dp(9), dp(12), dp(9))
        val params = android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT)
        params.bottomMargin = dp(8)
        input.layoutParams = params
        input.inputType = if (password) {
            android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
        } else {
            android.text.InputType.TYPE_CLASS_TEXT
        }
        return input
    }

    private fun addPlaylist() {
        val url = urlInput.text.toString().trim()
        val name = nameInput.text.toString().trim()
        val epg = epgInput.text.toString().trim()
        if (url.isEmpty()) {
            urlInput.setError("Enter the M3U link")
            return
        }
        val source: PlaylistSource
        try {
            source = PlaylistStore.addOrUpdateSource(this, name, url, epg)
        } catch (e: Exception) {
            status.text = e.message
            return
        }
        EpgStore.getInstance().reset()
        status.text = "Loading ${source.name}…"
        renderSources()
        PlaylistStore.downloadToFile(this, source.url, object : PlaylistStore.Callback {
            override fun onSuccess(count: Int) {
                if (isFinishing()) return
                status.text = "${source.name} loaded · $count channels"
                nameInput.setText("")
                urlInput.setText("")
                epgInput.setText("")
                renderSources()
            }
            override fun onError(message: String) {
                if (isFinishing()) return
                status.text = "Could not load playlist: $message"
                renderSources()
            }
        })
    }

    private fun renderSources() {
        rows.removeAllViews()
        val sources = PlaylistStore.getSources(this)
        val activeId = PlaylistStore.getActiveSource(this)?.id ?: ""
        if (sources.isEmpty()) {
            val empty = TextView(this)
            empty.text = "Add your first playlist above."
            empty.setTextColor(0xFFA6B2C2.toInt())
            empty.textSize = 16f
            empty.setPadding(8, 18, 8, 18)
            rows.addView(empty)
            return
        }
        for (source in sources) {
            rows.addView(sourceCard(source, source.id == activeId))
        }
    }

    private fun sourceCard(source: PlaylistSource, active: Boolean): View {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(dp(16), dp(13), dp(16), dp(14))
        card.setBackgroundResource(R.drawable.bg_card)
        val cardParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        cardParams.bottomMargin = dp(10)
        card.layoutParams = cardParams

        val title = TextView(this)
        title.text = "${source.name}${if (active) "  ·  ACTIVE" else ""}"
        title.setTextColor(if (active) getColor(R.color.accent) else 0xFFFFFFFF.toInt())
        title.textSize = 19f
        card.addView(title)

        val count = PlaylistStore.loadSourceChannels(this, source.id).size
        val host = if (source.url.isEmpty()) "Local file" else Uri.parse(source.url).host
        val details = TextView(this)
        details.text = "$count channels${if (host == null) "" else "  ·  $host"}"
        details.setTextColor(0xFFA6B2C2.toInt())
        details.textSize = 14f
        val detailParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        detailParams.topMargin = dp(4)
        card.addView(details, detailParams)

        val actions = LinearLayout(this)
        actions.orientation = LinearLayout.HORIZONTAL
        actions.gravity = Gravity.CENTER_VERTICAL
        val actionParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        actionParams.topMargin = dp(10)
        card.addView(actions, actionParams)

        val use = actionButton(if (active) "Active" else "Use")
        use.isEnabled = !active
        use.setOnClickListener {
            PlaylistStore.setActiveSource(this, source.id)
            EpgStore.getInstance().reset()
            Toast.makeText(this, "Active playlist: ${source.name}", Toast.LENGTH_SHORT).show()
            renderSources()
        }
        val refresh = actionButton("Refresh")
        refresh.setOnClickListener { refreshSource(source) }
        val remove = actionButton("Remove")
        remove.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Remove playlist?")
                .setMessage("Remove ${source.name} and its downloaded cache?")
                .setNegativeButton("Keep", null)
                .setPositiveButton("Remove") { _, _ ->
                    PlaylistStore.removeSource(this, source.id)
                    EpgStore.getInstance().reset()
                    renderSources()
                }
                .show()
        }
        addAction(actions, use)
        addAction(actions, refresh)
        addAction(actions, remove)
        return card
    }

    private fun refreshSource(source: PlaylistSource) {
        if (source.url.isEmpty()) {
            status.text = "${source.name} is a local file. Re-import its updated M3U to refresh it."
            return
        }
        status.text = "Refreshing ${source.name}…"
        PlaylistStore.downloadToFile(this, source.url, object : PlaylistStore.Callback {
            override fun onSuccess(count: Int) {
                if (isFinishing()) return
                status.text = "${source.name} refreshed · $count channels"
                renderSources()
            }
            override fun onError(message: String) {
                if (isFinishing()) return
                status.text = "Refresh failed: $message"
            }
        })
    }

    private fun actionButton(text: String): Button {
        val button = Button(this)
        button.text = text
        button.isAllCaps = false
        button.setTextColor(0xFFFFFFFF.toInt())
        button.textSize = 14f
        button.setBackgroundResource(R.drawable.bg_button)
        return button
    }

    private fun addAction(parent: LinearLayout, button: Button) {
        val params = LinearLayout.LayoutParams(0,
            LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        params.setMarginEnd(dp(7))
        parent.addView(button, params)
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density + 0.5f).toInt()
    }
}
