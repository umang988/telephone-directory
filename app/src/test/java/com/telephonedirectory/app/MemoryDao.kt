package com.telephonedirectory.app

import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.data.ContactDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** A directory kept in a map. Nothing suspends, so view models using it finish before their calls return. */
class MemoryDao(vararg contacts: Contact) : ContactDao {
    val rows = contacts.associateByTo(linkedMapOf()) { it.id }

    override fun observeAll(): Flow<List<Contact>> = flowOf(rows.values.toList())
    override fun observe(id: Long): Flow<Contact?> = flowOf(rows[id])
    override suspend fun get(id: Long) = rows[id]
    override suspend fun insert(contact: Contact): Long {
        val id = (rows.keys.maxOrNull() ?: 0) + 1
        rows[id] = contact.copy(id = id)
        return id
    }
    override suspend fun insertAll(contacts: List<Contact>) = contacts.map { insert(it) }
    override suspend fun update(contact: Contact) {
        rows[contact.id] = contact
    }
    override suspend fun delete(contact: Contact) {
        rows.remove(contact.id)
    }
    override suspend fun photoNames() = rows.values.mapNotNull { it.photo }
}
