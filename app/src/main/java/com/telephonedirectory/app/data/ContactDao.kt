package com.telephonedirectory.app.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ContactDao {
    @Query("SELECT * FROM contacts")
    fun observeAll(): Flow<List<Contact>>

    @Query("SELECT * FROM contacts WHERE id = :id")
    fun observe(id: Long): Flow<Contact?>

    @Query("SELECT * FROM contacts WHERE id = :id")
    suspend fun get(id: Long): Contact?

    @Insert
    suspend fun insert(contact: Contact): Long

    /** Adds all of [contacts] in one transaction: either every one is saved or none is. */
    @Insert
    suspend fun insertAll(contacts: List<Contact>): List<Long>

    @Update
    suspend fun update(contact: Contact)

    @Delete
    suspend fun delete(contact: Contact)

    @Query("SELECT photo FROM contacts WHERE photo IS NOT NULL")
    suspend fun photoNames(): List<String>
}
