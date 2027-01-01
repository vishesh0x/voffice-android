// Renders the Play Store images (phone + tablet screenshots, feature graphic, icon) from the Roborazzi shots.
// Usage: node render.js [locale]   (default en-US; also de-DE, es-ES, fr-FR, hi-IN, id-ID, pt-BR)
// English shots come from src/ and write to out/. A locale reads src/<locale>/ and writes out/<locale>/.
const { chromium } = require('playwright');
const path = require('path');
const fs = require('fs');
const dir = __dirname;
const locale = process.argv[2] || 'en-US';
// The StoreShots test classes that make each locale's shots (shot names are the same in every locale).
const CLASSES = {
  'de-DE': ['StorePhoneDe', 'StoreTabletDe'],
  'es-ES': ['StorePhoneEs', 'StoreTabletEs'],
  'fr-FR': ['StorePhoneFr', 'StoreTabletFr'],
  'hi-IN': ['StorePhoneHi', 'StoreTabletHi'],
  'id-ID': ['StorePhoneIn', 'StoreTabletIn'],
  'pt-BR': ['StorePhonePtBr', 'StoreTabletPtBr'],
};
if (locale !== 'en-US' && !CLASSES[locale]) { console.error('unknown locale ' + locale); process.exit(1); }
const out = locale === 'en-US' ? path.join(dir, 'out') : path.join(dir, 'out', locale);
for (const d of ['phoneScreenshots', 'sevenInchScreenshots', 'tenInchScreenshots']) fs.mkdirSync(path.join(out, d), { recursive: true });
const src = f => 'file://' + (locale === 'en-US' ? path.join(dir, 'src', f) : path.join(dir, 'src', locale, f));

const css = `
@font-face { font-family: PM; src: url('file://${dir}/paper_mono.ttf'); }
* { margin: 0; box-sizing: border-box; }
body { background: #F7F5F0; color: #1A1917; font-family: PM, 'Noto Sans Devanagari', 'Noto Sans', monospace; overflow: hidden; }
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
  ['ScreenFlowsTest-flow-doc-format-panel.png', 'Format like a<br><em>desktop app</em>', 'Styles, tables, images, headers, footers, footnotes.'],
  ['ScreenFlowsTest-flow-doc-mailmerge.png', '<em>Mail merge</em> from<br>a spreadsheet', 'One letter, a whole list, a PDF for each person.'],
  ['ScreenShots-scans.png', 'Scan paper to<br><em>searchable PDF</em>', 'Edge detection, clean-up filters, text recognition.'],
];
const tablet = [
  ['TabletShots-home.png', 'Your whole office, <em>offline</em>'],
  ['TabletShots-report_docx.png', 'Word files that <em>look right</em>'],
  ['TabletShots-tools.png', 'Edit, sign and convert <em>PDFs</em>'],
  ['TabletShots-comments_docx.png', 'Comments and <em>tracked changes</em>'],
  ['TabletShots-sales_xlsx.png', 'Spreadsheets with <em>real formulas</em>'],
  ['TabletShots-launch_pptx.png', 'Slides you can <em>edit and present</em>'],
  ['TabletShots-home-dark.png', 'Dark mode, <em>easy on the eyes</em>'],
];


// Captions per locale, in the same order as phone/tablet above. Plain JSON, so render.py can read it too.
const LOCALES = {
 "de-DE": {
  "phone": [
   [
    "Ihr ganzes Büro,<br><em>offline</em>",
    "Dokumente, Tabellen, Folien, PDFs und ein Scanner. Keine Werbung, kein Konto."
   ],
   [
    "Word-Dateien,<br>die <em>gut aussehen</em>",
    "DOCX, DOC, ODT, RTF und Markdown, wie auf der Seite."
   ],
   [
    "PDFs <em>bearbeiten</em><br>und signieren",
    "Zusammenführen, zuschneiden, schwärzen, vergleichen, PDF zu Word."
   ],
   [
    "Tabellen mit<br><em>echten Formeln</em>",
    "XLSX, XLS, ODS und CSV, Diagramme und Formatierung."
   ],
   [
    "Folien <em>bearbeiten</em><br>und zeigen",
    "PPTX, PPT und ODP, mit Referentenansicht."
   ],
   [
    "Formatieren wie<br>eine <em>Desktop-App</em>",
    "Stile, Tabellen, Bilder, Kopf- und Fußzeilen, Fußnoten."
   ],
   [
    "Serienbrief aus<br>einer <em>Tabelle</em>",
    "Ein Brief, eine ganze Liste, ein PDF für jede Person."
   ],
   [
    "Papier scannen,<br><em>PDF mit Text</em>",
    "Kantenerkennung, Filter und Texterkennung."
   ]
  ],
  "tablet": [
   "Ihr ganzes Büro, <em>offline</em>",
   "Word-Dateien, die <em>gut aussehen</em>",
   "PDFs bearbeiten, signieren und <em>umwandeln</em>",
   "Kommentare und <em>Änderungen verfolgen</em>",
   "Tabellen mit <em>echten Formeln</em>",
   "Folien <em>bearbeiten und zeigen</em>",
   "<em>Dunkler Modus</em>, gut für die Augen"
  ],
  "feature": [
   "Texte, Tabellen, Folien,<br>PDFs und ein Scanner.",
   "Privat, offline, werbefrei"
  ]
 },
 "es-ES": {
  "phone": [
   [
    "Tu oficina entera,<br><em>sin conexión</em>",
    "Documentos, hojas, presentaciones, PDF y un escáner. Sin anuncios, sin cuenta."
   ],
   [
    "Archivos de Word<br>que se ven <em>bien</em>",
    "DOCX, DOC, ODT, RTF y Markdown, como en la página."
   ],
   [
    "Edita, firma y<br>convierte <em>PDF</em>",
    "Une, recorta, oculta, compara, PDF a Word."
   ],
   [
    "Hojas con<br><em>fórmulas reales</em>",
    "XLSX, XLS, ODS y CSV, gráficos y formato."
   ],
   [
    "Diapositivas para<br><em>editar y mostrar</em>",
    "PPTX, PPT y ODP, con vista del orador."
   ],
   [
    "Formato como una<br>app de <em>escritorio</em>",
    "Estilos, tablas, imágenes, encabezados, pies y notas."
   ],
   [
    "Combinar correo<br>desde una <em>hoja</em>",
    "Una carta, una lista entera, un PDF por persona."
   ],
   [
    "Escanea papel a<br><em>PDF con texto</em>",
    "Detección de bordes, filtros y reconocimiento de texto."
   ]
  ],
  "tablet": [
   "Tu oficina entera, <em>sin conexión</em>",
   "Archivos de Word que se ven <em>bien</em>",
   "Edita, firma y convierte <em>PDF</em>",
   "Comentarios y <em>control de cambios</em>",
   "Hojas de cálculo con <em>fórmulas reales</em>",
   "Presentaciones para <em>editar y mostrar</em>",
   "<em>Modo oscuro</em>, fácil para la vista"
  ],
  "feature": [
   "Documentos, hojas y PDF,<br>presentaciones y escáner.",
   "Privado y sin anuncios"
  ]
 },
 "fr-FR": {
  "phone": [
   [
    "Tout votre bureau,<br><em>hors ligne</em>",
    "Documents, tableurs, diapos, PDF et un scanner. Sans pub, sans compte."
   ],
   [
    "Des fichiers Word<br>qui <em>rendent bien</em>",
    "DOCX, DOC, ODT, RTF et Markdown, comme sur la page."
   ],
   [
    "Éditez, signez,<br>convertissez <em>PDF</em>",
    "Fusionner, rogner, masquer, comparer, PDF vers Word."
   ],
   [
    "Tableurs avec de<br><em>vraies formules</em>",
    "XLSX, XLS, ODS et CSV, graphiques et mise en forme."
   ],
   [
    "Des diapos à<br><em>éditer, présenter</em>",
    "PPTX, PPT et ODP, avec vue présentateur."
   ],
   [
    "Comme une app<br><em>ordinateur</em>",
    "Styles, tableaux, images, en-têtes, pieds et notes."
   ],
   [
    "Publipostage<br>depuis un <em>tableur</em>",
    "Une lettre, toute une liste, un PDF par personne."
   ],
   [
    "Du papier aux<br><em>PDF cherchables</em>",
    "Détection des bords, filtres et reconnaissance de texte."
   ]
  ],
  "tablet": [
   "Tout votre bureau, <em>hors ligne</em>",
   "Des fichiers Word qui <em>rendent bien</em>",
   "Éditez, signez et convertissez des <em>PDF</em>",
   "Commentaires et <em>suivi des modifications</em>",
   "Tableurs avec de <em>vraies formules</em>",
   "Des diapos à <em>éditer et présenter</em>",
   "<em>Mode sombre</em>, doux pour les yeux"
  ],
  "feature": [
   "Documents, tableurs, diapos,<br>PDF et un scanner.",
   "Privé. Hors ligne. Sans pub."
  ]
 },
 "hi-IN": {
  "phone": [
   [
    "आपका पूरा ऑफ़िस,<br><em>ऑफ़लाइन</em>",
    "दस्तावेज़, शीट, स्लाइड, PDF और स्कैनर। कोई विज्ञापन नहीं, कोई खाता नहीं।"
   ],
   [
    "Word फ़ाइलें जो<br><em>सही दिखें</em>",
    "DOCX, DOC, ODT, RTF और Markdown, पेज जैसी ही।"
   ],
   [
    "<em>PDF</em> बदलें,<br>साइन करें",
    "जोड़ें, काटें, छिपाएँ, तुलना करें, PDF से Word।"
   ],
   [
    "शीट असली<br><em>फ़ॉर्मूलों</em> के साथ",
    "XLSX, XLS, ODS और CSV, चार्ट और फ़ॉर्मेटिंग।"
   ],
   [
    "स्लाइड <em>बदलें</em><br>और दिखाएँ",
    "PPTX, PPT और ODP, प्रस्तुतकर्ता दृश्य के साथ।"
   ],
   [
    "<em>डेस्कटॉप ऐप</em> जैसा<br>फ़ॉर्मेट",
    "स्टाइल, तालिका, तस्वीरें, हेडर, फ़ुटर, फ़ुटनोट।"
   ],
   [
    "शीट से <em>मेल मर्ज</em>",
    "एक पत्र, पूरी सूची, हर व्यक्ति के लिए एक PDF।"
   ],
   [
    "कागज़ स्कैन करें,<br><em>खोजने योग्य PDF</em>",
    "किनारा पहचान, सफ़ाई फ़िल्टर और टेक्स्ट पहचान।"
   ]
  ],
  "tablet": [
   "आपका पूरा ऑफ़िस, <em>ऑफ़लाइन</em>",
   "Word फ़ाइलें जो <em>सही दिखें</em>",
   "PDF बदलें, साइन और <em>कन्वर्ट</em> करें",
   "टिप्पणियाँ और <em>बदलाव ट्रैकिंग</em>",
   "शीट असली <em>फ़ॉर्मूलों</em> के साथ",
   "स्लाइड <em>बदलें और दिखाएँ</em>",
   "<em>डार्क मोड</em>, आँखों के लिए आसान"
  ],
  "feature": [
   "दस्तावेज़, शीट, स्लाइड,<br>PDF और स्कैनर।",
   "निजी। ऑफ़लाइन। बिना विज्ञापन।"
  ]
 },
 "id-ID": {
  "phone": [
   [
    "Kantor lengkap,<br><em>offline</em>",
    "Dokumen, spreadsheet, slide, PDF, dan pemindai. Tanpa iklan, tanpa akun."
   ],
   [
    "File Word yang<br><em>tampil tepat</em>",
    "DOCX, DOC, ODT, RTF, dan Markdown, seperti di halaman."
   ],
   [
    "Tanda tangani dan<br>konversi <em>PDF</em>",
    "Edit, gabung, potong, sensor, bandingkan, PDF ke Word."
   ],
   [
    "Spreadsheet dengan<br><em>rumus asli</em>",
    "XLSX, XLS, ODS, dan CSV, bagan dan format."
   ],
   [
    "Slide untuk <em>diedit</em><br>dan ditampilkan",
    "PPTX, PPT, dan ODP, dengan tampilan presenter."
   ],
   [
    "Format seperti<br>aplikasi <em>desktop</em>",
    "Gaya, tabel, gambar, header, footer, catatan kaki."
   ],
   [
    "Mail merge dari<br><em>spreadsheet</em>",
    "Satu surat, satu daftar penuh, PDF untuk tiap orang."
   ],
   [
    "Pindai jadi<br><em>PDF bisa dicari</em>",
    "Deteksi tepi, filter bersih, pengenalan teks."
   ]
  ],
  "tablet": [
   "Kantor lengkap Anda, <em>offline</em>",
   "File Word yang <em>tampil tepat</em>",
   "Edit, tanda tangan, konversi <em>PDF</em>",
   "Komentar dan <em>lacak perubahan</em>",
   "Spreadsheet dengan <em>rumus asli</em>",
   "Slide untuk <em>diedit dan ditampilkan</em>",
   "<em>Mode gelap</em>, nyaman di mata"
  ],
  "feature": [
   "Dokumen, spreadsheet, slide,<br>PDF, dan pemindai.",
   "Offline, tanpa iklan"
  ]
 },
 "pt-BR": {
  "phone": [
   [
    "Escritório todo,<br><em>offline</em>",
    "Documentos, planilhas, slides, PDFs e um scanner. Sem anúncios, sem conta."
   ],
   [
    "Arquivos do Word<br>com <em>visual certo</em>",
    "DOCX, DOC, ODT, RTF e Markdown, como na página."
   ],
   [
    "Edite, assine e<br>converta <em>PDFs</em>",
    "Junte, corte, oculte, compare, PDF para Word."
   ],
   [
    "Planilhas com<br><em>fórmulas reais</em>",
    "XLSX, XLS, ODS e CSV, gráficos e formatação."
   ],
   [
    "Slides para <em>editar</em><br>e apresentar",
    "PPTX, PPT e ODP, com visão do apresentador."
   ],
   [
    "Formate como<br>app de <em>computador</em>",
    "Estilos, tabelas, imagens, cabeçalhos, rodapés e notas."
   ],
   [
    "Mala direta de<br>uma <em>planilha</em>",
    "Uma carta, uma lista inteira, um PDF por pessoa."
   ],
   [
    "Escaneie para<br><em>PDF pesquisável</em>",
    "Detecção de bordas, filtros e reconhecimento de texto."
   ]
  ],
  "tablet": [
   "Seu escritório todo, <em>offline</em>",
   "Arquivos do Word com <em>visual certo</em>",
   "Edite, assine e converta <em>PDFs</em>",
   "Comentários e <em>controle de alterações</em>",
   "Planilhas com <em>fórmulas de verdade</em>",
   "Slides para <em>editar e apresentar</em>",
   "<em>Modo escuro</em>, bom para os olhos"
  ],
  "feature": [
   "Docs, planilhas, slides,<br>PDFs e um scanner.",
   "Offline, sem anúncios"
  ]
 }
};

const PHONE_SHOTS = ['home', 'report_docx', 'tools', 'sales_xlsx', 'launch_pptx', 'flow-doc-format-panel', 'flow-doc-mailmerge', 'scans'];
const TABLET_SHOTS = ['home', 'report_docx', 'tools', 'comments_docx', 'sales_xlsx', 'launch_pptx', 'home-dark'];
const phoneList = locale === 'en-US' ? phone
  : PHONE_SHOTS.map((n, i) => [`${CLASSES[locale][0]}-${n}.png`, LOCALES[locale].phone[i][0], LOCALES[locale].phone[i][1]]);
const tabletList = locale === 'en-US' ? tablet
  : TABLET_SHOTS.map((n, i) => [`${CLASSES[locale][1]}-${n}.png`, LOCALES[locale].tablet[i]]);
const featureLines = locale === 'en-US'
  ? ['Docs, sheets, slides,<br>PDFs and a scanner.', 'Private. Offline. No ads.']
  : LOCALES[locale].feature;
const featureShots = locale === 'en-US'
  ? ['ScreenShots-report_docx.png', 'ScreenShots-sales_xlsx.png']
  : [`${CLASSES[locale][0]}-report_docx.png`, `${CLASSES[locale][0]}-sales_xlsx.png`];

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
    <div style="font-size:27px;line-height:1.4;width:430px">${featureLines[0]}</div>
    <div style="font-size:27px;line-height:1.4;color:#C4421A">${featureLines[1]}</div>
    <div class="frame" style="--b:8px;--r:22px;position:absolute;left:530px;top:70px;transform:rotate(-4deg)"><img src="${src(featureShots[0])}" style="width:220px"></div>
    <div class="frame" style="--b:8px;--r:22px;position:absolute;left:750px;top:44px;transform:rotate(3deg)"><img src="${src(featureShots[1])}" style="width:220px"></div>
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
  for (const [i, s] of phoneList.entries()) await shot(phonePage(s), 1080, 1920, `phoneScreenshots/${i + 1}.png`);
  for (const [i, s] of tabletList.entries()) {
    await shot(tabletPage(s, 1920, 1200), 1920, 1200, `sevenInchScreenshots/${i + 1}.png`);
    await shot(tabletPage(s, 2560, 1600), 2560, 1600, `tenInchScreenshots/${i + 1}.png`);
  }
  await shot(feature(), 1024, 500, 'featureGraphic.png');
  if (locale === 'en-US') await shot(`<style>body{margin:0}</style>${iconSvg('10 10 88 88', 512)}`, 512, 512, 'icon.png');
  await b.close();
})();
