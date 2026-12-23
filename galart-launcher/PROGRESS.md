# GalArt Launcher — progress

Android launcher (`com.ayman.galart`, minSdk 33, no INTERNET). Original art drawn in code only. Owner: Ayman; explain in simple Arabic.

- **Stage 1 (2026-12-23), look only: waiting for Ayman's approval of the pictures.** No launcher behaviour yet, no APK, no signing key.
- `app/src/main/.../art/`: `Plates` (armor), `Cracks` (veins), `Orbs` (spheres, rims, clock ring), `Bolt` (black lightning), `Cloak`,
  `Digits`, `Slash`, `Light` (light maps + AGSL: baked once, a shader multiplies them by ENERGY), `Scene` (Home, Drawer).
- `./shots.sh` renders the pictures into `app/build/shots` (Robolectric native graphics; must be `sdk = [36]`: the older native
  runtime does not know `shader.eval`).
- Next: stage 2 (A-G, Home, Drawer, Settings), then stage 3 (H, My Art). Signing: as the other apps, a key of its own in the private
  `app-keys` repo (`galart/`), made in stage 2.
