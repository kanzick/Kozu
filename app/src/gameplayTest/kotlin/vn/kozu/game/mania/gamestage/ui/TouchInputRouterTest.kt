package vn.kozu.game.mania.gamestage.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class TouchInputRouterTest {
    @Test
    fun keepsColumnPressedUntilLastPointerReleases() {
        val router = TouchInputRouter(4, 0f, 100f, 0f)
        assertArrayEquals(intArrayOf(0), router.press(1, 50f)!!.pressed)
        assertArrayEquals(intArrayOf(), router.press(2, 50f)!!.pressed)
        assertArrayEquals(intArrayOf(), router.release(1).released)
        assertArrayEquals(intArrayOf(0), router.release(2).released)
    }

    @Test
    fun movingAndReleasingAllUpdatesBothColumns() {
        val router = TouchInputRouter(4, 0f, 100f, 0f)
        assertNotNull(router.press(1, 50f))
        val moved = router.move(1, 150f)
        assertArrayEquals(intArrayOf(0), moved.released)
        assertArrayEquals(intArrayOf(1), moved.pressed)
        assertArrayEquals(intArrayOf(1), router.releaseAll().released)
    }
}
