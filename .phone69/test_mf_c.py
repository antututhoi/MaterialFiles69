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

def s_undo():
    go(D + "Dup1"); tap("Select all"); tap("Delete"); time.sleep(1); tap("Confirm"); time.sleep(2); tap("Menu"); tap("Undo"); time.sleep(1); shot("undo"); tap("UNDO", last=True); time.sleep(2); shot("undone"); L(P.sh("ls /sdcard/Test69/Dup1"))
def s_open():
    for f in ("sample.db", "font.ttf"): go(D + "Docs"); open_(f); shot("open_" + f)
    go(); open_("sample_app.apk"); P.tap(P.W * .35, P.H * .362, wait=2); shot("apk_manifest"); back(); P.tap(P.W * .52, P.H * .362, wait=2); shot("apk_cert")
def s_conflict():
    P.sh("mkdir -p /sdcard/Test69/Clash; echo older > /sdcard/Test69/Clash/note.txt; echo older > /sdcard/Test69/Clash/readme.md; echo older > /sdcard/Test69/Clash/code.kt")
    go(D + "Docs"); tap("Select all"); tap("Copy"); tap("TEST69"); time.sleep(1.5); open_("Clash"); shot("clash_before"); tap("Tasks"); time.sleep(3); shot("conflict"); tap("Keep both"); time.sleep(2); shot("conflict_2"); tap("Remember"); tap("Skip"); time.sleep(3); shot("conflict_done"); L(P.sh("ls -l /sdcard/Test69/Clash"))
def s_arch():
    go(D + "Nested"); tap("Select all"); tap("Menu"); tap("Archive.*"); time.sleep(.8); tap("ARCHIVE", last=True); time.sleep(3); shot("archive_made"); L(P.sh("ls /sdcard/Test69/Nested"))
def s_add():
    for w in ("File", "Dot file|Dot File"): go(D + "Empty"); tap("Add"); tap(w); time.sleep(.8); shot("add_" + w[:3]); back()
def s_set():
    P.restart(4); tap("Menu"); tap("Settings"); time.sleep(1); tap("COMPONENTS"); time.sleep(1); shot("components"); tap("COMPONENTS"); tap("LANGUAGES"); time.sleep(1); shot("languages"); back()
    go(D + "Docs"); mark("note.txt"); tap("Menu"); shot("menu_marked"); tap("Permissions.*"); time.sleep(1); shot("permissions")

P.first_run()
for n, f in (("undo", s_undo), ("open", s_open), ("conflict", s_conflict), ("arch", s_arch), ("add", s_add), ("set", s_set)): P.step(n, f)
L("done", P.n, "screenshots")
