"""UI smoke test for the clean GitHub Actions emulator. No physical device is selected."""
import os
import itertools
from pathlib import Path
import re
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
    for _ in range(5):
        pixel = display()
        rows = max(groups(y for y in range(650, 1440) if mint(pixel(100,y))), key=len, default=[])
        if len(rows) >= 60:
            tap(100, (rows[0] + rows[-1]) // 2)
            return
        focus = focused()
        if "Application Not Responding: com.google.android.apps.nexuslauncher}" in focus:
            # Only the disposable launcher's Wait button on our 720 x 1600 AVD.
            capture("launcher-startup-wait")
            tap(290, 934)
        time.sleep(1)
    raise AssertionError("No primary action")


def centers(stage, pixel=None):
    pixel = pixel or display()
    if stage == "system":
        spans = groups(x for x in range(720)
                       if any(pixel(x,y)[0] > 44 for y in range(1528,1576)))
    else:
        # Find the actual outer symbols even when the slider moves them off
        # the original SystemUI masks. Home can be the native launcher icon.
        inks = (bytes.fromhex("f7fafc"), bytes.fromhex("656163"))
        middle = pixel(360,1552)
        spans = groups(x for x in range(720)
                       if pixel(x,1552) in ((middle,) if abs(x-360) <= 40 else inks))
        spans = [g for g in spans if 10 <= len(g) <= 42]
    positions = [round((g[0]+g[-1]+1)/2) for g in spans if len(g) >= 10]
    print("TEST", stage, positions, flush=True)
    assert len(positions) == 3, positions
    assert abs(positions[1] - 360) <= 2 and abs(positions[0] + positions[2] - 720) <= 3, positions
    return positions


def probe_colors(stage, pixel, mask, ink):
    # Pixel Launcher may report different Home/drawer states than Quickstep
    # on the T Phone. Keep color observations separate from input assertions.
    actual = [(pixel(x,1571).hex(), pixel(x,1552).hex()) for x in (180,540)]
    print("PROBE", stage, "mask/ink", actual, "match", actual == [(mask, ink)]*2, flush=True)
    if stage in ("setup", "selected Settings", "Home", "drawer", "Home restored"):
        assert actual == [(mask, ink)]*2, (stage, actual)


def test_drawer():
    home = display()
    centers("launcher", home)
    probe_colors("Home", home, "f05123", "f7fafc")
    shell("input", "swipe", 360, 1150, 360, 300, 350)
    capture("06-drawer")
    drawer = display()
    probe_colors("drawer", drawer, "f1e6e5", "656163")
    # Both launcher states use the same activity. Check the content changed.
    def differences(a,b):
        return sum(max(abs(i-j) for i,j in zip(a(x,y), b(x,y))) > 35
                   for x in range(60,720,100) for y in range(240,1300,100))
    changed = differences(home, drawer)
    assert changed >= 10, "Swipe did not open drawer"
    tap(360, 1552)
    wait_focus("launcher")
    capture("06-home-restored")
    restored = display()
    probe_colors("Home restored", restored, "f05123", "f7fafc")
    assert differences(home, restored) < changed, "Home did not close drawer"
    print("TEST launcher drawer and Home restored", flush=True)

def previous_card(destination, stage):
    # Bring the adjacent card to the center of the phone's overview and
    # select it by touching the preview, just as on the physical phone.
    shell("input", "swipe", 158, 738, 648, 738, 430)
    capture(stage + "-card")
    tap(350, 702)
    wait_focus(destination)
    capture(stage)
    print("TEST overview selection reached", destination, flush=True)


def test_spacing(original):
    default = centers("default")
    assert max(abs(a-b) for a,b in zip((180,360,540), default)) <= 2, default
    assert max(abs(a-b) for a,b in zip(original,default)) <= 8, (original, default)
    pixel = display()
    probe_colors("setup", pixel, "10181f", "f7fafc")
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


def panel(height=None):
    dump = shell("dumpsys", "window", "windows")
    rows = [r for r in re.split(r"(?m)^ *Window #\d+ ", dump)
            if re.match(r"Window\{\w+ u0 T Phone Navigation\}:", r)]
    if not rows:
        return "absent", None
    assert len(rows) == 1, "Duplicate navigation windows"
    row = rows[0]
    assert "package=" + pkg in row and "ty=ACCESSIBILITY_OVERLAY" in row
    # Check the window itself too. A newly added window can reuse its service token.
    identity = (re.match(r"Window\{(\w+)", row)[1],
                re.search(r"mToken=WindowToken\{(\w+)", row)[1])
    if height is not None and not re.search(rf"frame=\[\d+,{1500-height}\]\[\d+,1500\]", row):
        return "transition", identity
    alpha = re.search(r"\b(?:alpha|mAlpha)=([\d.]+)", row)
    opacity = float(alpha[1]) if alpha else 1.0  # default omitted in dumpsys
    touchable = "NOT_TOUCHABLE" not in row
    if not touchable and opacity == 0:
        return "parked", identity
    if touchable and opacity == 1 and "isVisible=true" in row and "Surface: shown=true" in row:
        return "shown", identity
    return "transition", identity


def wait_bar(expected, timeout=10, height=None):
    deadline = time.monotonic() + timeout
    while True:
        state, identity = panel(height)
        if state == expected:
            return identity
        if time.monotonic() >= deadline:
            raise AssertionError(("panel", state, identity, "expected", expected))
        time.sleep(.2)


def record_cycle():
    try:
        proc = subprocess.Popen(["adb", "-s", "emulator-5554", "shell", "screenrecord",
                                 "--size", "720x1600", "--time-limit", "11",
                                 "/sdcard/unlock.mp4"])
        time.sleep(1.3)  # Let the encoder start before triggering the transition.
        return proc
    except OSError as err:
        print("Optional recording unavailable", err, flush=True)


def save_cycle(proc, name):
    try:
        if proc.wait(timeout=12) == 0:
            adb("pull", "/sdcard/unlock.mp4", f"evidence/{name}.mp4")
    except (OSError, subprocess.SubprocessError) as err:
        print("Optional recording unavailable", err, flush=True)
        if proc.poll() is None:
            proc.kill()
            proc.wait()


def locked(policy):
    return "mIsShowing=true" in policy or "isStatusBarKeyguard=true" in policy


def unlock_avd(policy):
    # On a cold boot boot_completed can precede a responsive lock screen.
    # Perform the swipe on the credential-free AVD, once SystemUI is ready.
    for _ in range(6):
        if not locked(policy):
            return
        assert 'secure=true' not in policy
        shell("input", "swipe", 365, 1310, 365, 210, 350)
        time.sleep(2)
        policy = shell("dumpsys", "window", "policy")
        if locked(policy):
            shell("wm", "dismiss-keyguard")
            time.sleep(1.5)
            policy = shell("dumpsys", "window", "policy")
    assert not locked(policy), "AVD lock screen did not dismiss"


def wake(expected, delay, identity=None, name=None):
    shell("input", "keyevent", "KEYCODE_WAKEUP")
    time.sleep(delay)
    # This isolated AVD has no PIN or other device credential.
    policy = shell("dumpsys", "window", "policy")
    state = panel()
    if name:
        Path(f"evidence/{name}-policy.txt").write_text(policy)
        Path(f"evidence/{name}-awake.png").write_bytes(adb("exec-out", "screencap", "-p"))
        print("TEST before dismiss", name, state, flush=True)
    swipe = name in ("swipe", "gestures")
    if swipe:
        assert locked(policy), "Swipe keyguard not shown"
    if locked(policy):
        if identity:
            assert state == ("parked", identity), state
        else:
            assert state[0] == "absent" or (expected and state[0] == "parked"), state
        print("TEST hidden while locked", state, flush=True)
    recorder = record_cycle() if swipe else None
    try:
        unlock_avd(policy)
    finally:
        if recorder:
            save_cycle(recorder, name)
    target = "shown" if expected else "absent"
    restored = wait_bar(target, 25)
    if identity:
        assert restored == identity, ("Window recreated", identity, restored)
    time.sleep(1.3)
    assert panel() == (target, restored)


def sleep_cycle(expected, delay, name=None):
    identity = wait_bar("shown" if expected else "absent")
    recorder = record_cycle() if name == "default" else None
    try:
        power_key = name in ("swipe", "gestures")
        shell("input", "keyevent", "KEYCODE_POWER" if power_key else "KEYCODE_SLEEP")
        target = "parked" if expected else "absent"
        assert wait_bar(target) == identity
        time.sleep(1.3)
        assert panel() == (target, identity)
        if expected:
            Path(f"evidence/{name}-sleep-windows.txt").write_text(shell("dumpsys", "window", "windows"))
            print("TEST transparent, non-touchable while asleep", identity, flush=True)
        wake(expected, delay, identity, name)
    finally:
        if recorder:
            save_cycle(recorder, name)
    print("TEST wake restored" if expected else "TEST wake stayed off", delay, flush=True)


def prefs():
    return shell("run-as", pkg, "cat", "shared_prefs/navigation.xml")


def prepare_restart():
    # Use non-default spacing to distinguish our overlay from SystemUI.
    click_primary()
    click_primary()
    wait_bar("shown")
    pixel = display()
    thumb = max(groups(y for y in range(495, 880) if mint(pixel(360,y))), key=len)
    tap(230, (thumb[0] + thumb[-1]) // 2)
    positions = centers("custom before sleep")
    assert positions[0] > 200
    assert 'name="confirmed" value="true"' in prefs()
    assert 'name="keyHaptics" value="true"' in prefs()
    shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
    for scale in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        shell("settings", "put", "global", scale, 1)
    time.sleep(1.2)
    for i, delay in enumerate((.5, 3.5), 1):
        if i == 2:
            # Exercise a real swipe lock in addition to the AVD default.
            shell("locksettings", "set-disabled", "false")
            shell("settings", "put", "secure", "lock_screen_lock_after_timeout", 0)
            time.sleep(.8)
        sleep_cycle(True, delay, "swipe" if i == 2 else "default")
        assert "com.android.settings" in focused()
        assert centers("wake " + str(i)) == positions
        capture("10-wake-" + str(i))
    tap(positions[1], 1552)
    time.sleep(.8)
    assert "launcher" in focused().lower()
    Path("evidence/expected.json").write_text(json.dumps(positions))
    print("TEST ready for cold boot", flush=True)


def check_restart():
    positions = json.loads(Path("evidence/expected.json").read_text())
    wake(True, 8)
    assert pkg in shell("settings", "get", "secure", "enabled_accessibility_services")
    focus = focused()
    assert pkg not in focus
    if "Application Not Responding: com.android.systemui}" in focus:
        # A slow two-core AVD sometimes prompts about SystemUI during startup.
        # Choose Wait once on this 720x1600 image. Never dismiss an app failure.
        capture("11-systemui-wait")
        print("TEST SystemUI slow on this emulator boot, selecting Wait", flush=True)
        tap(260, 878)
        time.sleep(2)
        assert "Application Not Responding" not in focused()
    # Native Home on Pixel Launcher is centered one pixel left of ours.
    restored = centers("restored after cold boot")
    assert max(abs(a-b) for a,b in zip(restored, positions)) <= 2, (restored, positions)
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
    test_gestures(positions)


def wait_focus(*names):
    for _ in range(12):
        time.sleep(.5)
        focus = focused().lower()
        if any(name in focus for name in names):
            return
    raise AssertionError(("Expected focus", names, focus))


def check_gesture_home(positions, stage):
    wait_focus("launcher")
    wait_bar("shown", height=40)
    capture(stage)
    pixel = display()
    # Quickstep may monitor touches above the mandatory swipe inset. The
    # 20 dp row sits above it. The launcher shows through.
    for x in positions:
        # Flat white in the search field doesn't count as a gesture button.
        ink = [xx for xx in range(x-20,x+21) if pixel(xx,1480) == bytes.fromhex("f7fafc")]
        assert len(ink) >= 20 and abs((ink[0]+ink[-1]+1)/2 - x) <= 2, (stage, x, ink)
    background = {x: pixel(x,1480) for x in (185, 204, 266, 294, 426, 454, 516, 534)}
    # The Pixel launcher also has a flat white search field here. Compare to the
    # actual underlying surface when the bar is switched off below.
    # The old outer glyphs were centered at x=185 and 534. Detect a stock
    # icon by contrast against wallpaper samples immediately to either side.
    for x in (185, 534):
        strip = [sum(pixel(xx,1552)) / 3 for xx in (x-23,x,x+23)]
        assert abs(strip[1] - (strip[0]+strip[2])/2) < 70, ("Stock icon", x, strip)
    print("TEST", stage, "gesture keys and wallpaper", positions, flush=True)
    return background


def test_gestures(positions):
    # Change only the test guest's navigation mode. No app relaunch or grant.
    shell("cmd", "overlay", "enable-exclusive", "--user", 0, "--category",
          "com.android.internal.systemui.navbar.gestural")
    time.sleep(4)
    Path("evidence/gesture-windows.txt").write_text(shell("dumpsys", "window", "windows"))
    wait_bar("shown", timeout=20, height=40)
    assert shell("settings", "get", "secure", "navigation_mode") == "2"
    check_gesture_home(positions, "12-gesture-home")
    sleep_cycle(True, 3.5, "gestures")
    check_gesture_home(positions, "13-gesture-unlocked")
    for x, name, targets in zip(positions[::-1], ("back", "home", "recents"),
                                (("launcher",), ("launcher",), ("launcher","recents"))):
        shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
        wait_focus("com.android.settings")
        wait_bar("shown", height=40)
        time.sleep(1.6)
        tap(x, 1480)
        Path(f"evidence/gesture-{name}-haptics.txt").write_text(shell("dumpsys", "vibrator_manager"))
        try:
            wait_focus(*targets)
        except AssertionError:
            capture("missed-" + name)
            logs = shell("logcat", "-d", "-t", "2000")
            Path("evidence/guest-navigation.txt").write_text("\n".join(line for line in logs.splitlines()
                 if any(t in line for t in ("SystemActions", "InputConsumer", "SwipeUpHandler", "NavService", "OverviewCommandHelper"))))
            if name == "recents":
                # Distinguish an unavailable overview in the guest launcher from
                # a lost accessibility click. These probes cannot pass the test.
                shell("input", "keyevent", "KEYCODE_APP_SWITCH")
                time.sleep(2)
                print("TEST diagnostic APP_SWITCH", focused(), flush=True)
                capture("guest-app-switch")
                shell("input", "keyevent", "KEYCODE_HOME")
                time.sleep(2)
                tap(x, 1480)
                time.sleep(1.5)
                print("TEST diagnostic Recents from Home", focused(), flush=True)
                capture("guest-overview-from-home")
            raise
        capture("14-gesture-" + name)
        print("TEST gesture tap", name, flush=True)
    shell("input", "keyevent", "KEYCODE_HOME")
    time.sleep(2)
    behind = check_gesture_home(positions, "15-gesture-before-stop")
    shell("input", "swipe", 360, 1480, 360, 1480, 1400)
    wait_bar("absent")
    wait_focus("launcher")
    time.sleep(2)
    capture("16-gesture-stopped")
    pixel = display()
    # Allow for wallpaper panning and the native handle's appearance animation.
    deltas = [max(abs(a-b) for a,b in zip(rgb, pixel(x,1480))) for x,rgb in behind.items()]
    print("TEST gesture wallpaper differences", deltas, flush=True)
    assert sorted(deltas)[3] < 40, deltas
    assert 'name="confirmed" value="true"' not in prefs()
    print("TEST gestures OK: transparent strip, swipe unlock, three keys, manual stop", flush=True)
    # Check a fresh trial when Android is already in gesture mode.
    launch()
    click_primary()
    wait_bar("shown", height=40)
    click_primary()
    assert 'name="confirmed" value="true"' in prefs()
    tap(360, 1480)
    wait_focus("launcher")
    check_gesture_home(positions, "17-gesture-confirmed")
    print("TEST start in gestures OK", flush=True)
    launch()
    wait_focus(pkg)
    shell("input", "swipe", 400, 1350, 400, 245, 480)
    time.sleep(1)
    capture("18-gesture-controls")
    pixel = display()
    # The lift slider is the wide mint line in the lower settings card.
    rows = [y for y in range(720, 1400) if all(mint(pixel(x,y)) for x in (210,255,310,350))]
    assert rows, "Height slider not visible"
    y = (rows[0]+rows[-1])//2
    print("TEST lift", y, flush=True)
    tap(610,y)
    assert 'name="gestureLift" value="1"' in prefs(), prefs()
    tap(580,y-96)
    assert 'name="gestureLift" value="0"' in prefs(), prefs()
    wait_bar("shown", height=40)
    print("TEST height change and reset OK", flush=True)
    switches = [(yy,x) for yy in range(450,y-170) for x in range(589,642) if mint(pixel(x, yy))]
    assert switches, "Outline switch not visible"
    switch_y = max(yy for yy,x in switches)-15
    tap(610,switch_y)
    assert 'name="keyOutline" value="false"' in prefs(), prefs()
    capture("19-outline-off")
    tap(610,switch_y)
    assert 'name="keyOutline" value="true"' in prefs()
    print("TEST outline change and reset OK", flush=True)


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
    wait_bar("shown")
    print("TEST overlay enabled", flush=True)
    # Back from Android Settings should bring the setup screen back.
    shell("am", "start", "-W", "-a", "android.settings.SETTINGS")
    time.sleep(1.3)
    assert "com.android.settings" in focused()
    probe_colors("Settings", display(), "f1e6e5", "656163")
    tap(540, 1552)
    capture("05-back")
    assert pkg in focused(), "Right key did not go back"
    print("TEST right = Back", flush=True)
    tap(360, 1552)
    capture("06-home")
    home = focused().lower()
    assert "launcher" in home or "nexuslauncher" in home, "Middle key did not go home"
    print("TEST middle = Home", flush=True)
    test_drawer()
    launch()
    tap(180, 1552)
    capture("07-recents")
    focus = focused().lower()
    events = shell("dumpsys", "activity", "recents").lower()
    assert "recents" in focus or "launcher" in focus or "isrecentscomponent=true" in events, "Check overview screenshot"
    print("TEST left = Recents", flush=True)
    previous_card("com.android.settings", "07-settings")
    probe_colors("selected Settings", display(), "f1e6e5", "656163")
    tap(180, 1552)
    wait_focus("launcher", "recents")
    time.sleep(.6)
    previous_card(pkg, "07-setup")
    Path("evidence/haptics.txt").write_text(shell("dumpsys", "vibrator_manager"))
    test_spacing(original)
    shell("input", "swipe", 360, 1552, 360, 1552, 1400)
    capture("08-restored")
    wait_bar("absent")
    print("TEST long press = restore", flush=True)
    sleep_cycle(False, 1)
    click_primary()
    wait_bar("shown")
    time.sleep(31)
    assert panel()[0] == "absent", "Preview did not expire"
    print("TEST trial expires", flush=True)
    capture("09-expired")
    prepare_restart()
finally:
    capture("last-boot" if cold else "last")
    Path("evidence/boot-windows.txt" if cold else "evidence/windows.txt").write_text(shell("dumpsys", "window", "windows"))
    Path("evidence/boot-policy.txt" if cold else "evidence/policy.txt").write_text(shell("dumpsys", "window", "policy"))
    debug = shell("logcat", "-d", "-t", "4000")
    Path("evidence/boot-app-log.txt" if cold else "evidence/app-log.txt").write_text("\n".join(line for line in debug.splitlines()
         if pkg in line or "Accessibility" in line or "NavService" in line))
    crashes = shell("logcat", "-b", "crash", "-d")
    if cold:
        events = shell("logcat", "-b", "events", "-d")
        Path("evidence/boot-events.txt").write_text("\n".join(line for line in events.splitlines()
              if any(t in line for t in ("am_anr", "am_crash", "wm_task", "wm_resume", pkg))))
        assert not any("am_anr" in line and pkg in line for line in events.splitlines())
    print(crashes[-1600:])
    assert "Process: " + pkg not in crashes
