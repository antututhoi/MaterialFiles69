"""MiXplorer study F: windows that open from the task list, mass rename, new auto task, viewer menus (Buttons pages)."""
from mixc import *
W, H = P.W, P.H
def settings(*path):
    P.restart(4); menu(); tap("Settings"); time.sleep(1)
    for p in path: n = P.scroll_to(p, 6, ymin=0, ymax=H); n is not None and P.tap(*P.center(n), wait=1.2)
def s_viewer_buttons():
    for b in ("Text Editor", "Image Viewer", "Player", "eBook Reader", "HTML Viewer", "Cloud storage", "Checksum", "Key bar", "Settings"):
        settings("BUTTONS.*"); [P.up() for _ in range(3)] if b in ("Player", "eBook Reader", "HTML Viewer", "Cloud storage", "Checksum", "Key bar") else None
        n = P.scroll_to(b, 5, ymin=H * .12, ymax=H)
        if n is None: L("   no page", b); continue
        P.tap(*P.center(n), wait=1.2); pages("buttons_" + b.replace(" ", ""), 8)
def s_auto_task():
    settings("AUTO TASKS.*"); tap("NEW TASK"); time.sleep(1); pages("autotask", 5); list_clickables("auto task")
    c = [d for d in desc() if d[1] in ("Copy", "COPY", "Type", "Action", "Task")]
    for i, d in enumerate(c[:3]): P.tap(*d[0]); time.sleep(.7); shot(f"autotask_choice_{i}"); back()
def clear_tasks():
    b = P.find("Task list")
    if b is not None: P.hold(*P.center(b)); time.sleep(.6); tap("CLEAR"); time.sleep(.5); close_popups()
def task(path, name, item, tag, many=False):
    go(*path); clear_tasks()
    if many: tap("Select all", last=True)
    else: select(name)
    menu(); time.sleep(.4); m = P.scroll_to(item, 5, ymin=0, ymax=H * .97)
    if m is None: L("   no", item); back(2); return
    P.tap(*P.center(m), wait=1.5); b = P.find("Task list")
    if b is None: shot("task_" + tag + "_direct"); return
    P.tap(*P.center(b), wait=1.5); shot("task_" + tag + "_1"); 
    n = P.find("#\\d.*|.*NOT STARTED.*")
    if n is not None: P.tap(*P.center(n), wait=1.8)
    if P.has("CANCEL") or P.has("OK") or P.has("Cancel"): back() if P.sh("dumpsys input_method | grep mInputShown=true") else None
    pages("task_" + tag, 6); list_clickables("window " + tag)
    # every drop-down in the window
    for i, d in enumerate([d for d in desc() if d[0][0] < W * .9 and d[1] not in ("Cancel", "CANCEL", "OK", "SAVE", "?")][:6]):
        P.tap(*d[0]); time.sleep(.8); shot(f"task_{tag}_tap{i}_{re.sub(chr(92) + 'W+', '', d[1])[:12]}"); back(); 
        if not (P.has("CANCEL") or P.has("OK")): break
    close_popups()
def s_tasks():
    task(("Docs",), "note.txt", "Archive.*", "archive"); task(("Docs",), "note.txt", "Encrypt.*", "encrypt"); task(("Archives",), "files.zip", "Extract.*", "extract"); task(("Archives",), "files.zip", "Convert.*", "convert_zip")
    task(("Pictures",), "landscape_01.jpg", "Convert.*", "convert_image"); task(("Docs",), "note.txt", "Convert.*", "convert_text"); task((), "sample_app.apk", "Sign.*", "sign")
def s_rename_many():
    go("Pictures"); tap("Select all", last=True); time.sleep(.5); tap("Rename"); time.sleep(2); shot("rename_many_keyboard"); list_clickables("rename many")
    if P.sh("dumpsys input_method | grep mInputShown=true"): back()
    time.sleep(.8); pages("rename_many", 5)
    go("Pictures"); select("bars_07.jpg"); tap("Rename"); time.sleep(1); n = P.find("Advanced settings"); P.tap(*P.center(n)); time.sleep(.6); back(); pages("rename_advanced", 4)
    go("Pictures"); select("bars_07.jpg"); tap("Rename"); time.sleep(1); P.tap(W * .81, H * .43, 1); shot("rename_arrow"); back(3)
def s_paste():
    go("Pictures"); clear_tasks(); go("Pictures"); select("bars_07.jpg"); tap("Copy"); time.sleep(1); P.sh("cp /sdcard/Test69/Docs/note.txt /sdcard/Test69/Dup2/bars_07.jpg"); go("Dup2"); b = P.find("Task list"); P.tap(*P.center(b), wait=1); n = P.find(".*NOT STARTED.*"); P.tap(*P.center(n), wait=2); shot("paste_1"); list_clickables("paste"); time.sleep(1); pages("paste", 3)
    n = P.find("OK|Paste.*|Copy"); n is not None and (P.tap(*P.center(n), wait=2), shot("paste_2"), list_clickables("paste 2"))
    go(); clear_tasks(); go(); select("big_40MB.bin"); tap("Copy"); time.sleep(1); go("Empty"); b = P.find("Task list"); P.hold(*P.center(b)); time.sleep(.7); n = P.find(".*NOT STARTED.*"); n is not None and (P.hold(*P.center(n)), shot("task_expanded"), list_clickables("expanded"))
def s_viewer_menus():
    for path, name, app, tag in ((("Pictures",), "landscape_01.jpg", "Image Viewer", "image"), (("Docs",), "code.kt", "Code Editor", "code"), (("Videos",), "clip_landscape.mp4", "Player", "video"), (("Docs",), "sample.db", None, "db"), (("Docs",), "document.pdf", "eBook Reader", "pdf")):
        go(*path); view("Detailed"); n = P.scroll_to(re.escape(name)); P.tap(*P.center(n), wait=2); x = P.find(app) if app else None
        if x is not None: P.tap(*P.center(x), wait=3.5)
        for k in range(3):
            tap("Got it", sec=1); P.tap(W * .94, H * .1, 1.2); t = P.texts(P.tree())
            if len([a for a in t if a in ("Settings", "Rotate", "Slideshow", "Share", "Options", "Subtitle", "Find", "Exit", "Theme", "Edit", "Delete")]) >= 1: break
            if tag in ("image", "video"): P.tap(W * .5, H * .5, .8)
        pages("menu_of_" + tag, 6); back(2); P.focus() == P.pkg or P.restart(4)
s = P.step
for n, f in (("viewer buttons", s_viewer_buttons), ("auto task", s_auto_task), ("rename many", s_rename_many), ("tasks", s_tasks), ("paste", s_paste), ("viewer menus", s_viewer_menus)): s(n, f)
L("done", P.n, "screenshots")
