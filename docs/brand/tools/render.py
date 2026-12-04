#!/usr/bin/env python3
"""Render an animated HTML card to a still PNG, a GIF and an MP4, and check its safe zone.

Pocket's adaptation of Voxa's docs/brand/tools/render.py. The page contract is the
same: window.render(t) draws frame t (ms), window.DURATION is the loop length in
ms, ?t=<ms> freezes on a frame, ?still shows the finished frame, and elements
marked data-safe must stay inside GitHub's 1280x640 safe zone.

Real Chrome through Playwright, assembly through ffmpeg.

  python render.py social-preview.html
  python render.py social-preview.html --only png
  python render.py social-preview.html --only check
  python render.py social-preview.html --still-t 6400 --gif-width 960 --gif-fps 20 --gif-max-mb 4
"""
import argparse
import functools
import json
import shutil
import subprocess
import sys
import tempfile
import time
from pathlib import Path

try:
    from playwright.sync_api import sync_playwright
except ImportError:
    sync_playwright = None

DEFAULT_FFMPEG = shutil.which("ffmpeg") or "ffmpeg"
MIB = 1024 * 1024
# GitHub repository open graph template (fixed, every project).
WIDTH, HEIGHT = 1280, 640
GITHUB_ZONE = (80.0, 80.0, 1200.0, 560.0)

SAFE_JS = """(times) => {
  const Z = {x0: 80, y0: 80, x1: 1200, y1: 560};
  const op = el => { let o = 1; for (let e = el; e && e.nodeType === 1; e = e.parentElement) {
    const s = getComputedStyle(e); if (s.display === 'none' || s.visibility === 'hidden') return 0; o *= +s.opacity; } return o; };
  const els = [...document.querySelectorAll('[data-safe]')], bad = {};
  const check = t => {
    if (t !== null) window.render(t);
    els.forEach(el => {
      if (op(el) < 0.02) return;
      const r = el.getBoundingClientRect();
      if (!r.width && !r.height) return;
      if (r.left < Z.x0 - .5 || r.top < Z.y0 - .5 || r.right > Z.x1 + .5 || r.bottom > Z.y1 + .5) {
        const k = el.dataset.safe || el.id || el.tagName;
        if (!bad[k]) bad[k] = [t === null ? 'current' : t, Math.round(r.left), Math.round(r.top), Math.round(r.right), Math.round(r.bottom)];
      }
    });
  };
  times.forEach(check);
  return {n: els.length, bad};
}"""


def ff(ffmpeg, *args):
    p = subprocess.run([ffmpeg, "-hide_banner", "-loglevel", "error", "-y", *args], capture_output=True, text=True)
    if p.returncode != 0:
        raise SystemExit("ffmpeg failed: " + p.stderr)


def page_ready(page):
    page.wait_for_function(
        "window.READY === true || (window.READY === undefined && document.readyState === 'complete' "
        "&& document.fonts.status === 'loaded')",
        timeout=30000,
    )


def open_page(page, url):
    page.goto(url, wait_until="load", timeout=30000)
    page_ready(page)


def launch(pw, channel, executable):
    args = ["--force-color-profile=srgb", "--hide-scrollbars"]
    if executable:
        return pw.chromium.launch(executable_path=executable, args=args)
    try:
        return pw.chromium.launch(channel=channel, args=args)
    except Exception as first:
        if channel != "chrome":
            raise
        try:
            return pw.chromium.launch(args=args)
        except Exception:
            raise SystemExit(
                "Could not launch Chrome. Install Chrome, or run "
                "`python -m playwright install chromium` and use `--channel chromium`.\n"
                f"Original error: {first}"
            )


print = functools.partial(print, flush=True)


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("html", type=Path)
    ap.add_argument("--out-dir", type=Path, help="default: the page's folder")
    ap.add_argument("--png", default=None, help="still file name (default <page>.png)")
    ap.add_argument("--anim-name", default="hero", help="base name for the GIF and MP4 (default hero)")
    ap.add_argument("--only", choices=["png", "gif", "mp4", "check"], action="append",
                    help="repeatable; default all")
    ap.add_argument("--still-t", type=float, help="still frame time in ms (default: the page's ?still)")
    ap.add_argument("--fps", type=int, default=30, help="capture and MP4 frame rate")
    ap.add_argument("--crf", type=int, default=20, help="H.264 quality, lower is better")
    ap.add_argument("--gif-fps", type=int, default=20)
    ap.add_argument("--gif-width", type=int, default=960)
    ap.add_argument("--gif-colors", type=int, default=128)
    ap.add_argument("--gif-max-mb", type=float, default=4.0, help="MiB")
    ap.add_argument("--png-max-mb", type=float, default=1.0, help="MiB")
    ap.add_argument("--check-step", type=float, default=100, help="ms between safe zone checks over the loop")
    ap.add_argument("--ffmpeg", default=DEFAULT_FFMPEG)
    ap.add_argument("--channel", default="chrome", help="Playwright browser channel (default chrome)")
    ap.add_argument("--executable", help="explicit Chrome/Chromium executable path")
    ap.add_argument("--keep-frames", type=Path, help="keep the captured frames in this folder")
    a = ap.parse_args()

    if sync_playwright is None:
        raise SystemExit("render.py needs Playwright: python -m pip install playwright")

    only = set(a.only or ["png", "gif", "mp4", "check"])
    only.add("check")
    html = a.html.resolve()
    out = (a.out_dir or html.parent).resolve()
    out.mkdir(parents=True, exist_ok=True)
    url = html.as_uri()
    failed = False

    with sync_playwright() as pw:
        browser = launch(pw, a.channel, a.executable)
        page = browser.new_page(viewport={"width": WIDTH, "height": HEIGHT}, device_scale_factor=1)
        try:
            open_page(page, url + "?t=0")
            dur = page.evaluate("window.DURATION")
            if not isinstance(dur, (int, float)) or page.evaluate("typeof window.render") != "function":
                raise SystemExit("page must expose window.render(t) and window.DURATION (ms)")
            print(f"page: {html.name}, loop {dur:.0f} ms")

            # GitHub's repository open graph template is not optional: the canvas is 1280 x 640 and every
            # important element stays inside its 40 pt (80 px) border. There is no flag to change or skip this.
            times = [i * a.check_step for i in range(int(dur // a.check_step) + 1)]
            r = page.evaluate(SAFE_JS, times)
            n, bad = r["n"], dict(r["bad"])
            open_page(page, url + "?still")
            still_bad = page.evaluate(SAFE_JS, [None])["bad"]
            for k, v in still_bad.items():
                bad.setdefault(k, ["still"] + v[1:])
            if n == 0:
                print("safe zone: no element is marked data-safe, nothing checked")
                failed = True
            elif bad:
                failed = True
                for k, it in bad.items():
                    print(f"safe zone FAIL: {k} at t={it[0]} spans x {it[1]} to {it[3]}, y {it[2]} to {it[4]} "
                          f"(GitHub zone x 80 to 1200, y 80 to 560)")
            else:
                print(f"safe zone: {n} data-safe elements inside the GitHub zone at the still and every {a.check_step:.0f} ms")

            tmp = Path(tempfile.mkdtemp(prefix="pocket-brand-"))
            try:
                if "png" in only:
                    png = out / (a.png or html.with_suffix(".png").name)
                    open_page(page, url + (f"?t={a.still_t}" if a.still_t is not None else "?still"))
                    page.screenshot(path=str(png))
                    if png.stat().st_size > a.png_max_mb * MIB:  # fall back to a 256 colour PNG
                        raw = tmp / "still.png"
                        shutil.copyfile(png, raw)
                        ff(a.ffmpeg, "-i", str(raw), "-vf",
                           "split[a][b];[a]palettegen=max_colors=256:stats_mode=full[p];"
                           "[b][p]paletteuse=dither=sierra2_4a", str(png))
                    print(f"still: {png} ({png.stat().st_size / 1e3:.0f} kB)")
                    # Proof for review: the still with the template's red guide lines drawn on top.
                    if not page.evaluate("typeof window.checkSafe === 'function'"):
                        print("guides: the page doesn't load og-guides.js (copy it next to the page)")
                        failed = True
                    else:
                        guides = png.with_name(png.stem + "-guides.png")
                        open_page(page, url + (f"?t={a.still_t}&guides" if a.still_t is not None else "?still&guides"))
                        time.sleep(0.4)  # og-guides.js reports after 300 ms
                        page.screenshot(path=str(guides))
                        print(f"guides: {guides} (show this to the user as proof the template is followed)")
                    if png.stat().st_size > a.png_max_mb * MIB:
                        print("still: over the size target")
                        failed = True

                if only & {"gif", "mp4"}:
                    open_page(page, url + "?t=0")
                    frames = tmp / "frames"
                    frames.mkdir()
                    n_frames = round(dur * a.fps / 1000)
                    for i in range(n_frames):
                        page.evaluate("t => window.render(t)", i * 1000 / a.fps)
                        page.screenshot(path=str(frames / f"f{i:05d}.png"))
                        if i % 10 == 0:
                            print(f"\rframes: {i}/{n_frames}", end="", flush=True)
                    print(f"\rframes: {n_frames}/{n_frames}")
                    seq = str(frames / "f%05d.png")
                    if "mp4" in only:
                        mp4 = out / f"{a.anim_name}.mp4"
                        ff(a.ffmpeg, "-framerate", str(a.fps), "-i", seq, "-c:v", "libx264", "-preset", "slow",
                           "-crf", str(a.crf), "-pix_fmt", "yuv420p", "-movflags", "+faststart", "-tune", "animation",
                           str(mp4))
                        print(f"mp4: {mp4} ({mp4.stat().st_size / 1e3:.0f} kB, {a.fps} fps, {WIDTH}x{HEIGHT})")
                    if "gif" in only:
                        gif = out / f"{a.anim_name}.gif"
                        # step down quality until under the target: colours first, then dither, then width
                        w0, c0, even = a.gif_width, a.gif_colors, lambda x: int(x) // 2 * 2
                        tries = [(w0, c0, "bayer:bayer_scale=4"), (w0, c0, "none"), (w0, c0 * 3 // 4, "none"),
                                 (even(w0 * .92), c0 * 3 // 4, "none"), (even(w0 * .8), max(32, c0 // 2), "none")]
                        for w, c, d in tries:
                            ff(a.ffmpeg, "-framerate", str(a.fps), "-i", seq, "-vf",
                               f"fps={a.gif_fps},scale={w}:-2:flags=lanczos,split[a][b];"
                               f"[a]palettegen=max_colors={c}:stats_mode=full[p];"
                               f"[b][p]paletteuse=dither={d}:diff_mode=rectangle", "-loop", "0", str(gif))
                            size = gif.stat().st_size
                            print(f"gif: {w}px, {c} colours, dither {d}: {size / MIB:.2f} MiB")
                            if size <= a.gif_max_mb * MIB:
                                break
                        else:
                            print("gif: over the size target")
                            failed = True
                        print(f"gif: {gif}")
                    if a.keep_frames:
                        shutil.copytree(frames, a.keep_frames, dirs_exist_ok=True)
            finally:
                shutil.rmtree(tmp, ignore_errors=True)
        finally:
            browser.close()

    sys.exit(2 if failed else 0)


if __name__ == "__main__":
    main()
