package com.livetv.app.data;

import com.livetv.app.model.Channel;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class ChannelFilter {
    public static final String MODE_ALL = "all";
    public static final String MODE_FAVORITES = "favorites";
    public static final String MODE_CATEGORY = "category";
    public static final String MODE_SEARCH = "search";

    public static final String CATEGORY_ALL = "All Channels";
    public static final String CATEGORY_FAVORITES = "Favorites";

    private ChannelFilter() {}

    public static List<String> categories(List<Channel> all) {
        List<String> result = new ArrayList<>();
        result.add(CATEGORY_ALL);
        result.add(CATEGORY_FAVORITES);
        Set<String> seen = new LinkedHashSet<>();
        for (Channel channel : all) {
            String group = channel.group == null ? "" : channel.group.trim();
            if (!group.isEmpty() && seen.add(group)) {
                result.add(group);
            }
        }
        return result;
    }

    public static List<Channel> filter(List<Channel> all, String mode, String category,
                                       String query, Set<String> favoriteKeys) {
        List<Channel> result = new ArrayList<>();
        if (MODE_FAVORITES.equals(mode)) {
            for (Channel channel : all) {
                if (favoriteKeys != null && favoriteKeys.contains(Favorites.keyOf(channel))) {
                    result.add(channel);
                }
            }
            return result;
        }
        if (MODE_CATEGORY.equals(mode)) {
            String wanted = category == null ? "" : category.trim();
            for (Channel channel : all) {
                String group = channel.group == null ? "" : channel.group.trim();
                if (group.equals(wanted)) {
                    result.add(channel);
                }
            }
            return result;
        }
        if (MODE_SEARCH.equals(mode)) {
            String q = query == null ? "" : query.trim().toLowerCase(Locale.US);
            for (Channel channel : all) {
                if (q.isEmpty()
                        || channel.name.toLowerCase(Locale.US).contains(q)
                        || channel.group.toLowerCase(Locale.US).contains(q)) {
                    result.add(channel);
                }
            }
            return result;
        }
        result.addAll(all);
        return result;
    }

    public static List<Channel> forCategorySelection(List<Channel> all, String selection,
                                                     Set<String> favoriteKeys) {
        if (CATEGORY_FAVORITES.equals(selection)) {
            return filter(all, MODE_FAVORITES, null, null, favoriteKeys);
        }
        if (selection == null || CATEGORY_ALL.equals(selection)) {
            return filter(all, MODE_ALL, null, null, favoriteKeys);
        }
        return filter(all, MODE_CATEGORY, selection, null, favoriteKeys);
    }
}
