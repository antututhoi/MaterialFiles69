"""69-Material Files, batch 1: thumbnails that stay, folder covers, bookmarks, full dual panel, edge scrolling, two fingers."""
import sys, time, re
from ui69 import Phone
P = Phone(sys.argv[1], sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else 60)
tap, hold, shot, pages, back, L = P.tap_t, P.hold_t, P.shot, P.pages, P.back, P.L
W, H = P.W, P.H
def go(*names, first="Internal storage", root=("Test69",)):
    P.restart(3); tap("Tab menu"); tap("Reset tabs"); time.sleep(1); tap(first); time.sleep(1.2)
    for x in root + names:
        n = P.scroll_to(re.escape(x), 14)
        if n is None: L("   cannot find", x); return False
        P.tap(*P.center(n), wait=1.6)
    return True
def view(v): tap("View", last=True); tap(v); time.sleep(1.6)
def option(name):
    tap("View", last=True); tap("Options.*"); time.sleep(.6); n = P.scroll_to(re.escape(name) + ".*", 6, ymin=0, ymax=H)
    if n is None: L("   no option", name)
    else: P.tap(*P.center(n), wait=.6)
    back(); time.sleep(1.5)
def two(a, b, c, d, steps=45): P.d(className="android.widget.FrameLayout").gesture(a, b, c, d, steps); time.sleep(1.5)
def line(a, b, n=14): return [(a[0] + (b[0] - a[0]) * i / n, a[1] + (b[1] - a[1]) * i / n) for i in range(n + 1)]
def drag(path, first=1.1, step=.05):
    t = P.d.touch; t.down(*path[0]); time.sleep(first)
    for p in path[1:]: t.move(*p); time.sleep(step)
    return t
def record(name, sec): P.adb("shell", f"screenrecord --time-limit {sec} --size 540x1200 --bit-rate 4000000 /sdcard/{name}.mp4 >/dev/null 2>&1 &"); time.sleep(1.5); return time.time()
def pull(name, t, sec): time.sleep(max(0, t + sec + 1.5 - time.time())); P.adb("pull", f"/sdcard/{name}.mp4", P.out + f"/{name}.mp4")
P.sh("cd /sdcard/Test69 && mkdir -p Many Mixed ManyPics && for i in $(seq 10 69); do mkdir -p Many/folder_$i; done; for i in $(seq 10 39); do cp Docs/note.txt Many/zz_$i.txt; done; for i in 1 2 3; do mkdir -p Mixed/pics_$i Mixed/deep_$i/inner; cp Pictures/landscape_01.jpg Mixed/pics_$i/; done; cp Pictures/square_04.png Mixed/pics_2/a.png; rm Mixed/pics_2/landscape_01.jpg; mkdir -p Mixed/onlyvideo Mixed/onlymusic Mixed/onlydocs Mixed/onlyzip Mixed/onlyapk; cp Videos/fractal.mp4 Mixed/onlyvideo/; cp Music/tone.ogg Mixed/onlymusic/; cp Docs/document.pdf Mixed/onlydocs/; cp Archives/files.zip Mixed/onlyzip/; cp sample_app.apk Mixed/onlyapk/; for i in $(seq 10 49); do for p in landscape_01.jpg portrait_02.jpg gradient_06.jpg; do cp Pictures/$p ManyPics/${i}_$p; done; done", t=120)

def s_covers():
    go("Mixed"); time.sleep(2)
    for v in ("Detailed", "Compact", "Wrapped", "Grid", "Gallery"): view(v); time.sleep(1.5); shot("mixed_" + v)
def s_flicker():
    go("ManyPics"); view("Grid"); time.sleep(4); t = record("flicker", 40)
    tap("View", last=True, wait=.6); back(); tap("Sort", last=True, wait=.6); back(); tap("Menu", last=True, wait=.6); back()
    tap("Bookmarks", wait=.8); back()
    P.up(); P.up(); P.down(); P.down()
    tap("Up one folder|◁|Back", ymax=H * .5, wait=1.2); n = P.scroll_to("ManyPics", 6); n is not None and P.tap(*P.center(n), wait=1.5)
    P.key(3, 1.2); P.sh(f"monkey -p {P.pkg} -c android.intent.category.LAUNCHER 1"); time.sleep(2)
    pull("flicker", t, 40); shot("flicker_end")
def s_restart():
    P.sh("am force-stop " + P.pkg); time.sleep(.6); t = record("coldstart", 12); P.sh(f"monkey -p {P.pkg} -c android.intent.category.LAUNCHER 1"); pull("coldstart", t, 12); shot("after_cold_start")
    P.L("thumb files:", P.sh(f"ls -la /data/data/{P.pkg}/cache/mix_thumbs 2>&1 | tail -3"))
def pinches(tag):
    cx, cy = W * .5, H * .5; shot(f"pinch_{tag}_0")
    two((cx - 90, cy), (cx + 90, cy), (cx - 330, cy), (cx + 330, cy)); shot(f"pinch_{tag}_1_sideways_out")
    two((cx - 330, cy), (cx + 330, cy), (cx - 90, cy), (cx + 90, cy)); shot(f"pinch_{tag}_2_sideways_in")
    two((cx, cy - 90), (cx, cy + 90), (cx, cy - 330), (cx, cy + 330)); shot(f"pinch_{tag}_3_up_down_out")
    two((cx, cy - 330), (cx, cy + 330), (cx, cy - 90), (cx, cy + 90)); shot(f"pinch_{tag}_4_up_down_in")
def s_pinch():
    go("Pictures"); view("Grid"); pinches("grid"); view("Gallery"); pinches("gallery"); view("Detailed"); pinches("detailed")
    view("Grid"); cx, cy = W * .5, H * .5; two((cx - 90, cy), (cx + 90, cy), (cx - 250, cy), (cx + 250, cy)); shot("grid_before_restart"); P.restart(4); time.sleep(1.5); shot("grid_after_restart_same_size")
    two((cx - 250, cy), (cx + 250, cy), (cx - 90, cy), (cx + 90, cy)); shot("grid_back")
def s_edge():
    go("Many"); view("Detailed"); n = P.scroll_to("folder_1[2-6]"); a = P.center(n); t = drag(line(a, (W * .5, H * .5))); shot("drag_middle")
    for y in (.72, .80): 
        for k in range(16): t.move(W * .5 + k % 2 * 3, H * y); time.sleep(.09)
        shot(f"drag_bottom_{int(y * 100)}")
    time.sleep(1.5); shot("drag_bottom_finger_still")
    for y in (.25, .17):
        for k in range(16): t.move(W * .5 + k % 2 * 3, H * y); time.sleep(.09)
        shot(f"drag_top_{int(y * 100)}")
    t.move(W * .5, H * .45); time.sleep(.5); t.up(W * .5, H * .45); time.sleep(1.5); shot("drag_dropped"); back(3)
def s_dual():
    go("Pictures"); view("Detailed"); option("Full dual panel"); time.sleep(1); shot("dual_on")
    P.tap(W * .75, H * .4, 1.5); shot("dual_right_touched"); n = P.find("Pictures", ymin=H * .2, last=True)
    view("Grid"); shot("dual_grid"); view("Detailed")
    n = P.find("bars_07.jpg.*")
    if n is not None: a = P.center(n); t = drag(line(a, (W * .75, H * .55))); shot("dual_dragging"); t.up(W * .75, H * .55); time.sleep(1.2); shot("dual_dropped"); back(2)
    tap("Tab menu"); tap("Add new tab"); time.sleep(1); shot("dual_three_tabs"); P.swipe(W * .8, H * .6, W * .2, H * .6, 250); time.sleep(1); shot("dual_swiped"); P.swipe(W * .2, H * .6, W * .8, H * .6, 250); time.sleep(1); shot("dual_swiped_back")
    P.adb("shell", "settings", "put", "system", "accelerometer_rotation", "0"); P.adb("shell", "settings", "put", "system", "user_rotation", "1"); time.sleep(3); shot("dual_landscape"); P.adb("shell", "settings", "put", "system", "user_rotation", "0"); time.sleep(3)
    P.restart(4); shot("dual_after_restart"); option("Full dual panel"); shot("dual_off")
def s_side(): P.restart(4); tap("Bookmarks"); time.sleep(1.5); shot("bookmarks"); tap("Menu", last=True); shot("bookmarks_menu"); back(2)
def s_document():
    """a folder that comes from another app, the same way as rclone / RSAF"""
    P.restart(4); tap("Bookmarks"); time.sleep(1.5); n = [x for x in P.tree().iter("node") if x.get("content-desc") == "Menu"]; L("menus", [P.center(x) for x in n]); P.tap(*min((P.center(x) for x in n), key=lambda c: c[0])); tap("Add storage"); tap("Document provider.*"); time.sleep(3); shot("picker")
    n = P.scroll_to("Test69", 6, ymin=0, ymax=H)
    if n is None:
        tap("Show roots"); time.sleep(1); shot("picker_roots"); tap("sdk.*|.*phone.*", last=True); time.sleep(1.5); n = P.scroll_to("Test69", 6, ymin=0, ymax=H)
    if n is not None: P.tap(*P.center(n), wait=1.5)
    tap("USE THIS FOLDER"); time.sleep(1); tap("ALLOW"); time.sleep(2); shot("picked"); P.restart(4); tap("Bookmarks"); time.sleep(1.5); shot("bookmarks_with_document")
    n = next((x for x in P.tree().iter("node") if x.get("content-desc") == "Test69" and P.center(x)[0] < W * .4), None)
    if n is None: L("   no document storage"); return
    P.tap(*P.center(n), wait=2); shot("document_root"); n = P.scroll_to("Mixed"); P.tap(*P.center(n), wait=3); view("Gallery"); time.sleep(4); shot("document_gallery"); view("Detailed"); time.sleep(1.5); shot("document_detailed"); view("Grid"); time.sleep(1.5); shot("document_grid"); P.restart(4); time.sleep(2); shot("document_after_restart"); view("Gallery"); t = record("doc", 14); tap("Back|◁", ymax=H * .5, wait=1.5); n = P.scroll_to("Mixed", 6); P.tap(*P.center(n), wait=2); pull("doc", t, 14); go("Docs"); view("Detailed")
P.first_run()
for n, f in (("document", s_document),): P.step(n, f)
L("done", P.n, "screenshots")
