package com.livetv.app

import android.app.Activity
import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import com.livetv.app.data.Prefs
import com.livetv.app.data.PlaylistStore
import org.json.JSONArray
import org.json.JSONObject

class CustomGroupsActivity : Activity() {
    private lateinit var listView: ListView
    private lateinit var status: TextView
    private val groups = mutableListOf<GroupItem>()
    private lateinit var adapter: ArrayAdapter<String>

    private data class GroupItem(var id: String, var name: String, var channels: MutableList<String> = mutableListOf())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if ("tv" == Prefs.getDeviceMode(this)) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        setContentView(R.layout.settings_custom_groups)
        listView = findViewById(R.id.groupsList)
        status = findViewById(R.id.settingsStatusText)
        loadGroups()
        findViewById<Button>(R.id.btnAddGroup).setOnClickListener { addGroupDialog(null) }
    }

    private fun loadGroups() {
        groups.clear()
        try {
            val arr = JSONArray(Prefs.getCustomGroups(this))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val g = GroupItem(o.optString("id", "g$i"), o.optString("name", "Group ${i + 1}"), mutableListOf())
                val ch = o.optJSONArray("channels")
                if (ch != null) {
                    for (j in 0 until ch.length()) g.channels.add(ch.optString(j))
                }
                groups.add(g)
            }
        } catch (ignored: Exception) {}
        refreshList()
    }

    private fun refreshList() {
        val names = groups.map { "${it.name}  ·  ${it.channels.size} channels" }
        adapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, names)
        listView.adapter = adapter
        listView.setOnItemClickListener { _, _, position, _ ->
            if (position in groups.indices) editGroupDialog(groups[position])
        }
        listView.setOnItemLongClickListener { _, _, position, _ ->
            if (position in groups.indices) {
                AlertDialog.Builder(this)
                    .setTitle("Delete group?")
                    .setMessage("Remove \"${groups[position].name}\"?")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Delete") { _, _ ->
                        groups.removeAt(position)
                        saveGroups()
                        Toast.makeText(this, "Group deleted", Toast.LENGTH_SHORT).show()
                    }
                    .show()
                true
            } else false
        }
    }

    private fun addGroupDialog(edit: GroupItem?) {
        val input = EditText(this)
        input.hint = "Group name (e.g. Sports, Movies, News)"
        input.setText(edit?.name ?: "")
        input.setSelection(input.text.length)
        AlertDialog.Builder(this)
            .setTitle(if (edit == null) "Add Group" else "Edit Group")
            .setView(input)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                val name = input.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(this, "Enter a name", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                if (edit == null) {
                    val g = GroupItem("g${System.currentTimeMillis()}", name)
                    groups.add(g)
                } else {
                    edit.name = name
                }
                saveGroups()
            }
            .show()
    }

    private fun editGroupDialog(group: GroupItem) {
        val v = layoutInflater.inflate(R.layout.dialog_group_channels, null)
        val nameInput = v.findViewById<EditText>(R.id.groupNameInput)
        val channelList = v.findViewById<ListView>(R.id.groupChannelList)
        nameInput.setText(group.name)

        val allChannels = mutableListOf<String>()
        PlaylistStore.loadChannels(this).forEach { allChannels.add(it.name) }

        val channelAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_multiple_choice, allChannels)
        channelList.adapter = channelAdapter
        channelList.choiceMode = android.widget.ListView.CHOICE_MODE_MULTIPLE
        for (i in allChannels.indices) {
            if (group.channels.contains(allChannels[i])) channelList.setItemChecked(i, true)
        }

        AlertDialog.Builder(this)
            .setTitle("Group Channels")
            .setView(v)
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Save") { _, _ ->
                group.name = nameInput.text.toString().trim()
                if (group.name.isEmpty()) group.name = "Group"
                val selected = mutableListOf<String>()
                for (i in allChannels.indices) {
                    if (channelList.isItemChecked(i)) selected.add(allChannels[i])
                }
                group.channels = selected
                saveGroups()
                Toast.makeText(this, "Group saved: ${group.channels.size} channels", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun saveGroups() {
        try {
            val arr = JSONArray()
            for (g in groups) {
                val o = JSONObject()
                o.put("id", g.id)
                o.put("name", g.name)
                val ch = JSONArray()
                for (c in g.channels) ch.put(c)
                o.put("channels", ch)
                arr.put(o)
            }
            Prefs.setCustomGroups(this, arr.toString())
        } catch (ignored: Exception) {}
        refreshList()
        status.text = "Groups: ${groups.size}"
    }
}
