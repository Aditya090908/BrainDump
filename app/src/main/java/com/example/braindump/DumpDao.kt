package com.example.braindump

import kotlinx.coroutines.flow.Flow
import androidx.room3.Dao
import androidx.room3.Delete
import androidx.room3.Insert
import androidx.room3.Query
import androidx.room3.Update

@Dao
interface DumpDao {

    @Query("SELECT * FROM Dump ORDER BY id DESC")
    fun observeDumps(): Flow<List<Dump>>

    @Query("SELECT * FROM Dump ORDER BY id DESC LIMIT 2")
    fun observeRecent(): Flow<List<Dump>>

    @Query("SELECT EXISTS(SELECT 1 FROM Dump WHERE id = :id)")
    suspend fun exists(id: Int): Boolean

    @Insert
    suspend fun insertDump(dump: Dump): Long

    @Query("SELECT * FROM Dump ORDER BY id DESC")
    suspend fun getAllDumps(): List<Dump>

    @Query("SELECT * FROM Dump WHERE id < :before ORDER BY id DESC LIMIT :limit")
    suspend fun memoryPage(before: Long, limit: Int): List<Dump>

    @Update
    suspend fun updateDump(dump: Dump)

    @Delete
    suspend fun deleteDump(dump: Dump)
}