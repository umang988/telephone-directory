package com.telephonedirectory.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.data.ContactDao
import com.telephonedirectory.app.data.PhotoStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DetailState(val loaded: Boolean = false, val contact: Contact? = null)

class DetailViewModel(private val dao: ContactDao, private val photos: PhotoStore, id: Long) : ViewModel() {
    val state: StateFlow<DetailState> = dao.observe(id)
        .map { DetailState(loaded = true, contact = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailState())

    fun delete(contact: Contact, onDone: () -> Unit) {
        viewModelScope.launch {
            dao.delete(contact)
            contact.photo?.let(photos::delete)
            onDone()
        }
    }
}
