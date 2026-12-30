package com.vedant.dhanora

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "en-rUS-w393dp-h852dp-mdpi")
class VisionBoundaryTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun confirmedOrderReferenceRequiresApprovalOverHttps() {
        val model = System.getenv("DHANORA_TEST_VISION_MODEL").orEmpty()
        assumeTrue(model.isNotBlank())
        val files = listOfNotNull(System.getenv("DHANORA_TEST_ORDER_PDF"), System.getenv("DHANORA_TEST_SCAN"))
        require(files.isNotEmpty())
        val captures = System.getenv("DHANORA_TEST_VISION_CAPTURE_DIR")
        val results = compose.verifyInvoiceVision(
            requireNotNull(System.getenv("DHANORA_TEST_HTTPS_ORIGIN")),
            requireNotNull(System.getenv("DHANORA_TEST_TOKEN")),
            model, files.map(::File)
        ) { index ->
            // Capture the actual Compose dialog with Robolectric native graphics.
            // Legacy graphics still exercise semantics but cannot supply pixels.
            if (captures != null) compose.runOnIdle {
                val view = checkNotNull(ShadowDialog.getLatestDialog().window).decorView
                val frame = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                try {
                    view.draw(Canvas(frame))
                    val name = if (index == 0) "android-pdf.png" else "android-scan.png"
                    File(captures, name).outputStream().use {
                        check(frame.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                } finally {
                    frame.recycle()
                }
            }
        }
        File(requireNotNull(System.getenv("DHANORA_TEST_VISION_REPORT"))).writeText(results.toString(2))
    }
}
