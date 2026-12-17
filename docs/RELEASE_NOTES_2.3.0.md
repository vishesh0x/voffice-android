# Voffice 2.3.0 (versionCode 13)

Changes from 2.2.0.

## Languages
- New app languages: Spanish, Portuguese (Brazil), French, German and Indonesian. English and Hindi stay.
- You can choose the app language in Settings on every Android version (before, only on Android 13 and newer).
- Long translated labels fit on buttons and cards.

## PDF viewer
- The page count shows the page that you read. Before, it stayed at 1 when you scrolled the page list, and book view counted spreads as pages.
- Next, previous and "go to page" work in every layout. A change of layout keeps your page.
- Zoom in single-page view and book view: pinch, double tap, or Ctrl + mouse wheel, then drag to move across the page.
- A zoomed page moves with your finger in every layout, also at the top of the first page and at the end of the last page.
- On a zoomed single page or book spread, drag to the edge of the page, then push once more to turn the page.
- The page bar gets small (the page count only) when you scroll or after a few seconds. A tap on the page hides it or shows it again. A tap on the small count opens it fully.
- Book view uses the full screen: thin margins, the two pages touch at the centre, and no empty band at the bottom. A double tap zooms until the two pages fill the height.

## Motion
- Back no longer shows the current screen as a box that gets smaller over the screen behind it. Back, the button and the gesture, now plays a calm fade and slide at full size.
- A file that you open from Starred, Jump back in, Recent files or Scans grows out of its card. Back takes it into the same card again. A file from the system picker fades in.
- No screen change makes the page smaller.

## PDF tools
- Page numbers are centred at the bottom of turned and cropped pages, and their size follows the page size.
- Ink, signatures and watermarks go where you put them on turned and cropped pages. Signatures stay upright.

## Sheets
- Text in calculations and text compared to numbers work as in Excel.
- A power with no real result shows #NUM! (not NaN or Infinity).
- A division reads its left side first, so ="a"/0 gives #VALUE!, as in Excel.
- Old .xls files keep their number formats and error cells.

## Slides
- Tables in .pptx files show their table style: header row, banded rows and line colour.
- On old .ppt files, placeholders do not take the default fill of the file.
- On a phone, the current slide is the slide on the screen, so Play starts there.

## Documents and files
- Footnotes in table cells stay when you save to .docx and .odt.
- A damaged file shows the "can't open" message (not a page of random symbols).
- Large text files open with about one third of the memory they used, and a very long line no longer makes one huge field (it shows as short pieces and saves back as one line). Text files over 40 MB show a "too large" message instead of running out of memory.
- Typing in a long document stays quick: undo no longer copies the whole document at each pause, and the word count is counted in the background.
- PDF pages are never drawn into a bitmap too large for the phone's memory, so very tall pages and wide screens do not crash the app on phones with little memory.
- Large photos in a document are shown and printed at a size the phone can hold (a 6000 x 4000 photo took about 96 MB before), and they load in the background.
- Find in a long document or a large sheet searches in the background and stops at 10,000 matches, so one letter does not stop the screen.
- Undo in a large sheet keeps fewer steps, so many edits cannot fill the memory.

## Small fixes
- Exports to a place that refuses them (copy as .docx, .pptx, .xlsx, .csv or .pdf) show a message instead of closing the app.
- New files get their default name in the app's language, and sheet find shows its count in words.
- Open errors, tool errors and save errors show plain words in the app's language, with no file paths.
- A slow pinch in documents, sheets and reading view zooms. Before, a slow pinch stayed at 100 %.
- In PDF markup, redact, page organizer and form fill, a failed save keeps your work on the screen, and Back asks before unsaved changes are lost.
- A zoomed photo pans to the photo's edges, not into the empty bands around it.
- On slides, a shape or picture keeps its new size after you drag its corner.
- In sheets, column resize changes the sheet tab that is on the screen and follows the zoom.
- Rename shows no false file type for a name that has no type.
