package com.livetv.app.ui

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.ImageView
import android.widget.TextView
import com.livetv.app.R
import com.livetv.app.data.EpgStore
import com.livetv.app.model.Channel
import com.livetv.app.util.LogoLoader

class GuideAdapter(context: Context, private val channels: List<Channel>) : BaseAdapter() {
    interface OnChannelClickListener {
        fun onChannelClick(channel: Channel, position: Int)
    }

    private val inflater = LayoutInflater.from(context)
    private var listener: OnChannelClickListener? = null

    fun setOnChannelClickListener(listener: OnChannelClickListener) {
        this.listener = listener
    }

    override fun getCount(): Int = channels.size

    override fun getItem(position: Int): Channel = channels[position]

    override fun getItemId(position: Int): Long = position.toLong()

    inner class Holder {
        var logo: ImageView? = null
        var name: TextView? = null
        var nowText: TextView? = null
        var nextText: TextView? = null
        var position = -1
    }

    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val view: View
        val holder: Holder
        if (convertView == null) {
            view = inflater.inflate(R.layout.item_guide, parent, false)
            holder = Holder()
            holder.logo = view.findViewById(R.id.logoImage)
            holder.name = view.findViewById(R.id.channelName)
            holder.nowText = view.findViewById(R.id.nowText)
            holder.nextText = view.findViewById(R.id.nextText)
            view.tag = holder
        } else {
            view = convertView
            holder = view.tag as Holder
        }
        holder.position = position
        view.setOnClickListener {
            val h = view.tag as? Holder
            if (listener != null && h != null && h.position in channels.indices) {
                listener!!.onChannelClick(channels[h.position], h.position)
            }
        }
        val channel = channels[position]
        holder.name?.text = channel.name
        val nowNext = EpgStore.getInstance().getNowNext(channel)
        if (nowNext != null) {
            holder.nowText?.text = nowNext.nowText
            holder.nextText?.text = nowNext.nextText
        } else {
            holder.nowText?.text = "Now: --"
            holder.nextText?.text = "Next: --"
        }
        val logo = holder.logo
        if (logo != null) {
            LogoLoader.getInstance().load(logo.context, channel.logo, logo)
        }
        return view
    }
}
