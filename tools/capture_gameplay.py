"""Capture four PNGs from a running Space Force install through ADB."""
from pathlib import Path
from subprocess import check_output
from time import sleep
import re
import sys
import xml.etree.ElementTree as ET

destination = Path(sys.argv[1])
destination.mkdir(parents=True, exist_ok=True)

def adb(*args):
    return check_output(("adb", *args))

def tap(x, y):
    adb("shell", "input", "tap", str(x), str(y))

adb("shell", "wm", "size", "480x960")
adb("shell", "wm", "density", "160")
adb("shell", "input", "keyevent", "KEYCODE_WAKEUP")
adb("shell", "wm", "dismiss-keyguard")
print(adb("shell", "am", "start", "-W", "-n", "com.spaceforce.shooter/.MainActivity").decode())
sleep(2)

def hierarchy():
    adb("shell", "uiautomator", "dump", "/sdcard/space-force-view.xml")
    return adb("shell", "cat", "/sdcard/space-force-view.xml")

tree = ET.fromstring(hierarchy())
immersive_ok = next((node for node in tree.iter("node")
                     if node.attrib.get("resource-id") == "android:id/ok"
                     and node.attrib.get("text") == "Got it"), None)
if immersive_ok is not None:
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", immersive_ok.attrib["bounds"]))
    tap((x1 + x2) // 2, (y1 + y2) // 2)
    tree = ET.fromstring(hierarchy())
play = next((node for node in tree.iter("node")
             if any(node.attrib.get(key, "").strip().upper() == "PLAY" for key in ("text", "content-desc"))), None)
if play is None:
    # The main menu places Play above three 54dp buttons at the bottom of a 480x960 canvas.
    tap(240, 736)
else:
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", play.attrib["bounds"]))
    tap((x1 + x2) // 2, (y1 + y2) // 2)
sleep(.65)
started = hierarchy().decode()
if not any(label in started for label in ("LEVEL 1", "SHIELD", "SPECIAL")):
    print(started)
    print(adb("logcat", "-d", "-s", "AndroidRuntime:E").decode())
    raise SystemExit("Capture could not enter the playfield")

def capture(index):
    screenshot = adb("exec-out", "screencap", "-p")
    if not screenshot.startswith(b"\x89PNG\r\n\x1a\n"):
        raise SystemExit("ADB did not return a PNG")
    (destination / f"space-force-gameplay-{index}.png").write_bytes(screenshot)

sleep(2.3)
capture(1)
adb("shell", "input", "swipe", "245", "800", "160", "720", "480")
sleep(1.6)
tap(69, 927)
capture(2)
sleep(2)
tap(417, 927)
capture(3)
adb("shell", "input", "swipe", "192", "749", "331", "808", "470")
sleep(1.4)
capture(4)
