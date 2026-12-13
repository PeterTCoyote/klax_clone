# Klax Clone (Android / Jetpack Compose)

An Android puzzle game inspired by Atari Games' classic 1990 arcade title **[Klax](https://en.wikipedia.org/wiki/Klax_(video_game))**, built in Kotlin with Jetpack Compose and targeting modern Android devices (Pixel 11 Pro).

> **Learning Project:** This repository is a personal learning project for mobile and Android development, built collaboratively with **Gemini 4 Hydrogen**.
>
> **Current Stage:** This is **Step 1 (Opening Screen)**. More gameplay systems and code will be added in upcoming steps.

---

## Current State Snapshot

<p align="center">
  <img src="docs/images/start_screen.png" alt="Klax Clone Opening Screen Snapshot" width="320" />
</p>

### What Is Implemented (Step 1)
* **Opening Screen Layout (Mobile-Adapted):** Classic *Klax* playfield composition adapted for a portrait phone display with edge-to-edge system bars and no arcade coin/credit prompts.
* **21st-Century Backdrop & 3D-Shaded Playfield:** A twilight forest-ruins illustration (`bg_klax_forest.jpg`) layered behind a custom Jetpack Compose `Canvas` playfield featuring a 5-lane slide ramp, stone bridge console (`WAVE` & `DROP METER`), catcher paddle, striped guardrails, 5×5 well, and `KLAXS TO GO` plaque.
* **Live Attract-Mode Physics & True 3D Tumbling Bricks:** Bricks spawn randomly at the top of open ramp lanes, tumble end-over-end in 3D down the ramp, fall off the end under gravity, and share identical canonical dimensions with the bricks stacked on the paddle and inside the well.
* **Interactive Starting Wave Selection:** Choosing **Wave 1**, **Wave 6**, or **Wave 11** dynamically updates the `WAVE` readouts, `DROP METER` slot count (3–5), and `KLAXS TO GO` target on the playfield.

---

## Documentation

* **[Step 1: Opening Screen — Architecture & Beginner's Guide](docs/step_01_opening_screen.md)** — Detailed walkthrough of the Compose techniques, animation loop, 3D cuboid projection math, and where to find every component in the codebase.

---

## Planned Next Steps

* Touch controls for the catcher paddle (drag/tap movement, drop into well, flip/toss back up the ramp)
* Core gameplay loop: catching bricks on the paddle (up to 5), dropping into the 5×5 well, and Drop Meter game-over logic
* Horizontal, vertical, and diagonal *Klax* (3+ match) detection, gravity cascades, and scoring
* Wild bricks, wave objectives, and sound effects

---

## Tech Stack

* **Language:** Kotlin (`2.2.10`)
* **UI:** Jetpack Compose + Material 3 (`Compose BOM 2026.02.01`)
* **SDK:** `compileSdk 37`, `minSdk 37`, `targetSdk 37`
* **Build System:** Gradle (`AGP 9.5.3`, Kotlin DSL)
