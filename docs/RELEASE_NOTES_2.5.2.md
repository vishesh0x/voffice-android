# Voffice 2.5.2 (versionCode 17)

Changes from 2.5.1 (tag `v2.5.1`, f05cad6). Core 2.5.2.

## Redaction
- "Find and redact" covers the whole word also when a PDF names a bold or slanted standard font (Helvetica, Times) without its file.
  In 2.5.1 the last letters of such a word could stay visible at the end of the box.
- A box that you draw starts where the finger touches the page.

## Scanner
- The magnified view of the crop shows the point of the corner in its centre at every place, also at the edges of the photo. It is on
  the side away from the finger, and the corner follows the finger exactly.
- The last page of a scan asks before it is thrown away.

## Trash and delete
- Trash shows deleted files on Android 17. That version keeps them in a new folder, where Voffice did not look. Files that were
  deleted in the last 30 days show again.
- The menu of the large previews on Home says "Delete file" when the file goes to the trash. It said "Remove from recents".
- A photo or file that another app lent is only taken off the recents. A delete that fails says so. Undo on the Scans tab also puts the
  scan back in the recents.

## Dark mode
- On the white page of a document, PDF or slide these now show: the text selection, the cursor handle, the frame of an object, the
  table, picture and text box tools, the crop frame, and the ring of the current page, slide or colour.
- Selected cells, cell borders and marks on light cells show in a sheet. The text colour button shows for black text.
- Menus have a line round them. Lists in dialogs have no black block.
- Saved signatures, stamps and black marks in lists can be seen.
- On the dark reading page, shaded cells and highlighted text keep their printed ink.
- The start screen and the text toolbar of the system follow the theme that you choose in Settings.
- White pages stay white, and a save writes the same file in light and dark mode.

## Other fixes
- Slide show: the pen bar goes to a second line on a phone, so that white, Undo and Clear can be reached.
- Sheets: the sheet tabs do not touch the selection summary, the selected range is clear in light mode, and the fill handle does not
  hide the last digit.
- "Bookmarks", "AMOLED" and other labels do not break in the middle of a word.
- Signature pad: each stroke starts where the finger touches, and a dot stays.
- Slides: the selection box starts where the finger touches.

## Files
- Old .doc, .xls and .ppt files with a password open.
- Word: a save keeps each paragraph, table, header and page setting that nobody changed exactly as the file had it.
- Mail merge: a field in the header or footer has the data of each letter, also in a PDF. Cells keep their formats, and pictures stay.
- The core reads .odt, .ods and .xls files better: text from right to left, pictures and text boxes, cell styles, row heights, print
  areas and margins.

## System
- Edge to edge: the app does not use the calls for the bar colours that Android 15 deprecated.
- The keyboard does not cover the text that you type: the screen ends above the keyboard, and in a Word file the cursor also stays above
  the toolbar.
- Trash, the reading view, the pages side by side, the licences and the signature pad fill the whole screen, without a grey band at the
  top and the bottom.
- Sideways, the buttons "Add page" and "Save as PDF" of a scan are not under the camera cut-out.
- The start screen closes without an animation on Android 10 and 11.
