package com.livetv.app

import androidx.activity.ComponentActivity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.GridView
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.data.ChannelFilter
import com.livetv.app.data.EpgStore
import com.livetv.app.data.Favorites
import com.livetv.app.data.HiddenChannels
import com.livetv.app.data.PlaylistStore
import com.livetv.app.data.Prefs
import com.livetv.app.data.RecentChannels
import com.livetv.app.model.Channel
import com.livetv.app.ui.ChannelAdapter
import com.livetv.app.util.ChannelActions
import com.livetv.app.util.UpdateChecker
import com.livetv.app.util.LogoLoader
import com.livetv.app.work.PlaylistRefreshWorker
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

class MainActivity : ComponentActivity() {
    // Views (null-safe)
    private lateinit var statusText: TextView
    private lateinit var emptyText: TextView
    private lateinit var btnLastChannel: Button
    private lateinit var playlistFilter: Spinner
    private lateinit var channelPreviewPanel: View
    private lateinit var previewLogo: ImageView
    private lateinit var previewChannelName: TextView
    private lateinit var previewChannelMeta: TextView
    private lateinit var previewNowNext: TextView
    private lateinit var btnPreviewWatch: Button

    // Navigation buttons
    private lateinit var btnSearch: Button
    private lateinit var btnGuide: Button
    private lateinit var btnSettings: Button
    private lateinit var btnRefresh: Button
    private lateinit var btnManagePlaylists: Button
    private lateinit var navLive: Button
    private lateinit var navFavorites: Button
    private lateinit var navGuide: Button
    private lateinit var navPlaylists: Button
    private lateinit var btnMovies: Button // Future: Movies button
    private lateinit var btnRandomChannel: Button // Random channel button

    // Data
    private val allChannels = mutableListOf<Channel>()
    private val filteredChannels = mutableListOf<Channel>()
    private val categoryNames = mutableListOf<String>()
    private val sourceNames = mutableListOf<String>()
    private val sourceIds = mutableListOf<String>()

    private lateinit var channelAdapter: ChannelAdapter
    private lateinit var sourceAdapter: ArrayAdapter<String>
    private var selectedSourceId = ""
    private var updatingSourceSpinner = false
    private var selectedCategory = ChannelFilter.CATEGORY_ALL

    // State
    private var startupApplied = false
    private var pendingAutoLastChannel = false
    private var pendingAutoStartupChannel = false
    private var updateChecked = false
    private var loadedPlaylistModified = -1L
    private var loading = false
    private var autoRefreshStarted = false
    private val isTvMode: Boolean
        get() = "tv" == Prefs.getDeviceMode(this)

    // Back button exit confirmation
    private var exitDialogShown = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (isTvMode) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.activity_main_tv)

        initViews()
        setupButtons()
        setupSpinners()
        setupChannelGrid()
        setupPreviewPanel()

        refreshChannelsAsync()
        maybeCheckForUpdates()
        loadEPG()
        PlaylistRefreshWorker.schedule(this)

        // Auto-play last channel for family mode
        if (Prefs.getFamilyMode(this) && Prefs.getFamilyAutoplay(this)) {
            pendingAutoLastChannel = true
        }
    }

    /* ---------- View initialization (null-safe) ---------- */
    private fun initViews() {
        statusText = findViewById(R.id.statusText)
        emptyText = findViewById(R.id.emptyText)
        playlistFilter = findViewById(R.id.playlistFilter)
        btnLastChannel = findViewById(R.id.btnLastChannel)
        channelPreviewPanel = findViewById(R.id.channelPreviewPanel)
        previewLogo = findViewById(R.id.previewLogo)
        previewChannelName = findViewById(R.id.previewChannelName)
        previewChannelMeta = findViewById(R.id.previewChannelMeta)
        previewNowNext = findViewById(R.id.previewNowNext)
        btnPreviewWatch = findViewById(R.id.btnPreviewWatch)

        btnSearch = findViewById(R.id.btnSearch)
        btnGuide = findViewById(R.id.btnGuide)
        btnSettings = findViewById(R.id.btnSettings)
        btnRefresh = findViewById(R.id.btnRefresh)
        btnManagePlaylists = findViewById(R.id.btnManagePlaylists)
        navLive = findViewById(R.id.navLive)
        navFavorites = findViewById(R.id.navFavorites)
        navGuide = findViewById(R.id.navGuide)
        navPlaylists = findViewById(R.id.navPlaylists)
        btnMovies = findViewById(R.id.btnMovies)
        btnRandomChannel = findViewById(R.id.btnRandomChannel)
    }

    /* ---------- Button setup ---------- */
    private fun setupButtons() {
        btnSearch.setOnClickListener { startActivity(Intent(this, SearchActivity::class.java)) }
        btnGuide.setOnClickListener { startActivity(Intent(this, GuideActivity::class.java)) }
        btnSettings.setOnClickListener { openSettings() }
        btnLastChannel.setOnClickListener { openLastChannel() }
        btnRefresh.setOnClickListener { forceRefreshPlaylist() }
        btnManagePlaylists.setOnClickListener { openPlaylists() }
        navLive.setOnClickListener { selectCategory(ChannelFilter.CATEGORY_ALL) }
        navFavorites.setOnClickListener { selectCategory(ChannelFilter.CATEGORY_FAVORITES) }
        navGuide.setOnClickListener { startActivity(Intent(this, GuideActivity::class.java)) }
        navPlaylists.setOnClickListener { openPlaylists() }
        btnMovies.setOnClickListener { openMovies() }
        btnRandomChannel.setOnClickListener { playRandomChannel() }
        btnPreviewWatch.setOnClickListener { playPreviewChannel() }
    }

    private fun setupSpinners() {
        sourceAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, sourceNames)
        sourceAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        playlistFilter.adapter = sourceAdapter
        playlistFilter.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: android.widget.AdapterView<*>, view: View?, position: Int, id: Long) {
                if (!updatingSourceSpinner && position in sourceIds.indices) {
                    selectedSourceId = sourceIds[position]
                    selectedCategory = ChannelFilter.CATEGORY_ALL
                    applyFilter()
                }
            }
            override fun onNothingSelected(parent: android.widget.AdapterView<*>) {}
        }
    }

    private fun setupChannelGrid() {
        channelAdapter = ChannelAdapter(this, filteredChannels)
        channelAdapter.setOnChannelClickListener(object : ChannelAdapter.OnChannelClickListener {
            override fun onChannelClick(channel: Channel, position: Int) {
                if (position in filteredChannels.indices) {
                    startPlayer(position)
                }
            }
            override fun onChannelLongClick(channel: Channel, position: Int) {
                if (position !in filteredChannels.indices) return
                ChannelActions.showOptions(this@MainActivity, channel,
                    { startPlayer(position) },
                    { applyFilter() })
            }
            override fun onFavoriteClick(channel: Channel, position: Int) {
                toggleFavorite(channel)
            }
        })
        channelAdapter.setRowLayout(isTvMode)
    }

    private fun setupPreviewPanel() {
        btnPreviewWatch.setOnClickListener { playPreviewChannel() }
    }

    /* ---------- Navigation helpers ---------- */
    private fun openSettings() {
        if (Prefs.getPinLockSettings(this)) {
            askPin({ startActivity(Intent(this, SettingsActivity::class.java)) }, "Settings")
        } else {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
    }

    private fun openPlaylists() {
        if (Prefs.getPinLockPlaylists(this)) {
            askPin({ startActivity(Intent(this, PlaylistsActivity::class.java)) }, "Playlists")
        } else {
            startActivity(Intent(this, PlaylistsActivity::class.java))
        }
    }

    private fun openMovies() {
        // Future: Movies/Series section
        startActivity(Intent(this, com.livetv.app.movies.MoviesActivity::class.java))
    }

    /* ---------- Lifecycle ---------- */
    override fun onResume() {
        super.onResume()
        refreshSourceFilter()
        maybeCheckForUpdates()
        val modified = PlaylistStore.catalogSignature(this)
        if (loadedPlaylistModified != -1L && modified != loadedPlaylistModified) {
            refreshChannelsAsync()
        } else if (filteredChannels.isNotEmpty()) {
            applyFilter()
        }
        if (isTvMode && filteredChannels.isNotEmpty()) {
            val grid = findViewById<GridView>(R.id.channelGrid)
            if (grid != null && grid.adapter != null) {
                grid.post { grid.requestFocus() }
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
    }

    /* ---------- Channel loading ---------- */
    private fun refreshChannelsAsync() {
        if (loading) return
        loading = true
        setStatus("Loading channels...")
        lifecycleScope.launch {
            try {
                val channels = withContext(Dispatchers.IO) { PlaylistStore.loadChannels(this@MainActivity) }
                    loading = false
                    if (isFinishing) return@launch
                    allChannels.clear()
                    allChannels.addAll(channels)
                    loadedPlaylistModified = PlaylistStore.catalogSignature(this@MainActivity)
                    refreshSourceFilter()
                    categoryNames.clear()
                    categoryNames.addAll(ChannelFilter.categories(allChannels))
                    if (!startupApplied) {
                        startupApplied = true
                        val startupMode = Prefs.getStartupMode(this@MainActivity)
                        when {
                            "last" == startupMode -> pendingAutoLastChannel = true
                            "channel" == startupMode -> pendingAutoStartupChannel = true
                            !"all".equals(startupMode) && Favorites.get(this@MainActivity).isNotEmpty() ->
                                selectedCategory = ChannelFilter.CATEGORY_FAVORITES
                        }
                    }
                    if (!categoryNames.contains(selectedCategory)) {
                        selectedCategory = ChannelFilter.CATEGORY_ALL
                    }
                    applyFilter()
                    val grid = findViewById<GridView>(R.id.channelGrid)
                    if (grid != null) {
                        grid.setSelection(0)
                        grid.requestFocus()
                    }
                    maybeAutoRefreshPlaylist()
                    if (pendingAutoLastChannel) {
                        pendingAutoLastChannel = false
                        openLastChannel()
                    } else if (pendingAutoStartupChannel) {
                        pendingAutoStartupChannel = false
                        openStartupChannel()
                    } else if (Prefs.getFamilyMode(this@MainActivity) && Prefs.getFamilyAutoplay(this@MainActivity)) {
                        openLastChannel()
                    }
            } catch (e: Exception) {
                loading = false
                setStatus("Error loading channels: ${e.message}")
            }
        }
    }

    private fun loadEPG() {
        if (Prefs.getEpgUrl(this).isEmpty()) return
        EpgStore.getInstance().ensureLoaded(this) {
            if (!isFinishing && channelAdapter != null) {
                channelAdapter.notifyDataSetChanged()
            }
        }
    }

    private fun maybeAutoRefreshPlaylist() {
        if (autoRefreshStarted) return
        autoRefreshStarted = true
        val url = Prefs.getM3uUrl(this)
        if (url.isEmpty()) return
        val now = System.currentTimeMillis()
        val modified = PlaylistStore.playlistLastModified(this)
        val stale = modified == 0L || (now - modified) > 24L * 60 * 60 * 1000
        if (!stale) return
        setStatus("Updating playlist...")
        PlaylistStore.downloadToFile(this, url, object : PlaylistStore.Callback {
            override fun onSuccess(channelCount: Int) {
                loadedPlaylistModified = -1L
                refreshChannelsAsync()
            }
            override fun onError(message: String) {
                setStatus("Playlist update failed: $message")
            }
        })
    }

    /* ---------- Filter & UI ---------- */
    private fun applyFilter() {
        val sourceFiltered = allChannels.filter {
            selectedSourceId.isEmpty() || selectedSourceId == it.sourceId
        }
        val favorites = Favorites.get(this)
        val result = ChannelFilter.forCategorySelection(sourceFiltered, selectedCategory, favorites)
            .filterNot { HiddenChannels.isHidden(this, it) }.toMutableList()
        if (Prefs.getKidsMode(this)) {
            try {
                val arr = JSONArray(Prefs.getKidsAllowedGroups(this))
                val allowed = mutableSetOf<String>()
                for (i in 0 until arr.length()) allowed.add(arr.optString(i))
                result.removeAll { channel ->
                    channel.group.isNullOrBlank() || !allowed.contains(channel.group)
                }
            } catch (_: Exception) {}
        }
        filteredChannels.clear()
        filteredChannels.addAll(result)
        channelAdapter.notifyDataSetChanged()
        val grid = findViewById<GridView>(R.id.channelGrid)
        if (grid != null) grid.setSelection(0)
        emptyText.visibility = if (filteredChannels.isEmpty()) View.VISIBLE else View.GONE
        updateStatus()
    }

    private fun refreshSourceFilter() {
        if (playlistFilter == null || sourceAdapter == null) return
        val sources = PlaylistStore.getSources(this)
        val previous = selectedSourceId
        sourceNames.clear()
        sourceIds.clear()
        sourceNames.add("All Playlists")
        sourceIds.add("")
        for (source in sources) {
            sourceNames.add(source.name)
            sourceIds.add(source.id)
        }
        var selected = maxOf(0, sourceIds.indexOf(previous))
        if (previous !in sourceIds) selected = 0
        selectedSourceId = sourceIds[selected]
        updatingSourceSpinner = true
        sourceAdapter.notifyDataSetChanged()
        playlistFilter.setSelection(selected, false)
        updatingSourceSpinner = false
    }

    private fun updateStatus() {
        statusText.text = "${filteredChannels.size} / ${allChannels.size} channels  •  ${PlaylistStore.getSources(this).size} playlists" +
            (if (!PlaylistStore.hasPlaylist(this)) "  •  Add a playlist to get started" else "")
        btnLastChannel.visibility = if (Prefs.getLastChannelUrl(this).isEmpty()) View.GONE else View.VISIBLE
        val lastName = Prefs.getLastChannelName(this)
        if (Prefs.getLastChannelUrl(this).isNotEmpty() && lastName.isNotEmpty()) {
            btnLastChannel.text = "▶  Continue watching  ·  $lastName"
        }
    }

    private fun setStatus(text: String) {
        statusText.text = text
    }

    /* ---------- Playback ---------- */
    private fun startPlayer(positionInFiltered: Int) {
        if (positionInFiltered !in filteredChannels.indices) return
        val channel = filteredChannels[positionInFiltered]
        if (isParentalLocked(channel)) {
            askParentalPin { startPlayerDirect(positionInFiltered) }
            return
        }
        startPlayerDirect(positionInFiltered)
    }

    private fun startPlayerDirect(positionInFiltered: Int) {
        val intent = Intent(this, PlayerActivity::class.java)
        when {
            ChannelFilter.CATEGORY_FAVORITES == selectedCategory ->
                intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_FAVORITES)
            ChannelFilter.CATEGORY_ALL == selectedCategory ->
                intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_ALL)
            else -> {
                intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_CATEGORY)
                intent.putExtra(PlayerActivity.EXTRA_CATEGORY, selectedCategory)
            }
        }
        intent.putExtra(PlayerActivity.EXTRA_INDEX, positionInFiltered)
        intent.putExtra(PlayerActivity.EXTRA_SOURCE_ID, selectedSourceId)
        startActivity(intent)
    }

    private fun playPreviewChannel() {
        val grid = findViewById<GridView>(R.id.channelGrid)
        val pos = if (grid != null) grid.selectedItemPosition else 0
        startPlayer(pos)
    }

    private fun forceRefreshPlaylist() {
        val url = Prefs.getM3uUrl(this)
        if (url.isEmpty()) {
            Toast.makeText(this, "Add a playlist first", Toast.LENGTH_SHORT).show()
            startActivity(Intent(this, PlaylistsActivity::class.java))
            return
        }
        setStatus("Updating playlist...")
        PlaylistStore.downloadToFile(this, url, object : PlaylistStore.Callback {
            override fun onSuccess(channelCount: Int) {
                loadedPlaylistModified = -1L
                Toast.makeText(this@MainActivity, "Playlist updated: $channelCount channels",
                    Toast.LENGTH_SHORT).show()
                refreshChannelsAsync()
            }
            override fun onError(message: String) {
                Toast.makeText(this@MainActivity, "Playlist update failed: $message",
                    Toast.LENGTH_LONG).show()
                updateStatus()
            }
        })
    }

    private fun openLastChannel() {
        val lastUrl = Prefs.getLastChannelUrl(this)
        if (lastUrl.isEmpty()) return
        val lastSourceId = Prefs.getLastChannelSourceId(this)
        for (i in allChannels.indices) {
            if (lastUrl == allChannels[i].url &&
                (lastSourceId.isEmpty() || lastSourceId == allChannels[i].sourceId)) {
                var sourceIndex = 0
                if (lastSourceId.isNotEmpty()) {
                    for (j in 0 until i) {
                        if (lastSourceId == allChannels[j].sourceId) sourceIndex++
                    }
                } else sourceIndex = i
                val intent = Intent(this, PlayerActivity::class.java)
                intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_ALL)
                intent.putExtra(PlayerActivity.EXTRA_INDEX, sourceIndex)
                intent.putExtra(PlayerActivity.EXTRA_SOURCE_ID, allChannels[i].sourceId)
                startActivity(intent)
                return
            }
        }
        Toast.makeText(this, "Last channel is not in the current playlist",
            Toast.LENGTH_SHORT).show()
    }

    private fun openStartupChannel() {
        val url = Prefs.getStartupChannelUrl(this)
        if (url.isEmpty()) return
        val sourceId = Prefs.getStartupChannelSourceId(this)
        for (i in allChannels.indices) {
            val channel = allChannels[i]
            if (url == channel.url &&
                (sourceId.isEmpty() || sourceId == channel.sourceId)) {
                var sourceIndex = i
                if (sourceId.isNotEmpty()) {
                    sourceIndex = 0
                    for (j in 0 until i) {
                        if (sourceId == allChannels[j].sourceId) sourceIndex++
                    }
                }
                val intent = Intent(this, PlayerActivity::class.java)
                intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_ALL)
                intent.putExtra(PlayerActivity.EXTRA_INDEX, sourceIndex)
                intent.putExtra(PlayerActivity.EXTRA_SOURCE_ID, channel.sourceId)
                startActivity(intent)
                return
            }
        }
        Toast.makeText(this, "Startup channel playlist lo ledu", Toast.LENGTH_SHORT).show()
    }

    private fun playRandomChannel() {
        if (filteredChannels.isEmpty()) {
            Toast.makeText(this, "No channels available", Toast.LENGTH_SHORT).show()
            return
        }
        val randomIndex = (Math.random() * filteredChannels.size).toInt()
        startPlayer(randomIndex)
        Toast.makeText(this, "Playing random channel", Toast.LENGTH_SHORT).show()
    }

    /* ---------- Favorites ---------- */
    private fun toggleFavorite(channel: Channel) {
        val nowFavorite = Favorites.toggle(this, channel)
        Toast.makeText(this,
            if (nowFavorite) "Added to Favorites: ${channel.name}"
            else "Removed from Favorites: ${channel.name}",
            Toast.LENGTH_SHORT).show()
        channelAdapter.notifyDataSetChanged()
        if (ChannelFilter.CATEGORY_FAVORITES == selectedCategory) {
            applyFilter()
        }
    }

    private fun selectCategory(category: String) {
        selectedCategory = category
        applyFilter()
        val grid = findViewById<GridView>(R.id.channelGrid)
        if (grid != null) grid.setSelection(0)
    }

    /* ---------- Parental Control ---------- */
    private fun isParentalLocked(channel: Channel): Boolean {
        return try {
            val arr = JSONArray(Prefs.getParentalLocked(this))
            (0 until arr.length()).any { i -> arr.optString(i) == channel.name }
        } catch (_: Exception) {
            false
        }
    }

    private fun askParentalPin(onSuccess: () -> Unit) {
        val input = EditText(this)
        input.hint = "Enter PIN"
        input.inputType = android.text.InputType.TYPE_CLASS_NUMBER or
            android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        input.setFilters(arrayOf(android.text.InputFilter.LengthFilter(4)))
        input.isSingleLine = true
        AlertDialog.Builder(this)
            .setTitle("Parental Control")
            .setMessage("This channel is locked. Enter PIN to watch.")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("OK") { _, _ ->
                val code = input.text.toString().trim()
                if (code == Prefs.getPinCode(this)) {
                    onSuccess()
                } else {
                    Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    private fun askPin(onSuccess: () -> Unit, feature: String) {
        val input = EditText(this)
        input.hint = "Enter PIN"
        input.inputType = android.text.InputType.TYPE_CLASS_NUMBER or
            android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD
        input.setFilters(arrayOf(android.text.InputFilter.LengthFilter(4)))
        input.isSingleLine = true
        AlertDialog.Builder(this)
            .setTitle("PIN Lock")
            .setMessage("Enter PIN to open $feature")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("OK") { _, _ ->
                val code = input.text.toString().trim()
                if (code == Prefs.getPinCode(this)) {
                    onSuccess()
                } else {
                    Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    /* ---------- Update checker ---------- */
    private fun maybeCheckForUpdates() {
        val lastCheck = Prefs.getLastUpdateCheck(this)
        val now = System.currentTimeMillis()
        if (now - lastCheck < 6L * 3600L * 1000L) return
        Prefs.setLastUpdateCheck(this, now)
        lifecycleScope.launch {
            val release = withContext(Dispatchers.IO) {
                try { UpdateChecker.fetchLatestBlocking() } catch (_: Exception) { null }
            }
            if (release != null && UpdateChecker.isNewerVersion(release.versionName) && !isFinishing) {
                UpdateChecker.showUpdateDialog(this@MainActivity, release)
            }
        }
    }

    /* ---------- Back button exit confirmation ---------- */
    override fun onBackPressed() {
        if (exitDialogShown) return
        exitDialogShown = true
        AlertDialog.Builder(this)
            .setTitle("Exit LiveTV?")
            .setMessage("Press Back again to close the app.")
            .setNegativeButton("Cancel") { _, _ -> exitDialogShown = false }
            .setPositiveButton("Exit") { _, _ ->
                exitDialogShown = false
                finishAffinity()
                System.exit(0)
            }
            .setOnDismissListener { exitDialogShown = false }
            .show()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if (keyCode in KeyEvent.KEYCODE_0..KeyEvent.KEYCODE_9) {
            // Number key zapping - handled in PlayerActivity
            return super.onKeyDown(keyCode, event)
        }
        return super.onKeyDown(keyCode, event)
    }
}
