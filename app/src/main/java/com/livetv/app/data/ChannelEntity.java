package com.livetv.app.data;

import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

@Entity(tableName = "channels")
public class ChannelEntity {
    @PrimaryKey
    public int id;

    @ColumnInfo(name = "name")
    public String name;

    @ColumnInfo(name = "url")
    public String url;

    @ColumnInfo(name = "logo")
    public String logo;

    @ColumnInfo(name = "group")
    public String group;

    @ColumnInfo(name = "source_id")
    public String sourceId;

    @ColumnInfo(name = "source_name")
    public String sourceName;

    @ColumnInfo(name = "is_favorite")
    public int isFavorite;

    @ColumnInfo(name = "last_watched")
    public long lastWatched;
}
