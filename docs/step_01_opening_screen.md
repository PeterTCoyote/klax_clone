# Step 1: Opening Screen — Architecture & Beginner's Guide

This guide explains how the **Opening Screen** works in Step 1, which Android and Jetpack Compose techniques are used (including KISS, DRY, and 60–120 Hz performance optimizations), and where to find every piece in the project.

![Opening Screen Snapshot](images/start_screen.png)

---

## Quick Map: Where Everything Lives

| File | Responsibility | Key Symbols |
| :--- | :--- | :--- |
| [`MainActivity.kt`](../app/src/main/java/com/example/klax_clone/MainActivity.kt) | Android entry point; sets edge-to-edge dark system bars and mounts Compose UI | `MainActivity`, `onCreate`, `enableEdgeToEdge` |
| [`KlaxStartScreen.kt`](../app/src/main/java/com/example/klax_clone/ui/start/KlaxStartScreen.kt) | Screen layout, HUD, wave selector, lifecycle-aware physics loop, and Compose `@Preview` | `KlaxStartScreen`, `advanceAttractBricks`, `TopArcadeHud`, `StartControlsDock`, `arcadePlaque` |
| [`KlaxPlayfieldCanvas.kt`](../app/src/main/java/com/example/klax_clone/ui/start/KlaxPlayfieldCanvas.kt) | Two-layer playfield renderer: cached static cabinet (`drawWithCache`) + dynamic brick `Canvas` | `KlaxPlayfieldCanvas`, `PlayfieldGeometry`, `StaticCabinetLayer`, `measureCabinetLabels` |
| [`KlaxBrickRenderer.kt`](../app/src/main/java/com/example/klax_clone/ui/start/KlaxBrickRenderer.kt) | Brick palette, state model, and zero-allocation 3D cuboid projection & lighting | `KlaxBlockPalette`, `RampBrick`, `KlaxBrickScratch`, `draw3DCuboidBrick` |
| [`strings.xml`](../app/src/main/res/values/strings.xml) | Externalized UI and cabinet strings for localization and maintainability | `hud_player_one`, `hud_high_score`, `cabinet_drop_meter`, `action_start_wave` |
| [`bg_klax_forest.jpg`](../app/src/main/res/drawable-nodpi/bg_klax_forest.jpg) | Full-bleed twilight forest-ruins backdrop stored in `drawable-nodpi` to avoid bitmap scaling | `R.drawable.bg_klax_forest` |

---

## 1. App Entry Point & Edge-to-Edge Display

**Where:** [`MainActivity.kt`](../app/src/main/java/com/example/klax_clone/MainActivity.kt)

Modern Android apps draw behind the status bar (top) and gesture navigation bar (bottom) instead of leaving solid black bars.

* `enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(...), navigationBarStyle = SystemBarStyle.dark(...))` makes system bars transparent while keeping status icons light over the dark twilight scene.
* `setContent { ... }` mounts `KlaxStartScreen()` inside `Klax_cloneTheme`.

---

## 2. Safe Insets, Layered UI & DRY Modifiers

**Where:** `KlaxStartScreen` and `arcadePlaque` in [`KlaxStartScreen.kt`](../app/src/main/java/com/example/klax_clone/ui/start/KlaxStartScreen.kt)

1. **Background Layer (`Box` + `Image`):**
   * `Image(painter = painterResource(id = R.drawable.bg_klax_forest), contentScale = ContentScale.Crop)` fills the entire screen edge-to-edge.
   * A vertical gradient overlay adds a dark vignette so foreground elements stay crisp.
2. **Foreground Content (`Column` + `windowInsetsPadding`):**
   * `Modifier.windowInsetsPadding(WindowInsets.safeDrawing)` keeps the HUD and wave dock clear of the Pixel's camera cutout and gesture bar.
   * `KlaxPlayfieldCanvas` uses `Modifier.weight(1f)` to fill all remaining vertical space between `TopArcadeHud` and `StartControlsDock`.
3. **DRY Styling (`Modifier.arcadePlaque`):**
   * Shared `clip + background + border` styling is extracted into a single `arcadePlaque(...)` modifier extension instead of repeating it on every HUD card and wave chip.
4. **Externalized Strings:**
   * Labels and format strings live in [`strings.xml`](../app/src/main/res/values/strings.xml) and are read with `stringResource(...)`.

---

## 3. Lifecycle-Aware Animation Loop & Deferred State Reads

**Where:** `KlaxStartScreen` & `advanceAttractBricks` in [`KlaxStartScreen.kt`](../app/src/main/java/com/example/klax_clone/ui/start/KlaxStartScreen.kt)

Two Android/Compose performance best practices keep the 60–120 Hz attract-mode animation smooth and battery-friendly:

1. **Lifecycle-Aware Loop (`repeatOnLifecycle`):**
   * `LaunchedEffect(lifecycleOwner)` wraps the `withFrameNanos` loop inside `lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED)`. If the user switches apps or turns off the screen, physics pauses automatically and resumes cleanly when returning.
   * Pure simulation logic (`advanceAttractBricks`) is separated from the Composable so it stays easy to read and unit-test.
2. **Deferring State Reads to the Draw Phase:**
   * `KlaxStartScreen` passes `rampBricksProvider = { rampBricks }` into `KlaxPlayfieldCanvas`, rather than reading `rampBricks` during composition.
   * Because only the dynamic `Canvas` block calls `rampBricksProvider()`, each animation frame **skips Jetpack Compose recomposition completely** and jumps straight to redrawing the canvas.

---

## 4. Two-Layer Playfield Rendering (`drawWithCache` + Dynamic `Canvas`)

**Where:** [`KlaxPlayfieldCanvas.kt`](../app/src/main/java/com/example/klax_clone/ui/start/KlaxPlayfieldCanvas.kt)

Instead of rebuilding static paths, gradients, and text layouts 60–120 times per second:

1. **`PlayfieldGeometry`:** Computes every layout coordinate and canonical brick size (`canonicalBrickW × canonicalBrickH`) once from the canvas `Size` and `Density` (using `dp.toPx()` for resolution-independent strokes and padding).
2. **`StaticCabinetLayer` (`Modifier.drawWithCache`):**
   * Builds `StaticCabinetCache` (`Path`s and `Brush` gradients for the stone flanks, slide ramp, bridge console, decks, pits, well grid, guardrails, and footer) once per size or wave change.
   * Reuses pre-measured `CabinetTextLayouts` (`measureCabinetLabels` via `rememberTextMeasurer()`).
   * On animation ticks, this layer does **zero** object allocation or text measurement.
3. **Dynamic Foreground `Canvas`:**
   * Draws only the moving ramp bricks (`drawRampBrick`), well bricks, paddle stack (`drawPaddleAndStack`), and falling bricks (`drawFallingBrick`), all at the exact same canonical scale.

---

## 5. Zero-Allocation 3D Cuboid Projection (`draw3DCuboidBrick`)

**Where:** [`KlaxBrickRenderer.kt`](../app/src/main/java/com/example/klax_clone/ui/start/KlaxBrickRenderer.kt)

Every brick (tumbling, falling, paddle-stacked, or resting in the well) is rendered by `draw3DCuboidBrick`:

1. **Reusable Scratch Buffers (`KlaxBrickScratch`):**
   * Pre-allocated primitive arrays (`camZ`, `projX`, `projY`, `visibleFaces`, `visibleDepths`, `visibleBrightness`) and two reusable `Path` instances (`facePath`, `trayPath`) are created once via `remember { KlaxBrickScratch() }`, avoiding per-frame GC allocations.
2. **Two-Stage X-Axis Rotation & Corner Grounding:**
   * Vertices rotate forward around X by `tumbleAngleRad`, shift upward by `supportHeight = hy * |cos(a)| + hz * |sin(a)|` so the lowest corner stays planted on the ramp, and pitch by `viewPitchRad` for the overhead 3/4 view.
3. **Perspective, Backface Culling & Painter's Sort:**
   * One-point perspective (`focal / (focal - zC)`) projects corners toward the playfield center, revealing side faces on off-center columns/lanes.
   * A 2D screen-space cross product culls rear faces, and an insertion sort orders visible faces back-to-front by depth.
4. **Lighting & Recessed Tray Projection:**
   * Directional Lambertian lighting (`dot(normal, light)`) shades each face using `KlaxBlockPalette`.
   * On the Top (`+Y`) and Bottom (`-Y`) faces, `drawProjectedTray` uses bilinear interpolation (`bilerp`) to draw the recessed *Klax* tray inside the tilted 3D face.

---

## 6. Fast Iteration with Compose `@Preview`

**Where:** `KlaxStartScreenPreview` in [`KlaxStartScreen.kt`](../app/src/main/java/com/example/klax_clone/ui/start/KlaxStartScreen.kt)

The `@Preview(device = "spec:width=412dp,height=915dp,dpi=420", showSystemUi = true)` annotation renders a realistic Pixel-proportioned screen inside Android Studio alongside automated Visual Lint checks.
