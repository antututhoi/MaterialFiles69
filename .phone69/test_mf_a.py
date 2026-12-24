"""Opens every part of the MiXplorer-style screen of 69-Material Files and photographs it."""
import sys, time
from ui69 import Phone
P = Phone(sys.argv[1], sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else 50)
tap, hold, shot, pages, back, L = P.tap_t, P.hold_t, P.shot, P.pages, P.back, P.L
PKG = sys.argv[2]

def go(path="/sdcard/Test69"):
    """opens the app directly in a folder"""
    P.restart(3); tap("Tab menu"); tap("Reset tabs"); time.sleep(1)
    tap("Internal storage"); time.sleep(1.2)
    for part in path.replace("/sdcard/", "").split("/"):
        if not part: continue
        n = P.scroll_to(part)
        if n is None: L("   folder not found:", part); return
        P.tap(*P.center(n), wait=1.6)
def view(v): tap("View"); time.sleep(.5); tap(v); time.sleep(1.5)

def s_home():
    P.restart(4); time.sleep(3); shot("home")
    for v in ("Detailed", "Grid", "Compact"): view(v); shot("home_" + v)
    hold("Download"); shot("home_hold"); back()
def s_views():
    go(); shot("test69")
    for v in ("Compact", "Columned", "Detailed", "Wrapped", "Minimal", "Grid", "Gallery"): view(v); shot("view_" + v)
    view("Detailed")
def s_folders():
    for f in ("Pictures", "Videos", "Music", "Docs", "Archives", "Empty"): go("/sdcard/Test69/" + f); time.sleep(1.5); shot("folder_" + f)
def s_menus():
    go(); tap("Menu"); shot("menu_main"); back()
    for b in ("View", "Sort", "Add", "Servers"): tap(b); shot("menu_" + b); back()
    tap("Path menu"); shot("menu_title"); back()
    tap("View"); tap("Options.*"); pages("view_options", 3); back()
    tap("Sort"); tap("Options.*"); shot("sort_options"); back()
    tap("Menu"); tap("Tools"); shot("tools"); back()
    tap("Menu"); tap("Filter"); shot("filter"); tap("Image"); shot("filter_image")
    tap("Tab menu"); shot("tab_menu"); back()
def s_marks():
    go("/sdcard/Test69/Docs"); P.hold(P.W * .6, P.H * .22); shot("marked"); tap("Menu"); shot("menu_action"); back()
    tap("Path menu"); shot("menu_select"); tap("All"); shot("marked_all"); tap("Menu"); shot("menu_action_all"); back()
    tap("Rename"); shot("rename_many"); back(); tap("Properties"); shot("props_many"); back(); tap("Delete"); shot("delete_many"); back()
def s_one():
    go("/sdcard/Test69/Pictures"); P.hold(P.W * .6, P.H * .22); tap("Properties"); time.sleep(1.5); pages("props_one", 2); back()
    tap("Rename"); shot("rename_one"); back(2); go("/sdcard/Test69/Pictures"); P.hold(P.W * .6, P.H * .22)
    tap("Menu"); tap("Archive.*"); shot("archive_window"); back(2)
def s_tasks():
    go(); hold("Pictures"); tap("Copy"); shot("copied"); hold("Tasks"); shot("task_list"); hold("COPY"); shot("task_open"); back()
    tap("Empty"); time.sleep(1); tap("Tasks"); time.sleep(.6); shot("task_running"); time.sleep(4); shot("task_done")
    P.adb("shell", "cmd", "statusbar", "expand-notifications"); time.sleep(1.5); shot("task_notification"); P.adb("shell", "cmd", "statusbar", "collapse")
def s_side():
    P.restart(4); tap("Bookmarks"); time.sleep(1.2); shot("side"); tap("Menu", last=True); shot("side_menu"); tap("Options.*"); shot("side_options"); back()
    tap("Bookmarks / History"); shot("history")
def s_cats():
    for f in ("Image", "Video", "Audio", "Document", "App", "Recent"): P.restart(4); tap("Tab menu"); tap("Reset tabs"); time.sleep(1); tap(f); time.sleep(3); shot("cat_" + f)
def s_search():
    go(); tap("Search"); time.sleep(1); shot("search_bar"); P.adb("shell", "input", "text", "pic"); time.sleep(1); shot("search_typed")
    tap("Search recursively"); time.sleep(1); shot("search_window"); tap("Options"); time.sleep(.6); shot("search_options"); tap("Go"); time.sleep(3); shot("search_results")
def s_settings():
    P.restart(4); tap("Menu"); tap("Settings"); time.sleep(1.5); shot("settings")
    for n, w in (("SKINS", 1), ("BUTTONS", 1), ("MORE SETTINGS", 3), ("AUTO TASKS", 1), ("COMPONENTS", 1)):
        tap(n); time.sleep(.8); pages("set_" + n, w); back()
def s_skin():
    P.restart(4); tap("Menu"); tap("Settings"); time.sleep(1.5); tap("SKINS"); time.sleep(.6); r = P.tree(); L("skins:", P.texts(r))
def s_archive():
    go("/sdcard/Test69/Archives"); P.tap(P.W * .6, P.H * .165, wait=2.5); shot("inside_archive")
def s_add():
    go("/sdcard/Test69/Empty")
    for n in ("Folder", "File", "Shortcut", "Dot file", "Storage"): tap("Add"); tap(n); time.sleep(.8); shot("add_" + n); back(2 if n in ("Folder", "File", "Shortcut") else 1); time.sleep(.5)
def s_tabs():
    P.restart(4); tap("Tab menu"); tap("Add new tab"); time.sleep(1); tap("Internal storage"); time.sleep(1.5); shot("two_tabs")
    P.swipe(P.W * .3, P.H * .5, P.W * .9, P.H * .5, 200); time.sleep(1); shot("after_swipe"); hold("Home"); shot("tab_hold"); back()
    P.adb("shell", "settings", "put", "system", "accelerometer_rotation", "0"); P.adb("shell", "settings", "put", "system", "user_rotation", "1"); time.sleep(3); shot("landscape")
    P.adb("shell", "settings", "put", "system", "user_rotation", "0"); time.sleep(2); shot("portrait_again")

P.first_run()
for n, f in (("home", s_home), ("views", s_views), ("folders", s_folders), ("menus", s_menus), ("marks", s_marks), ("one", s_one), ("tasks", s_tasks), ("side", s_side),
             ("cats", s_cats), ("search", s_search), ("settings", s_settings), ("archive", s_archive), ("add", s_add), ("tabs", s_tabs)): P.step(n, f)
L("done", P.n, "screenshots")
