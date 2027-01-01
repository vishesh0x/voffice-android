# Store media

`render.js` builds the Play Store images from the Roborazzi screenshots, in English and in every
app language (de-DE, es-ES, fr-FR, hi-IN, id-ID, pt-BR). Captions for all locales live in
`render.js`; both scripts use them.

## English

1. Run `./gradlew :app:testDebugUnitTest -Pshots`.
2. Copy the shots named in `render.js` into `src/`, and copy `app/src/main/res/font/paper_mono.ttf` next to the script.
3. Run `node render.js` (Playwright with Chromium).
4. Copy `out/` into `fastlane/metadata/android/en-US/images/`.

## One locale (example: German)

1. Run `./gradlew :app:testDebugUnitTest --tests '*StorePhoneDe*' --tests '*StoreTabletDe*' -Pshots`.
   The classes are in `app/src/test/java/in/visheshraghuvanshi/voffice/shots/StoreShots.kt`:
   StorePhone/StoreTablet plus De, Es, Fr, Hi, In (Indonesian) or PtBr.
2. Copy `app/build/outputs/roborazzi/StorePhoneDe-*.png` and `StoreTabletDe-*.png` into `src/de-DE/`,
   and copy `app/src/main/res/font/paper_mono.ttf` next to the script.
3. Run `node render.js de-DE`.
4. Copy `out/de-DE/` into `fastlane/metadata/android/de-DE/images/`.

No Chromium? `python3 render.py tools/store-media de-DE` (Pillow only) reads the same shot lists,
captions and feature graphic text from `render.js` and draws the same layout. The 2.3.0 images
were made with it. Keep the captions in `render.js`; both scripts use them.

Hindi captions need Devanagari glyphs, which `paper_mono.ttf` does not have. `render.js` falls
back to a system Noto Sans Devanagari in the browser. `render.py` looks for one in
`/usr/share/fonts/truetype/noto/`; without it, Hindi captions draw as boxes.

Note: the live phone screenshot 8 shows a real camera screen, which Robolectric cannot render.
This pipeline uses the scans list screen for that slot, in every locale.
