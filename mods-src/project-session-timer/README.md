<p align="center">
  <img src="images/master-card.png" alt="Project & Session Time Counter in Bitwig" width="85%">
</p>

<h1 align="center">Project &amp; Session Time Counter</h1>

<p align="center">
  <b>Track total project time and current session time natively inside Bitwig Studio.</b>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Bitwig-6.1.0-ff6d00" alt="Bitwig 6.1.0">
  <img src="https://img.shields.io/badge/platform-Windows-0078D6" alt="Windows">
</p>

<p align="center">
  <a href="../../README.md"><b>Back to Bitwig Mods</b></a> •
  <a href="#quick-start"><b>Quick Start</b></a> •
  <a href="#comparison"><b>Comparison</b></a>
</p>

---

## What it does

- Counts **Total Pj Time** and **Session Time** in `HH:MM:SS` format, inspired by Ableton's Max for Live [Project x Session Time Counter](https://maxforlive.com/library/device/14476/project-x-session-time-counter).
- Shows in **two places at once** (both can be toggled on or off anytime):
  - **Master Device Panel**: a compact card on the left of the Master track's device chain. Hidden automatically on other tracks.
  - **Bottom Status Bar**: a small pill next to the bottom-right panel icons.
- **Total Pj Time** follows Bitwig's internal project UUID, so renaming a project or using *Save as New Version* (`song_1`, `song_2`, `song_3`) keeps adding to the same total.
- **Session Time** resets to `00:00:00` each time you open Bitwig.
- **AFK Auto-Pause** pauses after 5 minutes of inactivity (configurable: Off / 2 / 3 / 5 / 10 min) unless transport is playing. Clicking, typing, moving the mouse in the focused Bitwig window, or hitting Play resumes it right away.
- Runs purely on Bitwig's UI thread (1 tick/second), with zero audio-thread overhead and no Undo history entries.

## Comparison

| Ableton M4L (Reference) | Bitwig Studio (This Mod) |
| :---: | :---: |
| <img src="images/ableton-m4l-ref.png" alt="Ableton M4L Project x Session Time Counter" height="240"> | <img src="images/master-card.png" alt="Bitwig Master Device Panel Time Counter" height="240"> |

## Screenshots

<p align="center">
  <img src="images/master-card.png" alt="Master Device Panel card" width="44%">
  <img src="images/status-bar.png" alt="Bottom status bar pill" width="28%">
  <img src="images/options-menu.png" alt="Options menu" width="24%">
</p>
<p align="center"><i>Master Device Panel card · Bottom status bar pill · Native options menu</i></p>

## Quick Start

This mod is part of [bitwig-custom-mod](../../README.md) and builds into `mods/project-session-timer.jar`.

1. Follow the build steps in the [main README](../../README.md#quick-start) (`build.ps1`).
2. Run `launch-bitwig.cmd` and make sure **Project & Session Time Counter** is checked.
3. Click **Launch Bitwig** — the bottom-right pill appears right away, and the card appears when you select the **Master** track.

## Controls & Options

**Master card**
- Click **`‹`** to collapse the card into a thin vertical strip; click **`›`** to expand it back.
- Click either time readout to hide or show the numbers (`••:••:••`) while it keeps counting.
- Click the bottom status line (`Active · AFK 5m`) to pause or resume.

**Bottom status bar**
- Click the pill to collapse it down to `● T`; click again to expand. Hovering while collapsed still shows both timers in a tooltip.

**Options menu (`•••`)**
- Pause / Resume counting, Hide / Show numbers.
- Toggle **Show in Master Device Panel** and **Show in Bottom Status Bar** independently.
- Set **AFK Auto-Pause** (`Off`, `2 min`, `3 min`, `5 min`, `10 min`).
- Reset Session Time or Reset Total Project Time.

## Saved files

Stored under `%LOCALAPPDATA%\BitwigMods\`:

- `project-session-timer.properties` — UI visibility, collapse state, hide numbers, and AFK timeout.
- `project-session-times.properties` — cumulative seconds per project UUID (flushed every 30s, on project switch, pause, reset, and exit).
