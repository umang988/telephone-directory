package com.telephonedirectory.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.data.PhotoStore
import com.telephonedirectory.app.domain.readContacts
import com.telephonedirectory.app.domain.writeCsv
import com.telephonedirectory.app.domain.writeVCards
import com.telephonedirectory.app.ui.edit.toForm
import com.telephonedirectory.app.ui.importer.ImportViewModel
import com.telephonedirectory.app.ui.settings.ExportFormat
import com.telephonedirectory.app.ui.settings.SettingsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.StringWriter
import java.util.Date
import java.util.GregorianCalendar

/** What export writes, import reads back the same. */
class ContactExportTest {
    private val people = listOf(
        Contact(
            id = 1, name = "Samantha", surname = "Smith", mobile = "+91 98765 43210", email = "samantha@email.com",
            address = "Street 45678, Navrangpura\nNear the lake; gate 2", city = "Ahmedabad",
            nickname = "Sam, the doc", role = "Doctor",
        ),
        Contact(id = 2, name = "રમેશ", surname = "પટેલ", mobile = "98250 11223", role = "Milkman"),
        Contact(id = 3, name = "Shahid", surname = "Shah", mobile = "97277 44556", nickname = "😀 Shahu"),
        Contact(id = 4, name = "Gita", mobile = "99251 33221", address = "\\\\server\\share, back door"),
    )

    private fun forms(list: List<Contact>) = list.map { it.toForm().copy(photo = null) }

    @Test fun aContactsFileReadsBackTheSame() {
        val text = StringWriter().also { writeVCards(people, it) { c -> if (c.id == 1L) byteArrayOf(9, 8, 7) else null } }.toString()
        val back = readContacts(text.toByteArray())
        assertEquals(forms(people), back.map { it.form })
        assertArrayEquals(byteArrayOf(9, 8, 7), back[0].photo)
        assertNull(back[1].photo)
    }

    @Test fun aSpreadsheetReadsBackTheSame() {
        val text = StringWriter().also { writeCsv(people, it) }.toString()
        assertTrue("a byte-order mark tells Excel it is UTF-8", text.startsWith("﻿Name,Surname,Nickname,Role,Mobile,E-mail,Address,City\r\n"))
        assertEquals(forms(people), readContacts(text.toByteArray()).map { it.form })
    }

    @Test fun longLinesAreFoldedWithoutBreakingAnEmoji() {
        val long = "Plot 7, " + "Shanti Niketan Society 😀 ".repeat(12)
        val contact = Contact(id = 1, name = "Kiran", mobile = "98245 33344", address = long.trim())
        val text = StringWriter().also { writeVCards(listOf(contact), it) }.toString()
        val lines = text.split("\r\n")
        assertTrue(lines.all { it.length <= 75 })
        assertTrue(lines.none { it.isNotEmpty() && Character.isHighSurrogate(it.last()) })
        assertEquals(long.trim(), readContacts(text.toByteArray()).single().form.address)
    }

    @Test fun aCellThatLooksLikeAFormulaStaysText() {
        val sneaky = Contact(id = 1, name = "=HYPERLINK(\"http://x\")", mobile = "98245 33344", city = "@Surat")
        val text = StringWriter().also { writeCsv(listOf(sneaky), it) }.toString()
        assertTrue(text.contains("\"'=HYPERLINK(\"\"http://x\"\")\""))
        assertTrue(text.contains(",'@Surat\r\n"))
    }

    @Test fun suggestedFileNamesCarryTheDate() {
        val day = GregorianCalendar(2026, 11, 11).time
        assertEquals("Telephone Directory 2026-12-11.vcf", ExportFormat.VCARD.suggestedName(day))
        assertEquals("Telephone Directory 2026-12-11.csv", ExportFormat.CSV.suggestedName(Date(day.time)))
    }
}

/** Exporting from Settings and importing the file into an empty directory gives back the same people and photos. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ExportFlowTest {
    @get:Rule val tmp = TemporaryFolder()

    private val resolver get() = ApplicationProvider.getApplicationContext<Context>().contentResolver

    private fun photoStore(name: String) = PhotoStore(tmp.newFolder(name), resolver, Dispatchers.Unconfined)

    private fun jpeg(): ByteArray {
        val bitmap = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()
    }

    @Test fun exportThenImportGivesBackTheSameDirectory() = runBlocking {
        val photos = photoStore("photos")
        val picture = photos.import(jpeg())!!
        val source = MemoryDao(
            Contact(id = 1, name = "Samantha", surname = "Smith", mobile = "+91 98765 43210", city = "Ahmedabad", photo = picture),
            Contact(id = 2, name = "Aarav", surname = "Patel", mobile = "98250 11223", role = "Carpenter"),
        )
        val file = tmp.newFile("backup.vcf")
        val settings = SettingsViewModel(source, photos, resolver, Dispatchers.Unconfined)
        settings.export(Uri.fromFile(file), ExportFormat.VCARD)

        val result = settings.result!!
        assertFalse(result.message, result.failed)
        assertTrue(result.message.startsWith("Saved 2 contacts"))
        assertNull(settings.exporting)

        val target = MemoryDao()
        val newPhotos = photoStore("new-photos")
        ImportViewModel(target, newPhotos, resolver, Uri.fromFile(file), Dispatchers.Unconfined).import {}

        // Export goes in directory order: Aarav, then Samantha.
        assertEquals(listOf("Aarav", "Samantha"), target.rows.values.map { it.name })
        assertEquals(
            source.rows.values.sortedBy { it.name }.map { it.toForm().copy(photo = null) },
            target.rows.values.map { it.toForm().copy(photo = null) },
        )
        val copied = target.rows.values.single { it.name == "Samantha" }.photo
        assertNotNull("the photo travels inside the file", copied)
        assertNotNull(newPhotos.bytesOf(copied!!))
    }

    @Test fun aSpreadsheetExportIsWrittenToTheChosenFile() {
        val source = MemoryDao(Contact(id = 1, name = "Ravi", surname = "Kumar", mobile = "98240 22233"))
        val file = tmp.newFile("list.csv")
        val settings = SettingsViewModel(source, photoStore("photos"), resolver, Dispatchers.Unconfined)
        settings.export(Uri.fromFile(file), ExportFormat.CSV)

        assertTrue(settings.result!!.message.startsWith("Saved 1 contact"))
        assertEquals(
            "﻿Name,Surname,Nickname,Role,Mobile,E-mail,Address,City\r\nRavi,Kumar,,,98240 22233,,,\r\n",
            file.readText(),
        )
    }
}
