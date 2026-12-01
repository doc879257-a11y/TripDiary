package com.example.mytrip.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.mytrip.model.PlaceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaceDao {

    @Query("SELECT * FROM places_table")
    fun getAllPlaces(): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM places_table WHERE isFavorite = 1")
    fun getFavoritePlaces(): Flow<List<PlaceEntity>>

    @Query("UPDATE places_table SET isFavorite = :isFav WHERE id = :placeId")
    suspend fun updateFavorite(placeId: String, isFav: Boolean)

    @Query("UPDATE places_table SET imageResId = :imageResId WHERE id = :placeId")
    suspend fun updateImageRes(placeId: String, imageResId: Int)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(places: List<PlaceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(places: List<PlaceEntity>)

    @Query("SELECT COUNT(*) FROM places_table")
    suspend fun countPlaces(): Int

    @Query("DELETE FROM places_table")
    suspend fun deleteAll()
}
