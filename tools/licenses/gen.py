#!/usr/bin/env python3
"""Writes app/src/main/assets/licenses/: the third-party list and licence texts that Settings -> Open source licences shows.

Run from the repository root after a dependency changes:  python3 tools/licenses/gen.py
Rust crates come from `cargo metadata` (the crates the Android library links); Android, Kotlin and font entries are listed below
by hand because Gradle has no offline equivalent. Each line of index.tsv is: group, name, version, licence, text file.
"""
import json, os, re, subprocess, sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
OUT = os.path.join(ROOT, "app/src/main/assets/licenses")
# The Rust workspace is in voffice-core: a sibling checkout, or the submodule inside this repository.
RUST = next((p for p in (os.path.join(ROOT, "..", "voffice-core", "rust"), os.path.join(ROOT, "voffice-core", "rust"))
             if os.path.isdir(p)), os.path.join(ROOT, "rust"))

# (group, name, version, licence, shared text) for libraries Gradle adds. Keep in step with app/build.gradle.kts.
ANDROID = [
    ("Android", "AndroidX Compose (UI, Foundation, Material 3, Animation)", "BOM 2026.12.00", "Apache-2.0", "apache-2.0.txt"),
    ("Android", "AndroidX Core, Activity, Lifecycle, Navigation", "", "Apache-2.0", "apache-2.0.txt"),
    ("Android", "AndroidX DataStore, ExifInterface, Window, SplashScreen", "", "Apache-2.0", "apache-2.0.txt"),
    ("Android", "AndroidX CameraX", "1.7.0", "Apache-2.0", "apache-2.0.txt"),
    ("Android", "Material icons", "", "Apache-2.0", "apache-2.0.txt"),
    ("Android", "Kotlin standard library, kotlinx.coroutines", "", "Apache-2.0", "apache-2.0.txt"),
    ("Android", "JNA (Java Native Access)", "5.19.1", "Apache-2.0 OR LGPL-2.1", "apache-2.0.txt"),
    ("Fonts", "Paper Mono (from Geist Mono)", "", "OFL-1.1", "ofl-paper-mono.txt"),
    ("Fonts", "Atkinson Hyperlegible Next", "", "OFL-1.1", "ofl-atkinson.txt"),
]
# Text recognition: ML Kit with its bundled models (Gradle dependencies, listed by hand like the Android ones).
EXTRA = [
    ("Text recognition", "Google ML Kit Text Recognition v2 (Latin, Devanagari, Chinese, Japanese, Korean models)", "16.0.1",
     "ML Kit Terms of Service", "mlkit.txt"),
    # The word list of the thesaurus and the grammar check, inside voffice-core (made by rust/tools/words/make.py).
    ("Words", "Open English WordNet (from Princeton WordNet)", "2026 edition", "CC-BY-4.0", "words.txt"),
]

def crate_rows():
    meta = json.loads(subprocess.check_output(["cargo", "metadata", "--format-version", "1", "--filter-platform", "aarch64-linux-android"],
                                              cwd=RUST))
    pk = {p["id"]: p for p in meta["packages"]}
    nodes = {n["id"]: n for n in meta["resolve"]["nodes"]}
    root = next(i for i in pk if pk[i]["name"] == "documents-ffi")
    seen, stack = set(), [root]
    while stack:
        i = stack.pop()
        if i in seen: continue
        seen.add(i)
        for d in nodes[i]["deps"]:
            if any(k["kind"] in (None, "normal") for k in d["dep_kinds"]): stack.append(d["pkg"])
    return sorted((pk[i] for i in seen if pk[i]["source"]), key=lambda p: p["name"])

def licence_files(p):
    d = os.path.dirname(p["manifest_path"])
    return sorted(f for f in os.listdir(d) if re.match(r"(?i)(licen[cs]e|copying|unlicense)", f) and os.path.isfile(os.path.join(d, f)))

def main():
    os.makedirs(os.path.join(OUT, "texts"), exist_ok=True)
    for f in os.listdir(os.path.join(OUT, "texts")): os.remove(os.path.join(OUT, "texts", f))
    shared = {"ofl-paper-mono.txt": "docs/licenses/PaperMono-OFL.txt", "ofl-atkinson.txt": "docs/licenses/AtkinsonHyperlegibleNext-OFL.txt",
              "mlkit.txt": "docs/licenses/MLKit-notice.txt"}
    shared["words.txt"] = os.path.join(RUST, "core/src/docs/words/LICENSE.txt")
    for k, v in shared.items():
        open(os.path.join(OUT, "texts", k), "w").write(open(os.path.join(ROOT, v)).read())
    rows = list(ANDROID)
    apache = mpl = None
    for p in crate_rows():
        files = licence_files(p); d = os.path.dirname(p["manifest_path"]); lic = p["license"] or "see crate"
        texts = {f: open(os.path.join(d, f), errors="replace").read() for f in files}
        for f, t in texts.items():
            if apache is None and "Apache License" in t and "Version 2.0" in t and len(t) > 9000: apache = t
            if mpl is None and "Mozilla Public License Version 2.0" in t: mpl = t
        # The crate's own short licence (MIT, BSD, Zlib, Unicode): it carries the authors' copyright line, which those licences ask to keep.
        own = [t for f, t in texts.items() if not ("Apache License" in t and len(t) > 9000) and "Mozilla Public License" not in t]
        if own:
            name = f"crate-{p['name']}.txt"
            open(os.path.join(OUT, "texts", name), "w").write("\n\n".join(own))
        elif "MPL" in lic: name = "mpl-2.0.txt"
        else: name = "apache-2.0.txt"
        rows.append(("Rust", p["name"], p["version"], lic, name))
    if mpl is None: mpl = open(os.path.join(ROOT, "docs/licenses/MPL-2.0.txt")).read()  # UniFFI ships no licence file in its crates
    if apache is None or mpl is None: sys.exit("No Apache-2.0 or MPL-2.0 text found in the crates: run `cargo fetch` in rust/ first.")
    open(os.path.join(OUT, "texts", "apache-2.0.txt"), "w").write(apache)
    open(os.path.join(OUT, "texts", "mpl-2.0.txt"), "w").write(mpl)
    with open(os.path.join(OUT, "index.tsv"), "w") as f:
        for r in rows + EXTRA: f.write("\t".join(r) + "\n")
    print(f"{len(rows) + len(EXTRA)} entries, {len(os.listdir(os.path.join(OUT, 'texts')))} texts in {OUT}")

if __name__ == "__main__":
    main()
