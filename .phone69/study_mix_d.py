"""MiXplorer study D: every action menu, select menu, windows behind the actions, bookmarks panel."""
from mixc import *
W, H = P.W, P.H
CASES = ((("Pictures",), "landscape_01.jpg", "image"), (("Videos",), "clip_landscape.mp4", "video"), (("Music",), "01 - Song 1.mp3", "audio"), (("Docs",), "note.txt", "text"), (("Archives",), "files.zip", "zip"), ((), "sample_app.apk", "apk"), (("Docs",), "font.ttf", "font"), (("Docs",), "sample.db", "db"), (("Docs",), "document.pdf", "pdf"), (("Docs",), "script.sh", "script"))
def s_menus():
    for path, name, tag in CASES:
        go(*path); view("Detailed"); select(name); menu(); time.sleep(.5); pages("menu_" + tag, 4); back(2)
    go("Pictures"); tap("Select all", last=True); menu(); pages("menu_many", 4); back(2)
def s_select():
    go("Pictures"); select("bars_07.jpg"); shot("one_marked"); list_clickables("marked")
    n = P.find("1"); P.tap(*P.center(n)) if n is not None else P.tap(W * .2, H * .08); time.sleep(.6); pages("select_menu", 2); back(2)
    go("Pictures"); select("bars_07.jpg"); n = P.find("OK", ymax=H * .14); n is not None and (P.hold(*P.center(n)), shot("hold_ok")); back(2)
def act(path, name, item, tag=None, n=3):
    go(*path); select(name); menu(); time.sleep(.4)
    m = P.scroll_to(item, 5, ymin=0, ymax=H * .97)
    if m is None: L("   no", item, "for", name); back(2); return False
    P.tap(*P.center(m), wait=1.8); pages("do_" + (tag or re.sub(r"\W+", "", item)), n); list_clickables(item)
    if P.focus() != P.pkg: L("   other app:", P.focus()); back()
    return True
def s_actions():
    t = ("Docs",), "note.txt"
    for it in ("Send to.*", "Open with.*", "Encrypt.*", "Add to.*", "Archive.*", "Share local link.*", "Copy to.*", "Edit.*", "Mail to.*", "Set app icon.*", "Checksum.*|Hash.*", "Execute.*", "Convert.*", "Print.*"): act(*t, it, "text_" + re.sub(r"\W+", "", it)[:14])
    act(("Archives",), "files.zip", "Extract.*", "zip_extract"); act(("Archives",), "files.zip", "Convert.*", "zip_convert"); act(("Pictures",), "landscape_01.jpg", "Set as.*", "image_setas"); act(("Pictures",), "landscape_01.jpg", "Convert.*", "image_convert"); act(("Pictures",), "landscape_01.jpg", "Metadata.*", "image_meta", 4)
    act(("Music",), "01 - Song 1.mp3", "Metadata.*", "audio_meta", 4); act(("Videos",), "clip_landscape.mp4", "Metadata.*", "video_meta", 4); act((), "sample_app.apk", "Sign.*", "apk_sign"); act((), "sample_app.apk", "Metadata.*", "apk_meta", 4); act((), "Docs", "Set app icon.*", "folder_appicon"); act(("Docs",), "document.pdf", "Convert.*", "pdf_convert"); act(("Music",), "01 - Song 1.mp3", "Cast.*", "cast")
def s_props():
    for path, name, tag in CASES[:7]:
        go(*path); select(name); tap("Properties"); time.sleep(1.8); pages("props_" + tag, 4)
        for x in ("Permissions.*", "Checksum.*"):
            n = P.find(x)
            if n is not None and tag == "text": P.tap(*P.center(n), wait=1.5); shot("props_text_" + x[:5]); back()
        back(2)
def s_rename():
    go("Pictures"); select("bars_07.jpg"); tap("Rename"); time.sleep(.8); shot("rename_one"); list_clickables("rename one"); back(3)
    go("Pictures"); tap("Select all", last=True); tap("Rename"); time.sleep(1.2); back(); pages("rename_many", 4); list_clickables("rename many")
    n = P.find("%.*|Options.*|\\?|Help"); n is not None and (P.tap(*P.center(n)), shot("rename_many_more"))
def s_bookmarks():
    go(); tap("Bookmarks", ymax=H * .14); time.sleep(.8); shot("marks"); list_clickables("bookmarks panel")
    m = P.find("Menu", ymax=H * .14, last=True)
    n = [d for d in desc() if d[0][0] > W * .4 and d[0][1] < H * .14]; L("header buttons", n)
    P.tap(W * .505, H * .082); time.sleep(.6); pages("marks_menu", 2); 
    if tap("Options.*"): time.sleep(.6); pages("marks_options", 3); back()
    back(); tap("Bookmarks", ymax=H * .14); P.tap(W * .505, H * .082); tap("Create section.*|Add section.*|.*section.*"); time.sleep(.8); shot("marks_section"); back(3)
    go(); tap("Bookmarks", ymax=H * .14); n = P.find("Download.*", ymin=H * .14); P.hold(*P.center(n)); time.sleep(1); shot("marks_hold"); list_clickables("after hold"); back(2)
    go(); tap("Bookmarks", ymax=H * .14); n = P.find("Bookmarks", ymax=H * .14, last=True); P.tap(W * .2, H * .082); time.sleep(.8); shot("marks_history"); back(2)
    go(); tap("Bookmarks", ymax=H * .14); n = P.find("Download.*", ymin=H * .14)
    if n is not None:   # the icon: tap, then hold
        y = P.center(n)[1]; P.hold(70, y); time.sleep(.8); shot("marks_hold_icon"); back(1)
        go(); tap("Bookmarks", ymax=H * .14); t = drag(line((70, y), (90, y + 380)), first=.6); shot("marks_dragging"); t.up(90, y + 380); time.sleep(.8); shot("marks_dragged"); back(2)
def s_path_and_title():
    go("Nested", "one", "two"); shot("deep"); list_clickables("deep")
    n = P.find(".*NESTED.*", ymax=H * .2); n is not None and (P.hold(*P.center(n)), pages("crumb_hold", 2), back())
    P.tap(W * .95, H * .166); time.sleep(.6); shot("path_dots"); back()
    P.tap(W * .3, H * .08); time.sleep(.6); shot("title_menu"); back(); P.hold(W * .3, H * .08); time.sleep(.6); shot("title_hold"); back()
    go("Pictures")
    for t in ("Search", "View", "Add", "Refresh", "Sort", "Select all"):
        n = P.find(t, last=True); P.hold(*P.center(n)); time.sleep(.8); shot("hold_tool_" + t); close_popups()
    tap("Tab menu"); time.sleep(.3); back(); n = P.find("Tab menu"); P.hold(*P.center(n)); shot("hold_tab_menu"); close_popups()
    n = P.find("Pictures", ymax=H * .15); P.hold(*P.center(n)); pages("hold_tab", 2); back()
    P.tap(33, H * .166, .8); shot("path_back"); n = P.find("⌂|Breadcrumb"); n is not None and (P.hold(*P.center(n)), shot("hold_house"))
def s_delete():
    go("Dup1"); select("copy_a.jpg"); n = P.find("Delete"); P.hold(*P.center(n)); time.sleep(1.5); shot("hold_delete"); menu(); tap("Undo.*"); time.sleep(1.5); shot("undo_window"); list_clickables("undo")
s = P.step
for n, f in (("select", s_select), ("menus", s_menus), ("rename", s_rename), ("props", s_props), ("bookmarks", s_bookmarks), ("path and title", s_path_and_title), ("actions", s_actions), ("delete", s_delete)): s(n, f)
L("done", P.n, "screenshots")
