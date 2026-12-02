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
adb("shell", "am", "start", "-W", "-n", "com.spaceforce.shooter/.MainActivity")

for _ in range(5):
    adb("shell", "uiautomator", "dump", "/sdcard/space-force-view.xml")
    tree = ET.fromstring(adb("shell", "cat", "/sdcard/space-force-view.xml"))
    play = next((node for node in tree.iter("node") if node.attrib.get("text") == "PLAY"), None)
    if play is not None:
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", play.attrib["bounds"]))
        tap((x1 + x2) // 2, (y1 + y2) // 2)
        break
    sleep(1)
else:
    print(adb("logcat", "-d", "-s", "AndroidRuntime:E").decode())
    raise SystemExit("PLAY control missing after launch")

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
