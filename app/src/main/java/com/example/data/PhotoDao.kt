package com.example.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PhotoDao {
    @Query("SELECT * FROM swiped_photos ORDER BY timestamp DESC")
    fun getAllSwipedPhotos(): Flow<List<SwipedPhoto>>

    @Query("SELECT * FROM swiped_photos WHERE uri = :uri LIMIT 1")
    suspend fun getPhotoByUri(uri: String): SwipedPhoto?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(photo: SwipedPhoto)

    @Query("DELETE FROM swiped_photos WHERE uri = :uri")
    suspend fun deleteByUri(uri: String)

    @Query("DELETE FROM swiped_photos")
    suspend fun clearAll()
}
