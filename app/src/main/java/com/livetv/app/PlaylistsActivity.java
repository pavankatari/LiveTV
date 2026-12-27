package com.livetv.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ActivityInfo;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;

import com.livetv.app.data.EpgStore;
import com.livetv.app.data.PlaylistStore;
import com.livetv.app.data.Prefs;
import com.livetv.app.model.PlaylistSource;

import java.util.List;

public class PlaylistsActivity extends Activity {
    private static final int REQUEST_M3U_FILE = 4102;
    private EditText nameInput;
    private EditText urlInput;
    private EditText epgInput;
    private TextView status;
    private LinearLayout rows;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if ("tv".equals(Prefs.getDeviceMode(this))) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        }
        setContentView(R.layout.activity_playlists);
        nameInput = findViewById(R.id.playlistNameInput);
        urlInput = findViewById(R.id.playlistUrlInput);
        epgInput = findViewById(R.id.playlistEpgInput);
        status = findViewById(R.id.playlistManagerStatus);
        rows = findViewById(R.id.playlistRows);
        findViewById(R.id.btnAddPlaylist).setOnClickListener(v -> addPlaylist());
        findViewById(R.id.btnXtreamPlaylist).setOnClickListener(v -> showXtreamDialog());
        findViewById(R.id.btnImportPlaylist).setOnClickListener(v -> chooseM3uFile());
        renderSources();
    }

    private void chooseM3uFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/x-mpegurl", "audio/mpegurl",
                "application/vnd.apple.mpegurl", "application/x-mpegURL", "text/plain"});
        startActivityForResult(intent, REQUEST_M3U_FILE);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_M3U_FILE || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        String name = displayName(uri);
        status.setText("Importing " + name + "…");
        new Thread(() -> {
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new java.io.IOException("Could not open the selected file.");
                int count = PlaylistStore.importLocalM3u(this, name, uri.toString(), input);
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    EpgStore.getInstance().reset();
                    status.setText(name + " imported · " + count + " channels");
                    renderSources();
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    if (!isFinishing()) status.setText("Import failed: " +
                            (error.getMessage() == null ? "Could not read playlist" : error.getMessage()));
                });
            }
        }).start();
    }

    private String displayName(Uri uri) {
        try (android.database.Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String value = cursor.getString(0);
                if (value != null && !value.trim().isEmpty()) return value;
            }
        } catch (Exception ignored) {}
        return "Local Playlist";
    }

    private void showXtreamDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), 0);
        EditText name = field("Playlist name (optional)", false);
        EditText server = field("Server URL (https://example.com:8080)", false);
        EditText username = field("Username", false);
        EditText password = field("Password", true);
        form.addView(name); form.addView(server); form.addView(username); form.addView(password);
        new AlertDialog.Builder(this).setTitle("Xtream Codes login")
                .setMessage("Use provider credentials you already have. LiveTV creates the playlist and EPG links on this device.")
                .setView(form).setNegativeButton("Cancel", null)
                .setPositiveButton("Connect", (dialog, which) -> {
                    try {
                        PlaylistSource source = PlaylistStore.addXtreamSource(this,
                                name.getText().toString(), server.getText().toString(),
                                username.getText().toString(), password.getText().toString());
                        EpgStore.getInstance().reset();
                        status.setText("Loading " + source.name + "…");
                        renderSources();
                        PlaylistStore.downloadToFile(this, source.url, new PlaylistStore.Callback() {
                            @Override public void onSuccess(int count) {
                                if (isFinishing()) return;
                                status.setText(source.name + " loaded · " + count + " channels");
                                renderSources();
                            }
                            @Override public void onError(String message) {
                                if (!isFinishing()) status.setText("Could not load provider playlist: " + message);
                            }
                        });
                    } catch (Exception error) {
                        status.setText(error.getMessage() == null ? "Could not add provider" : error.getMessage());
                    }
                }).show();
    }

    private EditText field(String hint, boolean password) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint(hint);
        input.setTextColor(0xFFF5F6F8);
        input.setHintTextColor(0xFFA3A9B4);
        input.setBackgroundResource(R.drawable.bg_input);
        input.setPadding(dp(12), dp(9), dp(12), dp(9));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        input.setLayoutParams(params);
        if (password) input.setInputType(android.text.InputType.TYPE_CLASS_TEXT |
                android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);
        else input.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
        return input;
    }

    private void addPlaylist() {
        String url = urlInput.getText() == null ? "" : urlInput.getText().toString().trim();
        String name = nameInput.getText() == null ? "" : nameInput.getText().toString().trim();
        String epg = epgInput.getText() == null ? "" : epgInput.getText().toString().trim();
        if (url.isEmpty()) {
            urlInput.setError("Enter the M3U link");
            return;
        }
        final PlaylistSource source;
        try {
            source = PlaylistStore.addOrUpdateSource(this, name, url, epg);
        } catch (Exception e) {
            status.setText(e.getMessage());
            return;
        }
        EpgStore.getInstance().reset();
        status.setText("Loading " + source.name + "…");
        renderSources();
        PlaylistStore.downloadToFile(this, source.url, new PlaylistStore.Callback() {
            @Override public void onSuccess(int count) {
                if (isFinishing()) return;
                status.setText(source.name + " loaded · " + count + " channels");
                nameInput.setText("");
                urlInput.setText("");
                epgInput.setText("");
                renderSources();
            }
            @Override public void onError(String message) {
                if (isFinishing()) return;
                status.setText("Could not load playlist: " + message);
                renderSources();
            }
        });
    }

    private void renderSources() {
        rows.removeAllViews();
        List<PlaylistSource> sources = PlaylistStore.getSources(this);
        String activeId = PlaylistStore.getActiveSource(this) == null
                ? "" : PlaylistStore.getActiveSource(this).id;
        if (sources.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Add your first playlist above.");
            empty.setTextColor(0xFFA6B2C2);
            empty.setTextSize(16);
            empty.setPadding(8, 18, 8, 18);
            rows.addView(empty);
            return;
        }
        for (PlaylistSource source : sources) {
            rows.addView(sourceCard(source, source.id.equals(activeId)));
        }
    }

    private View sourceCard(PlaylistSource source, boolean active) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(13), dp(16), dp(14));
        card.setBackgroundResource(R.drawable.bg_card);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = dp(10);
        card.setLayoutParams(cardParams);

        TextView title = new TextView(this);
        title.setText(source.name + (active ? "  ·  ACTIVE" : ""));
        title.setTextColor(active ? getColor(R.color.accent) : 0xFFFFFFFF);
        title.setTextSize(19);
        title.setTypeface(null, 1);
        card.addView(title);

        int count = PlaylistStore.loadSourceChannels(this, source.id).size();
        TextView details = new TextView(this);
        String host = source.url.isEmpty() ? "Local file" : Uri.parse(source.url).getHost();
        details.setText(count + " channels" + (host == null ? "" : "  ·  " + host));
        details.setTextColor(0xFFA6B2C2);
        details.setTextSize(14);
        LinearLayout.LayoutParams detailParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        detailParams.topMargin = dp(4);
        card.addView(details, detailParams);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        actionParams.topMargin = dp(10);
        card.addView(actions, actionParams);
        Button use = actionButton(active ? "Active" : "Use");
        use.setEnabled(!active);
        use.setOnClickListener(v -> {
            PlaylistStore.setActiveSource(this, source.id);
            EpgStore.getInstance().reset();
            Toast.makeText(this, "Active playlist: " + source.name, Toast.LENGTH_SHORT).show();
            renderSources();
        });
        Button refresh = actionButton("Refresh");
        refresh.setOnClickListener(v -> refreshSource(source));
        Button remove = actionButton("Remove");
        remove.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Remove playlist?")
                .setMessage("Remove " + source.name + " and its downloaded cache?")
                .setNegativeButton("Keep", null)
                .setPositiveButton("Remove", (dialog, which) -> {
                    PlaylistStore.removeSource(this, source.id);
                    EpgStore.getInstance().reset();
                    renderSources();
                }).show());
        addAction(actions, use);
        addAction(actions, refresh);
        addAction(actions, remove);
        return card;
    }

    private void refreshSource(PlaylistSource source) {
        if (source.url.isEmpty()) {
            status.setText(source.name + " is a local file. Re-import its updated M3U to refresh it.");
            return;
        }
        status.setText("Refreshing " + source.name + "…");
        PlaylistStore.downloadToFile(this, source.url, new PlaylistStore.Callback() {
            @Override public void onSuccess(int count) {
                if (isFinishing()) return;
                status.setText(source.name + " refreshed · " + count + " channels");
                renderSources();
            }
            @Override public void onError(String message) {
                if (isFinishing()) return;
                status.setText("Refresh failed: " + message);
            }
        });
    }

    private Button actionButton(String text) {
        Button button = new Button(this);
        button.setText(text);
        button.setAllCaps(false);
        button.setTextColor(0xFFFFFFFF);
        button.setTextSize(14);
        button.setBackgroundResource(R.drawable.bg_button);
        return button;
    }

    private void addAction(LinearLayout parent, Button button) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        params.setMarginEnd(dp(7));
        parent.addView(button, params);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }
}
