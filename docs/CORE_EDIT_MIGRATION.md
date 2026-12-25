# Moving Android editors to the core edit layer

State on 2026-12-25. The Rust core has an edit layer
(`rust/core/src/edit/`: WordEdit, SheetEdit, DeckEdit, PdfEdit) with its own
undo. Linux uses it directly as a crate. Android cannot yet: UniFFI does not
expose the edit types, so Android edits through the shared Kotlin model.
Every editing fix is written twice, or Android lacks it. This document maps
the current state and the order to move.

## Current model and undo, per editor

Shared Kotlin is 4,564 lines. The model classes and their histories:

| Editor | Model (shared) | Undo today | Where |
| --- | --- | --- | --- |
| Word | `DocModel`/`Para`/`Run` (Docx.kt, 735 lines) | `DocHistory`: paragraph snapshots with sharing, up to 100 steps, fewer for very long documents | Docx.kt; used by WordScreen |
| Sheets | `Workbook`/`Sheet` (Xlsx.kt, 658 lines) | `SheetSnap` stacks in the UI state, one sheet at a time, trimmed by `SheetSnap.trim` | SheetState.kt (app) |
| Slides | `DeckDoc` interface; `PptxDoc`/`OdpDoc` over the Rust `DeckHandle` (RustDeck.kt) | Whole-package byte snapshots, 30 steps or 64 MB, typing grouped at 1.5 s | DeckSnapshotHistory (shared), used by DeckScreen |
| PDF | `PdfBackend` interface, `RustPdf` object | No document undo. Page organiser keeps a page-list history; annotation and presenter ink keep stroke lists | PdfViewer.kt, PageOrganizer.kt, Annotate.kt |

Usage weight (files referencing the type, app + shared): Sheet 38 files,
DocModel 23, DeckDoc 9, Workbook 12, PdfBackend 3. Sheets is the most
coupled editor. PDF is the least, but it also has the least editing.

`UndoStack<T>` in PlatformLogic.kt is for platform actions (file
operations), not editors. It stays.

## First slice: Slides

Slides is the smallest safe slice, for three reasons:

1. The deck model already lives in Rust. `DeckDoc` is an interface over the
   Rust `DeckHandle`; Kotlin holds records for drawing, not the document.
2. Its undo is the most expensive in the app: a full package write for every
   edit group, up to 64 MB of snapshots. Core DeckEdit undo removes that.
3. The screen already funnels every edit through one `edit(typing) { }`
   function and one pair of undo/redo buttons.

Done as preparation (no FFI dependency): the snapshot history moved out of
DeckScreen into `DeckSnapshotHistory` in shared, behind the new
`EditorHistory` interface (`office/EditorHistory.kt`), with unit tests.
DeckScreen calls `history.record/undo/redo/canUndo/canRedo` only.

DeckEdit is now exposed over UniFFI (`DeckEditHandle` in core
`rust/ffi/src/edit.rs`). Done behind a flag, default off
(`CoreEditFlags.deckHistory = false`; DeckScreen still uses
`DeckSnapshotHistory`):

1. `CoreDeckHistory : EditorHistory` exists in shared
   (`office/CoreDeckHistory.kt`), wrapping `DeckEditHandle` through a
   testable `DeckEditPort`. canUndo/canRedo/version are Compose snapshot
   state republished after every mutation. `record(typing)` only breaks
   grouping (`pause`) for non-typing edits: core operations create their
   own undo steps, so `record` cannot capture an edit made on DeckDoc.
   Edits must run through `CoreDeckHistory.edit { handle -> ... }`, which
   then syncs the rendering DeckDoc by reopening it from
   `handle.save(name).bytes`. Undo/redo sync the same way. That reopen is
   a full package write per edit group, the same cost snapshots pay today;
   it goes away only when rendering reads from the edit handle.
   Turning the flag on without routing edits through `edit` desyncs the
   two copies. Do not do it.
2. Route DeckScreen edits through the core edit operations instead of
   mutating `DeckDoc` directly, one command group at a time. Keep
   `DeckDoc` for drawing records. First group done (2026-12-25, flag
   still default off): slide add/duplicate/delete/move, from the slide
   menu, the sorter, the edit panel buttons, the layout picker and the
   filmstrip drag, go through `DeckScreen.slideCommand`, which runs a
   `DeckSlideCommand` on `CoreDeckHistory` while the flag is on and the
   old DeckDoc edit while it is off. Outline mode is unchanged. Safety
   while other edits still land on DeckDoc: the snapshot history records
   before each core slide command, undo/redo use the core history only
   when the DeckDoc version is exactly the one the core copy produced,
   and otherwise fall back to snapshots and drop the core copy, which is
   rebuilt from the current deck before the next slide command. Known
   difference while the flag is on: a core-added slide has empty
   placeholders, where DeckDoc wrote localised placeholder text. Next
   groups: text, then shapes, then tables/charts.
3. Delete `DeckSnapshotHistory` when no screen uses it.
4. Watch the outline mode: it has its own `BSlide` list and history in
   DeckScreen. It moves last, or stays Kotlin if core has no outline edit.

## Then: Word, Sheets, PDF

Word second. `DocHistory` is already one class behind WordScreen's
`undoStep/redoStep`, so the seam is small; the work is the model. WordScreen
and DocBlocks read `Para`/`Run` directly (85 references to DocModel), so the
screen needs a read model from core (paragraph records per version) before
edits can move. Move in this order: history first (core undo, Kotlin model
re-read after undo), then text edits, then formatting, then tables/images.

Sheets third. It is the most coupled (241 references to `Sheet`) and the
formula engine already lives in Rust, so the gain is undo and edit
semantics, not calculation. `SheetState` holds selection, menus and dialogs
as well as the workbook; split the workbook/history part behind
`EditorHistory` first, as was done for the deck.

PDF last. There is little editing to move. PdfEdit matters for page
operations and annotations gaining real undo; do it when the FFI shape is
proven by the other three.

## Rules for the move

- One editor at a time. The old history stays until the core history passes
  the same UI tests (ScreenFlowsTest slide tests first).
- No screen may hold two histories for one document.
- `version` must stay observable Compose state. The DeckDoc.version break
  (5 UI tests) came from exactly this; core-backed histories republish
  canUndo/canRedo/version as snapshot state after every mutation.
- Drafts and autosave keep writing through Formats until the editor's save
  path moves; a lossy save must still warn (SaveLoss) and autosave must
  still never write a lossy save.

## 2.5.0 release readiness (checked 2026-12-25)

- Version: app 2.5.0, versionCode 15, `voffice.coreVersion=2.5.0`, core
  VERSION 2.5.0. Consistent.
- Changelog: fastlane `changelogs/15.txt` present and current.
- Release notes: `docs/RELEASE_NOTES_2.5.0.md` present.
- Function count: README and fastlane full description already say 553.
  No "80 functions" text remains in README, docs or fastlane.
- Fixed in passing: a stale gradle.properties comment said :shared lives in
  voffice-core; it lives in this repository.
- Not checked here: Play listing screenshots against the 2.5.0 UI, signing,
  and the submodule pin commit. Play still serves 2.4.0 until 2.5.0 ships.
