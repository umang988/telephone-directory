package com.telephonedirectory.app

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.data.NumberList
import com.telephonedirectory.app.data.PhotoStore
import com.telephonedirectory.app.domain.ContactForm
import com.telephonedirectory.app.domain.Field
import com.telephonedirectory.app.domain.ImportStatus
import com.telephonedirectory.app.domain.ImportedContact
import com.telephonedirectory.app.domain.matches
import com.telephonedirectory.app.domain.readContacts
import com.telephonedirectory.app.domain.reviewImport
import com.telephonedirectory.app.domain.splitNumbers
import com.telephonedirectory.app.domain.writeCsv
import com.telephonedirectory.app.domain.writeVCards
import com.telephonedirectory.app.ui.detail.ContactActions
import com.telephonedirectory.app.ui.detail.DetailContent
import com.telephonedirectory.app.ui.edit.EditViewModel
import com.telephonedirectory.app.ui.edit.toForm
import com.telephonedirectory.app.ui.importer.ImportResult
import com.telephonedirectory.app.ui.importer.ImportStage
import com.telephonedirectory.app.ui.importer.ImportViewModel
import com.telephonedirectory.app.ui.theme.DirectoryTheme
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.StringWriter

/** Reading, writing and finding people who have more than one number. */
class SeveralNumbersTest {
    private fun read(text: String) = readContacts(text.toByteArray()).map { it.form }

    @Test fun everyNumberOnACardComesIn() {
        val vcf = """
            BEGIN:VCARD
            VERSION:2.1
            N:Patel;Aarav;;;
            TEL;HOME:0261 234 5678
            TEL;WORK;FAX:0261 234 9999
            TEL;CELL:+91 98250 11223
            TEL;CELL;PREF:98250 99887
            TEL;CELL:098250 11223
            TEL;PAGER:12345 67890
            END:VCARD
        """.trimIndent()

        val form = read(vcf).single()
        assertEquals("the first mobile is the main number", "+91 98250 11223", form.mobile)
        assertEquals(
            "the same phone written twice comes in once; faxes and pagers stay out",
            listOf("98250 99887", "0261 234 5678"),
            form.otherMobiles,
        )
    }

    @Test fun aSheetWithSeveralNumberColumnsAndCells() {
        val csv = "Name,Mobile,Mobile 2,WhatsApp,Landline,City\n" +
            "Ravi,98240 22233,99887 76655,98240 22233,0281 234 5678,Rajkot\n" +
            "Sunita,\"99099 12121 / 97277 80808\",,,022/2345 6789,\n" +
            "Gita,99251 33221,,,,\n"

        val people = read(csv)
        assertEquals(listOf("98240 22233", "99099 12121", "99251 33221"), people.map { it.mobile })
        assertEquals(listOf("99887 76655", "0281 234 5678"), people[0].otherMobiles)
        assertEquals("a slash after an area code is not a second number", listOf("97277 80808", "022 2345 6789"), people[1].otherMobiles)
        assertEquals(emptyList<String>(), people[2].otherMobiles)
    }

    @Test fun numberedPhoneHeadingsAsOutlookWritesThem() {
        val csv = "First Name,Last Name,Mobile Phone,Home Phone,Home Phone 2,Business Phone,Business Fax\n" +
            "Kiran,Trivedi,98245 33344,0261 222 3333,0261 222 4444,079 2630 1234,079 2630 9999\n"

        val form = read(csv).single()
        assertEquals("98245 33344", form.mobile)
        assertEquals(listOf("0261 222 3333", "0261 222 4444", "079 2630 1234"), form.otherMobiles)
    }

    @Test fun aSheetWithoutHeadingsKeepsEveryNumber() {
        val people = read("Ramesh Milkman,98765 12345,99887 76655\nSunita,99099 12121\n")
        assertEquals(listOf("98765 12345", "99099 12121"), people.map { it.mobile })
        assertEquals(listOf("99887 76655"), people[0].otherMobiles)
    }

    @Test fun splittingAFieldOfNumbers() {
        assertEquals(listOf("98765 43210", "99887 76655"), splitNumbers("98765 43210 ::: 99887 76655"))
        assertEquals(listOf("98765 43210", "99887 76655"), splitNumbers("98765 43210, 99887 76655"))
        assertEquals(listOf("98765 43210", "99887 76655"), splitNumbers("98765 43210 or 99887 76655"))
        assertEquals(listOf("98765 43210", "99887 76655"), splitNumbers("98765 43210/99887 76655"))
        assertEquals(listOf("022/2345 6789"), splitNumbers("022/2345 6789"))
        assertEquals(listOf("tel:+1-555-123-4567;ext=12"), splitNumbers("tel:+1-555-123-4567;ext=12"))
    }

    private val samantha = Contact(
        id = 1, name = "Samantha", surname = "Smith", mobile = "+91 98765 43210",
        otherMobiles = listOf("079 2630 1234", "98250 99887"), city = "Ahmedabad",
    )

    @Test fun aContactsFileAndASheetKeepEveryNumber() {
        val ravi = Contact(id = 2, name = "Ravi", mobile = "98240 22233")
        val vcf = StringWriter().also { writeVCards(listOf(samantha, ravi), it) }.toString()
        assertTrue(vcf.contains("TEL;TYPE=CELL:+91 98765 43210\r\nTEL;TYPE=CELL:079 2630 1234\r\nTEL;TYPE=CELL:98250 99887\r\n"))
        assertEquals(listOf(samantha.toForm(), ravi.toForm()), readContacts(vcf.toByteArray()).map { it.form })

        val csv = StringWriter().also { writeCsv(listOf(samantha, ravi), it) }.toString()
        assertTrue(csv.startsWith("﻿Name,Surname,Nickname,Role,Mobile,Mobile 2,Mobile 3,E-mail,Address,City\r\n"))
        assertTrue(csv.contains("\r\nRavi,,,,98240 22233,,,,,\r\n"))
        assertEquals(listOf(samantha.toForm(), ravi.toForm()), readContacts(csv.toByteArray()).map { it.form })
    }

    @Test fun searchFindsEveryNumber() {
        assertTrue(matches(samantha, "2630 1234"))
        assertTrue(matches(samantha, "9825099887"))
        assertFalse(matches(samantha, "99887 76655"))
    }

    @Test fun numbersAreStoredOneToALine() {
        val list = NumberList()
        assertEquals("98765 43210\n079 2630 1234", list.toText(listOf("98765 43210", "079 2630 1234")))
        assertEquals(listOf("98765 43210", "079 2630 1234"), list.toNumbers("98765 43210\n079 2630 1234"))
        assertEquals(emptyList<String>(), list.toNumbers(""))
    }

    @Test fun reviewAddsNewNumbersToTheSamePersonOnly() {
        val saved = listOf(
            Contact(id = 1, name = "Samantha", surname = "Smith", mobile = "+91 98765 43210"),
            Contact(id = 2, name = "Ravi", mobile = "98240 22233", otherMobiles = listOf("99887 76655")),
        )
        fun person(name: String, surname: String, vararg numbers: String) = ImportedContact(
            ContactForm(name = name, surname = surname, mobile = numbers.first(), otherMobiles = numbers.drop(1)),
        )
        val entries = reviewImport(
            listOf(
                person("samantha ", "SMITH", "98765 43210", "079 2630 1234"),
                person("Ravi", "", "99887 76655", "98240 22233"),
                person("Ravi's wife", "", "98240 22233", "97277 11111"),
                person("Samantha", "Smith", "079 2630 1234"),
            ),
            saved,
        )
        assertEquals(
            listOf(ImportStatus.MORE_NUMBERS, ImportStatus.DUPLICATE, ImportStatus.DUPLICATE, ImportStatus.DUPLICATE),
            entries.map { it.status },
        )
        assertEquals("samantha ", entries[0].form.name)
        assertEquals(1L, entries[0].target!!.id)
        assertEquals(listOf("079 2630 1234"), entries[0].newNumbers)
        assertEquals("Adds 079 2630 1234 to the saved contact", entries[0].note)
        assertEquals(
            "nothing new for Ravi; someone else sharing Ravi's number is not merged into Ravi; Samantha's second card repeats a number",
            listOf("Already in your directory", "Already in your directory", "Listed twice in this file"),
            entries.drop(1).map { it.note },
        )
    }
}

/** Saving people with several numbers, from the form and from a file. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class SeveralNumbersFlowTest {
    @get:Rule val tmp = TemporaryFolder()

    private val resolver get() = ApplicationProvider.getApplicationContext<Context>().contentResolver
    private fun photos() = PhotoStore(tmp.newFolder(), resolver, Dispatchers.Unconfined)

    @Test fun theFormAddsChecksAndRemovesNumbers() {
        val dao = MemoryDao()
        val vm = EditViewModel(dao, photos(), null)
        vm.change(Field.NAME, "Ravi")
        vm.change(Field.MOBILE, "98240 22233")
        repeat(3) { vm.addMobile() }
        vm.changeOtherMobile(0, "123")
        vm.changeOtherMobile(1, "+91 98240 22233") // the main number again
        vm.changeOtherMobile(2, "99887 76655")
        var saved: Long? = null
        vm.save { saved = it }
        assertNull("a number that is too short stops the save", saved)
        assertEquals(mapOf(0 to "A mobile number has 7 to 15 digits"), vm.otherMobileErrors)

        // The main number goes; the next one moves up and the message stays with its own row.
        vm.removeMobile(0)
        assertEquals(listOf("123", "+91 98240 22233", "99887 76655"), vm.form.mobiles)
        assertEquals("A mobile number has 7 to 15 digits", vm.errors[Field.MOBILE])
        assertEquals(emptyMap<Int, String>(), vm.otherMobileErrors)
        vm.removeMobile(0)
        assertNull(vm.errors[Field.MOBILE])

        vm.addMobile()
        vm.changeOtherMobile(1, "99887 76655")
        vm.addMobile() // left empty
        vm.save { saved = it }
        val contact = dao.rows.getValue(saved!!)
        assertEquals("+91 98240 22233", contact.mobile)
        assertEquals("a number typed twice and an empty row are dropped", listOf("99887 76655"), contact.otherMobiles)

        val edit = EditViewModel(dao, photos(), saved)
        assertEquals(listOf("+91 98240 22233", "99887 76655"), edit.form.mobiles)
        assertFalse(edit.hasChanges)
        edit.addMobile()
        assertFalse(edit.hasChanges)
    }

    @Test fun importAddsNewNumbersToTheSavedContact() {
        val dao = MemoryDao(Contact(id = 1, name = "Samantha", surname = "Smith", mobile = "+91 98765 43210", role = "Doctor"))
        val file = tmp.newFile("contacts.vcf").apply {
            writeText(
                """
                BEGIN:VCARD
                VERSION:3.0
                N:Smith;Samantha;;;
                TEL;TYPE=CELL:98765 43210
                TEL;TYPE=WORK:079 2630 1234
                END:VCARD
                BEGIN:VCARD
                VERSION:3.0
                N:Patel;Aarav;;;
                TEL;TYPE=CELL:98250 11223
                TEL;TYPE=CELL:98250 99887
                END:VCARD
                """.trimIndent(),
            )
        }
        val vm = ImportViewModel(dao, photos(), resolver, initial = Uri.fromFile(file), work = Dispatchers.Unconfined)
        val review = vm.stage as ImportStage.Review
        assertEquals(listOf(ImportStatus.NEW, ImportStatus.MORE_NUMBERS), review.entries.map { it.status })
        assertEquals("both start ticked", setOf(0, 1), vm.selected)

        var result: ImportResult? = null
        vm.import { result = it }
        assertEquals(ImportResult(added = 1, updated = 1), result)
        assertEquals("Imported 1 contact, added numbers to 1 contact", result!!.message)
        assertEquals(2, dao.rows.size)
        val samantha = dao.rows.getValue(1)
        assertEquals("the rest of the saved contact is kept", "Doctor", samantha.role)
        assertEquals(listOf("+91 98765 43210", "079 2630 1234"), samantha.mobiles)
        assertEquals(listOf("98250 11223", "98250 99887"), dao.rows.values.single { it.name == "Aarav" }.mobiles)
    }
}

/** On the contact page, Call and Message ask which number when there is more than one. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class NumberChooserTest {
    @get:Rule val compose = createComposeRule()

    @Test fun callAndMessageAskWhichNumber() {
        val called = mutableListOf<String>()
        val actions = object : ContactActions {
            override fun call(number: String) {
                called += "call $number"
            }
            override fun message(number: String) {
                called += "message $number"
            }
            override fun email(contact: Contact) = Unit
            override fun map(contact: Contact) = Unit
        }
        val ravi = Contact(id = 1, name = "Ravi", mobile = "98240 22233", otherMobiles = listOf("99887 76655"))
        compose.setContent { DirectoryTheme { DetailContent(ravi, actions, {}, {}, {}) } }

        compose.onNodeWithText("Message").performClick()
        compose.onNodeWithText("Message which number?").assertExists()
        // The sheet behind lists the same numbers: pick the one in the dialog.
        compose.onNode(hasText("99887 76655") and hasAnyAncestor(isDialog())).performClick()
        compose.onNodeWithText("Call").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Call which number?").assertDoesNotExist()
        // A number on the sheet calls that number straight away.
        compose.onNodeWithText("98240 22233").performClick()
        assertEquals(listOf("message 99887 76655", "call 98240 22233"), called)
    }
}
