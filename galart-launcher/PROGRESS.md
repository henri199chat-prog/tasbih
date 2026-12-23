# GalArt Launcher — progress

Android launcher (`com.ayman.galart`, minSdk 33, no INTERNET). Original art drawn in code only. Owner: Ayman; explain in simple Arabic.

- **Stage 1 (2026-12-23), look only: waiting for Ayman's approval of the pictures.** No launcher behaviour yet, no APK, no signing key.
- **Stage 1, second look (2026-12-23)**: Ayman sent 8 pictures: it must recall Asta's devil form (Black Clover) at first sight, his
  favourite character. What carries it, all original shapes: open torn wings beside the clock (he did not like horns: never again), the battery ring as a band of thorns, broad
  flat red claw marks burnt into slate-bordered plates (`Marks`), a red smoky sky, thick black lightning in a red
  line, the drawer as a torn wing, the thorn band behind the dock. Never the character himself, never an emblem of the series; his
  own pictures can become the wallpaper from Settings (stage 2).
- **Third look (2026-12-23)**: he did not like the armor as a whole. Two other directions sent, waiting for his choice (`Backdrop`):
  A `Eclipse` (black sun in a red storm, black lightning, the torn cloak under the apps), B `Picture` (his own picture, darkened where
  words and icons are). `GALART_PICTURE=/path ./shots.sh looks` renders B; never commit his pictures (public repo, not our art).
- **He chose B** («the one with Asta»): his picture behind everything; its own red burns with the energy (`PictureArt.embers` in the
  light map), black lightning on touch, the drawer as torn black cloth. All five scenes rendered on it; waiting for «موافق» for stage 2.
  Stage 2 needs: pick and place the picture (Photo Picker, drag to put the face between clock and apps); `Eclipse` when there is none.
- **The power awake (2026-12-23)**: he sent a clip of the anime and wants its effects so the launcher feels alive. `Alive.kt`:
  `AntiMagic` (thick black arms in a ragged red line, new shape 12 times a second like anime), `Burst` (fire with an eaten black edge under
  the finger), `Eye` (slit eye that opens at unlock; the clock is its pupil), `Debris`; `ArmorShader.live` moves only what burns in the
  picture, `black` is the colourless instant before the cut. `Demo.kt` renders a film: `GALART_DEMO=0-248 GALART_PICTURE=... ./shots.sh "Demo*"`
  (choreography there is what stage 2 drives with real touches). OPEN: life at rest breaks the brief's «zero redraws at rest»; proposed to him:
  alive for a few seconds after unlock or touch, then it settles to a still picture. Real 120 fps cost not measured (no phone here).
- `app/src/main/.../art/`: `Plates` (armor), `Cracks` (veins), `Orbs` (spheres, rims, clock ring), `Bolt` (black lightning), `Cloak`,
  `Digits`, `Slash`, `Light` (light maps + AGSL: baked once, a shader multiplies them by ENERGY), `Scene` (Home, Drawer).
- `./shots.sh` renders the pictures into `app/build/shots` (Robolectric native graphics; must be `sdk = [36]`: the older native
  runtime does not know `shader.eval`).
- Next: stage 2 (A-G, Home, Drawer, Settings), then stage 3 (H, My Art). Signing: as the other apps, a key of its own in the private
  `app-keys` repo (`galart/`), made in stage 2.
