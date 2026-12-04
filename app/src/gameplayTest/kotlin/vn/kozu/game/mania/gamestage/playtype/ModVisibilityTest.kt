package vn.kozu.game.mania.gamestage.playtype

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import vn.kozu.game.mania.gamestage.mods.GameMod
import vn.kozu.game.mania.gamestage.mods.GameMods

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ModVisibilityTest {
    @Test
    fun hiddenAndFlashlightMaskOnlyNoteLayer() {
        fun render(mod: GameMod): android.graphics.Bitmap {
            val image = ImageBitmap(100, 768)
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(image), Size(100f, 768f)) {
                drawRect(Color.Green)
                drawModNotes(GameMods().toggle(mod), 0, 700f, false) { drawRect(Color.Red) }
            }
            return image.asAndroidBitmap()
        }
        val hidden = render(GameMod.HD)
        assertTrue(android.graphics.Color.red(hidden.getPixel(50, 100)) > 200)
        assertTrue(android.graphics.Color.green(hidden.getPixel(50, 700)) > 200)
        val flashlight = render(GameMod.FL)
        assertTrue(android.graphics.Color.red(flashlight.getPixel(50, 384)) > 200)
        assertTrue(android.graphics.Color.green(flashlight.getPixel(50, 100)) > 200)
    }
}
