# GalArt Launcher — progress

Android launcher (`com.ayman.galart`, minSdk 33, no INTERNET). Original art drawn in code only. Owner: Ayman; explain in simple Arabic.

- **Stage 2 (2026-12-23), 0.2.0 (2): the working launcher, delivered as `GalArtLauncher.apk`, waiting for his test on the phone.**
  He approved the look and chose energy option 1: alive on unlock and touch, calm after a few seconds (then no frame is drawn).
  - `Stage` = the one view that draws and gets every touch; `HomeActivity` feeds it (art, icons, clock, battery, unlock, packages);
    `Power` = the energy (all times are there) and `Spring`; `SettingsActivity` (Compose, also the LAUNCHER icon) with placing the picture;
    `PlainScreen` after two crashes in a minute (`Guard`); `Apps`/`Icons`, `Search`/`Slots`, `Prefs`, `Disk` (baked art as raw pixels).
  - Bugs found in review and fixed: a rounding error in `Place.rect` crashed on some picture sizes; Home could stay black when the
    "screen off" message came late; a box was visible in the fire round the date; the search bolt ran over the app's name; a quick tap
    while the drawer still swung was lost; the search glass did not open the keyboard.
  - Tests: `LogicTest`, `StageHomeTest`, `StageDrawerTest` (simulated fingers), `ScreensTest` (real activities). Pictures: `app/build/shots/stage`.
  - Not measured (no phone here): 120 fps, cold start, battery, One UI's own transitions, real icons, keyboard. No TalkBack on Home.
  - Signing key: private `app-keys`, folder `galart/`, merged into main there (2026-12-23); never make another.
- **0.2.1 (3), 2026-12-23**: his first try on the phone: no effects, no Asta. Power saving was on (leaf in the battery icon), which the brief says
  stops everything, and nothing told him. Now Settings says it first, with one button («التأثيرات حتى مع توفير الطاقة», `Settings.always`).
  His chosen picture is in his own build from the start (`Prefs.gift`): `/home/user/galart-private/start.webp`, outside this public repo;
  a build without that folder starts with the black sun. The settings app is found by name (Secure Folder took its place before).
  A launcher cannot change the lock screen: proposed to him, waiting for his answer (live wallpaper of ours, or a still picture).
- **0.3.0 (4), 2026-12-23: the lock screen** (he: effects work now; wants a living lock wallpaper, music and notifications there in our look).
  Samsung draws its own music and notifications over any wallpaper and nobody can restyle them, so there are two layers, each his choice:
  - `WallService` (`WallScene`, `HomeArt.bare`): his picture and the living fire, no clock, no dock; alive when the screen comes on or is
    touched, then no frame. Set from Settings; One UI may offer it for Home only.
  - `LockActivity` + `LockView` + `art/Lock.kt`: our whole screen over the keyguard (showWhenLocked). It unlocks nothing: swipe up or a tap
    on a notification calls `requestDismissKeyguard`. Music on the dock, notifications as plates (tap opens, sideways dismisses).
    Back, a crash loop (`Guard`), or the switch off = Samsung's own lock. Off by default (`Settings.lock`); words hidden until `Settings.texts`.
  - `Watcher` (NotificationListenerService): hears notifications and media sessions, keeps them in memory only, starts `LockActivity` at SCREEN_OFF
    (needs notification access + display over other apps; sideloaded: «Allow restricted settings» first).
  - `World` (art held once, clock, date, rules) and `Phone` (battery, cable, minute, saving) are shared by Home and the lock.
  - Found in review and fixed: a notification that changes all the time (a download) kept all others from being read; words could stay hidden
    or follow another notification's ranking when the phone gave none; a dismissed plate flashed back for a moment; the lock prepared pictures
    with a dark screen; the hint ran over the dock while the screen is pulled up; plate count 4 covered Asta's face (now 3, 2 with music).
  - Tests: `LockTest` (fingers), `LockScreenTest` (activity, keyguard, wallpaper), `WatcherTest` (the real service). 40 in all.
  - Not measured: whether One UI takes the wallpaper on the lock, the fingerprint while our screen is up, battery, screen timeout over the lock.
- Next: his feedback on 0.3.0, then stage 3 (H, My Art: one page left of Home).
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
  picture, `black` is the colourless instant before the cut. The film test (`Demo.kt`) was removed in stage 2. Was open: life at rest breaks the brief's «zero redraws at rest»; proposed to him:
  alive for a few seconds after unlock or touch, then it settles to a still picture. Real 120 fps cost not measured (no phone here).
- `app/src/main/.../art/`: `Plates` (armor), `Cracks` (veins), `Orbs` (spheres, rims, clock ring), `Bolt` (black lightning), `Cloak`,
  `Digits`, `Slash`, `Light` (light maps + AGSL: baked once, a shader multiplies them by ENERGY), `Scene` (Home, Drawer).
- `./shots.sh` renders the pictures into `app/build/shots` (Robolectric native graphics; must be `sdk = [36]`: the older native
  runtime does not know `shader.eval`).
