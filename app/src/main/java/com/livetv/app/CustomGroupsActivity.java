package com.livetv.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.livetv.app.data.Prefs;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class CustomGroupsActivity extends Activity {
    private ListView listView;
    private TextView status;
    private List<GroupItem> groups = new ArrayList<>();
    private ArrayAdapter<String> adapter;

    private static class GroupItem {
        String id, name;
        List<String> channels = new ArrayList<>();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.settings_custom_groups);
        listView = findViewById(R.id.groupsList);
        status = findViewById(R.id.settingsStatusText);
        loadGroups();
        findViewById(R.id.btnAddGroup).setOnClickListener(v -> addGroupDialog(null));
    }

    private void loadGroups() {
        groups.clear();
        try {
            JSONArray arr = new JSONArray(Prefs.getCustomGroups(this));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                GroupItem g = new GroupItem();
                g.id = o.optString("id", "g" + i);
                g.name = o.optString("name", "Group " + (i + 1));
                JSONArray ch = o.optJSONArray("channels");
                if (ch != null) {
                    for (int j = 0; j < ch.length(); j++) g.channels.add(ch.optString(j));
                }
                groups.add(g);
            }
        } catch (Exception ignored) {}
        refreshList();
    }

    private void refreshList() {
        List<String> names = new ArrayList<>();
        for (GroupItem g : groups) names.add(g.name + "  ·  " + g.channels.size() + " channels");
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, names);
        listView.setAdapter(adapter);
        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < groups.size()) editGroupDialog(groups.get(position));
        });
        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < groups.size()) {
                new AlertDialog.Builder(this)
                        .setTitle("Delete group?")
                        .setMessage("Remove \"" + groups.get(position).name + "\"?")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete", (d, w) -> {
                            groups.remove(position);
                            saveGroups();
                            Toast.makeText(this, "Group deleted", Toast.LENGTH_SHORT).show();
                        }).show();
            }
            return true;
        });
    }

    private void addGroupDialog(GroupItem edit) {
        EditText input = new EditText(this);
        input.setHint("Group name (e.g. Sports, Movies, News)");
        input.setText(edit == null ? "" : edit.name);
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(this)
                .setTitle(edit == null ? "Add Group" : "Edit Group")
                .setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) {
                        Toast.makeText(this, "Enter a name", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (edit == null) {
                        GroupItem g = new GroupItem();
                        g.id = "g" + System.currentTimeMillis();
                        g.name = name;
                        groups.add(g);
                    } else {
                        edit.name = name;
                    }
                    saveGroups();
                }).show();
    }

    private void editGroupDialog(GroupItem group) {
        View v = getLayoutInflater().inflate(R.layout.dialog_group_channels, null);
        EditText nameInput = v.findViewById(R.id.groupNameInput);
        ListView channelList = v.findViewById(R.id.groupChannelList);
        nameInput.setText(group.name);

        List<String> allChannels = new ArrayList<>();
        // Collect all unique channel names from playlist
        com.livetv.app.data.PlaylistStore.loadChannels(this).forEach(c -> allChannels.add(c.name));

        ArrayAdapter<String> channelAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_list_item_multiple_choice, allChannels);
        channelList.setAdapter(channelAdapter);
        channelList.setChoiceMode(ListView.CHOICE_MODE_MULTIPLE);
        for (int i = 0; i < allChannels.size(); i++) {
            if (group.channels.contains(allChannels.get(i))) channelList.setItemChecked(i, true);
        }

        new AlertDialog.Builder(this)
                .setTitle("Group Channels")
                .setView(v)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (d, w) -> {
                    group.name = nameInput.getText().toString().trim();
                    if (group.name.isEmpty()) group.name = "Group";
                    List<String> selected = new ArrayList<>();
                    for (int i = 0; i < allChannels.size(); i++) {
                        if (channelList.isItemChecked(i)) selected.add(allChannels.get(i));
                    }
                    group.channels = selected;
                    saveGroups();
                    Toast.makeText(this, "Group saved: " + group.channels.size() + " channels",
                            Toast.LENGTH_SHORT).show();
                }).show();
    }

    private void saveGroups() {
        try {
            JSONArray arr = new JSONArray();
            for (GroupItem g : groups) {
                JSONObject o = new JSONObject();
                o.put("id", g.id);
                o.put("name", g.name);
                JSONArray ch = new JSONArray();
                for (String c : g.channels) ch.put(c);
                o.put("channels", ch);
                arr.put(o);
            }
            Prefs.setCustomGroups(this, arr.toString());
        } catch (Exception ignored) {}
        refreshList();
        status.setText("Groups: " + groups.size());
    }
}
