package com.livetv.app.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import com.livetv.app.R
import com.livetv.app.data.EpgStore
import com.livetv.app.data.Favorites
import com.livetv.app.model.Channel
import com.livetv.app.util.LogoLoader

class ChannelAdapter(context: Context, private val channels: MutableList<Channel>) : BaseAdapter() {

    interface OnChannelClickListener {
        fun onChannelClick(channel: Channel, position: Int)
        fun onChannelLongClick(channel: Channel, position: Int)
        fun onFavoriteClick(channel: Channel, position: Int)
    }

    private val inflater = LayoutInflater.from(context)
    private var listener: OnChannelClickListener? = null
    private var rowLayout = false

    fun setOnChannelClickListener(listener: OnChannelClickListener) {
        this.listener = listener
    }

    fun setRowLayout(rowLayout: Boolean) {
        this.rowLayout = rowLayout
    }

    override fun getCount(): Int = channels.size

    override fun getItem(position: Int): Channel = channels[position]

    override fun getItemId(position: Int): Long = position.toLong()

    inner class Holder {
        var logo: ImageView? = null
        var number: TextView? = null
        var name: TextView? = null
        var meta: TextView? = null
        var favorite: TextView? = null
        var progress: ProgressBar? = null
        var position = -1
    }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view: View
        val holder: Holder
        if (convertView == null) {
            view = inflater.inflate(if (rowLayout) R.layout.item_channel_row else R.layout.item_channel, parent, false)
            holder = Holder()
            holder.logo = view.findViewById(R.id.logoImage)
            holder.number = view.findViewById(R.id.channelNumber)
            holder.name = view.findViewById(R.id.channelName)
            holder.meta = view.findViewById(R.id.channelMeta)
            holder.favorite = view.findViewById(R.id.favoriteToggle)
            holder.progress = view.findViewById(R.id.epgProgress)
            view.tag = holder
        } else {
            view = convertView
            holder = view.tag as Holder
        }
        holder.position = position
        // Direct click handling on the item itself: reliable for touch screens,
        // while AbsListView D-pad handling still drives TV remote focus/clicks.
        view.setOnClickListener {
            val h = view.tag as? Holder
            if (listener != null && h != null && h.position in channels.indices) {
                listener!!.onChannelClick(channels[h.position], h.position)
            }
        }
        view.setOnLongClickListener {
            val h = view.tag as? Holder
            if (listener != null && h != null && h.position in channels.indices) {
                listener!!.onChannelLongClick(channels[h.position], h.position)
                true
            } else false
        }
        holder.favorite?.tag = holder
        holder.favorite?.setOnClickListener {
            val tag = it.tag
            val h = tag as? Holder
            if (listener != null && h != null && h.position in channels.indices) {
                listener!!.onFavoriteClick(channels[h.position], h.position)
            }
        }
        val channel = channels[position]
        holder.number?.text = (position + 1).toString()
        holder.name?.text = channel.name
        val favorite = Favorites.isFavorite(view.context, channel)
        holder.favorite?.text = if (favorite) "★" else "☆"
        holder.favorite?.setTextColor(if (favorite)
            view.context.getColor(R.color.gold) else 0xFF9AA6BC.toInt())
        holder.favorite?.contentDescription = if (favorite) "Remove from favorites" else "Add to favorites"
        val nowNext = EpgStore.getInstance().getNowNext(channel)
        var meta = channel.group
        if (nowNext != null && nowNext.programmeTitle.isNotEmpty()) {
            meta = "ON NOW · ${nowNext.programmeTitle} · ${nowNext.minutesLeft} min left"
        }
        if (channel.sourceName.isNotEmpty()) {
            if (meta.isNullOrEmpty()) meta = channel.sourceName
            else meta += "  ·  ${channel.sourceName}"
        }
        holder.meta?.text = meta
        val progress = holder.progress
        if (progress != null && nowNext != null && nowNext.programmeTitle.isNotEmpty()) {
            progress.visibility = View.VISIBLE
            progress.progress = nowNext.progressPercent
        } else {
            progress?.visibility = View.GONE
        }
        val logo = holder.logo
        if (logo != null) {
            LogoLoader.getInstance().load(logo.context, channel.logo, logo)
        }
        return view
    }
}
