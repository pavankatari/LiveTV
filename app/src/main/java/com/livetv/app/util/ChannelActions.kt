package com.livetv.app.util

import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.livetv.app.data.EpgStore
import com.livetv.app.data.Favorites
import com.livetv.app.data.HiddenChannels
import com.livetv.app.model.Channel

/** Shared long-press menu for channel rows (home grid + search results). */
object ChannelActions {
    fun showOptions(context: Context, channel: Channel, onWatch: () -> Unit, onChanged: () -> Unit) {
        if (context == null || channel == null) return
        val favorite = Favorites.isFavorite(context, channel)
        val hidden = HiddenChannels.isHidden(context, channel)
        val items = arrayOf(
            "▶  Watch channel",
            if (favorite) "★  Remove from Favorites" else "☆  Add to Favorites",
            "Channel info",
            "Share channel",
            "Copy stream URL",
            if (hidden) "Unhide channel" else "Hide channel"
        )
        AlertDialog.Builder(context)
            .setTitle(channel.name)
            .setItems(items) { _, which ->
                when (which) {
                    0 -> onWatch()
                    1 -> {
                        val added = Favorites.toggle(context, channel)
                        Toast.makeText(
                            context,
                            if (added) "Added to Favorites" else "Removed from Favorites",
                            Toast.LENGTH_SHORT
                        ).show()
                        if (added) onChanged()
                    }
                    2 -> showInfo(context, channel)
                    3 -> share(context, channel)
                    4 -> copyUrl(context, channel)
                    5 -> {
                        val nowHidden = HiddenChannels.toggle(context, channel)
                        Toast.makeText(
                            context,
                            if (nowHidden) "Channel hidden" else "Channel visible again",
                            Toast.LENGTH_SHORT
                        ).show()
                        if (nowHidden) onChanged()
                    }
                }
            }
            .show()
    }

    private fun showInfo(context: Context, channel: Channel) {
        val text = StringBuilder()
        if (channel.group.isNotEmpty()) text.append(channel.group)
        if (channel.sourceName.isNotEmpty()) {
            text.append(if (text.length > 0) " • " else "").append(channel.sourceName)
        }
        val host = try { Uri.parse(channel.url).host } catch (_: Exception) { null }
        if (host != null) {
            text.append(if (text.length > 0) " • " else "").append(host)
        }
        val guide = EpgStore.getInstance().getNowNext(channel)
        if (guide != null) {
            text.append("\n\nNOW\n").append(guide.nowText)
            text.append("\n\nNEXT\n").append(guide.nextText)
        } else {
            text.append("\n\nNo programme guide information for this channel.")
        }
        AlertDialog.Builder(context)
            .setTitle(channel.name)
            .setMessage(text.toString())
            .setPositiveButton("Close", null)
            .show()
    }

    private fun share(context: Context, channel: Channel) {
        val intent = Intent(Intent.ACTION_SEND)
        intent.type = "text/plain"
        intent.putExtra(Intent.EXTRA_SUBJECT, channel.name)
        intent.putExtra(Intent.EXTRA_TEXT, "${channel.name}\n${channel.url}")
        try {
            context.startActivity(Intent.createChooser(intent, "Share channel"))
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, "No app available to share with", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyUrl(context: Context, channel: Channel) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("stream url", channel.url))
        Toast.makeText(context, "Stream URL copied", Toast.LENGTH_SHORT).show()
    }
}
