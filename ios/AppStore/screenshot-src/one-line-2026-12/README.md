# Store screenshots, direction A "one line" (Dec 2026, iOS 1.16)

The gold line runs across the set as one story: the drawn face speaks, the voice crosses into
the recording, is sealed as a wax-sealed letter, waits as a star, opens one morning. Frames 6–10
are the features (Ask, Your year, Privacy check, typing, six languages).

- `shoot.sh` / `cap-locales.sh` capture the app in `-ScreenshotMode` on iPhone 17 Pro Max and
  iPad Pro 13" (fresh install per shot, en-GB formats; other languages use `locales/<loc>/seed.json`).
- `final.py <locale>` writes the HTML for 10 iPhone (1320x2868) + 4 iPad (2064x2752) frames;
  `render-final.js` renders them with Playwright. Copy per locale is in `copy/<locale>.json`.
- `night-portrait.svg` is the contour drawing traced from a generated portrait (labelled as
  AI-edited on Google Play).
- Paths inside the scripts point at the scratchpad they were built in; adjust `S`/`CAP` before re-running.
- App Store Connect takes the iPhone set at 1206x2622; the 1320x2868 masters here were resized on upload.
