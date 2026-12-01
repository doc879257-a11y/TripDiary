package com.example.mytrip.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.mytrip.model.TripEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {

    @Query("SELECT * FROM trips_table ORDER BY id DESC")
    fun getAllTrips(): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips_table WHERE id = :tripId LIMIT 1")
    fun getTripById(tripId: Int): Flow<TripEntity?>

    @Query("SELECT * FROM trips_table WHERE id = :tripId LIMIT 1")
    suspend fun getTripByIdOnce(tripId: Int): TripEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrip(trip: TripEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllTrips(trips: List<TripEntity>)

    @Update
    suspend fun updateTrip(trip: TripEntity)

    @Delete
    suspend fun deleteTrip(trip: TripEntity)

    @Query("SELECT COUNT(*) FROM trips_table")
    suspend fun countTrips(): Int

    @Query("DELETE FROM trips_table")
    suspend fun deleteAll()
}
