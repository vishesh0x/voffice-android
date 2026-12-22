# Design notes

Each line is either **M3** (published guidance) or **Decision** (a product choice that goes beyond it).

## Direction: Paper & Ink
* **Decision:** the app should feel like good stationery, not like a theme generator: warm paper, black ink, one red accent, hairlines instead of shadows, and a serif for the big words. Colour is kept for meaning (which file type, which action is primary), never for decoration.

## Brand
* **Decision:** the app is **Voffice**. The mark is one strip of paper folded into a **V**: the ink arm is the front of the strip, the vermilion arm is its back, turned up over the fold. It sits on a paper tile (`ic_launcher_*`, and `BrandMark` in Compose for the Files header, onboarding and Settings). The themed (monochrome) icon keeps a thin gap along the fold so the two arms still read as paper.
* **Decision:** why this mark: the folded-corner page is the generic "file" glyph that most document apps and file-type icons use, so it did not identify the app; a V made from one fold is the letter and the paper in one shape, it has no small details, and it fills the 66 dp safe zone, so it reads at 48 dp and in a themed icon. Paper tile, not ink: an ink tile vanishes on a dark wallpaper, and the paper tile matches the app's own surface.
* **Decision:** the source of every icon file is `docs/brand/` (SVG masters, `geometry.json`); the vector drawables use the same paths. Do not redraw the mark by hand.

## Colour
* **M3:** body = `background`/`surface`; primary = main action; tertiary = small elements needing emphasis.
* **Decision:** a hand-set static scheme. Light: paper `#F7F5F0`, ink `#1A1917` as primary (buttons, selection, switches), cards in white (`surfaceContainerLowest`) edged by a 1 dp `outlineVariant` hairline `#C9C3B6` (was `#DCD7CC`, too faint at 1.3:1; changed 2026-12-22). Text fields have the stronger `outline` border (3.5:1), so they can be found. Dark: warm black `#141311` with paper-white ink. Vermilion `#C4421A` (dark `#FF8F66`) is the tertiary accent and is used sparingly: the create key, the scanner, the content-match highlight. Material You stays an opt-in setting; AMOLED uses true black surfaces.
* **Decision:** one muted ink per document family (`LocalKindColors`): documents blue `#2B5BA6`, sheets green `#2B7148`, slides orange `#B9531E`, PDFs red `#AF2A22`, images violet `#6E4C9A`. They appear as the spine of a thumbnail, a dot beside a label or the colour of an icon, never as a filled blob.

## Shape
* **Decision:** crisp radii, 4 / 8 / 12 / 16 / 20 / 24 / 28 / 36 dp. Paper-like things (thumbnails, page previews) use 2–8 dp; cards 16 dp; sheets and dialogs larger. No Material cookie or burst shapes.
* **Decision:** cards are white sheets with a hairline (`HairCard`), no shadow, no tint. Icons sit on a small paper square (`IconTile`) in one ink colour.

## Type
* **Decision (v1.8, Paper theme, default):** one family, **Paper Mono** (variable 100–800, OFL, based on Geist Mono) for every style; the scale is a step smaller than Material's because a mono sets wide, headlines use slightly negative tracking. Monospace (the system font) only for cell references.
* **Decision (v2.1):** the Classic theme (Fraunces and Plus Jakarta Sans, pill controls) is removed. A stored "classic" id opens as Paper.
* **Decision (v2.2):** file and document names are set in **Atkinson Hyperlegible Next** (variable, OFL, 112 KB) through `TextStyle.asName()`, at the size and weight of the style they replace. Everything else stays Paper Mono, including the numbers beside a name (pages, size, date). Reasons, from a measurement of 9 open fonts on 6 sample names at weight 500: it sets 22 % narrower than Paper Mono (Geist 18 %, Inter 17 %), so more of a long name shows before the ellipsis; it keeps I, l, 1, O and 0 apart (serifed I, tailed l, flagged 1, slashed 0), which matters for names such as IMG_0012; and it is the smallest file. Geist and Inter were rejected because their I, l and | have the same shape; the serifs (Literata, Source Serif 4, Newsreader) because they are 4 to 10 times larger and less clear at 13 sp. Devanagari names fall back to the system font, as before.
* **Decision (v2.5, 2026-12-22):** body text, buttons, chips and other labels (the body* and label* styles) also use **Atkinson Hyperlegible Next**, at Material's own sizes (16 / 14 / 12 sp body, 14 / 12 / 11 sp labels). On a Galaxy S24 at the normal display size, Paper Mono cut labels ("Spreadshee", "PDF too…", "On this", "20 De…"). Display, headline and title styles stay in Paper Mono, so headings keep the app's voice; cell references stay in the system monospace.

## Motion
* **Decision:** `MotionScheme.standard()` (springs without overshoot): quick, calm, no bounce. Pressable cards scale to 0.97. Transitions are skipped when system animations are off.

## Navigation and bars
* **M3:** large flexible app bars with a subtitle on top-level screens; floating toolbars for page actions; navigation rail from medium windows up, expanded on large windows; list-detail and supporting-pane layouts; window classes compact < 600, medium 600–839, expanded 840–1199, large 1200–1599, extra-large ≥ 1600.
* **Decision:** on compact windows the navigation is a docked bar on paper with a hairline above it, labelled tabs, a short ink indicator under the selected one, and a vermilion create key in the middle. Selected state, role and labels are exposed to accessibility services.

## Page appearance
Documents are never recoloured automatically when the app theme changes. Reading modes (as printed, sepia, dim, invert-keeping-colours) are an explicit choice, per document or as the default in Settings.


## Themes (v1.8)
* A theme is an `AppTheme` in `ui/theme/Theme.kt`: light and dark colour schemes, file-type inks, typography, the shape scale and `ControlShapes` (button, pressed button, connected segments, icon buttons, FAB, floating toolbar, dots, swatches, switch). Add one by building an `AppTheme` and appending it to `AppThemes.all` with a name string; Settings → Appearance → Look lists every entry with a preview. The choice is stored by id (`look` preference), so released ids never change. Light/dark/AMOLED and Material You apply on top of any theme.
* Controls never pick their own shape: `ExButton` family, `ExIconButton`, `ExIconToggle`, `BoxSwitch`, `ConnectedChoice` and the rail indicator read `LocalControls`. **Paper** is boxes: 6 dp buttons (3 dp pressed), 6/2 dp joined segments, 8 dp cards, square switch and page dots — the same corner language as the cards around them. **Classic** keeps pills and circles.
