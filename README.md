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
Wallpaper / solid / gradient background, text color, accent, clock (big, stacked, minimal, none, size, 12/24h, date),
icon shape (circle, squircle, rounded, square), columns, icon size, labels, home screen apps, dock apps and style,
and the swipe-up app drawer (grid or list, with search).
