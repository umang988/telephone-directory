package com.telephonedirectory.app.ui.importer

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.telephonedirectory.app.data.ContactDao
import com.telephonedirectory.app.data.PhotoStore
import com.telephonedirectory.app.data.displayName
import com.telephonedirectory.app.domain.ImportEntry
import com.telephonedirectory.app.domain.ImportStatus
import com.telephonedirectory.app.domain.NotAContactsFile
import com.telephonedirectory.app.domain.readContacts
import com.telephonedirectory.app.domain.reviewImport
import com.telephonedirectory.app.domain.withNumbers
import com.telephonedirectory.app.ui.edit.toContact
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Where the import has got to. */
sealed interface ImportStage {
    /** Nothing chosen yet: how to get a contacts file, and a button to choose one. */
    data object Start : ImportStage

    data object Reading : ImportStage

    /** The people found, new ones first. */
    class Review(val fileName: String?, val entries: List<ImportEntry>) : ImportStage {
        val newCount = entries.count { it.status == ImportStatus.NEW }
        val moreNumbersCount = entries.count { it.status == ImportStatus.MORE_NUMBERS }
        val duplicateCount = entries.count { it.status == ImportStatus.DUPLICATE }
        val invalidCount = entries.count { it.status == ImportStatus.INVALID }

        /** Everyone who can be ticked: the new ones, the saved ones with more numbers, and the duplicates. */
        val selectable: Set<Int> = entries.indices.filterTo(HashSet()) { entries[it].status != ImportStatus.INVALID }

        /** Ticked to begin with: the new ones and the saved ones with more numbers. */
        val suggested: Set<Int> = entries.indices.filterTo(HashSet()) {
            entries[it].status == ImportStatus.NEW || entries[it].status == ImportStatus.MORE_NUMBERS
        }
    }

    data class Saving(val done: Int, val total: Int) : ImportStage
}

/** What an import did: people [added] to the directory, and saved contacts that got more numbers ([updated]). */
data class ImportResult(val added: Int, val updated: Int) {
    val message: String
        get() {
            fun people(n: Int) = if (n == 1) "1 contact" else "$n contacts"
            return when {
                updated == 0 -> "Imported ${people(added)}"
                added == 0 -> "Added numbers to ${people(updated)}"
                else -> "Imported ${people(added)}, added numbers to ${people(updated)}"
            }
        }
}

/** Bigger than any phone's contacts export, or this app's own, even one full of photos. */
const val MAX_IMPORT_BYTES = 64 * 1024 * 1024

private const val UNREADABLE = "That file could not be read. Choose a .vcf contacts file or a CSV spreadsheet."
private const val TOO_BIG = "That file is too big. A contacts file is usually well under 64 MB."
private const val EMPTY = "No contacts were found in that file. Choose a .vcf contacts file, " +
    "or a CSV spreadsheet with headings such as Name and Mobile in the first row."

/** Reads a contacts file, lets the user choose who to bring in, then saves them. */
class ImportViewModel(
    private val dao: ContactDao,
    private val photos: PhotoStore,
    private val resolver: ContentResolver,
    initial: Uri? = null,
    private val work: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    var stage by mutableStateOf<ImportStage>(ImportStage.Start)
        private set

    /** Indices into the review's entries. */
    var selected by mutableStateOf<Set<Int>>(emptySet())
        private set

    /** What went wrong with the last file or the last save, in words for the user. */
    var problem by mutableStateOf<String?>(null)
        private set

    val busy: Boolean get() = stage == ImportStage.Reading || stage is ImportStage.Saving

    init {
        if (initial != null) open(initial)
    }

    fun open(uri: Uri) {
        if (busy) return
        problem = null
        stage = ImportStage.Reading
        viewModelScope.launch {
            try {
                val review = withContext(work) { load(uri) }
                selected = review.suggested
                stage = review
            } catch (e: CancellationException) {
                throw e
            } catch (e: NotAContactsFile) {
                fail(e.message ?: UNREADABLE)
            } catch (e: Exception) {
                fail(UNREADABLE)
            } catch (e: OutOfMemoryError) {
                fail(TOO_BIG)
            }
        }
    }

    private fun fail(message: String) {
        problem = message
        stage = ImportStage.Start
    }

    private suspend fun load(uri: Uri): ImportStage.Review {
        val bytes = readBytes(uri) ?: throw NotAContactsFile(UNREADABLE)
        val people = readContacts(bytes)
        if (people.isEmpty()) throw NotAContactsFile(EMPTY)
        val existing = dao.observeAll().first()
        return ImportStage.Review(resolver.displayName(uri), reviewImport(people, existing))
    }

    private fun readBytes(uri: Uri): ByteArray? {
        val input = resolver.openInputStream(uri) ?: return null
        return input.use { stream ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                if (out.size() + n > MAX_IMPORT_BYTES) throw NotAContactsFile(TOO_BIG)
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        }
    }

    fun toggle(index: Int) {
        val review = stage as? ImportStage.Review ?: return
        if (index !in review.selectable) return
        selected = if (index in selected) selected - index else selected + index
    }

    /** Ticks everyone who can be imported, or nobody. */
    fun selectAll(all: Boolean) {
        val review = stage as? ImportStage.Review ?: return
        selected = if (all) review.selectable else emptySet()
    }

    /** Saves the people ticked: new ones are added, saved ones get their new numbers. Reports how many of each. */
    fun import(onDone: (ImportResult) -> Unit) {
        val review = stage as? ImportStage.Review ?: return
        val chosen = review.entries.filterIndexed { i, _ -> i in selected }
        if (chosen.isEmpty()) return
        problem = null
        stage = ImportStage.Saving(0, chosen.size)
        viewModelScope.launch {
            val stored = mutableListOf<String>()
            try {
                // Saved contacts are read again, so an edit made since the file was opened is kept.
                val extras = chosen.filter { it.status == ImportStatus.MORE_NUMBERS && it.target != null }
                val saved = extras.map { it.target!!.id }.distinct().associateWith { dao.get(it) }
                val updates = extras.filter { saved[it.target!!.id] != null }
                    .groupBy { it.target!!.id }
                    .map { (id, entries) -> withNumbers(saved.getValue(id)!!, entries.flatMap { it.newNumbers }) }
                // Deleted since: they come in as someone new.
                val additions = chosen.filter { entry -> entry !in extras || saved[entry.target!!.id] == null }
                // No photos are involved here, so these go first: if adding the new people fails, nothing is left over.
                updates.forEach { dao.update(it) }
                val done = chosen.size - additions.size
                stage = ImportStage.Saving(done, chosen.size)
                val contacts = additions.mapIndexed { i, entry ->
                    // A picture that cannot be read is left out; the person still comes in.
                    val photo = entry.contact.photo?.let { photos.import(it) }?.also(stored::add)
                    stage = ImportStage.Saving(done + i + 1, chosen.size)
                    entry.form.copy(photo = photo).toContact(0)
                }
                if (contacts.isNotEmpty()) dao.insertAll(contacts)
                onDone(ImportResult(added = contacts.size, updated = updates.size))
            } catch (e: Throwable) {
                // None of the new people were saved, so none of the photos belong to anyone.
                stored.forEach(photos::delete)
                if (e is CancellationException) throw e
                problem = "The contacts could not be saved. Please try again."
                stage = review
            }
        }
    }
}
