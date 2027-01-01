# Voffice 2.5.5 (versionCode 20)

Changes from 2.5.4 (4be3dde). Core a67768d, which is after core 2.5.4 (476e599).

## Slides: tables and text boxes
- A table on a slide has the column widths, row heights, colours and lines of its file. A row is as high as its text, and a merged cell
  is one box.
- Tap a cell and type there, on the slide. Tab goes to the next cell, and Shift+Tab goes back.
- A text box grows and becomes smaller with its text, if the file says so. Its top stays at its place.

## Documents
- Text above 200 points keeps its size on the page. It was made smaller.
- A negative indent hangs in the margin, and the spaces grow with the zoom.
- A table shows more of its table style: fonts, sizes, alignment, spaces, cell margins, wide bands, corners and header rows.
- Text after a page break in a paragraph goes to the next page, and a save keeps the paragraph as one.

## Sheets
- A chart with more than 1,000 rows shows all of them, up to 32,000 points.
- A long sheet with a filter opens quickly.
- A print or a PDF of a sheet leaves out the pages that have nothing on them.
- The selection stays in the sheet at its last row and column.

## Files that stopped the app
Each of these has a test. The app now opens the file, or says what is wrong:
- Slides: a deck with no slides, and a slide or an object of extreme size.
- Documents: merged cells in a table with uneven rows, and very high cells.
- PDF: a damaged page in Redact, and two form fields of one name.
- Scans: a photo that is gone, and a phone with full storage.
- The first save of a new sheet or deck on a phone with full storage: the app says that the save failed, and the work stays open.
- 17 functions of the core give an answer for damaged values.

## Texts
- Counts read right for one thing in all languages, for example "1 record".

## System
- Android 12 and later: a rule says that no data of the app goes to a cloud backup. Backup was off before, and this is the newer form.

## Slides of LibreOffice
- The core reads more of an .odp file: backgrounds, cropped pictures, hatches, holes in shapes and the colours of charts.

## Known limits
- Documents: merged cells do not move when you add or delete a row of their table.
- Sheets: formulas over millions of empty cells need one to two seconds.
- Find in slides does not look in the cells of a table, and Find in a sheet looks in the open sheet only.
- Grammar does not check the text in tables and text boxes.
