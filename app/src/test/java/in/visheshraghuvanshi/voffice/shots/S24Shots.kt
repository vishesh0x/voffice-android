package `in`.visheshraghuvanshi.voffice.shots

import org.robolectric.annotation.Config
import androidx.compose.ui.test.*
import com.github.takahirom.roborazzi.captureRoboImage

/** Every screen at the size of a Galaxy S24 at the normal display size (about 384 x 832 dp), where Paper Mono labels were cut. */
@Config(sdk = [36], qualifiers = "w384dp-h832dp-xxhdpi")
class S24Shots : ScreenShots()

/** Phone-size checks for fixes from the 2026-12-22 design review. */
@Config(sdk = [36], qualifiers = "w384dp-h832dp-xxhdpi")
class S24FixShots : ScreenTestBase() {
    @org.junit.Test fun markdownFitsTheScreen() = open("notes.md")
    @org.junit.Test fun documentTitleHasRoom() = open("report.docx")
    @org.junit.Test fun reviewScanKeepsSaveInView() {
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val vm = `in`.visheshraghuvanshi.voffice.ui.ScanViewModel()
        repeat(2) {
            val f = java.io.File.createTempFile("scan", ".jpg")
            android.graphics.Bitmap.createBitmap(600, 800, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
                .compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, f.outputStream())
            vm.pages.add(`in`.visheshraghuvanshi.voffice.ui.ScanPage(f))
        }
        shot("review-scan") { `in`.visheshraghuvanshi.voffice.ui.ScanEditScreen(vm, {}, {}, {}) }
        rule.onNodeWithText(ctx.getString(`in`.visheshraghuvanshi.voffice.R.string.save_as_pdf_count, 2)).assertIsDisplayed()
    }
    @org.junit.Test fun homeListRowsAndPlaces() {
        withRecents()
        shot("home-list") { `in`.visheshraghuvanshi.voffice.ui.AppNav(null, {}) }
        rule.onAllNodesWithText("sales.xlsx", useUnmergedTree = true).onLast().performScrollTo(); settle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/S24FixShots-home-list-rows.png")
    }
}
