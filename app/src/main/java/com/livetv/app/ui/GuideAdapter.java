package com.livetv.app.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import com.livetv.app.R;
import com.livetv.app.data.EpgStore;
import com.livetv.app.model.Channel;
import com.livetv.app.util.LogoLoader;

import java.util.List;

public class GuideAdapter extends BaseAdapter {
    public interface OnChannelClickListener {
        void onChannelClick(Channel channel, int position);
    }

    private final LayoutInflater inflater;
    private final List<Channel> channels;
    private OnChannelClickListener listener;

    public GuideAdapter(Context context, List<Channel> channels) {
        this.inflater = LayoutInflater.from(context);
        this.channels = channels;
    }

    public void setOnChannelClickListener(OnChannelClickListener listener) {
        this.listener = listener;
    }

    @Override
    public int getCount() {
        return channels == null ? 0 : channels.size();
    }

    @Override
    public Channel getItem(int position) {
        return channels.get(position);
    }

    @Override
    public long getItemId(int position) {
        return position;
    }

    static class Holder {
        ImageView logo;
        TextView name;
        TextView nowText;
        TextView nextText;
        int position = -1;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        Holder holder;
        View view;
        if (convertView == null) {
            view = inflater.inflate(R.layout.item_guide, parent, false);
            holder = new Holder();
            holder.logo = view.findViewById(R.id.logoImage);
            holder.name = view.findViewById(R.id.channelName);
            holder.nowText = view.findViewById(R.id.nowText);
            holder.nextText = view.findViewById(R.id.nextText);
            view.setTag(holder);
        } else {
            view = convertView;
            holder = (Holder) view.getTag();
        }
        holder.position = position;
        view.setOnClickListener(v -> {
            Holder h = (Holder) v.getTag();
            if (listener != null && h != null && h.position >= 0 && h.position < channels.size()) {
                listener.onChannelClick(channels.get(h.position), h.position);
            }
        });
        Channel channel = channels.get(position);
        holder.name.setText(channel.name);
        EpgStore.NowNext nowNext = EpgStore.getInstance().getNowNext(channel);
        if (nowNext != null) {
            holder.nowText.setText(nowNext.nowText);
            holder.nextText.setText(nowNext.nextText);
        } else {
            holder.nowText.setText("Now: --");
            holder.nextText.setText("Next: --");
        }
        LogoLoader.getInstance().load(holder.logo.getContext(), channel.logo, holder.logo);
        return view;
    }
}
