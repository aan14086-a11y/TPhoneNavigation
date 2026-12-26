"""Optional gesture handle experiment, restricted to the disposable GitHub AVD."""
import json
import os
from pathlib import Path
import time


def check_handle(shell, capture, tap, focused, display, positions, y):
    if not (os.getenv("GITHUB_ACTIONS") == "true"
            and os.getenv("RUNNER_ENVIRONMENT") == "github-hosted"
            and os.getenv("ANDROID_SERIAL") == "emulator-5554"):
        return
    results = {"icons": positions, "center_y": y, "frames": {}, "errors": {}}
    out = Path("evidence/handle.json")

    def attempt(label, operation):
        try:
            return operation()
        except Exception as exc:
            results["errors"][label] = str(exc)[:400]
            print("PROBE", label, exc, flush=True)

    def observe(label):
        capture("handle-" + label)
        frame = {"image": "handle-" + label + ".png", "focus": focused()}
        results["frames"][label] = frame
        pixel = display()
        # A 108 dp handle spans 216 px on this 320 dpi guest. Check both
        # polarities against nearby rows without assuming a wallpaper color.
        contrast = []
        for x in range(264, 457, 12):
            tone = lambda row: sum(pixel(x, row)) / 3
            contrast.append(round(tone(1576) - (tone(1560) + tone(1591)) / 2))
        delta = sorted(contrast)[len(contrast) // 2]
        frame["handle_contrast"] = delta
        frame["handle_visible"] = abs(delta) >= 40
        frame["icon_rgb"] = [list(pixel(x, y)) for x in positions]
        print("PROBE", label, "handle contrast", delta, frame["focus"], flush=True)

    def exercise(phase, action, x):
        shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
        time.sleep(1)
        if "com.android.settings" not in focused():
            raise RuntimeError("Settings is not foreground")
        if action == "swipe":
            shell("input", "swipe", 360, 1594, 360, 770, 230)
        else:
            tap(x, y)
        time.sleep(.8)
        # Overview and Home may report the same process. Retain the actual UI.
        observe(phase + "-" + action)

    def controls(phase):
        for action, x in (("home", positions[1]), ("back", positions[2]),
                          ("recents", positions[0]), ("swipe", None)):
            attempt(phase + "-" + action, lambda: exercise(phase, action, x))

    def flag(value):
        results[value] = shell("cmd", "statusbar", "send-disable-flag", value)
        time.sleep(.7)
        status = shell("dumpsys", "statusbar")
        results[value + "_status"] = [line.strip()[:300] for line in status.splitlines()
                                     if "disable" in line.lower()][:12]

    try:
        if (shell("getprop", "ro.kernel.qemu") != "1"
                or shell("getprop", "ro.build.version.sdk") != "35"
                or shell("settings", "get", "secure", "navigation_mode") != "2"
                or "launcher" not in focused().lower()):
            return
        observe("before")
        try:
            attempt("command", lambda: flag("home"))
            attempt("disabled", lambda: observe("disabled"))
            controls("disabled")
        finally:
            attempt("reset", lambda: flag("none"))
        shell("input", "keyevent", "KEYCODE_HOME")
        time.sleep(1)
        attempt("restored", lambda: observe("restored"))
        controls("restored")
    except Exception as exc:
        results["errors"]["probe"] = str(exc)[:400]
        print("PROBE unavailable", exc, flush=True)
    finally:
        out.write_text(json.dumps(results, indent=2))
