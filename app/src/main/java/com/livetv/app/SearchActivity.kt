package com.livetv.app

import androidx.activity.ComponentActivity
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.GridView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.data.ChannelFilter
import com.livetv.app.data.Favorites
import com.livetv.app.data.HiddenChannels
import com.livetv.app.data.PlaylistStore
import com.livetv.app.data.Prefs
import com.livetv.app.model.Channel
import com.livetv.app.ui.ChannelAdapter
import com.livetv.app.util.ChannelActions
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray

class SearchActivity : ComponentActivity() {
    private lateinit var resultsGrid: GridView
    private lateinit var searchInput: EditText
    private lateinit var resultCountText: TextView
    private lateinit var historySection: LinearLayout
    private lateinit var historyChips: LinearLayout

    private val allChannels = mutableListOf<Channel>()
    private val filteredChannels = mutableListOf<Channel>()
    private lateinit var adapter: ChannelAdapter
    private var currentQuery = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_search)

        resultsGrid = findViewById(R.id.resultsGrid)
        searchInput = findViewById(R.id.searchInput)
        resultCountText = findViewById(R.id.resultCountText)
        historySection = findViewById(R.id.historySection)
        historyChips = findViewById(R.id.historyChips)
        val btnClearHistory = findViewById<TextView>(R.id.btnClearHistory)
        btnClearHistory?.setOnClickListener {
            saveHistory(mutableListOf())
            renderHistory()
        }
        renderHistory()

        adapter = ChannelAdapter(this, filteredChannels)
        adapter.setOnChannelClickListener(object : ChannelAdapter.OnChannelClickListener {
            override fun onChannelClick(channel: Channel, position: Int) {
                launchPlayer(position)
            }
            override fun onChannelLongClick(channel: Channel, position: Int) {
                if (position !in filteredChannels.indices) return
                ChannelActions.showOptions(this@SearchActivity, channel,
                    { launchPlayer(position) },
                    { applySearch() })
            }
            override fun onFavoriteClick(channel: Channel, position: Int) {
                val added = com.livetv.app.data.Favorites.toggle(this@SearchActivity, channel)
                android.widget.Toast.makeText(this@SearchActivity,
                    if (added) "Added to Favorites" else "Removed from Favorites",
                    android.widget.Toast.LENGTH_SHORT).show()
                adapter.notifyDataSetChanged()
            }
        })
        resultsGrid.adapter = adapter
        applyGridColumnWidth()

        searchInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable) {
                currentQuery = s.toString().trim()
                applySearch()
            }
        })

        searchInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE) {
                recordQuery(currentQuery)
            }
            false
        }

        resultsGrid.setOnItemClickListener { _, _, position, _ -> launchPlayer(position) }

        resultCountText.text = "Loading channels..."
        lifecycleScope.launch {
            val channels = withContext(Dispatchers.IO) { PlaylistStore.loadChannels(this@SearchActivity) }
            if (isFinishing) return@launch
            allChannels.clear()
            allChannels.addAll(channels)
            applySearch()
        }

        searchInput.post { searchInput.requestFocus() }
    }

    private fun launchPlayer(position: Int) {
        if (position !in filteredChannels.indices) return
        recordQuery(currentQuery)
        val intent = Intent(this, PlayerActivity::class.java)
        intent.putExtra(PlayerActivity.EXTRA_MODE, ChannelFilter.MODE_SEARCH)
        intent.putExtra(PlayerActivity.EXTRA_QUERY, currentQuery)
        intent.putExtra(PlayerActivity.EXTRA_INDEX, position)
        startActivity(intent)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyGridColumnWidth()
    }

    private fun applyGridColumnWidth() {
        if (resultsGrid == null) return
        val mode = Prefs.getDeviceMode(this)
        val widthDp = resources.configuration.screenWidthDp
        var columnDp = if ("phone" == mode && widthDp < 600) {
            Math.max(128, Math.min(170, (widthDp - 32) / 2 - 8))
        } else {
            270
        }
        adapter.setRowLayout(!("phone" == mode) || widthDp >= 600)
        resultsGrid.columnWidth = (columnDp * resources.displayMetrics.density).toInt()
    }

    private fun loadHistory(): MutableList<String> {
        val history = mutableListOf<String>()
        try {
            val raw = getSharedPreferences("livetv_prefs", MODE_PRIVATE).getString("search_history", null)
            if (raw != null) {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) history.add(array.optString(i))
            }
        } catch (_: Exception) {}
        return history
    }

    private fun saveHistory(history: List<String>) {
        try {
            val array = JSONArray()
            for (query in history) array.put(query)
            getSharedPreferences("livetv_prefs", MODE_PRIVATE).edit()
                .putString("search_history", array.toString()).apply()
        } catch (_: Exception) {}
    }

    private fun recordQuery(queryText: String?) {
        if (queryText.isNullOrBlank()) return
        val query = queryText.trim()
        if (query.length < 2) return
        val history = loadHistory()
        history.removeAll { entry -> entry.equals(query, ignoreCase = true) }
        history.add(0, query)
        while (history.size > 12) history.removeAt(history.lastIndex)
        saveHistory(history)
        renderHistory()
    }

    private fun renderHistory() {
        if (historyChips == null || historySection == null) return
        historyChips.removeAllViews()
        for (query in loadHistory()) {
            val chip = TextView(this)
            chip.text = query
            chip.textSize = 14f
            chip.setTextColor(0xFFFFFFFF.toInt())
            chip.setPadding(dp(14), dp(8), dp(14), dp(8))
            chip.setBackgroundResource(R.drawable.bg_category_inactive)
            chip.isFocusable = true
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT)
            params.setMarginEnd(dp(7))
            chip.layoutParams = params
            chip.setOnClickListener {
                searchInput.setText(query)
                searchInput.setSelection(query.length)
            }
            historyChips.addView(chip)
        }
        updateHistoryVisibility()
    }

    private fun updateHistoryVisibility() {
        if (historySection == null) return
        val show = currentQuery.isEmpty() && loadHistory().isNotEmpty()
        historySection.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density + 0.5f).toInt()
    }

    private fun applySearch() {
        val result = ChannelFilter.filter(
            allChannels, ChannelFilter.MODE_SEARCH, null, currentQuery, emptySet()).toMutableList()
        result.removeAll { HiddenChannels.isHidden(this, it) }
        filteredChannels.clear()
        filteredChannels.addAll(result)
        adapter.notifyDataSetChanged()
        if (currentQuery.isEmpty()) {
            resultCountText.text = "${filteredChannels.size} channels - start typing to search"
        } else {
            resultCountText.text = "${filteredChannels.size} channels found for \"$currentQuery\""
        }
        updateHistoryVisibility()
    }
}
