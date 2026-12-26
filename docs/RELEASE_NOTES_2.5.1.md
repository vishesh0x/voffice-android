# Voffice 2.5.1 (versionCode 16)

Changes from 2.5.0. Core 2.5.1. Google Play had 2.4.0 before this version, so its "What's new" text also names the work of 2.5.0
(`docs/RELEASE_NOTES_2.5.0.md`).

## Saves keep the whole file
The app copies a file into its own model. Before, a save wrote only what is in that model. Now each sheet and document carries the
rest of its file, and a save puts it back.
- **Excel and .ods:** Excel Tables, pivot tables, print setup, links, shapes, array formulas, formats of whole rows and columns, fonts
  and patterns of cells, filters by date or condition, the zoom, and the tab that was open.
- **Word, .odt and .rtf:** fields, content controls, tab stops, tables in tables, charts and shapes, headers with pictures, the theme.
  A paragraph that you edit keeps its fields and controls around the edit.
- **Pictures** that the app made smaller to show them are saved in their full size. A picture of a kind that Android cannot show
  stays in the file.
- **CSV and .tsv** files keep their delimiter, quotes, decimal sign, encoding and line ends. A CSV file asks before other sheets are lost.
- **Files with macros** (.docm, .xlsm, .pptm) are saved in their own format with their macros. Voffice does not run macros.
- Tracked changes in .odt and .rtf files stay recorded.
- An RTF save says what it drops, as the other formats do. Hidden text does not go into .txt and .md files.

## Sheets
- A new or deleted row or column also moves the formulas on other sheets, the workbook names and the rules. Before, a formula on
  another sheet then read the wrong cell. Undo takes all of it back, with charts, pictures and column widths.
- Undo goes back into the correct sheet after the tabs moved, and shows that sheet.
- A new sheet name also changes the workbook names, the rules and the links.
- What you type becomes a number with its format: 24/12/2026, 14:30, 5%, ₹1,200.50, 1 1/2. Text that you paste from other apps too.
- Conditional formats with formulas, dates, repeated values and text show in the grid and in the PDF.
- Data validation checks dates, times, formulas and limits that come from cells. A rule that only warns takes the entry.
- Formulas with Excel Tables (`SUM(Goods[Price])`) calculate.

## File types
- New: .xlsb, .sxw, .stw, .sxc, .stc, .sxi, .sti, .slk, .dif, .xhtml, and tables from web sites that have the name .xls.
- .ppt files open with their masters, layouts and effects.
- The core also reads .odt, .ods, .odp, .doc, .xls and .rtf files better: sections, line numbers, charts, page styles, and passwords
  of old OpenOffice files.

## Rating card
- A small card on Home asks for a rating on Google Play, with the answers "Rate on Google Play", "Not now" and "Don't show again".
  It shows only when the app is from Google Play, after a week, four days of use and eight files. "Not now" gives a rest of 60
  days, then 120 days. It shows three times at most, and never again after "Rate" or "Don't show again". It needs no new permission.

## Still missing on Android
- Macros do not run. Charts, SmartArt and shapes in a Word file, and shapes over a sheet, stay in the file but do not show.
- Slicers, live pivot tables, Power Query and the Solver.
- Files larger than 256 MB in a package do not open.
