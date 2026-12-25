"""Helpers for the third MiXplorer study: always starts from Home, opens folders by name, two-finger and drag gestures."""
import sys, time, re
from ui69 import Phone
P = Phone(sys.argv[1], sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else 60)
tap, hold, shot, pages, back, L = P.tap_t, P.hold_t, P.shot, P.pages, P.back, P.L

def desc():
    r = P.tree(); return [(P.center(x), (x.get("content-desc") or x.get("text") or "?").replace("\n", " / ")[:60]) for x in r.iter("node") if x.get("clickable") == "true"]
def close_popups():
    for _ in range(4):
        if P.has("Tab menu") and P.has("Search", last=True): return
        back()
def go(*names):
    """Home > Internal storage > Test69 > names"""
    if P.focus() != P.pkg: P.restart(4)
    close_popups()
    if not P.has("Tab menu"): P.restart(4)
    tap("Tab menu"); tap("Reset tabs"); time.sleep(1.2)
    n = P.wait("Internal storage.*", 6, ymin=P.H * .15); P.tap(*P.center(n), wait=1.5)
    for x in ("Test69",) + names:
        n = P.scroll_to(re.escape(x), 12)
        if n is None: L("   cannot find", x); return False
        P.tap(*P.center(n), wait=1.6)
    return True
def view(v):
    n = P.find("View", last=True)
    if n is not None: P.tap(*P.center(n), wait=.8); tap(v); time.sleep(1.6)
def select(name):
    n = P.scroll_to(re.escape(name), 10); P.hold(*P.center(n)); time.sleep(.4)
def menu(): tap("Menu", ymax=P.H * .14)
def list_clickables(tag): L(tag, desc()[:40])
def two(a, b, c, d, steps=45):
    P.d(className="android.widget.FrameLayout").gesture(a, b, c, d, steps); time.sleep(1.5)
def drag(path, first=1.1, step=.05, hold_end=0.0):
    t = P.d.touch; t.down(*path[0]); time.sleep(first)
    for p in path[1:]: t.move(*p); time.sleep(step)
    if hold_end: 
        end = time.time() + hold_end; k = 0
        while time.time() < end:
            k ^= 1; t.move(path[-1][0] + k * 2, path[-1][1]); time.sleep(.08)
    return t
def line(a, b, n=14): return [(a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n) for i in range(n + 1)]
def landscape(on):
    P.adb("shell", "settings", "put", "system", "accelerometer_rotation", "0"); P.adb("shell", "settings", "put", "system", "user_rotation", "1" if on else "0"); time.sleep(3); P.size()
def options(): 
    n = P.find("View", last=True); P.tap(*P.center(n), wait=.8); tap("Options.*"); time.sleep(.8)
def option(name):
    options(); n = P.scroll_to(re.escape(name), 5, ymin=0, ymax=P.H)
    if n is None: L("   no option", name); back(); return
    P.tap(*P.center(n), wait=.6); back(); time.sleep(1.5)
P.sh("cd /sdcard/Test69 && mkdir -p Many Mixed && for i in $(seq 10 69); do mkdir -p Many/folder_$i; done; for i in $(seq 10 39); do cp Docs/note.txt Many/zz_$i.txt; done; for i in 1 2 3; do mkdir -p Mixed/pics_$i Mixed/deep_$i/inner; cp Pictures/landscape_01.jpg Mixed/pics_$i/; cp Pictures/square_04.png Mixed/deep_$i/inner/; done; mkdir -p Mixed/onlyvideo Mixed/onlymusic Mixed/onlydocs Mixed/onlyzip Mixed/onlyapk Mixed/custom; cp Videos/fractal.mp4 Mixed/onlyvideo/; cp Music/tone.ogg Mixed/onlymusic/; cp Docs/document.pdf Mixed/onlydocs/; cp Archives/files.zip Mixed/onlyzip/; cp sample_app.apk Mixed/onlyapk/; cp Pictures/gradient_06.jpg Mixed/custom/.foldericon; cp Docs/note.txt Mixed/custom/")
P.first_run()
