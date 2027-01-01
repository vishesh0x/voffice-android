# Voffice

A private office suite for Android: documents, spreadsheets, presentations, PDF tools and a document scanner, all on your device.
No account, no cloud, no ads and **no internet permission**.

[![License: Apache-2.0](https://img.shields.io/badge/license-Apache--2.0-blue)](LICENSE)

* Version 2.5.5 (versionCode 20)
* Download: Google Play (the only store)
* Package: `in.visheshraghuvanshi.voffice` · min SDK 29 · target SDK 37 · compile SDK 37.2
* Built with Kotlin, Jetpack Compose (Material 3 Expressive) and a Rust core

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="160" alt="Home">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="160" alt="A Word file">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="160" alt="PDF tools">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="160" alt="A spreadsheet">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5.png" width="160" alt="Slides">
</p>

The store screenshots are made from the screen tests; see `tools/store-media/README.md`.

## What you can do

| Area | Highlights |
|---|---|
| **Documents** | Fonts, colours, styles and multi-level lists; tables, pictures, links; headers, footers (also different on odd and even pages), footnotes and endnotes, table of contents; columns, watermarks, page colour, different first page; comment threads and tracked changes; compare with an earlier version; web layout and pages side by side; spell check, find and replace, format painter, read aloud; **mail merge** from CSV, Excel or ODS |
| **Sheets** | Formula engine with 553 functions and references across sheets; formatting, merged cells, freeze panes, sort and filter; conditional formatting and data validation; charts |
| **Slides** | Layouts, text boxes, pictures, shapes and tables; bullets, backgrounds, transitions and entrance effects; hide slides, slide numbers, find and replace; presenter view with pen, laser pointer and slide grid |
| **PDF** | Viewer with search, thumbnails and passwords; scroll, single-page and book (two-page) layouts with pinch, double-tap and Ctrl + wheel zoom; a page bar that gets small or hides while you read; long press to select text, then copy it or mark it with a highlight, underline or strike-through; a reading view that reflows the text in a size you choose; add and edit bookmarks and comments; organise, merge, split, extract, insert, rotate and crop pages; draw and sign (signatures you draw or import are kept on the device for the next document), fill forms, redact, watermark, page numbers; compress, protect and unlock, edit properties; PDF to Word, Excel or images; compare two PDFs |
| **Scanner** | Live edge detection with auto-capture (in a batch it waits for the next page, so a page is not taken twice), perspective crop, adaptive clean-paper filters and a whiteboard filter, a file name suggested from the page title, book mode (a photo of an open book becomes its two pages, cut through the spine), ID card copies (both sides on one A4 page at real size), business cards to the new-contact screen, searchable PDFs (on-device text recognition with the bundled ML Kit models for Latin, Devanagari, Chinese, Japanese and Korean) |
| **Everywhere** | Long press or right-click inside a PDF, document, sheet or slide for a menu (copy, paste, highlight, comment and more); phones, tablets, foldables and Chromebooks; keyboard and mouse; light and dark modes; English, Hindi, Spanish, Portuguese (Brazil), French, German and Indonesian |

## Supported formats

| Kind | Open | Save |
|---|---|---|
| PDF | `.pdf` | `.pdf` |
| Documents | `.docx` `.docm` `.doc`¹ `.odt` `.fodt` `.sxw` `.rtf` `.wps` `.html` `.txt` `.md` `.markdown` `.epub`² | `.docx` `.docm` `.odt` `.rtf` `.html` `.txt` `.md` `.pdf` |
| Slides | `.pptx` `.ppt` `.pps` `.pot` `.odp` `.fodp` `.sxi` | `.pptx` `.odp` `.pdf` |
| Sheets | `.xlsx` `.xlsm` `.xlsb` `.xls`¹ `.ods` `.fods` `.sxc` `.csv` `.tsv` `.slk` `.dif` | `.xlsx` `.xlsm` `.ods` `.csv` `.tsv` `.pdf` |
| Images | `.jpg` `.jpeg` `.png` `.webp` `.heic` `.heif` `.gif` `.bmp` `.avif` | via PDF / scan |

¹ Legacy binary files open with their text, values, basic formulas (`.xls`) and bold/italic/underline (`.doc`); saving writes a modern copy.
`.ppt` files are imported in full (shapes, pictures, text styling, notes, transitions) and saved as `.pptx`. Flat OpenDocument files
(`.fodt`, `.fodp`, `.fods`) are saved as packaged copies.
² EPUB books open as documents and are saved as a copy in another format. Books with DRM give a message.

Text and CSV files keep their encoding (UTF-8, UTF-16 or an old code page such as Windows-1251 or Shift_JIS) and line ends when
you save. Files are found by their content, not only by their name: a picture or other binary file with a wrong name is not
opened as text.

### Damaged and unusual files
Version 2.4 was tested with damaged, cut-short, very large and unusual files of every kind (Word, sheets, slides, PDF, text,
web, EPUB and pictures). A damaged file opens with what can be read, as a copy, so the original is not saved over. A
password-protected Word, Excel, PowerPoint, OpenDocument or PDF file asks for its password, and a save keeps the password. An
old .doc, .xls or .ppt with a password opens too. A file type that Voffice cannot open gives a plain message and an "Open in
another app" button.
See `docs/RELEASE_NOTES_2.4.0.md` and, in voffice-core, `docs/ROBUSTNESS.md`. For version 2.5 (Word features and a design review of every screen), see `docs/RELEASE_NOTES_2.5.0.md`. For version 2.5.1 (saves that keep the whole file), see `docs/RELEASE_NOTES_2.5.1.md`. For version 2.5.2 (dark mode, Trash on Android 17, the crop view of the scanner), see `docs/RELEASE_NOTES_2.5.2.md`. For version 2.5.3 (text on the slide, animations, grammar and thesaurus), see `docs/RELEASE_NOTES_2.5.3.md`. For version 2.5.4 (the table cell crash fix and damaged-file guards), see `docs/RELEASE_NOTES_2.5.4.md`. For version 2.5.5 (tables on the slide, and files that stopped the app), see `docs/RELEASE_NOTES_2.5.5.md`.

## Builds
There is one build, for Google Play. Text recognition is Google ML Kit Text Recognition v2 with the bundled models (Latin, Devanagari,
Chinese, Japanese, Korean), so it works offline and without Google Play services. Release signing comes from
`keystore.properties` (see `keystore.properties.example`) or `VOFFICE_*` environment variables; `fastlane/` has lanes for tests,
the Play bundle and Play internal-track upload.

## Building from a terminal
The Rust engine lives in [voffice-core](https://github.com/vishesh0x/voffice-core) (pure Rust). Clone it next to this repository
(the usual layout, so core edits are picked up live), or use the submodule:

```
git clone https://github.com/vishesh0x/voffice-android
git clone https://github.com/vishesh0x/voffice-core   # sibling checkout, preferred for development
# or: git -C voffice-android submodule update --init
```

`settings.gradle.kts` finds voffice-core (sibling first, then the submodule, or `-PvofficeCoreDir=<path>`) for its
`rust/` tree; the Kotlin `shared/` module (models + UniFFI glue) lives in this repository since 2026-12-18.

`./gradlew` needs a full JDK 17-25 (it must include `javac`; a Java *runtime* alone fails with "does not provide the required capabilities: [JAVA_COMPILER]").
Install your distribution's `-devel` / `-jdk` package, or point Gradle at Android Studio's bundled JDK:
`./gradlew -Dorg.gradle.java.home=/path/to/android-studio/jbr testDebugUnitTest`, or set `JAVA_HOME`.

## Project layout

- `app/`: the Android app. Screens, rendering (slides, document pages, PDF export with Android's graphics), files and sharing,
  scanner, OCR. It sets the platform hooks (`Pictures.codec`) at start-up.
- `shared/`: plain Kotlin/JVM, no Android classes — document, sheet and slide models, observable state and the
  UniFFI glue over the Rust core (moved here from voffice-core on 2026-12-18). Pictures stay encoded (`Picture`)
  and the platform decodes them when drawing. The format test corpus lives in `shared/src/test/resources/`.
- [voffice-core](https://github.com/vishesh0x/voffice-core) (`../voffice-core`, or the `voffice-core/` submodule):
  the pure-Rust engine — every codec and all logic, exposed through UniFFI (`rust/ffi`).

## Native core (required)
All format codecs, PDF operations and scanner image processing run in the Rust core (in voffice-core, see its
`rust/README.md`). Every build compiles it (`:shared:buildRustCore` writes the libraries into `app/src/rust/jniLibs`), so
you need Rust 1.89 or newer (rustup), `cargo-ndk` and the Android NDK r30 (the build script checks each and says what is
missing). Unit tests also call it on your computer through the host library the build produces
(`../voffice-core/rust/target/debug`).

## Tests
```
./gradlew :shared:test -PhostOnly=true     # shared module on a plain JVM: models/glue, corpus + complex formats
./gradlew testDebugUnitTest            # Android side: corpus, features, native Rust glue, screens, journeys
./gradlew testDebugUnitTest -Pshots    # also writes screenshots of every screen to app/build/outputs/roborazzi
cd ../voffice-core/rust && cargo test --workspace   # Rust core
```
`shared/src/test/resources/corpus` holds real files in every supported format; add a file there whenever one fails to open.

## Languages
English, Hindi (हिन्दी), Spanish (Español), Portuguese (Português, Brazil), French (Français), German (Deutsch) and Indonesian (Bahasa Indonesia). Choose the app language in Settings → Language, on every Android version. To add a language, copy `app/src/main/res/values/strings.xml` to `values-xx/strings.xml` and translate it.

## Where your files go
Everything you create is saved in `Documents/Voffice/` on shared storage, visible in the Files app, without any storage permission
(MediaStore). Exported page images go to `Pictures/Voffice/`. The folder name is the `APP_FOLDER` constant in `core/Files.kt`.

## Writing, sheets and slides

- Templates for new files: letter, résumé, meeting notes, report, proposal; budget, invoice, task tracker, grade book, expense
  report; pitch deck, project update, lesson, event (New document / spreadsheet / presentation opens the gallery).
- Documents: headers and footers with page numbers ({PAGE}, {PAGES}), footnotes (Insert > Footnote), comments (read, add,
  delete; kept in .docx / .odt), tracked changes accepted or rejected all at once, undo / redo, print.
- Spreadsheets: 553 functions (lookups, conditional sums, text, dates, statistics), references to other sheets, a Date format,
  column widths (drag a column border), frozen rows / columns, filters, column / bar / line / area / pie / doughnut charts, copy and paste
  with other apps.
- Presentations: speaker notes, presenter view (current and next slide, notes, timer), slides on a second display while presenting.

## Finding files

- Search on Home matches file names and the text inside files (documents, sheets, slides with their notes, PDFs), showing the line
  that matched.
- Long press a file to select more than one, then share, star, tag, merge or delete them together.
- Delete moves files to the Trash, with Undo; the Trash view restores them or deletes them for good.

## Googlebooks, Chromebooks and desktop mode

- Opens as a resizable desktop window (1100 x 780 dp to start); installs on devices without a touchscreen.
- Keyboard: Ctrl+O open, Ctrl+S save, Ctrl+P print, Ctrl+F find, Ctrl+Z / Ctrl+Y (or Ctrl+Shift+Z) undo / redo in documents and
  sheets, Ctrl+B / I / U; sheets: arrows, Shift+arrows to select a range, Ctrl+A, Ctrl+C / X / V (tab-separated text, so cells paste
  to and from other spreadsheets; formulas move with the paste), typing or F2 / Enter edits a cell, Delete clears the range;
  slides: F5 / Shift+F5 present, arrows, Home / End; PDF: Ctrl+= / Ctrl+- / Ctrl+0 zoom, Page Up / Down. Meta + / lists them all.
- Mouse: right-click a file for its menu, Ctrl + wheel zooms PDFs, Shift + click selects a cell range (formatting applies to it).
- Printing (Android's print dialog, including "Save as PDF") for documents, sheets, slides and PDFs.
- Open in new window: every file can open in a window of its own, next to the current one.
- Continue On (Android 17): hand an open document over to or from a Googlebook.
- App lock (Settings > Privacy): fingerprint, face or the screen lock when the app opens and after one minute away; recent apps then show no document.
- Start from outside the app: launcher shortcuts, a home screen widget (Scan, New, Open) and a Quick Settings tile that opens the scanner.
- Tags on Home: select files, tap Tags and tick or make tags; the tag chips next to the kind filters show only the files with that tag.

## Adaptive
Phones, foldables, tablets and desktop-class windows: a floating pill navigation on compact windows, a collapsible navigation rail on
larger ones, list-detail on expanded windows, fold-aware postures (tabletop / book), keyboard shortcuts, drag-and-drop, multi-window,
and Android 17 Continue On handoff.

## Build
Open in a current Android Studio and sync. Versions are in `app/build.gradle.kts` (AGP 9.5.3, Gradle 9.9.4, Kotlin 2.5.0,
Compose BOM 2026.12.00 with Material 3 1.5.0, compileSdk 37.2, targetSdk 37, NDK r30 30.0.16248370 from `voffice.ndkVersion` in
`gradle.properties`).

### Scanning
Scan quality (Settings) controls the camera photo size and the detail kept in the saved PDF; High is the default. A lens picker appears on the camera
screen when the device offers more than one lens or zoom stop. On desktop and Chromebook devices the scanner is hidden unless you turn on
Settings > "Scanning on this computer".

### Requirements
- Android Studio with Android SDK Platform 37.2 (compileSdk 37.2, targetSdk 37, minSdk 29)
- NDK 30.0.16248370 (set in `gradle.properties` as `voffice.ndkVersion`)
- JDK 17 to 25, with `javac`
- Rust 1.89 or newer, with `cargo-ndk`
- Gradle 9.9.4 (the wrapper downloads it)

The app has no internet permission. Text recognition uses the ML Kit models that are bundled in the APK, so nothing is downloaded.

### APK files per CPU architecture
By default a build writes one APK per ABI plus a universal one, in `app/build/outputs/apk/<type>/`, for example for `assembleDebug`:

| File | For |
|---|---|
| `app-arm64-v8a-debug.apk` | almost every phone made since about 2017 |
| `app-armeabi-v7a-debug.apk` | older 32-bit ARM phones |
| `app-x86_64-debug.apk` | emulators and some tablets / Chromebooks |
| `app-x86-debug.apk` | old 32-bit x86 emulators |
| `app-universal-debug.apk` | all of the above in one (largest) |

Each file has its own versionCode (base × 10 + 1 armeabi-v7a, 2 arm64-v8a, 3 x86, 4 x86_64; universal base × 10).
Gradle properties: `-Pabis=arm64-v8a` builds one architecture only (fastest, good for daily development),
`-Pabis=arm64-v8a,x86_64` any subset, `-Puniversal=false` skips the universal file, `-Psplits=false` writes a single APK that holds the selected ABIs. The Rust core is compiled for every selected ABI; missing Rust targets are installed automatically with `rustup target add`. Besides the files AGP writes, every build copies the APKs to `app/build/outputs/named/<variant>/` as `Voffice-v<version>-arm64-v8a.apk`, `-armeabi-v7a.apk`, `-x64.apk` (x86_64), `-x86.apk` and `-universal.apk` (with `-Psplits=false` only the `-universal` file); debug builds add `-debug` (for example `Voffice-v2.3.0-arm64-v8a-debug.apk`). A bundle build (`bundleRelease`) copies the app bundle to the same folder as `Voffice-v<version>.aab`. The version in these names comes from `versionName`.


See `docs/DESIGN.md` for the design system, and voffice-core's `docs/ARCHITECTURE.md` / `docs/PROJECT_STATUS.md` for how the repositories fit together, status, libraries and code structure.

## Before you push a change
Run the tests above, and add a file to the test corpus when one fails to open.

## Licence
Apache License 2.0, see [LICENSE](LICENSE). Bundled fonts are under the SIL Open Font License (`docs/licenses/`).
Settings → Third-party licences lists every third-party part with its licence text, from `app/src/main/assets/licenses/`.
Run `python3 tools/licenses/gen.py` after a dependency changes (it reads the Rust crates with `cargo metadata`).
The privacy policy is at https://voffice.visheshraghuvanshi.in/privacy and is linked from Settings.
Made by Vishesh Kumar Raghuvanshi.

Core edit migration state is tracked in docs/CORE_EDIT_MIGRATION.md.
