package com.livetv.app.util;

import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import com.livetv.app.data.EpgStore;
import com.livetv.app.data.Favorites;
import com.livetv.app.data.HiddenChannels;
import com.livetv.app.model.Channel;

/** Shared long-press menu for channel rows (home grid + search results). */
public final class ChannelActions {
    private ChannelActions() {}

    public static void showOptions(Context context, Channel channel,
                                   Runnable onWatch, Runnable onChanged) {
        if (context == null || channel == null) return;
        boolean favorite = Favorites.isFavorite(context, channel);
        boolean hidden = HiddenChannels.isHidden(context, channel);
        String[] items = {
                "▶  Watch channel",
                favorite ? "★  Remove from Favorites" : "☆  Add to Favorites",
                "Channel info",
                "Share channel",
                "Copy stream URL",
                hidden ? "Unhide channel" : "Hide channel"
        };
        new AlertDialog.Builder(context)
                .setTitle(channel.name)
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        if (onWatch != null) onWatch.run();
                    } else if (which == 1) {
                        boolean added = Favorites.toggle(context, channel);
                        Toast.makeText(context,
                                added ? "Added to Favorites" : "Removed from Favorites",
                                Toast.LENGTH_SHORT).show();
                        if (onChanged != null) onChanged.run();
                    } else if (which == 2) {
                        showInfo(context, channel);
                    } else if (which == 3) {
                        share(context, channel);
                    } else if (which == 4) {
                        copyUrl(context, channel);
                    } else if (which == 5) {
                        boolean nowHidden = HiddenChannels.toggle(context, channel);
                        Toast.makeText(context,
                                nowHidden ? "Channel hidden" : "Channel visible again",
                                Toast.LENGTH_SHORT).show();
                        if (onChanged != null) onChanged.run();
                    }
                })
                .show();
    }

    private static void showInfo(Context context, Channel channel) {
        StringBuilder text = new StringBuilder();
        if (channel.group != null && !channel.group.isEmpty()) {
            text.append(channel.group);
        }
        if (channel.sourceName != null && !channel.sourceName.isEmpty()) {
            text.append(text.length() > 0 ? " • " : "").append(channel.sourceName);
        }
        String host = null;
        try {
            host = Uri.parse(channel.url).getHost();
        } catch (Exception ignored) {
        }
        if (host != null) {
            text.append(text.length() > 0 ? " • " : "").append(host);
        }
        EpgStore.NowNext guide = EpgStore.getInstance().getNowNext(channel);
        if (guide != null) {
            text.append("\n\nNOW\n").append(guide.nowText);
            text.append("\n\nNEXT\n").append(guide.nextText);
        } else {
            text.append("\n\nNo programme guide information for this channel.");
        }
        new AlertDialog.Builder(context)
                .setTitle(channel.name)
                .setMessage(text.toString())
                .setPositiveButton("Close", null)
                .show();
    }

    private static void share(Context context, Channel channel) {
        Intent intent = new Intent(Intent.ACTION_SEND);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_SUBJECT, channel.name);
        intent.putExtra(Intent.EXTRA_TEXT, channel.name + "\n" + channel.url);
        try {
            context.startActivity(Intent.createChooser(intent, "Share channel"));
        } catch (ActivityNotFoundException error) {
            Toast.makeText(context, "No app available to share with",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private static void copyUrl(Context context, Channel channel) {
        ClipboardManager clipboard = (ClipboardManager)
                context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("stream url", channel.url));
            Toast.makeText(context, "Stream URL copied", Toast.LENGTH_SHORT).show();
        }
    }
}
