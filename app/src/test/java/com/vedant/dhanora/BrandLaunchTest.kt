package com.vedant.dhanora

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w393dp-h852dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BrandLaunchTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun lidLiftsAndReturnsBeforeOpeningTheWorkspaceOnce() {
        var openings = 0
        compose.mainClock.autoAdvance = false
        compose.setContent { BrandLaunch { openings++ } }

        compose.mainClock.advanceTimeBy(32)
        val closed = topOfLid()
        compose.mainClock.advanceTimeBy(288)
        assertTrue(topOfLid() < closed)
        assertEquals(0, openings)

        compose.mainClock.advanceTimeBy(800)
        assertEquals(closed, topOfLid())
        assertEquals(1, openings)
    }

    // A static drawable would also complete the timer. Check actual rendered movement.
    private fun topOfLid(): Int = compose.runOnIdle {
        val view = compose.activity.window.decorView
        val frame = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(frame))
        val center = frame.width / 2
        (frame.height / 4 until frame.height / 2).first { y ->
            frame.getPixel(center, y) != frame.getPixel(0, y)
        }
    }
}
