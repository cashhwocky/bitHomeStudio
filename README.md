# bitHome Studio

Design a home screen on your phone, tap **Build & install**, and get a real, installable launcher APK. No PC, no code.

Made by Alex Desrosier for bitDroid.

## How it works
- `template/` is a small, framework-only launcher. It reads its whole look from `assets/design.json`.
- `studio/` bundles that template APK. When you build, it:
  1. rewrites the package name and app name inside the compiled manifest (so every launcher is its own app)
  2. swaps in a generated icon and your `design.json`
  3. re-zips (4-byte aligned) and signs it (v2 + v3) with a key made on your phone
  4. opens the installer, then "Make it my home screen" picks it as your launcher
- Rebuilding the same design updates the same launcher. "Start a new separate launcher" makes another one.

## What you can design
- **8 home styles:** Bloom, Glass, Stacked, Analog, Mono, Paper, Minimal, Grid Pro. Pick one, then tweak anything
- **Background:** wallpaper / solid / gradient, darken slider, light or dark text, accent color, 9 fonts, hide status bar
- **Clock:** big, stacked, split, analog, minimal or none · size · top or middle · left or centered · accent color · 12/24h · date
- **Home grid:** 3–6 columns, 3–7 rows, 1–3 pages, page dots
- **Icons:** circle, squircle, rounded, square, teardrop or the app's own · full color, themed (mono) or bubble · size · names + name size
- **Dock:** pill, glass, flat or none · 3–6 slots · search bar at top or above the dock
- **Drawer:** grid or list, columns, background opacity, auto keyboard
- **Gestures:** swipe up = drawer, left/right = pages, swipe down = notifications / search / nothing

## On the phone
Long-press any app → drag it anywhere on the grid or dock. Hold it at the screen edge to move it to another page.
Drop it on **Remove** or **App info**. Long-press an empty spot to rearrange. Drag apps out of the drawer onto the home screen.
Every launcher has its own **Settings** (gear in the app drawer, or long-press empty space → Settings): change the look, clock, grid, icons, dock, drawer keyboard and gestures right on the phone, no rebuild needed.
If the launcher ever hits an error it shows it on screen instead of going black.
