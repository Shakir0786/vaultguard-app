package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface VaultNoteDao {
    @Query("SELECT * FROM vault_notes ORDER BY isPinned DESC, updatedAt DESC")
    fun observeAllNotes(): Flow<List<VaultNoteEntity>>

    @Query("SELECT * FROM vault_notes WHERE id = :id")
    suspend fun getNoteById(id: Long): VaultNoteEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNote(note: VaultNoteEntity): Long

    @Update
    suspend fun updateNote(note: VaultNoteEntity)

    @Query("DELETE FROM vault_notes WHERE id = :id")
    suspend fun deleteNoteById(id: Long)
}
