# Voffice brand

The mark is one strip of paper folded into a **V**. The ink arm is the front of the strip; the vermilion arm is its back, turned up over the fold.

| File | Use |
|---|---|
| `voffice-mark.svg` | The mark alone, ink and vermilion, for light backgrounds |
| `voffice-mark-paper.svg` | The mark alone, paper and vermilion, for dark backgrounds |
| `voffice-mark-mono.svg` | One colour (the themed-icon shape, with the gap along the fold) |
| `voffice-icon.svg` | The app icon: the mark on the paper tile, cropped to the 72 dp visible area |
| `voffice-icon-dark.svg` | The mark on a warm-black tile (for dark pages only, not the launcher) |
| `voffice-icon-512.png` | 512 px icon (same as the store icon) |
| `geometry.json` | The paths and the parameters they come from |

Colours: ink `#1A1917`, vermilion `#C4421A`, paper `#F7F5F0` (tile gradient `#FBF9F4` to `#EFEBE3`).

Rules:
* Keep the ink arm on the left and the vermilion arm on top of it. Do not rotate, outline, add shadows or put text inside the mark.
* Clear space around the mark: at least the width of one arm.
* Smallest size: 16 px for the mark alone, 24 px for the icon.
* The launcher layers (`app/src/main/res/drawable/ic_launcher_*.xml`) use the same paths, inside the 66 dp safe zone (farthest point 32.8 dp from the centre).

## Store assets
`tools/store-media/render.js` builds them from the Robolectric screen renders, in the paper look with Paper Mono type.

| Asset | Size | Content |
|---|---|---|
| Feature graphic | 1024×500 | The mark and "Voffice", "Docs, sheets, slides, PDFs and a scanner." and "Private. Offline. No ads." in vermilion, with a Word file and a sheet in tilted phone frames |
| Store icon | 512×512 | The mark on the paper tile (same as `voffice-icon-512.png`) |
| Phone screenshots | 1080×1920 | A two-line caption (one word in vermilion italic) and one short line under it |
| Tablet screenshots | 1920×1200, 2560×1600 | A one-line caption |

Rules:
* The feature graphic must still read with its text cut off: the mark and the two screens carry it.
* One benefit per caption, in plain words. The first three screenshots get the most views, so they show Home, a Word file and the PDF tools.
* Show only what the app does. No device brand, no award, no price, no "best" or "#1".
* Captions use ink on paper; vermilion only for the one stressed word.
