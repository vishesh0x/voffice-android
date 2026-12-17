// Renders the Play Store images (phone + tablet screenshots, feature graphic, icon) from the Roborazzi shots.
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');
const dir = __dirname;
const out = path.join(dir, 'out');
for (const d of ['phoneScreenshots', 'sevenInchScreenshots', 'tenInchScreenshots']) fs.mkdirSync(path.join(out, d), { recursive: true });
const src = f => 'file://' + path.join(dir, 'src', f);

const css = `
@font-face { font-family: PM; src: url('file://${dir}/paper_mono.ttf'); }
* { margin: 0; box-sizing: border-box; }
body { background: #F7F5F0; color: #1A1917; font-family: PM, monospace; overflow: hidden; }
.cap { font-size: var(--h); line-height: 1.12; letter-spacing: -0.02em; font-weight: 500; }
.cap em { font-style: normal; color: #C4421A; }
.sub { color: #5C5850; font-size: var(--s); margin-top: calc(var(--s) * .5); line-height: 1.35; }
.frame { background: #1A1917; padding: var(--b); border-radius: var(--r); box-shadow: 0 30px 60px -30px rgba(26,25,23,.45); }
.frame img { display: block; border-radius: calc(var(--r) - var(--b)); }
.rule { height: 4px; width: 72px; background: #C4421A; margin-bottom: 28px; }
`;

const phone = [
  ['ScreenShots-home.png', 'Your whole office,<br><em>offline</em>', 'Docs, sheets, slides, PDFs and a scanner. No ads, no account.'],
  ['ScreenShots-report_docx.png', 'Word files that<br><em>look right</em>', 'DOCX, DOC, ODT, RTF and Markdown, laid out like the page.'],
  ['ScreenShots-tools.png', 'Edit, sign and<br>convert <em>PDFs</em>', 'Merge, crop, redact, compare, PDF to Word.'],
  ['ScreenShots-sales_xlsx.png', 'Spreadsheets with<br><em>real formulas</em>', 'XLSX, XLS, ODS and CSV, charts and formatting.'],
  ['ScreenShots-launch_pptx.png', 'Slides you can<br><em>edit and present</em>', 'PPTX, PPT and ODP, with presenter view.'],
  ['ScreenFlowsTest-flow-doc-format-panel.png', 'Format like a<br><em>desktop</em> editor', 'Fonts, colours, styles, lists, tables and pictures.'],
  ['ScreenFlowsTest-flow-doc-mailmerge.png', '<em>Mail merge</em><br>from a sheet', 'One letter per row from CSV, Excel or ODS.'],
  ['ScreenShots-scans.png', 'Scan paper into<br><em>searchable PDFs</em>', 'Edge detection and clean-paper filters, on-device.'],
];
const tablet = [
  ['TabletShots-home.png', 'Your whole office, <em>offline</em>'],
  ['TabletShots-report_docx.png', 'Word files that <em>look right</em>'],
  ['TabletShots-tools.png', 'Edit, sign and convert <em>PDFs</em>'],
  ['TabletShots-comments_docx.png', 'Comments and <em>tracked changes</em>'],
  ['TabletShots-sales_xlsx.png', 'Spreadsheets with <em>real formulas</em>'],
  ['TabletShots-launch_pptx.png', 'Slides you can <em>edit and present</em>'],
  ['TabletShots-home-dark.png', 'Easy on the eyes, <em>day and night</em>'],
];

function phonePage([img, cap, sub]) {
  return `<style>${css} :root{--h:84px;--s:38px;--b:16px;--r:40px}</style>
  <div style="width:1080px;height:1920px;padding:110px 90px 0;display:flex;flex-direction:column;align-items:center">
    <div style="width:100%"><div class="rule"></div><div class="cap">${cap}</div><div class="sub">${sub}</div></div>
    <div class="frame" style="margin-top:70px"><img src="${src(img)}" style="width:620px"></div>
  </div>`;
}
function tabletPage([img, cap], W, H) {
  const k = W / 2560;
  return `<style>${css} :root{--h:${Math.round(76 * k)}px;--s:0px;--b:${Math.round(14 * k)}px;--r:${Math.round(36 * k)}px}</style>
  <div style="width:${W}px;height:${H}px;padding:${Math.round(90 * k)}px ${Math.round(150 * k)}px 0;display:flex;flex-direction:column;align-items:center">
    <div style="width:100%;display:flex;align-items:center;gap:${Math.round(32 * k)}px"><div class="rule" style="margin:0"></div><div class="cap">${cap}</div></div>
    <div class="frame" style="margin-top:${Math.round(70 * k)}px"><img src="${src(img)}" style="width:${Math.round(2060 * k)}px"></div>
  </div>`;
}
// The launcher icon (docs/brand/voffice-icon.svg): the folded V on the paper tile.
const iconSvg = (vb, size) => `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="${vb}">
  <defs><linearGradient id="g" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FBF9F4"/><stop offset="1" stop-color="#EFEBE3"/></linearGradient></defs>
  <rect x="0" y="0" width="108" height="108" fill="url(#g)"/>
  <path fill="#1A1917" d="M44.27,76.05 L44.42,76.32 L44.62,76.55 L44.86,76.74 L45.14,76.88 L45.43,76.97 L45.73,77.00 L60.84,77.00 L61.16,76.97 L61.46,76.87 L61.74,76.72 L61.98,76.52 L62.18,76.27 L62.33,75.99 L62.42,75.68 L62.44,75.37 L62.40,75.05 L62.30,74.75 L42.38,30.00 L42.23,29.73 L42.02,29.49 L41.77,29.30 L41.49,29.16 L41.19,29.08 L40.88,29.06 L40.57,29.09 L40.27,29.19 L27.66,34.81 L27.39,34.96 L27.15,35.17 L26.96,35.41 L26.82,35.69 L26.74,36.00 L26.71,36.31 L26.75,36.62 L26.85,36.92 Z"/>
  <path fill="#C4421A" d="M45.70,74.75 L45.60,75.05 L45.56,75.37 L45.58,75.68 L45.67,75.99 L45.82,76.27 L46.02,76.52 L46.26,76.72 L46.54,76.87 L46.84,76.97 L47.16,77.00 L62.27,77.00 L62.57,76.97 L62.86,76.88 L63.14,76.74 L63.38,76.55 L63.58,76.32 L63.73,76.05 L81.15,36.92 L81.25,36.62 L81.29,36.31 L81.26,36.00 L81.18,35.69 L81.04,35.41 L80.85,35.17 L80.61,34.96 L80.34,34.81 L67.73,29.19 L67.43,29.09 L67.12,29.06 L66.81,29.08 L66.51,29.16 L66.23,29.30 L65.98,29.49 L65.77,29.73 L65.62,30.00 Z"/></svg>`;
function feature() {
  return `<style>${css}</style>
  <div style="width:1024px;height:500px;position:relative;padding:70px 64px">
    <div style="display:flex;align-items:center;gap:22px">
      <div style="width:88px;height:88px">${iconSvg('16 16 76 76', 88).replace(/<rect[^>]*\/>/, '')}</div>
      <div style="font-size:72px;letter-spacing:-0.03em">Voffice</div></div>
    <div class="rule" style="margin:40px 0 22px"></div>
    <div style="font-size:27px;line-height:1.4;width:430px">Docs, sheets, slides,<br>PDFs and a scanner.</div>
    <div style="font-size:27px;line-height:1.4;color:#C4421A">Private. Offline. No ads.</div>
    <div class="frame" style="--b:8px;--r:22px;position:absolute;left:530px;top:70px;transform:rotate(-4deg)"><img src="${src('ScreenShots-report_docx.png')}" style="width:220px"></div>
    <div class="frame" style="--b:8px;--r:22px;position:absolute;left:750px;top:44px;transform:rotate(3deg)"><img src="${src('ScreenShots-sales_xlsx.png')}" style="width:220px"></div>
  </div>`;
}

(async () => {
  const b = await chromium.launch();
  async function shot(html, w, h, file) {
    const p = await b.newPage({ viewport: { width: w, height: h }, deviceScaleFactor: 1 });
    const f = path.join(dir, 'page.html'); fs.writeFileSync(f, '<!doctype html><meta charset="utf-8">' + html);
    await p.goto('file://' + f, { waitUntil: 'load' });
    await p.evaluate(() => document.fonts.ready);
    await p.screenshot({ path: path.join(out, file) });
    await p.close();
  }
  for (const [i, s] of phone.entries()) await shot(phonePage(s), 1080, 1920, `phoneScreenshots/${i + 1}.png`);
  for (const [i, s] of tablet.entries()) {
    await shot(tabletPage(s, 1920, 1200), 1920, 1200, `sevenInchScreenshots/${i + 1}.png`);
    await shot(tabletPage(s, 2560, 1600), 2560, 1600, `tenInchScreenshots/${i + 1}.png`);
  }
  await shot(feature(), 1024, 500, 'featureGraphic.png');
  await shot(`<style>body{margin:0}</style>${iconSvg('10 10 88 88', 512)}`, 512, 512, 'icon.png');
  await b.close();
})();
