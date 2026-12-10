package com.telephonedirectory.app.ui.edit

import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.data.ContactDao
import com.telephonedirectory.app.data.PhotoStore
import com.telephonedirectory.app.domain.ContactForm
import com.telephonedirectory.app.domain.Field
import com.telephonedirectory.app.domain.distinctNumbers
import com.telephonedirectory.app.domain.otherMobileProblems
import com.telephonedirectory.app.domain.phoneKey
import com.telephonedirectory.app.domain.validate
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

fun Contact.toForm() = ContactForm(
    name = name,
    surname = surname,
    mobile = mobile,
    email = email,
    address = address,
    city = city,
    nickname = nickname,
    role = role,
    photo = photo,
    otherMobiles = otherMobiles,
)

fun ContactForm.with(field: Field, value: String): ContactForm = when (field) {
    Field.NAME -> copy(name = value)
    Field.SURNAME -> copy(surname = value)
    Field.NICKNAME -> copy(nickname = value)
    Field.ROLE -> copy(role = value)
    Field.MOBILE -> copy(mobile = value)
    Field.EMAIL -> copy(email = value)
    Field.ADDRESS -> copy(address = value)
    Field.CITY -> copy(city = value)
}

fun ContactForm.toContact(id: Long) = Contact(
    id = id,
    name = name.trim(),
    surname = surname.trim(),
    mobile = mobile.trim(),
    email = email.trim(),
    address = address.trim(),
    city = city.trim(),
    nickname = nickname.trim(),
    role = role.trim(),
    photo = photo,
    // Empty rows are dropped, and a number typed twice (or the same as the main one) is kept once.
    otherMobiles = distinctNumbers(otherMobiles).filter { phoneKey(it) != phoneKey(mobile) },
)

/** Add (id == null) or edit an existing contact. */
class EditViewModel(
    private val dao: ContactDao,
    private val photos: PhotoStore,
    private val id: Long?,
) : ViewModel() {
    val isNew = id == null

    var form by mutableStateOf(ContactForm())
        private set
    var errors by mutableStateOf<Map<Field, String>>(emptyMap())
        private set

    /** Problems with "Mobile 2", "Mobile 3" …, by their place in [ContactForm.otherMobiles]. */
    var otherMobileErrors by mutableStateOf<Map<Int, String>>(emptyMap())
        private set
    var loaded by mutableStateOf(isNew)
        private set

    /** True while a picked picture is being copied in. */
    var photoBusy by mutableStateOf(false)
        private set
    var photoProblem by mutableStateOf<String?>(null)
        private set

    private var original = ContactForm()
    private var saving = false
    private var photoJob: Job? = null

    /** An empty number row on its own is not worth asking about. */
    val hasChanges: Boolean get() = form.copy(otherMobiles = form.otherMobiles.filter { it.isNotBlank() }) != original

    init {
        if (id != null) {
            viewModelScope.launch {
                dao.get(id)?.toForm()?.let {
                    form = it
                    original = it
                }
                loaded = true
            }
        }
    }

    fun change(field: Field, value: String) {
        form = form.with(field, value)
        if (field in errors) errors = errors - field
    }

    /** Typing in "Mobile 2" ([index] 0), "Mobile 3" (1) … */
    fun changeOtherMobile(index: Int, value: String) {
        if (index !in form.otherMobiles.indices) return
        form = form.copy(otherMobiles = form.otherMobiles.toMutableList().also { it[index] = value })
        if (index in otherMobileErrors) otherMobileErrors = otherMobileErrors - index
    }

    /** A new, empty number row under the others. */
    fun addMobile() {
        form = form.copy(otherMobiles = form.otherMobiles + "")
    }

    /** Takes away a number row: [row] 0 is the main mobile, and the next number moves up to take its place. */
    fun removeMobile(row: Int) {
        val rows = form.mobiles
        if (rows.size < 2 || row !in rows.indices) return
        // Each row keeps its own message as the rows below move up.
        val rowErrors = (listOf(errors[Field.MOBILE]) + rows.indices.drop(1).map { otherMobileErrors[it - 1] })
            .toMutableList().apply { removeAt(row) }
        val left = rows.toMutableList().apply { removeAt(row) }
        form = form.copy(mobile = left.first(), otherMobiles = left.drop(1))
        errors = rowErrors.first()?.let { errors + (Field.MOBILE to it) } ?: (errors - Field.MOBILE)
        otherMobileErrors = rowErrors.drop(1).withIndex().mapNotNull { (i, e) -> e?.let { i to it } }.toMap()
    }

    /** The user picked a picture: copy it in and use it as the contact's photo. */
    fun pickedPhoto(uri: Uri) {
        if (photoBusy || saving) return
        photoProblem = null
        photoBusy = true
        photoJob = viewModelScope.launch {
            val name = photos.import(uri)
            if (name != null) setPhoto(name) else photoProblem = "That picture could not be opened. Try another one."
            photoBusy = false
        }
    }

    fun removePhoto() {
        if (photoBusy || saving) return
        photoProblem = null
        setPhoto(null)
    }

    private fun setPhoto(name: String?) {
        dropIfUnsaved(form.photo)
        form = form.copy(photo = name)
    }

    /** Deletes a photo picked during this edit. The photo the contact already had is never touched here. */
    private fun dropIfUnsaved(name: String?) {
        if (name != null && name != original.photo) photos.delete(name)
    }

    /** Validates, then saves and reports the contact's id. */
    fun save(onSaved: (Long) -> Unit) {
        if (saving) return
        errors = validate(form)
        otherMobileErrors = otherMobileProblems(form)
        if (errors.isNotEmpty() || otherMobileErrors.isNotEmpty()) return
        saving = true
        viewModelScope.launch {
            photoJob?.join() // A picture still being copied in is saved with the contact.
            val contact = form.toContact(id ?: 0)
            val savedId = if (id == null) {
                dao.insert(contact)
            } else {
                dao.update(contact)
                id
            }
            // The photo the contact had before has now been replaced or removed.
            original.photo?.takeIf { it != form.photo }?.let(photos::delete)
            original = form
            onSaved(savedId)
        }
    }

    override fun onCleared() {
        // Closed without saving: nobody uses a photo picked here.
        dropIfUnsaved(form.photo)
    }
}
