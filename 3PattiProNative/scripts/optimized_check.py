#!/usr/bin/env python3
"""Exercise the shrunk release code against the local demo-three-patti emulators only.

The instrumented suites need the unshrunk sandbox build, so they cannot notice code the
optimizer removed. This drives the optimized app like a person: live sync, admin login, a
real transaction and the bundled online table.
"""
import re, subprocess, time
import xml.etree.ElementTree as ET

PKG = "com.hozefa.threepattipro.nativeapp.sandbox"
ACTIVITY = PKG + "/com.hozefa.threepattipro.nativeapp.MainActivity"

def adb(*args, check=True, timeout=60):
    return subprocess.run(("adb",) + args, text=True, capture_output=True, check=check, timeout=timeout).stdout

def nodes():
    for _ in range(6):
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/optimized.xml")
            return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/optimized.xml")).iter("node"))
        except (subprocess.SubprocessError, ET.ParseError):
            time.sleep(1)
    raise AssertionError("Cannot read the screen")

def label(node):
    return node.attrib.get("text", "").strip() or node.attrib.get("content-desc", "").strip()

def find(pattern):
    return next((n for n in nodes() if re.search(pattern, label(n)) or re.search(pattern, n.attrib.get("content-desc", ""))), None)

def wait(pattern, seconds=60):
    end = time.time() + seconds
    while time.time() < end:
        node = find(pattern)
        if node is not None:
            print("Found:", pattern, flush=True)
            return node
        time.sleep(1)
    seen = [label(n) for n in nodes() if label(n)]
    crash = adb("logcat", "-d", "-s", "AndroidRuntime:E", check=False)[-3000:]
    raise AssertionError(f"Missing {pattern!r}. Screen: {seen}\n{crash}")

def tap(node):
    left, top, right, bottom = map(int, re.findall(r"\d+", node.attrib["bounds"]))
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))
    time.sleep(1)

def scroll_to(pattern):
    for _ in range(8):
        node = find(pattern)
        if node is not None:
            return node
        width, height = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1])
        adb("shell", "input", "swipe", str(width // 2), str(height * 7 // 10), str(width // 2), str(height * 4 // 10), "500")
        time.sleep(1)
    return wait(pattern, 1)

adb("logcat", "-c", check=False)
print(adb("shell", "am", "start", "-W", "-n", ACTIVITY), flush=True)
wait(r"●\s+LIVE$", 120)
tap(wait(r"^LOGIN$"))
for hint, value in (("Admin email", "tester@example.test"), ("Password", "test-password-123")):
    tap(wait("^" + hint + "$"))
    adb("shell", "input", "text", value)
tap(wait(r"^Login$"))
wait(r"^ADMIN$", 60)
tap(scroll_to(r"Start Session$"))
tap(wait(r"^(Start|START)$"))
wait(r"SESSION ACTIVE", 60)
for tab in ("Ranks", "History", "Players", "Home"):
    tap(wait("^" + tab + "$"))
tap(wait(r"^Play Online Kali Ki Tidi$"))
wait(r"Join your table", 90)
assert adb("shell", "pidof", PKG).strip(), "Optimized app is not running"
crashes = adb("logcat", "-d", "-s", "AndroidRuntime:E", check=False)
if "FATAL EXCEPTION" in crashes:
    # Emulator system apps can crash too; name the process, and fail only for ours.
    print("CRASH LOG\n" + crashes[-6000:], flush=True)
assert not re.search(r"Process: " + re.escape(PKG) + r"\b", crashes), "The optimized app crashed"
print("PASS: optimized build syncs, signs in, saves a session and opens the online table")
