"""Uses MiXplorer like a person and photographs how things look and behave (part A: list, views, menus, dialogs)."""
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

def view(v): tap("View", last=True); time.sleep(.6); tap(v); time.sleep(1.5)

def s_views():
    test_folder(); shot("test_detailed_default")
    for v in ("Compact", "Columned", "Detailed", "Wrapped", "Minimal", "Grid", "Gallery"):
        view(v); shot("view_root_" + v)
    view("Detailed")
def s_views_pics():
    test_folder("Pictures"); shot("pics_default")
    for v in ("Compact", "Columned", "Detailed", "Wrapped", "Minimal", "Grid", "Gallery"):
        view(v); shot("view_pics_" + v)
def s_views_other():
    for f in ("Videos", "Music", "Docs", "Empty"):
        test_folder(f); shot("folder_" + f)
def s_view_options():
    test_folder(); tap("View", last=True); shot("view_popup"); tap("Options.*"); pages("view_options", 4)
    n = P.scroll_to("Thumbnail quality.*", 1)
    P.down(); P.down()
    if tap("Thumbnail quality.*"): shot("thumbnail_quality")
def s_sort():
    test_folder("Docs"); tap("Sort", last=True); shot("sort_popup"); tap("Options.*"); shot("sort_options")
    tap("Sections"); shot("sort_sections_ticked"); back(); shot("docs_sections")
    tap("Sort", last=True); tap("Date .newer."); shot("docs_sections_date")
    tap("Sort", last=True); tap("Type .ascending."); shot("docs_sections_type")
    tap("Sort", last=True); tap("Size .larger."); shot("docs_sections_size")
    tap("Sort", last=True); tap("Options.*"); tap("Sections"); back()
def menu_for(sub, name, tag):
    test_folder(sub); n = P.scroll_to(name); P.hold(*P.center(n)); shot(f"sel_{tag}")
    tap("Menu", last=False); pages(f"actionmenu_{tag}", 3); back()
def s_menus():
    menu_for(None, "Docs", "folder"); menu_for("Pictures", "landscape_01.jpg", "image"); menu_for("Videos", "clip_landscape.mp4", "video")
    menu_for("Music", "01 - Song 1.mp3", "audio"); menu_for("Docs", "note.txt", "text"); menu_for("Archives", "files.zip", "zip")
    menu_for(None, "sample_app.apk", "apk"); menu_for("Docs", "font.ttf", "font"); menu_for("Docs", "sample.db", "db"); menu_for("Docs", "document.pdf", "pdf")
def s_select_menu():
    test_folder("Pictures"); n = P.scroll_to("bars_07.jpg"); P.hold(*P.center(n))
    n = P.find("1 .*|1") ; shot("select_one")
    # the little arrow next to the counter opens the select menu
    r = P.tree(); c = [x for x in r.iter("node") if x.get("clickable") == "true" and P.center(x)[1] < P.H * .13]
    L("top clickable:", [(P.center(x), (x.get("content-desc") or x.get("text") or "")) for x in c])
    P.tap(P.W * .28, P.H * .055 if not c else P.center(c[0])[1]); shot("select_menu")
    if P.has("Same extension"): tap("Same extension"); shot("select_same_extension")
    elif P.has("Inverse"): tap("Inverse"); shot("select_inverse")
def s_action_submenus():
    test_folder("Docs"); n = P.scroll_to("note.txt"); P.hold(*P.center(n))
    for it in ("Send to.*", "Open with.*", "Add to.*", "Archive.*", "Encrypt.*", "Convert.*", "Edit.*", "Copy path.*", "Set as.*", "Copy to.*", "Share local link.*", "Pin.*", "Metadata.*"):
        if not P.has("Menu"): break
        tap("Menu"); time.sleep(.5)
        n = P.scroll_to(it, 3)
        if n is None: back(); continue
        P.tap(*P.center(n), wait=1.6); shot("action_text_" + it.replace(".*", ""))
        if P.focus() != P.pkg: back()
        for _ in range(3):
            if P.has("Copy") and P.has("Move") and P.has("Rename"): break
            back()
        if not (P.has("Move") and P.has("Rename")):
            test_folder("Docs"); n = P.scroll_to("note.txt"); P.hold(*P.center(n))
def props(sub, name, tag, n=4):
    test_folder(sub); e = P.scroll_to(name); P.hold(*P.center(e)); tap("Properties"); time.sleep(1.5); pages("props_" + tag, n); back(2)
def s_props():
    props(None, "Pictures", "folder"); props("Pictures", "landscape_01.jpg", "image"); props("Videos", "clip_landscape.mp4", "video", 5); props("Music", "01 - Song 1.mp3", "audio", 5)
    props("Archives", "files.zip", "zip"); props(None, "sample_app.apk", "apk", 6); props("Docs", "note.txt", "text", 5)
def s_rename():
    test_folder("Pictures"); e = P.scroll_to("bars_07.jpg"); P.hold(*P.center(e)); tap("Rename"); shot("rename_one"); back(3)
    test_folder("Pictures"); tap("Select all", last=True); shot("all_selected"); tap("Rename"); time.sleep(1); pages("rename_many", 3)
    for t in ("Options.*", "Pattern.*", "Preview.*"): 
        if tap(t): shot("rename_many_" + t[:6])
def s_delete():
    test_folder("Dup1"); e = P.scroll_to("copy_a.jpg"); P.hold(*P.center(e)); tap("Delete"); shot("delete_one"); back()
    test_folder("Dup1"); tap("Select all", last=True); tap("Delete"); shot("delete_many"); back()
def s_copy():
    test_folder("Pictures"); tap("Select all", last=True); tap("Copy"); time.sleep(1); shot("copy_added")
    r = P.tree(); L("after copy texts:", P.texts(r)[:40])
    tap("Internal storage.*Test69.*|Test69") ; shot("copy_go_up")
    test = P.find("Task.*|Paste.*|Clipboard.*")
    L("task button:", None if test is None else test.attrib.get("content-desc"))
    if test is not None: P.hold(*P.center(test)); shot("tasks_long_press"); back()
P.first_run()
s = P.step
s("views", s_views); s("views pictures", s_views_pics); s("other folders", s_views_other); s("view options", s_view_options); s("sort", s_sort)
s("action menus", s_menus); s("select menu", s_select_menu); s("action sub menus", s_action_submenus); s("properties", s_props); s("rename", s_rename); s("delete", s_delete); s("copy", s_copy)
L("done", P.n, "screenshots")
