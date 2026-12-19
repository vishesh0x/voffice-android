# Voffice 2.4.0 (versionCode 14)

Changes from 2.3.0. Core 2.4.0.

This version was tested with damaged, cut-short, very large and unusual files of every kind. Each fix has a test.
The core part of the list is in voffice-core `docs/ROBUSTNESS.md`.

## All files
- A damaged file opens with what can be read, as a copy, and a message says so. The original is not saved over.
- A file with a password gives a password message (Word, Excel, PowerPoint, OpenDocument and PDF files).
- A file type that Voffice cannot open gives a plain message and an "Open in another app" button.
- The file type is found from the content, so a picture or other binary file with a wrong name is not opened as text.
- A file is read off the main thread when it opens, so a slow file does not stop the screen.

## Documents
- Of 1,410 damaged test copies of Word files, 1,209 open (945 before), and none stops the app.
- Word 6 and Word 95 .doc files, Word 2003 XML and Word 2007 flat XML files open.
- .doc, .docx and .odt files that are cut short open with the text up to the cut.
- RTF files in old code pages, also Japanese, Chinese and Korean, show the right letters.
- A read, save and read again keeps the same text in .docx, .odt and .rtf. Saved files are always valid XML.
- Tables with 50,000 rows save in less than a second.

## Text, Markdown, web and EPUB
- Text files in UTF-16 (with or without a BOM) and in 22 old code pages (for example Windows-1251, Shift_JIS, GBK, Big5) show the right letters, and a save keeps the encoding and the line ends.
- Markdown keeps front matter, code blocks, wrapped paragraphs, quotes, task boxes, list start numbers and table alignment, and saves back the same.
- HTML files use the encoding in their `<meta charset>`.
- EPUB books open as documents, with their chapters in order, pictures, title and author. Books with DRM give a message.

## Sheets
- Text cells that look like numbers ("00123", phone numbers, IDs) stay text, with their zeros.
- The 1904 date system, East Asian date formats, currency formats, elapsed time ([h]:mm:ss) and formats with conditions show as in Excel.
- Excel 5.0 / 95 files, hidden sheets, chart and macro sheets, merged cells and column widths in .xls files are read.
- "Excel" files that are really tab-separated text or XML Spreadsheet 2003 open as sheets.
- CSV: quotes in fields, old Mac line ends, `sep=` lines, pipe delimiters and very long lines are read correctly.

## Slides
- Damaged packages, duplicate zip parts, odd part names, Strict measures and a bad autofit scale are read correctly.
- EMF and WMF pictures show the bitmap that they hold.
- A save adds the package lists that were missing, so other programs open the file.

## PDF
- A damaged PDF is repaired for the viewer when Android's viewer refuses the file or its first page.
- No page is lost to numbers in an odd form. Every tool checks the file that it writes and does not save a file that lost pages.
- Very large compressed content is limited, broken encryption entries are ignored, and text in hidden layers is not found or copied.
- Split every N pages is faster.

## Pictures
- GIF, BMP and AVIF pictures open in the picture viewer and show in Recent files.
- A photo turns and mirrors by its EXIF data, and a transparent picture gets a white background in a PDF.
