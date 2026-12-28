package com.livetv.app.data;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import java.util.List;

@Dao
public interface ChannelDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(ChannelEntity channel);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insertAll(List<ChannelEntity> channels);

    @Query("DELETE FROM channels")
    void deleteAll();

    @Query("SELECT * FROM channels WHERE is_favorite = 1")
    List<ChannelEntity> getFavorites();

    @Query("SELECT * FROM channels ORDER BY last_watched DESC LIMIT 20")
    List<ChannelEntity> getRecentlyWatched();

    @Query("SELECT * FROM channels WHERE source_id = :sourceId")
    List<ChannelEntity> getBySource(String sourceId);

    @Delete
    void delete(ChannelEntity channel);
}
