# Brand renders: social card, still, GIF and MP4

Generic tooling for an animated 1280 by 640 card (a GitHub social preview, a
README hero). Nothing in here knows about Pocket; the content lives in
`../social-preview.html`.

The frame contract and the safe-zone helper are adapted from Voxa's brand
tooling, which is Apache-2.0. Fonts and the wallet icon sit next to the page in
`../fonts/` and `../icon-256.png`.

## The HTML contract

A page that follows this can be rendered by `render.py`:

| Piece | What the page does |
| --- | --- |
| `window.render(t)` | Draws frame `t` (ms) deterministically: same `t`, same pixels. No timers, no CSS animations or transitions; every moving value is a function of `t`. |
| `window.DURATION` | Loop length in ms. Frame 0 and frame `DURATION` should look the same for a seamless loop. |
| `window.READY` | Optional. Set to `true` once fonts and images are loaded. Without it the renderer waits for `document.fonts` and `readyState`. |
| `?t=<ms>` | Renders that frame and stays frozen (no animation loop). The renderer opens the page this way. |
| `?still` | Renders the finished frame, the one used for the static PNG. |
| `?guides` | Draws the safe zone guide lines and reports violations on the page (the page loads `tools/og-guides.js`). |
| `data-safe="name"` | Marks content that must stay inside the safe zone: text, logos, the icon, cards. Backgrounds and decoration that may bleed to the edges are not marked. |
| `prefers-reduced-motion` | With no `?t`, the page shows the finished frame, still. |

Load fonts with `@font-face` from files in the repo so every render matches.
The page uses the Manrope variable font in `../fonts/`; its SIL Open Font
License is `../fonts/OFL.txt`.

## Safe zone

GitHub's repository open graph template: canvas 1280 by 640, important content
inside x 80 to 1200 and y 80 to 560 (its 40 pt border at 2x). `og-guides.js`
gives the page `?guides` and `window.checkSafe()`. `render.py` runs the same
check itself on every run, at the still and every 100 ms over the loop (any
`data-safe` element that is visible, at opacity 0.02 or more, and outside the
zone fails), and exits with code 2 on a violation. The canvas and the zone are
fixed: there is no option to change them or skip the check.

## render.py

Python plus Playwright. It launches real Chrome, loads the page once, calls
`render(t)` and takes a screenshot per frame, then assembles with ffmpeg.
Playwright uses the installed Chrome channel by default, so it does not need
its own browser download.

```bash
python -m pip install playwright
python docs/brand/tools/render.py docs/brand/social-preview.html
python docs/brand/tools/render.py docs/brand/social-preview.html --only check
python docs/brand/tools/render.py docs/brand/social-preview.html --only png --still-t 6400
python docs/brand/tools/render.py docs/brand/social-preview.html --only gif --gif-width 960 --gif-fps 20 --gif-max-mb 4
```

If Chrome is not installed, use Playwright's bundled Chromium:

```bash
python -m playwright install chromium
python docs/brand/tools/render.py docs/brand/social-preview.html --channel chromium
```

`--only` is repeatable; the safe-zone check always runs. Outputs are
`social-preview.png`, `social-preview-guides.png`, `hero.gif`, and `hero.mp4`
next to the page. The GIF uses a generated palette and steps down until it is
under `--gif-max-mb` (MiB): dithered, then undithered, then three quarters of
the colours, then 92 % width, then 80 % width and half the colours. The PNG
falls back to 256 colours if it is over `--png-max-mb`.

Useful options: `--fps` (capture and MP4, default 30), `--gif-fps` (default
20), `--gif-width` (default 960), `--gif-colors` (default 128), `--still-t`
(ms), `--channel` / `--executable` for the browser, `--ffmpeg`, and
`--keep-frames DIR`.

Each run also writes `<name>-guides.png`: the still with the template guide
lines, as proof for review.

Exit codes: 0 fine, 2 a check failed (safe zone, a missing `og-guides.js`, or a
file over its size target).
