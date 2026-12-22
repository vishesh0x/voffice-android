package `in`.visheshraghuvanshi.voffice.shots

import org.robolectric.annotation.Config

/** Every screen at the size of a Galaxy S24 at the normal display size (about 384 x 832 dp), where Paper Mono labels were cut. */
@Config(sdk = [36], qualifiers = "w384dp-h832dp-xxhdpi")
class S24Shots : ScreenShots()

/** Phone-size checks for fixes from the 2026-12-22 design review. */
@Config(sdk = [36], qualifiers = "w384dp-h832dp-xxhdpi")
class S24FixShots : ScreenTestBase() {
    @org.junit.Test fun markdownFitsTheScreen() = open("notes.md")
    @org.junit.Test fun documentTitleHasRoom() = open("report.docx")
}
