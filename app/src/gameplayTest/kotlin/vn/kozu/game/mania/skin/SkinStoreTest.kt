package vn.kozu.game.mania.skin

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SkinStoreTest {
    private lateinit var root: File
    private lateinit var store: SkinStore

    @Before
    fun setUp() {
        root = Files.createTempDirectory("kozu-skin-test").toFile()
        store = SkinStore(root)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun importSelectAndReopen() {
        val skin = store.import(archive("skin.ini" to "[General]\nName: My Skin\n", "mania-note1.png" to "image"), "skin.osk")
        assertEquals("My Skin", skin.name)
        assertNull(store.selectedId())
        store.select(skin.id)
        val reopened = SkinStore(root)
        assertEquals(skin.id, reopened.selectedId())
        assertEquals(listOf(skin), reopened.list())
        reopened.select(null)
        assertNull(SkinStore(root).selectedId())
    }

    @Test
    fun rejectsUnsafeAndInvalidArchivesWithoutInstallingThem() {
        assertThrows(IOException::class.java) {
            store.import(archive("../escape.png" to "bad"), "unsafe.osk")
        }
        assertThrows(IOException::class.java) {
            store.import(ByteArrayInputStream("not a zip".toByteArray()), "invalid.osk")
        }
        assertThrows(IOException::class.java) {
            store.import(archive("Note.png" to "a", "note.PNG" to "b"), "duplicate.osk")
        }
        assertTrue(store.list().isEmpty())
        assertFalse(File(root.parentFile, "escape.png").exists())
    }

    @Test
    fun rejectsUnknownSelection() {
        assertThrows(IOException::class.java) { store.select("not-a-skin") }
        assertNull(store.selectedId())
    }

    @Test
    fun selectedSkinSurvivesGameDataCopy() {
        val skin = store.import(archive("mania-note1.png" to "image"), "sample.osk")
        store.select(skin.id)
        val restoredRoot = Files.createTempDirectory("kozu-skin-restored").toFile()
        try {
            root.copyRecursively(restoredRoot, overwrite = true)
            val restored = SkinStore(restoredRoot)
            assertEquals(skin.id, restored.selectedId())
            assertEquals(listOf(skin), restored.list())
        } finally {
            restoredRoot.deleteRecursively()
        }
    }

    private fun archive(vararg entries: Pair<String, String>): ByteArrayInputStream {
        val output = ByteArrayOutputStream()
        ZipOutputStream(output).use { zip ->
            entries.forEach { (name, value) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(value.toByteArray())
                zip.closeEntry()
            }
        }
        return ByteArrayInputStream(output.toByteArray())
    }
}
