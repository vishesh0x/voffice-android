# Google Play listing: Voffice 2.5.0

The listing text and images live in `fastlane/metadata/android/en-US/`, so `fastlane supply` can upload them. Upload the bundle
from `./gradlew bundleRelease`. Google Play is the only store for Voffice.

| Field | Value |
|---|---|
| App name (30) | `title.txt`: Voffice: Office Suite & PDF |
| Short description (80) | `short_description.txt` |
| Full description (4000) | `full_description.txt` (about 3,400 characters) |
| App icon 512×512 | `images/icon.png` (from the adaptive launcher icon) |
| Feature graphic 1024×500 | `images/featureGraphic.png` |
| What's new (500) | `changelogs/<versionCode>.txt` (15.txt for 2.5.0) |
| Phone screenshots, 8 × 1080×1920 | `images/phoneScreenshots/` |
| 7-inch tablet, 7 × 1920×1200 | `images/sevenInchScreenshots/` |
| 10-inch tablet, 7 × 2560×1600 | `images/tenInchScreenshots/` |
| Category | Productivity |
| Tags | Office, Documents, PDF, Spreadsheet, Presentation, Scanner |
| Contains ads | No |
| In-app purchases | No |
| Price | Free |

## App content answers
- **Privacy policy** (required, as the app asks for the camera): host a short page saying the app collects no data, has no
  internet permission and uses the camera only for on-device scanning.
- **Data safety**: no data collected, no data shared. Data is not encrypted in transit because nothing is sent.
- **Content rating** (IARC questionnaire): no violence, sexual content, gambling or user-to-user communication; expected
  rating Everyone / PEGI 3.
- **Target audience**: 13 and over (no designed-for-children content).
- **Permissions**: CAMERA (scanner); USE_BIOMETRIC (optional app lock, no prompt at install). No storage permission (files go through MediaStore and the system file picker).

## Screenshots
Rebuilt for 2.3.0 from the current UI by `tools/store-media/render.py` (the same layout and captions as `render.js`: Paper look, Paper Mono captions).
The screenshots are the Robolectric renders from the screen tests (`-Pshots`), framed with captions. The PDF viewer and the
live camera cannot render in those tests, so they are not shown. Add real-device captures of both when available.

## How the text is written (store search)
Google Play has no keyword field. It reads the title, the short description and the full description, so the words people
search for go there, in plain sentences:
- **Title** (30): the brand, then the two widest terms: "Office Suite" and "PDF". Docs, Sheets and Slides follow in the short description.
- **Short description** (80): one sentence with documents, spreadsheets, slides, PDFs, offline, scanner and "No ads". It does not repeat the title's main words.
- **Full description** (4000): the main terms (office suite, PDF editor, offline, documents, spreadsheets, presentations, scanner)
  in the first two sentences, then a "Why Voffice" list, one section per part of the app, and a closing sentence with the same terms.
  Each term is used a few times, never as a list of keywords. Only features that the app has.
- **Screenshots**: the first three carry the most weight, so they show Home (everything offline), a Word file and the PDF tools. Each caption gives one benefit.
- **What's new**: at most 500 characters, the largest changes first.

Sources (guidance only, nothing run from them): the app-store-optimization skill in sickn33/antigravity-awesome-skills and the
android-aso skill in Eronred/aso-skills on GitHub.
