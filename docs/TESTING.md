# Testing

Voffice: everything below runs on a computer (no device or emulator): Android code under Robolectric, the Rust core natively, and the
files the app writes are opened by other software (LibreOffice, pikepdf, pypdf).

```
./gradlew :shared:test -PhostOnly=true     # shared module tests on a plain JVM (no Android/NDK): models/glue, every corpus format
./gradlew testDebugUnitTest            # 659 Android tests under Robolectric (features, screens, journeys, rendering)
./gradlew testDebugUnitTest -Pshots    # also writes screenshots of every screen to app/build/outputs/roborazzi
./gradlew testDebugUnitTest -Pshots -Pdark   # the same in dark mode, and a picture after every step in app/build/outputs/dark-steps
./gradlew lintDebug                        # Android lint, 0 errors expected
cd ../voffice-core/rust && cargo test --workspace   # the Rust tests (in voffice-core)
python3 app/src/test/resources/check_pdfs.py   # every PDF the tests wrote, opened by pikepdf + pypdf (after the JVM tests)
bash app/src/test/resources/check_interop.sh   # every document / sheet / deck the tests saved, opened by LibreOffice
```

## What is covered

| Layer | Test | What it checks |
|---|---|---|
| Formats | `corpus/CorpusTest` | 19 real files (python-docx/pptx/openpyxl, reportlab, LibreOffice) open with the right structure and looks; content-based format detection (no / wrong extension); saving to docx / odt keeps looks, runs, page breaks, tables, pictures |
| PDF tools | `features/PdfFeaturesTest` | merge, split / extract / delete (page ranges), rotate, organise, protect / unlock / wrong password, text, images to PDF, scan PDF with Latin + Hindi text layer, compress, watermark, page numbers, form fill + flatten, redact, annotate (strokes, stamps), bookmarks, search boxes |
| Editing | `features/EditingFeaturesTest` | slide edits (text, pictures, shapes, move, duplicate, delete) on pptx and odp, decks from outlines and .ppt; sheet formulas, row / column edits, sort, formats, charts, undo; document runs and styles; every writer; LibreOffice interop |
| Scanner | `features/ScannerFeaturesTest` | auto-crop on a synthetic photo, live camera-frame detection (rotation, row stride), perspective crop, every filter, searchable scan PDF |
| Shared on a desktop JVM | `shared: PlainJvmTest` | format detection, every document / deck / sheet of the corpus opens and round-trips with no Android classes (kxml2 parser, Rust core through JNA) |
| Engines | `shared: office/*` (incl. SheetRefsTest), `rust/core/tests` (engine_cases.tsv: 77 cases run by both engines) | formula engine (shared cases run by both engines), memoised evaluation and cycles, Kotlin and Rust engines identical after edits and sorts, XLSX / ODS / CSV codecs, hostile files (zip bombs, cyclic OLE2) |
| Screens | `shots/ScreenFlowsTest`, `EditorBehaviourTest` | Home search / filters / star / remove, tabs, tools, create sheet, document edit + save + reopen, legacy files, sheet formula + save, slide text edit + save, settings, onboarding, toolbar only while typing |
| Templates, notes, layout | `shared: TemplatesTest`, `NotesTest`, `HeaderFooterNotesTest`, `CommentsTest`, `SheetFeaturesTest` | every template builds without formula errors and saves to every format; speaker notes from python-pptx / LibreOffice and through saving; headers, footers, page fields and footnotes through docx / odt / md and from LibreOffice files; column widths and frozen panes through xlsx / ods; comments from python-docx / LibreOffice and through saving; tracked changes shown accepted |
| Keyboard and mouse | `shots/KeyboardMouseTest`, `shared: DesktopEditingTest` | spreadsheet: Shift+arrows ranges, Ctrl+C / V (tab-separated text for other apps, formulas move with the paste), typing starts editing, Ctrl+Z / Y; documents: Ctrl+Z / Y across paragraphs |
| Journeys | `shots/JourneysTest` | open from another app -> edit -> save -> find on Home -> reopen; attachment without extension; present a deck; rotate a PDF and open the result |
| Redaction on a device | `androidTest/RedactOnDeviceTest` (emulator) | "Find and redact" with Android's own PDF renderer in eight standard fonts: no pixel of the word stays outside the black boxes, and the saved file does not hold the word |
| Dark mode | `shots/DarkModeTest` | the screens and states the other tests do not reach, in dark mode (PDF viewer and tools, scan review and crop, table / picture / text box tools on the page, dark reading page, cell ranges and borders); the same change saved in light and in dark mode gives the same file |
| Looks | `shots/ScreenShots`, `TabletShots`, `SlideRenders`, `DocPdfRenders` | every screen composes (phone / tablet, light / dark); slides, document pages and sheet print pages drawn by the real renderers |
| 2.1 / 2.2 features | `features/Release22FeaturesTest`, `shared: Release22BreakTest` | file tags (blank, long, emoji, remove), signature pad and the 8-signature store, ID card copies of every card shape stay on the A4 page, every licence has its text, PDF highlight / strike-out round trip and refused bad input (page out of range, unknown kind, NaN boxes), widget and tile declared and the widget builds; business-card fields, scan names, book split, smart batch, reading view and text selection with worst-case input |

| 2.3 features | `shots/PageCounterTest`, `PageBarTest`, `PdfPanTest`, `LargeFilesTest`, `SmallFixesTest`, `ZoomShotsTest`, `BackMotionTest`, `LiveSamplesTest`, `ui/ZoomStateTest`, `core/AppLanguageTest`, `shared: XlsFormatsTest`, `LargeFilesTest`, `PptReadTest`, `PptxTableStyleTest`, `DetectDamagedTest`, `rust/core/tests/pdf.rs` | the PDF page count follows the page in scroll, single-page and book view; the page bar gets small, hides and comes back; zoom limits and double tap; a zoomed page pans at the top of the first page and the end of the last, and a push past its edge turns it; large .txt files open with little memory, keep long lines exactly and stay quick to type in, PDF page bitmaps stay under the pixel limit, large photos in documents are decoded smaller, find stops at 10,000 matches and sheet undo keeps fewer steps for large sheets; exports, tools and PDF tools report failures in plain words and keep the work, a slow pinch zooms, a zoomed photo stays on screen, a slide object resize is kept and unsaved PDF tool work asks before Back; Back from a tab and from a document shows no shrinking screen; real sample files from the web open; the app language follows Settings; .xls number formats and error cells, old .ppt text, .pptx table styles, the damaged-file message; marks on turned PDF pages and page numbers |
| 2.4 robustness | `shared: WordRobustTest`, `SheetFilesFromOtherProgramsTest`, `SlideZipTest`, `OtherFilesTest`, `DetectDamagedTest`, `ExifTurnTest`, `oracle/RtfParityTest`, `oracle/DocxParityTest`, `features/PdfFeaturesTest`, `shots/JourneysTest`; in voffice-core `word_robust.rs`, `sheet_robustness.rs`, `slides_robust.rs`, `pdf_robust.rs`, `other_files.rs` | damaged, cut-short, password-protected, very large and unusual files of every kind open with what can be read or give a plain message, and never stop the app; old code pages, Word 6/95, Excel 5/95, EPUB books, more picture types; text, CSV and Markdown save back the same; a damaged PDF is repaired for the viewer; a picture turns by its EXIF data; a file opens off the main thread |
| 2.5.1 whole files | `shared: FileStaysWholeTest`, `CondFormatTest`, `ValidationTest`, `features/ReviewCardTest`; in voffice-core `ffi/src/kept_tests.rs`, `review_ask.rs` | a table, print setup, links, column formats, fields, tab stops and content controls stay through an edit and a save; a new row moves the formulas on other sheets, names and tables, and undo takes it back; CSV files keep their form; formula rules, typed dates and percents, rules for entries; when the rating card shows, and its answers |
| 2.5.2 dark mode, trash, edges | `shots/DarkModeTest`, `features/ScanCropTest`, `DragFromTouchTest`, `DeleteTest`, `OfficePasswordTest`; on an emulator (GitHub action "Android versions"): `TrashOnDeviceTest`, `DeleteFlowOnDeviceTest`, `RedactOnDeviceTest`, and `EdgeToEdgeOnDeviceTest` on request | each screen in dark mode; the magnified view of the scan crop shows the point of the corner; a drag starts where the finger touched; a deleted file is in Trash and comes back on Android 11 to 17; a redaction box covers bold words; old .doc, .xls and .ppt files open with their password; nothing to press is under a system bar, the cut-out or the keyboard |
## Not covered here (needs a device or emulator)

- Android's `PdfRenderer` and `PdfDocument` (PDF viewer, thumbnails, PDF to images, compress with flatten, the PDF file of
  "export to PDF"): Robolectric has no implementation. The layout behind export is tested by drawing its pages to bitmaps.
- The camera itself (CameraX), text recognition (ML Kit: it has no native models under Robolectric, so the tests check only that a failure never stops a save), the system file picker, sharing, MediaStore on a real device.
- Compose dialogs that contain a text field (find and replace, save-as name): under Robolectric they never go idle (checked with a
  bare AlertDialog); their logic is tested without the dialog (`DocModel.replaceAll`).
- Performance and memory on real phones.
- The print dialog (PrintManager), new windows on a Googlebook / Chromebook, right-click and Ctrl + wheel with a real mouse, the
  system keyboard-shortcut list (Meta + /).
