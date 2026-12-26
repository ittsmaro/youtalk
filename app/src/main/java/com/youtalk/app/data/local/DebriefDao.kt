package com.youtalk.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DebriefDao {

    @Query("SELECT * FROM debriefs ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<DebriefEntity>>

    @Query("SELECT * FROM debriefs ORDER BY timestamp DESC LIMIT 1")
    fun observeLatest(): Flow<DebriefEntity?>

    @Query("SELECT * FROM debriefs ORDER BY timestamp DESC LIMIT 1")
    suspend fun latest(): DebriefEntity?

    @Query("SELECT * FROM debriefs WHERE id = :id LIMIT 1")
    suspend fun byId(id: Long): DebriefEntity?

    @Insert
    suspend fun insert(entity: DebriefEntity): Long

    @Query("DELETE FROM debriefs")
    suspend fun clear()

    @Query("SELECT COUNT(*) FROM debriefs")
    suspend fun count(): Int
}
