package com.telephonedirectory.app

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.core.app.ApplicationProvider
import com.telephonedirectory.app.data.Contact
import com.telephonedirectory.app.data.ContactDao
import com.telephonedirectory.app.data.PhotoStore
import com.telephonedirectory.app.domain.Field
import com.telephonedirectory.app.ui.detail.DetailViewModel
import com.telephonedirectory.app.ui.edit.EditViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Picking, replacing and removing photos: the right files are kept and nothing is left behind. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class)
class PhotoTest {
    @get:Rule val tmp = TemporaryFolder()

    private lateinit var dir: File
    private lateinit var photos: PhotoStore
    private val dao = FakeDao()

    @Before fun setUp() {
        dir = tmp.newFolder("photos")
        val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
        // Unconfined: imports and deletes finish before the call returns.
        photos = PhotoStore(dir, resolver, Dispatchers.Unconfined)
    }

    /** A picture whose left half is red and right half blue, saved as a JPEG with an EXIF orientation. */
    private fun picture(width: Int, height: Int, orientation: Int = ExifInterface.ORIENTATION_NORMAL): Uri {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawRect(0f, 0f, width / 2f, height.toFloat(), Paint().apply { color = Color.RED })
            drawRect(width / 2f, 0f, width.toFloat(), height.toFloat(), Paint().apply { color = Color.BLUE })
        }
        val file = tmp.newFile()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        if (orientation != ExifInterface.ORIENTATION_NORMAL) {
            ExifInterface(file.path).apply {
                setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                saveAttributes()
            }
        }
        return Uri.fromFile(file)
    }

    private fun stored(): Set<String> = dir.list()!!.toSet()

    private fun isRed(pixel: Int) = Color.red(pixel) > 200 && Color.blue(pixel) < 60
    private fun isBlue(pixel: Int) = Color.blue(pixel) > 200 && Color.red(pixel) < 60

    private fun editor(id: Long? = null): Pair<EditViewModel, ViewModelStore> {
        val owner = ViewModelStore()
        val factory = viewModelFactory { initializer { EditViewModel(dao, photos, id) } }
        return ViewModelProvider(owner, factory)[EditViewModel::class.java] to owner
    }

    private fun savedContact(photo: String?) =
        Contact(id = 1, name = "Samantha", mobile = "+91 98765 43210", photo = photo).also { dao.rows[1] = it }

    @Test fun importCutsASquareTheRightWayUp() = runBlocking {
        // Stored sideways, as phone cameras do: turned a quarter clockwise, the red left half is on top.
        val name = photos.import(picture(1200, 800, ExifInterface.ORIENTATION_ROTATE_90))!!
        val square = BitmapFactory.decodeFile(File(dir, name).path)
        assertEquals(PhotoStore.SIZE, square.width)
        assertEquals(PhotoStore.SIZE, square.height)
        assertTrue(isRed(square.getPixel(256, 40)))
        assertTrue(isBlue(square.getPixel(256, 470)))
    }

    @Test fun aSmallPictureIsNotBlownUp() = runBlocking {
        val name = photos.import(picture(300, 200))!!
        val square = BitmapFactory.decodeFile(File(dir, name).path)
        assertEquals(200, square.width)
        assertEquals(200, square.height)
    }

    @Test fun somethingThatIsNotAPictureIsRefused() = runBlocking {
        val notAPicture = tmp.newFile("notes.jpg").apply { writeText("hello") }
        assertNull(photos.import(Uri.fromFile(notAPicture)))
        assertTrue(stored().isEmpty())
    }

    @Test fun loadReadsAPhotoAtTheSizeShown() = runBlocking {
        val name = photos.import(picture(600, 600))!!
        assertEquals(PhotoStore.SIZE / 4, photos.load(name, 100)!!.width)
        assertNotNull(photos.cached(name, 100))
        assertNull(photos.load("missing.jpg", 100))
    }

    @Test fun closingANewContactWithoutSavingDropsItsPhotos() {
        val (vm, owner) = editor()
        vm.pickedPhoto(picture(600, 600))
        val first = vm.form.photo!!
        vm.pickedPhoto(picture(600, 600))
        val second = vm.form.photo!!
        assertEquals("the first pick is replaced", setOf(second), stored())
        assertTrue(first != second && vm.hasChanges)

        owner.clear()
        assertEquals(emptySet<String>(), stored())
    }

    @Test fun savingANewContactKeepsItsPhoto() {
        val (vm, owner) = editor()
        vm.change(Field.NAME, "Samantha")
        vm.change(Field.MOBILE, "+91 98765 43210")
        vm.pickedPhoto(picture(600, 600))
        var savedId = -1L
        vm.save { savedId = it }
        val photo = dao.rows.getValue(savedId).photo!!
        owner.clear()
        assertEquals(setOf(photo), stored())
    }

    @Test fun savingANewPhotoDeletesTheOldOne() = runBlocking {
        val old = photos.import(picture(600, 600))!!
        savedContact(photo = old)
        val (vm, owner) = editor(1)
        assertEquals(old, vm.form.photo)

        vm.pickedPhoto(picture(600, 600))
        val new = vm.form.photo!!
        assertEquals("the old photo stays until the change is saved", setOf(old, new), stored())
        vm.save {}
        owner.clear()

        assertEquals(new, dao.rows.getValue(1).photo)
        assertEquals(setOf(new), stored())
    }

    @Test fun removingAPhotoThenDiscardingKeepsIt() = runBlocking {
        val old = photos.import(picture(600, 600))!!
        savedContact(photo = old)
        val (vm, owner) = editor(1)
        vm.removePhoto()
        assertNull(vm.form.photo)
        assertTrue(vm.hasChanges)

        owner.clear()
        assertEquals(old, dao.rows.getValue(1).photo)
        assertEquals(setOf(old), stored())
    }

    @Test fun removingAPhotoThenSavingDeletesIt() = runBlocking {
        val old = photos.import(picture(600, 600))!!
        savedContact(photo = old)
        val (vm, owner) = editor(1)
        vm.removePhoto()
        vm.save {}
        owner.clear()

        assertNull(dao.rows.getValue(1).photo)
        assertTrue(stored().isEmpty())
    }

    @Test fun deletingAContactDeletesItsPhoto() = runBlocking {
        val old = photos.import(picture(600, 600))!!
        val contact = savedContact(photo = old)
        var done = false
        DetailViewModel(dao, photos, 1).delete(contact) { done = true }
        assertTrue(done)
        assertTrue(stored().isEmpty())
    }

    @Test fun sweepClearsOnlyOldUnusedPhotos() = runBlocking {
        val used = photos.import(picture(600, 600))!!
        val abandoned = photos.import(picture(600, 600))!!
        val justPicked = photos.import(picture(600, 600))!!
        val start = System.currentTimeMillis()
        File(dir, used).setLastModified(start - 60_000)
        File(dir, abandoned).setLastModified(start - 60_000)
        File(dir, justPicked).setLastModified(start + 1_000)

        photos.sweep(keep = setOf(used), olderThan = start)
        assertEquals(setOf(used, justPicked), stored())
    }

    private class FakeDao : ContactDao {
        val rows = mutableMapOf<Long, Contact>()
        private var next = 1L

        override fun observeAll(): Flow<List<Contact>> = flowOf(rows.values.toList())
        override fun observe(id: Long): Flow<Contact?> = flowOf(rows[id])
        override suspend fun get(id: Long) = rows[id]
        override suspend fun insert(contact: Contact): Long {
            val id = maxOf(next++, (rows.keys.maxOrNull() ?: 0) + 1)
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
}
