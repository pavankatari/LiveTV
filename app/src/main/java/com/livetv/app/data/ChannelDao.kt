package com.livetv.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface ChannelDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insert(channel: ChannelEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun insertAll(channels: List<ChannelEntity>)

    @Query("DELETE FROM channels")
    fun deleteAll()

    @Query("SELECT * FROM channels WHERE is_favorite = 1")
    fun getFavorites(): List<ChannelEntity>

    @Query("SELECT * FROM channels ORDER BY last_watched DESC LIMIT 20")
    fun getRecentlyWatched(): List<ChannelEntity>

    @Query("SELECT * FROM channels WHERE source_id = :sourceId")
    fun getBySource(sourceId: String): List<ChannelEntity>

    @Delete
    fun delete(channel: ChannelEntity)
}
