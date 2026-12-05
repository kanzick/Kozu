package vn.kozu.game.mania.skin

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class SkinStoreTest {
    @get:Rule
    val temporary = TemporaryFolder()

    @Test
    fun acceptsExactlyFiveGibibytesAndRejectsMore() {
        val limit = SkinSizeLimit("Skin")
        limit.add(5L * 1024 * 1024 * 1024 - 1)
        limit.add(1)
        assertThrows(IOException::class.java) { limit.add(1) }
    }

    @Test
    fun importsLargeSkinWithoutBufferingExpandedContents() {
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("large.dat"))
            val chunk = ByteArray(1024 * 1024)
            repeat(129) { zip.write(chunk) }
            zip.closeEntry()
        }
        val store = SkinStore(temporary.root)
        val skin = store.import(ByteArrayInputStream(archive.toByteArray()), "large.osk")
        assertEquals(129L * 1024 * 1024, store.directory(skin.id).resolve("large.dat").length())
    }

    @Test
    fun importsSkinWithMoreThan4096Entries() {
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            repeat(4097) {
                zip.putNextEntry(ZipEntry("file$it"))
                zip.closeEntry()
            }
        }
        val store = SkinStore(temporary.root)
        val skin = store.import(ByteArrayInputStream(archive.toByteArray()), "many.osk")
        assertEquals(4097, store.directory(skin.id).listFiles()!!.size)
    }

    @Test
    fun rejectsUnsafeAndInvalidArchives() {
        val store = SkinStore(temporary.root)
        val archive = ByteArrayOutputStream()
        ZipOutputStream(archive).use { zip ->
            zip.putNextEntry(ZipEntry("../outside"))
            zip.write(1)
            zip.closeEntry()
        }
        assertThrows(IOException::class.java) {
            store.import(ByteArrayInputStream(archive.toByteArray()), "unsafe.osk")
        }
        assertThrows(IOException::class.java) {
            store.import(ByteArrayInputStream(byteArrayOf(1, 2, 3)), "invalid.osk")
        }
        assertEquals(emptyList<SkinRecord>(), store.list())
    }
}
