"""MiXplorer study E: viewers, tasks, servers, auto tasks, components, buttons, skin editor, search options."""
from mixc import *
W, H = P.W, P.H
def viewer(path, name, tag, wait=3.5):
    go(*path); view("Detailed"); n = P.scroll_to(re.escape(name)); P.tap(*P.center(n), wait=wait)
    if P.has("Open with.*") or P.has("Open as.*"):
        pages("openwith_" + tag, 2); x = P.find("Text editor|Code editor|Image viewer|Media player|HTML viewer.*|.*viewer.*|.*Reader.*|.*Player.*|.*Editor.*")
        if x is not None: P.tap(*P.center(x), wait=wait)
    shot("view_" + tag); L("front", P.focus()); P.tap(W * .5, H * .5, 1.2); shot("view_" + tag + "_tap"); list_clickables("viewer " + tag)
    m = P.find("Menu|More options") or P.find("⋮")
    if m is not None: P.tap(*P.center(m)); pages("view_" + tag + "_menu", 4); back()
    back(2)
    if P.focus() != P.pkg: P.restart(4)
def s_viewers():
    viewer(("Pictures",), "landscape_01.jpg", "image"); viewer(("Docs",), "note.txt", "text"); viewer(("Docs",), "code.kt", "code"); viewer(("Videos",), "clip_landscape.mp4", "video", 5); viewer(("Music",), "01 - Song 1.mp3", "audio", 5)
    viewer(("Docs",), "page.html", "html"); viewer(("Docs",), "sample.db", "db"); viewer(("Docs",), "font.ttf", "font"); viewer(("Docs",), "document.pdf", "pdf"); viewer(("Docs",), "readme.md", "md"); viewer((), "big_40MB.bin", "bin"); viewer((), "sample_app.apk", "apk"); viewer(("Archives",), "files.zip", "zip")
def s_tasks():
    go("Pictures"); select("bars_07.jpg"); tap("Copy"); time.sleep(1); go("Empty"); b = P.find("Task.*"); list_clickables("task button")
    if b is None: return
    P.hold(*P.center(b)); time.sleep(.8); shot("task_list"); list_clickables("task list"); back(); P.tap(*P.center(b), wait=1.5); shot("task_tap"); 
    for t in ("Paste.*|Copy.*here.*|OK|Start.*|Execute.*",): tap(t)
    time.sleep(2); shot("task_done")
    go("Pictures"); select("bars_07.jpg"); tap("Copy"); time.sleep(1); go("Dup1"); P.sh("cp /sdcard/Test69/Docs/note.txt /sdcard/Test69/Dup1/bars_07.jpg"); b = P.find("Task.*"); P.tap(*P.center(b), wait=1.5); tap("Paste.*|OK|Start.*|Execute.*", sec=2); time.sleep(1.5); pages("task_conflict", 3); list_clickables("conflict"); back(2)
    go(); select("big_40MB.bin"); tap("Copy"); time.sleep(1); go("Empty"); b = P.find("Task.*"); P.tap(*P.center(b), wait=.3); shot("task_running"); time.sleep(.4); shot("task_running2"); time.sleep(3)
def settings(*path):
    P.restart(4); menu(); tap("Settings"); time.sleep(1)
    for p in path: n = P.scroll_to(p, 5, ymin=0, ymax=H); n is not None and P.tap(*P.center(n), wait=1.2)
def s_settings():
    settings("COMPONENTS.*"); pages("components", 5); settings("AUTO TASKS.*"); pages("autotasks", 2); list_clickables("auto tasks"); tap("ADD|Add.*|New.*"); time.sleep(1); pages("autotask_new", 5); list_clickables("auto task new")
    settings("BUTTONS.*"); pages("buttons", 3); names = [t for t in P.texts(P.tree())]; L("buttons entries", names)
    for b in ("Main menu", "Navbar.*", "Tab.*", "Tool.*bar.*", "Action bar.*", "Action menu.*", "Add.*", "Dot.*", "Sort.*", "View.*", "Select.*", "Servers.*", "Bookmarks.*", "Breadcrumb.*", "Send.*", "Storage.*"):
        settings("BUTTONS.*"); n = P.scroll_to(b, 4, ymin=0, ymax=H)
        if n is None: L("   no buttons page", b); continue
        P.tap(*P.center(n), wait=1.2); pages("buttons_" + re.sub(r"\W+", "", b), 6)
    settings("MORE SETTINGS.*", "Reset"); pages("reset", 2); back(); settings("MORE SETTINGS.*"); [P.up() for _ in range(6)]; shot("more_end"); settings("LANGUAGES.*"); shot("languages"); settings("ADD-ONS.*", "ADD"); time.sleep(1); pages("addons_add", 2)
def s_skin():
    settings("SKINS.*"); n = P.find("Edit"); P.tap(*P.center(n), wait=1.5); tap("Edit"); time.sleep(1.5); pages("skin_editor", 14); settings("SKINS.*", "ADD"); time.sleep(1); pages("skin_add", 2)
def s_servers():
    go(); menu(); tap("Servers"); time.sleep(.6); shot("servers"); list_clickables("servers"); c = [d for d in desc() if d[0][0] > W * .7]
    for i, d in enumerate(c[:5]): P.tap(*d[0]); time.sleep(1); pages(f"server_config_{i}", 3); back(); P.has("Start FTP.*") or (close_popups(), menu(), tap("Servers"))
def s_search():
    go(); tap("Search", last=True); time.sleep(.6); n = P.find("Options"); P.tap(*P.center(n)); time.sleep(.5); shot("search_modes"); back()
    n = P.find("Search recursively"); P.tap(*P.center(n), wait=1.2); back(); tap("Options", exact=True); time.sleep(.8); pages("search_options", 4); list_clickables("search options"); n = P.find("All.*|Type.*"); n is not None and (P.tap(*P.center(n)), shot("search_types"), back())
def s_add():
    go()
    for a in ("Folder", "File", "Encrypted", "KeyStore", "Shortcut", "Dot file", "Storage"):
        go(); n = P.find("Add", last=True); P.tap(*P.center(n)); tap(a); time.sleep(1); back() if a in ("Folder", "File", "Shortcut", "KeyStore") else None; pages("add_" + a, 2); list_clickables("add " + a)
        if a == "Encrypted": tap("GocryptFs"); time.sleep(1); pages("add_gocryptfs", 2)
def s_apps():
    go(); tap("Tab menu"); tap("Reset tabs"); tap("App.*"); time.sleep(2.5); shot("apps"); n = P.scroll_to(".*Chrome.*"); n is not None and (P.hold(*P.center(n)), shot("app_marked"), menu(), pages("app_menu", 4)); back(2)
    n = P.find("Sort", last=True); n is not None and (P.tap(*P.center(n)), shot("app_sort"), tap("Options.*"), shot("app_sort_options"))
def s_more_menu():
    go(); menu(); shot("main_menu"); tap("Filter"); shot("filter"); back(); go(); menu(); tap("Tools"); shot("tools"); tap("Duplicates"); n = P.find("All Files"); P.tap(*P.center(n)); shot("dup_types"); back(); n = P.find("SHA-1"); P.tap(*P.center(n)); shot("dup_hash"); back(); tap("GO"); time.sleep(4); pages("dup_results", 2); list_clickables("dup results"); n = P.find("1.*|.*jpg.*"); 
s = P.step
for n, f in (("viewers", s_viewers), ("tasks", s_tasks), ("search", s_search), ("settings", s_settings), ("skin", s_skin), ("servers", s_servers), ("add", s_add), ("apps", s_apps), ("more menu", s_more_menu)): s(n, f)
L("done", P.n, "screenshots")
