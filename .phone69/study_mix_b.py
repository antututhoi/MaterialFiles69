"""Uses MiXplorer like a person (part B: copy tasks, archives, viewers, tabs, breadcrumb, search, drawer, settings, landscape)."""
import sys, time
from ui69 import Phone
P = Phone(sys.argv[1], sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else 50)
tap, hold, shot, pages, back, L = P.tap_t, P.hold_t, P.shot, P.pages, P.back, P.L

def test_folder(sub=None):
    P.restart(5)
    if P.has("allow|ok|got it|grant"): tap("allow|ok|got it|grant")
    tap("Internal storage"); time.sleep(1)
    n = P.scroll_to("Test69"); P.tap(*P.center(n), wait=1.5)
    if sub:
        n = P.scroll_to(sub); P.tap(*P.center(n), wait=1.8)
def desc():
    r = P.tree(); return [(P.center(x), x.get("content-desc") or x.get("text")) for x in r.iter("node") if x.get("clickable") == "true" and (x.get("content-desc") or x.get("text"))]

def s_tasks():
    test_folder("Pictures"); n = P.scroll_to("bars_07.jpg"); P.hold(*P.center(n)); tap("Copy"); time.sleep(1); shot("task_added"); L(desc())
    P.back(); time.sleep(1); n = P.scroll_to("Dup1"); P.tap(*P.center(n), wait=1.5); shot("task_in_target"); L(desc())
    b = P.find("Tasks?.*|Paste.*|Clipboard.*")
    if b is not None:
        P.hold(*P.center(b)); shot("task_list"); back()
        P.tap(*P.center(b), wait=2); shot("task_run"); time.sleep(2); shot("task_run_after")
    # the same file again: shows the "already exists" question
    test_folder("Pictures"); n = P.scroll_to("bars_07.jpg"); P.hold(*P.center(n)); tap("Copy"); time.sleep(.8); P.back(); n = P.scroll_to("Dup1"); P.tap(*P.center(n), wait=1.5)
    b = P.find("Tasks?.*|Paste.*|Clipboard.*")
    if b is not None: P.tap(*P.center(b), wait=2); shot("task_conflict"); L(P.texts(P.tree())[:60])
def s_archive():
    test_folder("Docs"); n = P.scroll_to("note.txt"); P.hold(*P.center(n)); tap("Menu"); n = P.scroll_to("Archive.*", 3); P.tap(*P.center(n)); time.sleep(1); pages("archive_dialog", 3); back(3)
    test_folder("Archives"); n = P.scroll_to("files.zip"); P.tap(*P.center(n), wait=2); shot("archive_open"); 
    test_folder("Archives"); n = P.scroll_to("files.zip"); P.hold(*P.center(n)); tap("Menu"); n = P.scroll_to("Extract.*", 3)
    if n is not None: P.tap(*P.center(n)); time.sleep(1); shot("extract_dialog"); back(2)
def viewer(sub, name, tag, wait=3, menu=True):
    test_folder(sub); n = P.scroll_to(name); P.tap(*P.center(n), wait=wait); shot("open_" + tag); L("front:", P.focus())
    if menu:
        P.tap(P.W * .5, P.H * .5); m = P.find("Menu|More options")
        if m is not None: P.tap(*P.center(m)); pages("viewer_menu_" + tag, 3); back()
    back(2)
def s_viewers():
    viewer("Docs", "note.txt", "text"); viewer("Pictures", "landscape_01.jpg", "image"); viewer("Videos", "clip_landscape.mp4", "video", 4); viewer("Music", "01 - Song 1.mp3", "audio", 4)
    viewer("Docs", "page.html", "html"); viewer("Docs", "data.json", "json"); viewer("Docs", "code.kt", "code"); viewer("Docs", "sample.db", "db"); viewer("Docs", "font.ttf", "font"); viewer("Docs", "document.pdf", "pdf")
    viewer(None, "sample_app.apk", "apk", menu=False); viewer(None, "big_40MB.bin", "bin", menu=False)
def s_openwith():
    test_folder("Docs"); n = P.scroll_to("note.txt"); P.hold(*P.center(n)); tap("Menu"); n = P.scroll_to("Open with.*", 3); P.tap(*P.center(n), wait=2); pages("open_with_text", 4)
    if tap("Hex viewer"): time.sleep(2); shot("hex_viewer"); m = P.find("Menu|More options"); m is not None and (P.tap(*P.center(m)), shot("hex_menu"))
    test_folder("Docs"); n = P.scroll_to("note.txt"); P.hold(*P.center(n)); tap("Menu"); n = P.scroll_to("Open with.*", 3); P.tap(*P.center(n), wait=2)
    if tap("Open as.*"): shot("open_as")
def s_breadcrumb():
    test_folder("Nested"); P.tap_t("one"); P.tap_t("two"); shot("deep"); L(desc())
    n = P.find("NESTED|Nested"); n is not None and (P.hold(*P.center(n)), shot("crumb_long_press"), back())
    n = P.find("NESTED|Nested"); n is not None and (P.tap(*P.center(n)), shot("crumb_tap"))
    # the three dots at the end of the path line, and the title drop-down
    r = P.tree()
    for x in r.iter("node"):
        t = (x.get("content-desc") or x.get("text") or "")
        if x.get("clickable") == "true" and P.center(x)[0] > P.W * .85 and P.H * .14 < P.center(x)[1] < P.H * .24: P.tap(*P.center(x)); shot("path_dots_menu"); back(); break
    P.tap(P.W * .2, P.H * .05); shot("title_dropdown"); back()
def s_tabs():
    test_folder("Pictures"); tap("Tab menu"); shot("tab_menu"); tap("Add new tab"); time.sleep(1); shot("tab_new"); 
    n = P.find("Pictures", ymax=P.H * .2); n is not None and (P.hold(*P.center(n)), shot("tab_long_press"), back())
    P.swipe(P.W * .2, P.H * .6, P.W * .9, P.H * .6, 250); shot("tab_swipe")
def s_search():
    test_folder(); tap("Search", last=True); shot("search_bar"); P.type("note"); time.sleep(1.2); shot("search_filter_typed"); L(desc())
    P.key(66, 2); shot("search_enter"); 
    test_folder(); tap("Search", last=True); time.sleep(.5)
    c = [x for x in desc() if x[0][0] > P.W * .85 and x[0][1] > P.H * .3]; L("right buttons", c)
    if c: P.tap(*c[-1][0]); time.sleep(1); pages("search_recursive_dialog", 2); P.type("note"); tap("Go"); time.sleep(3); shot("search_results"); L(P.texts(P.tree())[:60])
def s_drawer():
    P.restart(5); tap("Bookmarks"); shot("drawer"); hold("Download"); shot("drawer_item_long_press"); back()
    tap("Bookmarks"); hold("Internal storage", last=False); shot("drawer_storage_long_press"); back()
    P.restart(4); tap("Bookmarks"); n = P.find("Menu", ymax=P.H * .1); L(desc()[:12]); n is not None and (P.tap(*P.center(n)), shot("drawer_menu"))
def s_home():
    P.restart(5); shot("home"); hold("Image"); shot("home_item_long_press"); tap("Menu"); shot("home_item_menu"); back(2)
    for c in ("Image", "Video", "Audio", "Document", "Recent"):
        P.restart(4); tap(c); time.sleep(1.5); shot("cat_" + c)
def s_skins():
    P.restart(5); tap("Menu"); tap("Settings"); time.sleep(1); tap("SKINS|Skins"); time.sleep(1); pages("skins", 3); L(desc()[:30])
    n = P.find("Default"); n is not None and (P.hold(*P.center(n)), shot("skin_long_press"))
    for t in ("Edit", "Clone.*", "New.*"):
        if tap(t): time.sleep(1.2); pages("skin_editor", 6); break
def s_more_settings():
    P.restart(5); tap("Menu"); tap("Settings"); time.sleep(1); tap("MORE SETTINGS|More settings"); time.sleep(1); pages("more_settings", 6)
    P.restart(4); tap("Menu"); tap("Settings"); time.sleep(1); tap("ADD-ONS|Add-ons"); time.sleep(1); shot("add_ons")
def s_tools():
    test_folder(); tap("Menu"); tap("Tools"); shot("tools"); tap("Duplicates"); time.sleep(3); pages("duplicates", 2); L(P.texts(P.tree())[:60]); L(desc()[:30])
def s_dual():
    test_folder("Pictures"); P.adb("shell", "settings", "put", "system", "accelerometer_rotation", "0"); P.adb("shell", "settings", "put", "system", "user_rotation", "1"); time.sleep(3); P.size(); shot("landscape_dual")
    P.adb("shell", "settings", "put", "system", "user_rotation", "0"); time.sleep(2); P.size()
def s_bottom_bars():
    # the owner's own set-up: bars at the bottom, split action bar
    P.restart(5); tap("Menu"); tap("Settings"); time.sleep(1); tap("MORE SETTINGS|More settings"); time.sleep(1)
    for t in ("Bottom bar", "Split action bar"):
        n = P.scroll_to(t, 6); n is not None and P.tap(*P.center(n))
    shot("bars_ticked"); test_folder("Pictures"); shot("bottom_bars"); n = P.scroll_to("bars_07.jpg"); P.hold(*P.center(n)); shot("bottom_bars_selected"); tap("Menu"); shot("bottom_bars_menu"); back()
P.first_run()
s = P.step
s("tasks", s_tasks); s("archive", s_archive); s("viewers", s_viewers); s("open with", s_openwith); s("breadcrumb", s_breadcrumb); s("tabs", s_tabs); s("search", s_search); s("drawer", s_drawer); s("home", s_home)
s("tools", s_tools); s("skins", s_skins); s("more settings", s_more_settings); s("landscape", s_dual); s("bottom bars", s_bottom_bars)
L("done", P.n, "screenshots")
