package `in`.visheshraghuvanshi.voffice.shots

import org.robolectric.annotation.Config

/** Phone held sideways (a 6.3" phone: 915 x 412 dp). */
@Config(sdk = [36], qualifiers = "w915dp-h412dp-land-xxhdpi")
class PhoneLandShots : ScreenShots()

/** A small phone held sideways (740 x 360 dp): medium width, very short. */
@Config(sdk = [36], qualifiers = "w740dp-h360dp-land-xxhdpi")
class SmallLandShots : ScreenShots()

/** A book-style foldable open flat (673 x 841 dp). */
@Config(sdk = [36], qualifiers = "w673dp-h841dp-port-xxhdpi")
class FoldShots : ScreenShots()

/** Largest text (200%). */
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi", fontScale = 2.0f)
class BigFontShots : ScreenShots()

/** Right-to-left (Arabic). */
@Config(sdk = [36], qualifiers = "ar-w412dp-h915dp-xxhdpi")
class RtlShots : ScreenShots()
