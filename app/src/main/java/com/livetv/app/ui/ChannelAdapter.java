package com.livetv.app.ui;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.livetv.app.R;
import com.livetv.app.data.EpgStore;
import com.livetv.app.data.Favorites;
import com.livetv.app.model.Channel;
import com.livetv.app.util.LogoLoader;

import java.util.List;

public class ChannelAdapter extends BaseAdapter {
    public interface OnChannelClickListener {
        void onChannelClick(Channel channel, int position);
        void onChannelLongClick(Channel channel, int position);
        void onFavoriteClick(Channel channel, int position);
    }

    private final LayoutInflater inflater;
    private final List<Channel> channels;
    private OnChannelClickListener listener;

    public ChannelAdapter(Context context, List<Channel> channels) {
        this.inflater = LayoutInflater.from(context);
        this.channels = channels;
    }

    public void setOnChannelClickListener(OnChannelClickListener listener) {
        this.listener = listener;
    }

    private boolean rowLayout;

    public void setRowLayout(boolean rowLayout) {
        this.rowLayout = rowLayout;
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
        TextView number;
        TextView name;
        TextView meta;
        TextView favorite;
        ProgressBar progress;
        int position = -1;
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        Holder holder;
        View view;
        if (convertView == null) {
            view = inflater.inflate(rowLayout ? R.layout.item_channel_row : R.layout.item_channel, parent, false);
            holder = new Holder();
            holder.logo = view.findViewById(R.id.logoImage);
            holder.number = view.findViewById(R.id.channelNumber);
            holder.name = view.findViewById(R.id.channelName);
            holder.meta = view.findViewById(R.id.channelMeta);
            holder.favorite = view.findViewById(R.id.favoriteToggle);
            holder.progress = view.findViewById(R.id.epgProgress);
            view.setTag(holder);
        } else {
            view = convertView;
            holder = (Holder) view.getTag();
        }
        holder.position = position;
        // Direct click handling on the item itself: reliable for touch screens,
        // while AbsListView D-pad handling still drives TV remote focus/clicks.
        view.setOnClickListener(v -> {
            Holder h = (Holder) v.getTag();
            if (listener != null && h != null && h.position >= 0 && h.position < channels.size()) {
                listener.onChannelClick(channels.get(h.position), h.position);
            }
        });
        view.setOnLongClickListener(v -> {
            Holder h = (Holder) v.getTag();
            if (listener != null && h != null && h.position >= 0 && h.position < channels.size()) {
                listener.onChannelLongClick(channels.get(h.position), h.position);
                return true;
            }
            return false;
        });
        holder.favorite.setTag(holder);
        holder.favorite.setOnClickListener(v -> {
            Object tag = v.getTag();
            Holder h = tag instanceof Holder ? (Holder) tag : null;
            if (listener != null && h != null && h.position >= 0 && h.position < channels.size()) {
                listener.onFavoriteClick(channels.get(h.position), h.position);
            }
        });
        Channel channel = channels.get(position);
        if (holder.number != null) holder.number.setText(String.valueOf(position + 1));
        holder.name.setText(channel.name);
        boolean favorite = Favorites.isFavorite(view.getContext(), channel);
        holder.favorite.setText(favorite ? "★" : "☆");
        holder.favorite.setTextColor(favorite
                ? view.getContext().getColor(R.color.gold) : 0xFF9AA6BC);
        holder.favorite.setContentDescription(favorite ? "Remove from favorites" : "Add to favorites");
        EpgStore.NowNext nowNext = EpgStore.getInstance().getNowNext(channel);
        String meta = channel.group;
        if (nowNext != null && nowNext.programmeTitle != null && !nowNext.programmeTitle.isEmpty()) {
            meta = "ON NOW · " + nowNext.programmeTitle + " · " + nowNext.minutesLeft + " min left";
        }
        if (channel.sourceName != null && !channel.sourceName.isEmpty()) {
            if (meta == null || meta.isEmpty()) meta = channel.sourceName;
            else meta += "  ·  " + channel.sourceName;
        }
        holder.meta.setText(meta);
        if (holder.progress != null) {
            boolean hasProgress = nowNext != null && nowNext.programmeTitle != null
                    && !nowNext.programmeTitle.isEmpty();
            holder.progress.setVisibility(hasProgress ? View.VISIBLE : View.GONE);
            if (hasProgress) holder.progress.setProgress(nowNext.progressPercent);
        }
        LogoLoader.getInstance().load(holder.logo.getContext(), channel.logo, holder.logo);
        return view;
    }
}
