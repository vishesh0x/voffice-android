# Voffice 2.5.4 (versionCode 19)

Changes from 2.5.3. Core 2.5.4. A fix release, one day after 2.5.3.

## The crash
- A document with a negative paragraph indent or spacing inside a rich table cell crashed the app
  (Play Console: "Padding must be non-negative"). Negative indents are legal in Word files. On
  screen they now read as no space. The same guard covers paragraph spacing on the page, cell
  padding, merge spans, text direction, column widths, run size and character spacing.

## Damaged and unusual files
- Word: an RTF file with a zero, negative or huge page size or margin opens on a sane page.
- Word: a small picture no longer crashes when you tap it. A picture with a damaged size or crop
  shows whole instead of crashing.
- Sheets: a sparkline or chart range that names billions of cells no longer hangs the app.
  Freeze panes of 1000 rows and 1000 columns show the first 100 rows and 50 columns.
  A picture anchored far outside the sheet is skipped, not walked to.
- Slides: an extreme slide ratio no longer makes a gigapixel picture. A pie chart with
  categories and no data draws nothing. A damaged crop or gradient angle no longer crashes
  the editors.
- PDF: annotation geometry from a damaged file is bounded before it is drawn.
- Password files: a damaged encrypted OpenDocument or Office file is refused with a clear
  error. Declared sizes, key sizes, salts and checksums are checked before any large
  allocation or key work.

## Build
- The two Rust deprecation warnings in the ODF password code are gone. CI now treats a
  deprecated call as an error.
- Four deprecated Android calls are replaced, with the old call kept for old Android versions.

## Known limits
- The limits of 2.5.3 stay. See docs/RELEASE_NOTES_2.5.3.md.
