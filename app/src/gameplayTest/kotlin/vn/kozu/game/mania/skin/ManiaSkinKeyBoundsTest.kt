package vn.kozu.game.mania.skin

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
class ManiaSkinKeyBoundsTest {
    @Test
    fun trimsTransparentPaddingAroundKeyArtwork() {
        val bitmap = Bitmap.createBitmap(10, 12, Bitmap.Config.ARGB_8888)
        bitmap.setPixel(2, 3, Color.WHITE)
        bitmap.setPixel(7, 8, Color.WHITE)
        assertEquals(Rect(2, 3, 8, 9), ManiaSkin.visibleBounds(bitmap))
    }

    @Test
    fun transparentKeyUsesWholeImage() {
        val bitmap = Bitmap.createBitmap(5, 6, Bitmap.Config.ARGB_8888)
        assertEquals(Rect(0, 0, 5, 6), ManiaSkin.visibleBounds(bitmap))
    }

    @Test
    fun noteAppearanceUsesVisibleWidthAndCenterColor() {
        val bitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        bitmap.setPixel(2, 5, Color.RED)
        bitmap.setPixel(7, 5, Color.RED)
        bitmap.setPixel(5, 5, Color.BLUE)
        val appearance = ManiaSkin.noteAppearance(bitmap)
        assertEquals(Rect(2, 5, 8, 6), appearance.bounds)
        assertEquals(Color.BLUE, appearance.color?.toArgb())
    }

    @Test
    fun noteAppearanceFindsOpaqueColorWhenCenterIsTransparent() {
        val bitmap = Bitmap.createBitmap(7, 7, Bitmap.Config.ARGB_8888)
        bitmap.setPixel(1, 3, Color.RED)
        bitmap.setPixel(3, 4, Color.BLUE)
        val appearance = ManiaSkin.noteAppearance(bitmap)
        assertEquals(Color.BLUE, appearance.color?.toArgb())
        assertEquals(null, ManiaSkin.noteAppearance(Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)).color)
    }
}
