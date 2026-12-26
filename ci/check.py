"""UI smoke test for the clean GitHub Actions emulator. No physical device is selected."""
import os
from pathlib import Path
import re
import subprocess
import time
import xml.etree.ElementTree as ET

pkg = "eu.tphone.navigation"
assert os.getenv("GITHUB_ACTIONS") == "true" and os.getenv("ANDROID_SERIAL") == "emulator-5554"


def adb(*args):
    return subprocess.check_output(["adb", "-s", "emulator-5554", *map(str, args)], timeout=25)


def shell(*args):
    return adb("shell", *args).decode().strip()


assert shell("getprop", "ro.kernel.qemu") == "1"
assert shell("getprop", "ro.build.version.sdk") == "35"


def capture(name):
    time.sleep(.8)
    Path(f"evidence/{name}.png").write_bytes(adb("exec-out", "screencap", "-p"))


def launch():
    shell("am", "start", "-W", "-n", pkg + "/.MainActivity")
    time.sleep(.8)


def tap(x, y):
    shell("input", "tap", x, y)
    time.sleep(.7)


def click(label):
    for attempt in range(3):
        shell("uiautomator", "dump", "/sdcard/ui.xml")
        tree = ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml"))
        for node in tree.iter("node"):
            if node.get("text", "").casefold() == label.casefold():
                x, y, r, b = map(int, re.findall(r"\d+", node.get("bounds")))
                tap((x+r)//2, (y+b)//2)
                return
        time.sleep(1)
    raise AssertionError([label, [n.get("text") for n in tree.iter("node") if n.get("text")]])


def focused():
    value = next((s for s in shell("dumpsys", "window", "windows").splitlines()
                  if "mCurrentFocus" in s), "")
    if not value:
        value = next((s for s in shell("dumpsys", "window").splitlines()
                      if "mCurrentFocus" in s), "")
    print("TEST focus", value, flush=True)
    return value


def shown():
    return "T Phone Navigation" in shell("dumpsys", "window", "windows")


try:
    launch()
    capture("01-setup")
    # Simulate the user's opt-in on this fresh, ephemeral emulator only.
    shell("settings", "put", "secure", "enabled_accessibility_services", pkg + "/.NavService")
    shell("settings", "put", "secure", "accessibility_enabled", "1")
    time.sleep(2)
    capture("02-ready")
    click("Vyzkoušet na 30 s")
    capture("03-trial")
    click("Ponechat lištu")
    capture("04-on")
    assert shown(), "No navigation panel"
    print("TEST overlay enabled", flush=True)
    # Back from Android Settings should bring the setup screen back.
    shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
    time.sleep(1.3)
    assert "com.android.settings" in focused()
    tap(600, 1552)
    capture("05-back")
    assert pkg in focused(), "Right key did not go back"
    print("TEST right = Back", flush=True)
    tap(360, 1552)
    capture("06-home")
    home = focused().lower()
    assert "launcher" in home or "nexuslauncher" in home, "Middle key did not go home"
    print("TEST middle = Home", flush=True)
    launch()
    tap(120, 1552)
    capture("07-recents")
    focus = focused().lower()
    events = shell("dumpsys", "activity", "recents").lower()
    assert "recents" in focus or "launcher" in focus or "isrecentscomponent=true" in events, "Check overview screenshot"
    print("TEST left = Recents", flush=True)
    launch()
    shell("input", "swipe", 360, 1552, 360, 1552, 1400)
    capture("08-restored")
    assert not shown(), "Long press failed to restore original bar"
    print("TEST long press = restore", flush=True)
    click("Vyzkoušet na 30 s")
    assert shown()
    time.sleep(31)
    assert not shown(), "Preview did not expire"
    print("TEST trial expires", flush=True)
    capture("09-expired")
finally:
    capture("last")
    Path("evidence/windows.txt").write_text(shell("dumpsys", "window", "windows"))
    crashes = shell("logcat", "-b", "crash", "-d")
    print(crashes[-1600:])
    assert "Process: " + pkg not in crashes
