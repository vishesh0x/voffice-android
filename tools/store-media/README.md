# Store media

`render.js` builds the Play Store images from the Roborazzi screenshots.

1. Run `./gradlew :app:testDebugUnitTest -Pshots`.
2. Copy the shots named in `render.js` into `src/`, and copy `app/src/main/res/font/paper_mono.ttf` next to the script.
3. Run `node render.js` (Playwright with Chromium).
4. Copy `out/` into `fastlane/metadata/android/en-US/images/`.

No Chromium? `python3 render.py tools/store-media` (Pillow only) reads the same shot lists, captions and feature graphic
text from `render.js` and draws the same layout. The 2.3.0 images were made with it. Keep the captions in `render.js`; both
scripts use them.
