package com.livetv.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "channels")
data class ChannelEntity(
    @PrimaryKey
    val id: Int = 0,

    @ColumnInfo(name = "name")
    val name: String = "",

    @ColumnInfo(name = "url")
    val url: String = "",

    @ColumnInfo(name = "logo")
    val logo: String = "",

    @ColumnInfo(name = "group")
    val group: String = "",

    @ColumnInfo(name = "source_id")
    val sourceId: String = "",

    @ColumnInfo(name = "source_name")
    val sourceName: String = "",

    @ColumnInfo(name = "is_favorite")
    val isFavorite: Int = 0,

    @ColumnInfo(name = "last_watched")
    val lastWatched: Long = 0L
)
