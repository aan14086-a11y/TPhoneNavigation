"""UI smoke test for the clean GitHub Actions emulator. No physical device is selected."""
import os
import itertools
from pathlib import Path
import struct
import subprocess
import time
import sys
import json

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


def display():
    # UiAutomation suspends the service, so inspect the isolated AVD directly.
    pixels = adb("exec-out", "screencap")
    width, height, fmt = struct.unpack_from("<3I", pixels)
    assert (width, height) == (720, 1600), (width, height, fmt)
    start = len(pixels) - width * height * 4
    assert start in (12, 16), start

    def rgb(x, y):
        pos = start + (width * y + x) * 4
        return pixels[pos:pos+3]
    return rgb


def groups(values):
    return [[v for _, v in g] for _, g in
            itertools.groupby(enumerate(values), lambda pair: pair[1] - pair[0])]


def mint(rgb):
    return all(abs(a-b) < 6 for a, b in zip(rgb, (102,227,205)))


def click_primary():
    pixel = display()
    rows = max(groups(y for y in range(650, 1440) if mint(pixel(100,y))), key=len)
    assert len(rows) >= 60, ("No primary action", len(rows))
    tap(100, (rows[0] + rows[-1]) // 2)


def centers(stage):
    pixel = display()
    spans = groups(x for x in range(720)
                   if any(pixel(x,y)[0] > 44 for y in range(1528,1576)))
    positions = [round((g[0]+g[-1]+1)/2) for g in spans if len(g) >= 10]
    print("TEST", stage, positions, flush=True)
    assert len(positions) == 3, positions
    return positions


def test_spacing(original):
    default = centers("default")
    assert max(abs(a-b) for a,b in zip(original,default)) <= 4, (original, default)
    pixel = display()
    thumb = max(groups(y for y in range(495, 880) if mint(pixel(360,y))), key=len)
    y = (thumb[0] + thumb[-1]) // 2
    toggle_y = y + 96
    tap(620, toggle_y)
    assert 'name="keyHaptics" value="false"' in shell("run-as", pkg, "cat", "shared_prefs/navigation.xml")
    capture("04-haptics-off")
    tap(620, toggle_y)
    assert 'name="keyHaptics" value="true"' in shell("run-as", pkg, "cat", "shared_prefs/navigation.xml")
    print("TEST haptics off/on saved", flush=True)
    tap(200, y)
    narrow = centers("narrow")
    assert narrow[0] > default[0]+12 and narrow[2] < default[2]-12
    assert narrow[1] == default[1]
    tap(610, y)
    wider = centers("plus")
    assert wider[0] < narrow[0] and wider[2] > narrow[2]
    tap(105, y)
    assert centers("minus") == narrow
    capture("04-narrow")
    shell("input", "keyevent", "KEYCODE_BACK")
    time.sleep(.8)
    launch()
    assert centers("reopened") == narrow
    tap(580, y-96)
    assert centers("reset") == default
    capture("04-reset")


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



def wait_bar(expected, timeout=10):
    t = time.monotonic()
    while time.monotonic() - t < timeout:
        if shown() == expected:
            return
        time.sleep(.25)
    raise AssertionError(("panel visible", shown(), "expected", expected))


def wake(expected, delay):
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    time.sleep(delay)
    # This AVD has the default swipe screen with no device credential.
    if "isStatusBarKeyguard=true" in shell("dumpsys", "window", "policy"):
        assert not shown(), "Panel over lock screen"
        print("TEST hidden while locked", flush=True)
    shell("wm", "dismiss-keyguard")
    wait_bar(expected, 25)
    time.sleep(1.3)
    assert shown() == expected


def sleep_cycle(expected, delay):
    shell("input", "keyevent", "KEYCODE_SLEEP")
    wait_bar(False)
    time.sleep(1.3)
    assert not shown()
    wake(expected, delay)
    print("TEST wake restored" if expected else "TEST wake stayed off", delay, flush=True)


def prefs():
    return shell("run-as", pkg, "cat", "shared_prefs/navigation.xml")


def prepare_restart():
    # Use non-default spacing to distinguish our overlay from SystemUI.
    click_primary()
    click_primary()
    wait_bar(True)
    pixel = display()
    thumb = max(groups(y for y in range(495, 880) if mint(pixel(360,y))), key=len)
    tap(230, (thumb[0] + thumb[-1]) // 2)
    positions = centers("custom before sleep")
    assert positions[0] > 200
    assert 'name="confirmed" value="true"' in prefs()
    assert 'name="keyHaptics" value="true"' in prefs()
    shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
    time.sleep(1.2)
    for i, delay in enumerate((.5, 3.5), 1):
        sleep_cycle(True, delay)
        assert "com.android.settings" in focused()
        assert centers("wake " + str(i)) == positions
        capture("10-wake-" + str(i))
    tap(positions[1], 1552)
    assert "launcher" in focused().lower()
    Path("evidence/expected.json").write_text(json.dumps(positions))
    print("TEST ready for cold boot", flush=True)


def check_restart():
    positions = json.loads(Path("evidence/expected.json").read_text())
    wake(True, 1)
    assert pkg in shell("settings", "get", "secure", "enabled_accessibility_services")
    assert pkg not in focused()
    assert centers("restored after cold boot") == positions
    assert 'name="confirmed" value="true"' in prefs()
    assert 'name="keyHaptics" value="true"' in prefs()
    capture("11-cold-boot")
    # Open only the Android settings app and use the restored right key.
    shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
    time.sleep(1.5)
    assert "com.android.settings" in focused()
    tap(positions[2], 1552)
    time.sleep(1)
    assert "launcher" in focused().lower()
    vibrations = shell("dumpsys", "vibrator_manager")
    Path("evidence/boot-haptics.txt").write_text(vibrations)
    assert any(pkg in line and "performHapticFeedback" in line for line in vibrations.splitlines())
    print("TEST cold boot OK: automatic restore, saved spacing, Back and haptics", flush=True)


cold = "--cold-boot" in sys.argv
try:
    if cold:
        check_restart()
        sys.exit(0)
    launch()
    capture("01-setup")
    # Simulate the user's opt-in on this fresh, ephemeral emulator only.
    shell("settings", "put", "secure", "enabled_accessibility_services", pkg + "/" + pkg + ".NavService")
    shell("settings", "put", "secure", "accessibility_enabled", "1")
    for i in range(10):
        time.sleep(1)
        if "NavService" in shell("dumpsys", "activity", "services", pkg):
            break
    print("TEST enabled", shell("settings", "get", "secure", "enabled_accessibility_services"))
    Path("evidence/connection.txt").write_text(shell("dumpsys", "accessibility") + shell("dumpsys", "activity", "services", pkg))
    capture("02-ready")
    original = centers("system")
    click_primary()
    capture("03-trial")
    click_primary()
    capture("04-on")
    assert shown(), "No navigation panel"
    print("TEST overlay enabled", flush=True)
    # Back from Android Settings should bring the setup screen back.
    shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
    time.sleep(1.3)
    assert "com.android.settings" in focused()
    tap(original[2], 1552)
    capture("05-back")
    assert pkg in focused(), "Right key did not go back"
    print("TEST right = Back", flush=True)
    tap(360, 1552)
    capture("06-home")
    home = focused().lower()
    assert "launcher" in home or "nexuslauncher" in home, "Middle key did not go home"
    print("TEST middle = Home", flush=True)
    launch()
    tap(original[0], 1552)
    capture("07-recents")
    focus = focused().lower()
    events = shell("dumpsys", "activity", "recents").lower()
    assert "recents" in focus or "launcher" in focus or "isrecentscomponent=true" in events, "Check overview screenshot"
    print("TEST left = Recents", flush=True)
    launch()
    Path("evidence/haptics.txt").write_text(shell("dumpsys", "vibrator_manager"))
    test_spacing(original)
    shell("input", "swipe", 360, 1552, 360, 1552, 1400)
    capture("08-restored")
    assert not shown(), "Long press failed to restore original bar"
    print("TEST long press = restore", flush=True)
    sleep_cycle(False, 1)
    click_primary()
    assert shown()
    time.sleep(31)
    assert not shown(), "Preview did not expire"
    print("TEST trial expires", flush=True)
    capture("09-expired")
    prepare_restart()
finally:
    capture("last-boot" if cold else "last")
    Path("evidence/boot-windows.txt" if cold else "evidence/windows.txt").write_text(shell("dumpsys", "window", "windows"))
    debug = shell("logcat", "-d", "-t", "1500")
    Path("evidence/boot-app-log.txt" if cold else "evidence/app-log.txt").write_text("\n".join(line for line in debug.splitlines()
         if pkg in line or "Accessibility" in line or "NavService" in line))
    crashes = shell("logcat", "-b", "crash", "-d")
    print(crashes[-1600:])
    assert "Process: " + pkg not in crashes
