# Voffice 2.5.0 (versionCode 15)

Changes from 2.4.0. Core 2.5.0.

In this version, a senior designer review of every screen found 194 UI and UX problems. 193 of them are fixed (some in part).
The list of problems and fixes is in the review report. The version also adds new Word features and opens password-protected Office files.

## Documents
- Endnotes, apart from footnotes. They show at the end of the document and of the PDF, and are kept in .docx, .odt, .rtf, Markdown and .txt files.
- Different headers and footers on odd and even pages.
- Comment threads: reply to a comment, and mark it as resolved.
- Double strikethrough and ALL CAPS, next to strikethrough and small caps.
- Keep with next, keep lines together and widow/orphan control in the paragraph panel. A heading that keeps with next stays on the page of the table after it.
- Page colour in page setup, on the pages and in the PDF export.
- Vertical alignment of a table cell (top, centre, bottom).
- Compare with an earlier version: the differences open as tracked changes in a new .docx file.
- Web layout view (no page frame, the text fills the window) and pages side by side (two pages at a time on a wide window).
- Look up the word at the cursor in a dictionary app on the phone.
- .wps (WPS Writer) and .html files show in the document list and open from other apps.
- Set the number of a list item (start again at 1, start at a number, or continue).
- Markdown, plain text and EPUB files fit the screen width. A 100,000-line text file stays quick when you type.
- The ruler and page setup use inches in the US, Liberia and Myanmar, and centimetres in other regions. Page setup does not accept sizes and margins that do not fit.
- Header and footer codes (page number, date) go to the field that has the focus.

## All files
- Password-protected .docx, .xlsx and .pptx files open with their password, and a save keeps the password.
- A save puts back what it can, and asks before it drops content.
- Each kind of core failure shows a translated message.
- 91 strings that had no translation are now in all seven languages.

## Screens and controls (from the design review)
- The long menus of Word, PDF and sheets are in groups with headings (View, Edit, File, and so on).
- Deletes that cannot be undone, and Discard on the unsaved-changes question, show in the error colour and ask first.
- Messages show in a bar at the bottom of the screen in place of short toasts, and TalkBack reads them.
- The title bar marks a file that has changes that are not saved.
- Colour swatches have names for TalkBack ("Light blue", not "#DDEBF7"). Buttons and rows have a touch area of 48 dp or more.
- Body text, buttons and chips use Atkinson Hyperlegible Next, so labels are not cut on a phone.
- Phones held sideways, foldables and short windows: bars, panels, dialogs and bottom sheets fit and scroll.
- Settings: the cards are in a new order, and messages show in a bar at the bottom.
- Pinch zoom in Draw & sign and Redact. In Word, the zoom bar shows for 4 seconds when a document opens.

## PDF
- Form fields show the name from the file's tooltip ("Your first name") in place of codes such as f1_01[0].
- Select text on this page: the page's text opens in a sheet where you can select any part, also with TalkBack.
- The PDF tools sheet is in three groups: Edit and protect, Organize, Convert and export.
- Draw & sign: Signatures has its own toolbar button, and the signature pad is full screen. A file is saved as "(signed)" only when it has a signature.
- Go to page, search counts and the page thumbnails are correct.

## Sheets
- Multi-level sort uses drop-down lists with the column names ("B · Price") in place of number fields.
- Go to cell. Save, then leave, in one step from the unsaved-changes question.
- The scope chip of the format bar opens a menu. Conditional formats and validation rules say when a rule is added or replaced.
- A phone held sideways shows more rows. Pinch zoom is smoother.

## Slides
- A slide chart says how many series and categories it reads from the data, and how many lines it leaves out.
- The slide show uses the dark theme of the app and shows a tap hint for 3 seconds.
- Custom shapes, cut-out and cropped pictures, picture fills and transparency show correctly. Animated GIFs play in the slide show.
- Rows in the deck style panel are 48 dp high.

## Scanner and Home
- The scanner asks before it discards pages, and says when a photo or a picture fails.
- Home says when a search or a filter finds nothing. The auto-save mark is a chip.
