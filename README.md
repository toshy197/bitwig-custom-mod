# Bitwig Studio 6.1 Standalone Mods

A lightweight, standalone multi-mod loader and collection of UI/workflow mods for **Bitwig Studio 6.1.0** (Windows). Runs purely via a custom Java `ClassLoader` + ASM bytecode patching — **no Patchbay required** and **no on-disk modifications to `bitwig.jar`**.

- **Target Bitwig Version:** `6.1.0.22652`
- **Target `bitwig.jar` SHA-256:** `51516D5488942C8752BB1C4572EE8C7F86FD3238CCE183E8B30A1E31443FAC4C`
- **Bitwig Bundled JRE:** OpenJDK Zulu `25.0.3` (ships without `java.instrument`)
- **Build Requirement:** JDK 17+ (`javac --release 17`) & ASM 9.8 (`tools/asm.jar`)

> **Disclaimer:** Modifying Bitwig Studio at runtime is unofficial, unsupported by Bitwig GmbH, and violates Bitwig's standard EULA. Use at your own risk and always back up your projects. This repository contains only original mod/loader source code and no Bitwig binaries or decompiled code.

---

## Included Mods (`mods-src/`)

Each mod builds into its own independent `.jar` under `mods/` and can be toggled on/off individually in the launcher:

| Mod ID | Description |
|---|---|
| `cue-lines` | Draws Ableton-style full-height vertical lines across the Arranger at every Cue Marker (tinted with each marker's color). |
| `quick-sidechain` | Adds a **Recent** section (up to 6 recently used sources per project, separated by Audio/Note) right at the top of Bitwig's sidechain & routing source menu. |
| `quick-audio-event` | Fast access to Audio Event **Stretch Mode** (grouped into `GRANULAR` / `SPECTRAL` / `UNSTRETCHED` with descriptions; clicking a mode keeps the popup open) and Bitwig's native **Tempo** input box directly in the arranger clip right-click menu or as a compact popup via **Ctrl + Right-Click**. |
| `group-track-color` | Newly created tracks inside a Group (`+` button, `Ctrl+T`, `Ctrl+Shift+T`, Create Group/Effect) automatically inherit the parent Group track's color. |
| `dock-master-fx` | Pins the **Master** and **FX** tracks to the bottom of the Arranger (like Ableton Live) across all 3 synchronized columns (Track Headers, Clip Launcher, Timeline with horizontal scroll, playhead, and Cue Lines), with on/off toggles in the Master track header right-click menu. |
| `fold-selected-group` | Registers a native shortcut (**Settings → Shortcuts → Project → Fold/Unfold Selected Group Track**) that folds/unfolds only the selected Group Track(s) — or folds the parent Group and selects it when triggered from a child track (Ableton Live `U`-key style). |
| `save-new-version` | Adds an FL Studio-style **Save as New Version** item directly below `Save as...` in the **FILE** popup menu (with native icon, toolbar pin button, and optional shortcut in **Settings → Shortcuts → File**). Saves incremental numbered versions (`MySong_2.bwproject`, `MySong_3.bwproject`, ...) inside the same project folder without overwriting older versions. |
| `close-plugin-windows` | Registers a native shortcut (**Settings → Shortcuts → Window Management → Close / Reopen All Plug-in Windows**) that closes all open plug-in and Bitwig device windows of the active project, and reopens the exact same windows on the next press. |
| `browser-instant-sample-preview` | Removes the browser sample audition lag via three lightweight bytecode tweaks: `300ms → 0ms` browser selection throttle, `100ms → 20ms` preview follow-up wait, and skips the sync-to-project double-load delay. |
| `commit-typed-values` | Clicking away from a number or text field while typing commits the typed value (just like pressing `Enter`) instead of discarding it. `Escape` still cancels. |
| `loop-to-time-selection` | Adds **Convert Loop to Time Selection** to the Arranger loop region right-click menu and **Settings → Shortcuts → Arranger**, turning the loop range into a time selection (reverse of `Loop Time Selection`). |
| `consolidate-notes` | Adds **Consolidate** to the right-click menu of selected notes in the Detail Editor's Tracks view (and **Settings → Shortcuts → Detail Editor → Consolidate Selected Notes**), consolidating from the first selected note's start to the last one's end into one clip per track in a single Undo step. |
| `snap-grid-controls` | Restores Bitwig 5-style Snap Grid buttons (`1/1`–`1/32` with horizontal drag to change grid density, plus triplet/dotted/adaptive toggles) right in the bottom-right Arranger toolbar. |
| `export-filename-patterns` | Adds a **Filename...** pattern editor (`[Project Name]`, `[BPM]`, `[Key]`, `[Camelot]`, `[Track Name]`, date/time tags, and modifiers) to Bitwig's Export Audio dialog for both Master and Track exports. |
| `export-snapshots` | Adds a **Snapshots...** menu to Export Audio so you can save and recall per-project export presets (selected tracks, formats, sample rate, range, options) as JSON files inside the project folder. |
| [`project-session-timer`](mods-src/project-session-timer/README.md) | Ableton M4L-inspired **Total Pj Time** & **Session Time** counter (`HH:MM:SS`) with both a collapsible Master Device Panel card and a collapsible Bottom Status Bar pill, AFK auto-pause, and UUID-based cumulative tracking across project versions. → **[See README & screenshots](mods-src/project-session-timer/README.md)** |

---

## Quick Start

1. **Download ASM 9.8** into `tools/asm.jar` (from Maven Central: `org.ow2.asm:asm:9.8`).
2. **Build the loader and all mods:**
   ```powershell
   powershell -ExecutionPolicy Bypass -File build.ps1
   ```
   This outputs `build/modloader.jar` and `mods/*.jar`.
3. **Update paths if needed:**
   - Edit `BITWIG_EXE` and `JAVA_EXE` in `launch-bitwig.cmd` to match your Bitwig installation folder.
4. **Launch Bitwig:**
   - Close Bitwig Studio if it is running.
   - Run `launch-bitwig.cmd` to open the checkbox **Bitwig Mod Launcher**, toggle the mods you want, and click **Launch Bitwig** (or **Launch Vanilla** to start without mods).

---

## Project Structure

```text
├── build.ps1                    # Compiles modloader.jar and every mod in mods-src/*
├── launch-bitwig.cmd            # Opens the ModLauncher checkbox GUI
├── loader/src/modloader/        # Standalone multi-mod ClassLoader, ModTransformer API, ModLauncher GUI
├── mods-src/<mod-id>/           # Independent source folder for each mod
├── docs/
│   ├── ARCHITECTURE.md          # Loader architecture & ASM/JVM notes
│   ├── MODS-REFERENCE.md        # Bitwig 6.1.0 obfuscated class/method mappings for all 12 mods
│   └── UPDATING-FOR-NEW-BITWIG.md # How to remap for newer Bitwig versions & add new mods
└── research/
    ├── cpscan.py                # Constant-pool string/reference scanner for bitwig.jar
    └── decomp.py                # On-demand Vineflower decompiler helper
```

---

## Runtime Logs & Configuration

All runtime state is stored in `%LOCALAPPDATA%\BitwigMods\`:

- `modloader.log` — Startup log, patched classes, and any runtime errors.
- `mods.properties` — Saved enabled/disabled state for each mod.
- `dock-master-fx.properties` — Saved `dockMaster` and `dockFx` toggle state.
- `export-filename-patterns.properties` — Saved Master/Tracks filename templates.
- `project-session-timer.properties` & `project-session-times.properties` — Saved timer settings and cumulative project time totals.
- Bitwig's own log: `%LOCALAPPDATA%\Bitwig Studio\BitwigStudio.log`.
