"""Uses the deeper parts of the MiXplorer-style screen of 69-Material Files and photographs it."""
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


def mark(name): n = P.scroll_to(name); P.hold(*P.center(n))
def open_(name): n = P.scroll_to(name); P.tap(*P.center(n), wait=2.5)
D = "/sdcard/Test69/"
def s_many():
    go(D + "Docs"); tap("Select all"); shot("many"); tap("Rename"); time.sleep(1); pages("rename_many", 2); back(2)
    go(D + "Docs"); tap("Select all"); tap("Properties"); time.sleep(1.5); shot("props_many"); back(2)
    go(D + "Dup1"); tap("Select all"); tap("Delete"); time.sleep(1); shot("delete_many"); tap("Confirm"); time.sleep(2); shot("deleted")
    tap("Menu"); tap("Undo"); time.sleep(1); shot("undo")
def s_open():
    for sub, f in (("Pictures", "landscape_01.jpg"), ("Videos", "clip_landscape.mp4"), ("Docs", "note.txt"), ("Docs", "page.html"), ("Docs", "sample.db"), ("Docs", "font.ttf"), ("Docs", "document.pdf"), ("Music", "02 - Song 2.mp3")):
        go(D + sub); open_(f); shot("open_" + f)
    go("/sdcard/Test69"); open_("sample_app.apk"); shot("open_apk"); tap("Manifest"); time.sleep(1.5); shot("apk_manifest"); back(); tap("Certificate"); time.sleep(1); shot("apk_cert")
def s_viewers():
    for f, v in (("readme.md", "HTML / Markdown Viewer"), ("note.txt", "Hex Viewer"), ("sample.db", "SQLite Viewer")):
        go(D + "Docs"); mark(f); tap("Menu"); tap("Open with.*"); time.sleep(1.5); shot("openwith_" + f); tap(v); time.sleep(2); shot("viewer_" + f)
    go(D + "Music"); mark("02 - Song 2.mp3"); tap("Menu"); tap("Open with.*"); time.sleep(1.2); tap("Music Player"); time.sleep(2); shot("viewer_music")
    go(D + "Docs"); mark("note.txt"); tap("Menu"); tap("Checksum"); time.sleep(1.5); shot("checksum"); back(); tap("Menu"); tap("Copy to.*"); time.sleep(1.2); shot("picker")
def s_conflict():
    go(D + "Pictures"); tap("Select all"); tap("Copy"); tap("Tasks"); time.sleep(2.5); shot("conflict"); tap("Remember"); tap("Keep both"); time.sleep(3); shot("kept_both")
def s_big():
    P.sh("dd if=/dev/zero of=/sdcard/Test69/big_1GB.bin bs=1048576 count=1200", t=120)
    go(); mark("big_1GB.bin"); tap("Copy"); tap("Empty"); time.sleep(.6); P.tap(P.W * .8, P.H * .94, wait=1.3); shot("file_operation"); tap("More", sec=2); shot("file_operation_more"); time.sleep(6)
    P.adb("shell", "cmd", "statusbar", "expand-notifications"); time.sleep(1.5); shot("notifications"); P.adb("shell", "cmd", "statusbar", "collapse"); P.sh("rm -f /sdcard/Test69/big_1GB.bin /sdcard/Test69/Empty/big_1GB.bin")
def s_arch():
    go(D + "Nested"); tap("Select all"); tap("Menu"); tap("Archive.*"); time.sleep(.8); tap("ARCHIVE"); time.sleep(2.5); shot("archive_made")
    go(D + "Archives"); mark("files.zip"); tap("Menu"); tap("Extract.*"); time.sleep(.8); shot("extract_window"); tap("EXTRACT"); time.sleep(2.5); shot("extracted")
    open_("files.7z"); P.tap(P.W * .5, P.H * .165, wait=2); shot("inside_7z")
def s_dup():
    go(); tap("Menu"); tap("Tools"); tap("Duplicates"); time.sleep(5); shot("duplicates"); tap("MARK…|Mark…"); shot("dup_mark"); tap("All but the oldest"); shot("dup_marked")
def s_skin():
    P.restart(4); tap("Menu"); tap("Settings"); time.sleep(1.2); tap("SKINS"); tap("Light blue"); time.sleep(1.5); shot("settings_light"); back(); time.sleep(1); shot("light_home"); go(); shot("light_list"); view("Grid"); shot("light_grid"); view("Detailed")
    tap("Bookmarks"); time.sleep(1); shot("light_side"); back(); tap("Menu"); shot("light_menu"); tap("Settings"); time.sleep(1); tap("SKINS"); tap("Edit"); time.sleep(.8); shot("skin_edit"); back(); tap("SKINS"); tap("Black . green"); time.sleep(1)
def s_pick():
    P.adb("shell", "am", "start", "-a", "android.intent.action.GET_CONTENT", "-t", "image/*", "-n", PKG + "/me.zhanghai.android.files.filelist.FileListActivity"); time.sleep(3); shot("pick_image")
    P.adb("shell", "am", "start", "-a", "android.intent.action.OPEN_DOCUMENT_TREE", "-n", PKG + "/me.zhanghai.android.files.filelist.FileListActivity"); time.sleep(3); shot("pick_folder")
    P.adb("shell", "am", "start", "-a", "android.intent.action.CREATE_DOCUMENT", "-t", "text/plain", "-e", "android.intent.extra.TITLE", "report.txt", "-n", PKG + "/me.zhanghai.android.files.filelist.FileListActivity"); time.sleep(3); shot("pick_save")
def s_server():
    go(); tap("Servers"); tap("Start HTTP/WebDav Server"); time.sleep(2); shot("http_window"); back(); L(P.sh("(echo -e 'GET /Test69/ HTTP/1.0\\r\\n\\r'; sleep 2) | nc 127.0.0.1 8080 | head -c 700"))
    tap("Servers"); shot("servers_on"); tap("Stop HTTP/WebDav Server")
def s_two():
    go(); tap("Menu"); tap("Two panels"); time.sleep(3); shot("two_panels")
def s_normal():
    P.restart(4); tap("Menu"); tap("Settings"); time.sleep(1); tap("MORE SETTINGS"); time.sleep(.6); n = P.scroll_to("MiXplorer-style screen"); P.tap(*P.center(n)); back(2); time.sleep(2); shot("normal_look")

P.first_run()
for n, f in (("many", s_many), ("open", s_open), ("viewers", s_viewers), ("conflict", s_conflict), ("big", s_big), ("arch", s_arch), ("dup", s_dup), ("skin", s_skin), ("pick", s_pick), ("server", s_server), ("two", s_two), ("normal", s_normal)): P.step(n, f)
L("done", P.n, "screenshots")
