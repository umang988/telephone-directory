package com.telephonedirectory.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.data.PhotoStore
import com.telephonedirectory.app.domain.ContactForm
import com.telephonedirectory.app.domain.ImportStatus
import com.telephonedirectory.app.domain.ImportedContact
import com.telephonedirectory.app.domain.NotAContactsFile
import com.telephonedirectory.app.domain.cleanPhone
import com.telephonedirectory.app.domain.readContacts
import com.telephonedirectory.app.domain.reviewImport
import com.telephonedirectory.app.ui.importer.ImportStage
import com.telephonedirectory.app.ui.importer.ImportViewModel
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64

/** Reading contacts files: vCards as phones and chat apps write them, and CSV sheets. */
class ContactFileTest {
    private fun read(text: String) = readContacts(text.toByteArray()).map { it.form }

    /** Quoted-printable, as Android's Contacts app writes names in other scripts. */
    private fun qp(text: String) = text.toByteArray().joinToString("") { "=%02X".format(it) }

    @Test fun androidExportWithGujaratiNameAndPhoto() {
        val name = qp("પટેલ") + ";" + qp("રમેશ") + ";;;"
        // Android breaks long quoted-printable lines with a trailing "=".
        val brokenName = name.substring(0, 27) + "=\r\n" + name.substring(27)
        val picture = ByteArray(300) { it.toByte() }
        val folded = Base64.getEncoder().encodeToString(picture).chunked(76).joinToString("\r\n  ")
        val vcf = listOf(
            "BEGIN:VCARD",
            "VERSION:2.1",
            "N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:$brokenName",
            "FN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:${qp("રમેશ પટેલ")}",
            "TEL;HOME:0261 2345678",
            "TEL;CELL:+91 98250 11223",
            "PHOTO;ENCODING=BASE64;JPEG:$folded",
            "",
            "END:VCARD",
        ).joinToString("\r\n")

        val person = readContacts(vcf.toByteArray()).single()
        assertEquals("રમેશ", person.form.name)
        assertEquals("પટેલ", person.form.surname)
        assertEquals("the mobile number wins over the home one", "+91 98250 11223", person.form.mobile)
        assertArrayEquals(picture, person.photo)
    }

    @Test fun vCard3WithEscapesTypesAndGroups() {
        val vcf = """
            BEGIN:VCARD
            VERSION:3.0
            FN:Samantha Smith
            N:Smith;Samantha;;Dr.;
            NICKNAME:Sam,Sammy
            item1.EMAIL;TYPE=INTERNET:not-an-email
            EMAIL;TYPE=INTERNET;TYPE=pref:samantha@email.com
            TEL;TYPE=WORK,VOICE:079 2630 1234
            TEL;TYPE=CELL,VOICE:+91-98765-43210
            ADR;TYPE=HOME:;Flat 4;Street 45678\, Navrangpura;Ahmedabad;Gujarat;380009;India
            TITLE:Doctor
            ORG:City Clinic
            PHOTO;VALUE=URI:https://example.com/p.jpg
            END:VCARD
        """.trimIndent()

        val person = readContacts(vcf.toByteArray()).single()
        assertEquals(
            ContactForm(
                name = "Samantha",
                surname = "Smith",
                mobile = "+91-98765-43210",
                email = "samantha@email.com",
                address = "Flat 4, Street 45678, Navrangpura, Gujarat 380009, India",
                city = "Ahmedabad",
                nickname = "Sam",
                role = "Doctor",
                otherMobiles = listOf("079 2630 1234"),
            ),
            person.form,
        )
        assertNull("pictures online are not fetched", person.photo)
    }

    @Test fun vCard4WithTelUriAndDataPhoto() {
        val vcf = """
            BEGIN:VCARD
            VERSION:4.0
            FN:Bhavesh Shah
            TEL;VALUE=uri;TYPE="voice,cell":tel:+91-97277-44556
            PHOTO:data:image/jpeg;base64,AQID
            END:VCARD
        """.trimIndent()

        val person = readContacts(vcf.toByteArray()).single()
        assertEquals("Bhavesh Shah", person.form.name)
        assertEquals("", person.form.surname)
        assertEquals("+91-97277-44556", person.form.mobile)
        assertArrayEquals(byteArrayOf(1, 2, 3), person.photo)
    }

    @Test fun manyCardsAndOddOnes() {
        val vcf = """
            BEGIN:VCARD
            VERSION:3.0
            N:;;;;
            ORG:Sharma Dairy
            TEL:98989 89898
            END:VCARD
            BEGIN:VCARD
            VERSION:3.0
            N:Joshi;;;;
            TEL;TYPE=CELL:94260 11122
            END:VCARD
            BEGIN:VCARD
            VERSION:3.0
            FN:Hetal
            END:VCARD
        """.trimIndent()

        val people = read(vcf)
        assertEquals(3, people.size)
        assertEquals("a business is filed under its name", "Sharma Dairy", people[0].name)
        assertEquals("", people[0].role)
        assertEquals("Joshi", people[1].name)
        assertEquals("", people[1].surname)
        assertEquals("Hetal", people[2].name)
        assertEquals("", people[2].mobile)
    }

    @Test fun googleContactsCsv() {
        val csv = "First Name,Middle Name,Last Name,Nickname,Organization Name,Organization Title," +
            "E-mail 1 - Label,E-mail 1 - Value,Phone 1 - Label,Phone 1 - Value,Phone 2 - Label,Phone 2 - Value," +
            "Address 1 - Label,Address 1 - Formatted,Address 1 - Street,Address 1 - City,Address 1 - PO Box," +
            "Address 1 - Region,Address 1 - Postal Code,Address 1 - Country\n" +
            "Kiran,,Trivedi,,,Electrician,* Home,kiran@example.com,Home,0261 222 3333,Mobile,98245 33344 ::: 98245 00000," +
            "Home,\"Plot 12, Adajan\nSurat\",Plot 12 Adajan,Surat,,Gujarat,395009,India\n"

        assertEquals(
            ContactForm(
                name = "Kiran",
                surname = "Trivedi",
                mobile = "98245 33344",
                email = "kiran@example.com",
                address = "Plot 12 Adajan, Gujarat 395009, India",
                city = "Surat",
                role = "Electrician",
                otherMobiles = listOf("98245 00000", "0261 222 3333"),
            ),
            read(csv).single(),
        )
    }

    @Test fun ownHeadingsWithSemicolonsQuotesAndByteOrderMark() {
        val csv = "﻿Name;Surname;Mobile No.;Address;City\r\n" +
            "Ravi;Kumar;98240 22233;\"Shop 3; Main Road\r\nNear Temple\";Rajkot\r\n" +
            "\"Mansi \"\"Moni\"\"\";Parekh;99099 55566;;\r\n" +
            ";;;;\r\n"

        val people = read(csv)
        assertEquals(2, people.size)
        assertEquals("Ravi", people[0].name)
        assertEquals("Kumar", people[0].surname)
        assertEquals("98240 22233", people[0].mobile)
        assertEquals("Shop 3; Main Road\nNear Temple", people[0].address)
        assertEquals("Rajkot", people[0].city)
        assertEquals("Mansi \"Moni\"", people[1].name)
    }

    @Test fun aSheetWithoutHeadingsIsGuessed() {
        val people = read("Ramesh Milkman,98765 12345\nSunita,sunita@example.com,99887 76655\n")
        assertEquals(listOf("Ramesh Milkman", "Sunita"), people.map { it.name })
        assertEquals(listOf("98765 12345", "99887 76655"), people.map { it.mobile })
        assertEquals("sunita@example.com", people[1].email)
    }

    @Test fun oldWindowsAndUnicodeSpreadsheets() {
        val ansi = readContacts("Name,Mobile\nJosé,9876543210\n".toByteArray(charset("windows-1252")))
        assertEquals("José", ansi.single().form.name)

        val utf16 = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Name\tMobile\r\nAarav\t98250 11223\r\n".toByteArray(Charsets.UTF_16LE)
        assertEquals("98250 11223", readContacts(utf16).single().form.mobile)
    }

    @Test fun anExcelWorkbookIsTurnedAwayWithAHint() {
        try {
            readContacts(byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0, 0))
            fail("a workbook is not a contacts file")
        } catch (e: NotAContactsFile) {
            assertTrue(e.message!!.contains("CSV"))
        }
    }

    @Test fun phoneNumbersAreCleanedUp() {
        assertEquals("+1-555-123-4567", cleanPhone("tel:+1-555-123-4567;ext=12"))
        assertEquals("98765 43210", cleanPhone("૯૮૭૬૫ ૪૩૨૧૦"))
        assertEquals("98765 43210", cleanPhone("98765.43210"))
        assertEquals("+91 (22) 2345 6789", cleanPhone(" +91 (22) 2345/6789 "))
    }

    @Test fun reviewSortsNewDuplicateAndUnusable() {
        val saved = listOf(Contact(id = 1, name = "Samantha", mobile = "+91 98765 43210"))
        fun person(name: String, mobile: String) = ImportedContact(ContactForm(name = name, mobile = mobile))
        val entries = reviewImport(
            listOf(
                person("Sam again", "098765 43210"),
                person("Ananya", "99887 76655"),
                person("Ananya twice", "9988776655"),
                person("", "98250 11223"),
                person("No number", ""),
                person("Short", "12345"),
            ),
            saved,
        )
        assertEquals(
            listOf("Ananya", "Sam again", "Ananya twice", "", "No number", "Short"),
            entries.map { it.form.name },
        )
        assertEquals(
            listOf(null, "Already in your directory", "Listed twice in this file", "No name", "No mobile number", "12345 is not a mobile number"),
            entries.map { it.note },
        )
        assertEquals(
            listOf(ImportStatus.NEW, ImportStatus.DUPLICATE, ImportStatus.DUPLICATE, ImportStatus.INVALID, ImportStatus.INVALID, ImportStatus.INVALID),
            entries.map { it.status },
        )
    }
}

/** Choosing a file, reviewing it and saving: the right people and photos end up in the directory. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class ImportFlowTest {
    @get:Rule val tmp = TemporaryFolder()

    private val dao = MemoryDao()

    private fun photos(dir: File) =
        PhotoStore(dir, ApplicationProvider.getApplicationContext<Context>().contentResolver, Dispatchers.Unconfined)

    private fun viewModel(file: File, photos: PhotoStore) = ImportViewModel(
        dao,
        photos,
        ApplicationProvider.getApplicationContext<Context>().contentResolver,
        initial = Uri.fromFile(file),
        work = Dispatchers.Unconfined,
    )

    private fun jpeg(): String {
        val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        return Base64.getEncoder().encodeToString(out.toByteArray())
    }

    @Test fun importsTheNewPeopleWithTheirPhotos() {
        dao.rows[1] = Contact(id = 1, name = "Samantha", mobile = "+91 98765 43210")
        val file = tmp.newFile("contacts.vcf").apply {
            writeText(
                """
                BEGIN:VCARD
                VERSION:3.0
                N:Patel;Aarav;;;
                TEL;TYPE=CELL:98250 11223
                PHOTO;ENCODING=b;TYPE=JPEG:${jpeg()}
                END:VCARD
                BEGIN:VCARD
                VERSION:3.0
                N:Smith;Sam;;;
                TEL:98765 43210
                END:VCARD
                BEGIN:VCARD
                VERSION:3.0
                N:Iyer;Ananya;;;
                TEL:99887 76655
                PHOTO;ENCODING=b:bm90IGEgcGljdHVyZQ==
                END:VCARD
                """.trimIndent(),
            )
        }
        val photoDir = tmp.newFolder("photos")
        val vm = viewModel(file, photos(photoDir))

        val review = vm.stage as ImportStage.Review
        // On a Windows test machine the file URI keeps its backslashes; on a phone the provider names the file.
        assertTrue(review.fileName!!.endsWith("contacts.vcf"))
        assertEquals(listOf("Aarav", "Ananya", "Sam"), review.entries.map { it.form.name })
        assertEquals("the duplicate starts unticked", setOf(0, 1), vm.selected)

        var imported = -1
        vm.import { imported = it.added }
        assertEquals(2, imported)
        val aarav = dao.rows.values.single { it.name == "Aarav" }
        val ananya = dao.rows.values.single { it.name == "Ananya" }
        assertNotNull(aarav.photo)
        assertTrue(File(photoDir, aarav.photo!!).exists())
        assertNull("a picture that cannot be read is left out", ananya.photo)
        assertEquals(3, dao.rows.size)
    }

    @Test fun aDuplicateCanBeTickedAndImportedAnyway() {
        dao.rows[1] = Contact(id = 1, name = "Samantha", mobile = "98765 43210")
        val file = tmp.newFile("list.csv").apply { writeText("Name,Mobile\nSam,98765 43210\n") }
        val vm = viewModel(file, photos(tmp.newFolder("photos")))

        assertEquals(emptySet<Int>(), vm.selected)
        vm.toggle(0)
        vm.import {}
        assertEquals(2, dao.rows.size)
    }

    @Test fun aFileWithoutContactsSaysSo() {
        val file = tmp.newFile("notes.txt").apply { writeText("Buy milk\nCall the plumber\n") }
        val vm = viewModel(file, photos(tmp.newFolder("photos")))

        assertEquals(ImportStage.Start, vm.stage)
        assertTrue(vm.problem!!.startsWith("No contacts were found"))
    }
}
