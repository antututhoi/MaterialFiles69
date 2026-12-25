"""MiXplorer study C: gestures, dragging, columns, folder pictures, two panels."""
from mixc import *
W, H = P.W, P.H
def s_folder_pictures():
    go("Mixed")
    for v in ("Detailed", "Compact", "Wrapped", "Grid", "Gallery"): view(v); time.sleep(2); shot("mixed_" + v)
def s_columns():
    go("Pictures"); view("Grid"); options(); tap("Columns count.*"); time.sleep(.8); shot("columns_window"); list_clickables("columns"); back(2)
    view("Detailed"); options(); tap("Columns count.*"); time.sleep(.8); shot("columns_window_detailed"); back(2)
def pinches(tag):
    cx, cy = W * .5, H * .5
    shot(f"pinch_{tag}_0")
    two((cx - 90, cy), (cx + 90, cy), (cx - 430, cy), (cx + 430, cy)); shot(f"pinch_{tag}_1_horizontal_out")
    two((cx - 430, cy), (cx + 430, cy), (cx - 90, cy), (cx + 90, cy)); shot(f"pinch_{tag}_2_horizontal_in")
    two((cx - 430, cy), (cx + 430, cy), (cx - 90, cy), (cx + 90, cy)); shot(f"pinch_{tag}_3_horizontal_in_more")
    two((cx, cy - 90), (cx, cy + 90), (cx, cy - 560), (cx, cy + 560)); shot(f"pinch_{tag}_4_vertical_out")
    two((cx, cy - 560), (cx, cy + 560), (cx, cy - 90), (cx, cy + 90)); shot(f"pinch_{tag}_5_vertical_in")
    two((cx, cy - 560), (cx, cy + 560), (cx, cy - 90), (cx, cy + 90)); shot(f"pinch_{tag}_6_vertical_in_more")
    # both fingers move the same way
    two((cx - 150, cy), (cx + 150, cy), (cx - 150 - 260, cy), (cx + 150 - 260, cy)); shot(f"pinch_{tag}_7_two_left")
    two((cx - 150, cy), (cx + 150, cy), (cx - 150, cy - 500), (cx + 150, cy - 500)); shot(f"pinch_{tag}_8_two_up")
def s_pinch_detailed(): go("Many"); view("Detailed"); pinches("detailed")
def s_pinch_grid(): go("Pictures"); view("Grid"); pinches("grid")
def s_pinch_gallery(): go("Pictures"); view("Gallery"); pinches("gallery")
def s_pinch_home():
    go(); tap("Tab menu"); tap("Reset tabs"); time.sleep(1); pinches("home")
def s_pinch_live():
    """how it looks while two fingers are still down"""
    go("Pictures"); view("Grid")
    P.adb("shell", "screenrecord --time-limit 8 --size 540x1200 --bit-rate 3000000 /sdcard/pinch.mp4 >/dev/null 2>&1 &"); time.sleep(1.2)
    cx, cy = W * .5, H * .5
    two((cx - 430, cy), (cx + 430, cy), (cx - 90, cy), (cx + 90, cy), 160); two((cx, cy - 90), (cx, cy + 90), (cx, cy - 560), (cx, cy + 560), 160); time.sleep(4)
    P.adb("pull", "/sdcard/pinch.mp4", P.out + "/pinch.mp4")
def s_drag():
    go("Many"); view("Detailed"); n = P.scroll_to("folder_1[0-9]"); a = P.center(n)
    t = drag(line(a, (a[0] + 60, a[1] + 200))); shot("drag_started"); 
    for p in line((a[0] + 60, a[1] + 200), (W * .5, H * .70)): t.move(*p); time.sleep(.05)
    shot("drag_near_bottom_a")
    for y in (.80, .84, .87, .89):
        t.move(W * .5, H * y)
        for k in range(12): t.move(W * .5 + k % 2 * 3, H * y); time.sleep(.09)
        shot(f"drag_bottom_{int(y * 100)}")
    for y in (.5, .2, .17, .15):
        t.move(W * .5, H * y)
        for k in range(14): t.move(W * .5 + k % 2 * 3, H * y); time.sleep(.09)
        shot(f"drag_top_{int(y * 100)}")
    t.move(W * .5, H * .5); time.sleep(.4); t.up(W * .5, H * .5); time.sleep(1.5); shot("drag_dropped"); list_clickables("dropped"); back(3)
def s_drag_places():
    """dragging over the drawer edge, a tab, the path line and the bars"""
    go("Many"); tap("Tab menu"); tap("Add new tab"); time.sleep(1); P.tap(W * .3, H * .127, wait=1.5); shot("two_tabs")
    n = P.scroll_to("folder_1[0-9]"); a = P.center(n); t = drag(line(a, (W * .5, H * .4)))
    for name, p in (("tab2", (W * .55, H * .127)), ("path", (W * .3, H * .166)), ("left_edge", (4, H * .5)), ("right_edge", (W - 4, H * .5)), ("toolbar", (W * .3, H * .894))):
        for k in range(16): t.move(p[0] + k % 2 * 2, p[1]); time.sleep(.09)
        shot("drag_over_" + name)
    t.move(W * .5, H * .5); t.up(W * .5, H * .5); time.sleep(1); shot("drag_places_end"); back(3)
def s_multi_select():
    go("Many"); view("Detailed"); n = P.scroll_to("folder_1[0-9]"); a = P.center(n); P.hold(*a); shot("select_first")
    # sliding over the icons marks several?
    t = drag(line((70, a[1] + 200), (70, a[1] + 900), 20), first=.05); t.up(70, a[1] + 900); time.sleep(.8); shot("slide_over_icons")
    n = P.find("folder_16"); n is not None and (P.hold(*P.center(n)), shot("hold_second_item"))
    back(2)
def s_dual():
    go("Pictures"); view("Detailed"); option("Dual panel in landscape"); landscape(True); shot("dual_landscape"); list_clickables("dual landscape")
    landscape(False); shot("dual_landscape_back_portrait"); go("Pictures"); option("Full dual panel"); time.sleep(1.5); shot("full_dual_portrait"); list_clickables("full dual portrait")
    n = P.find("landscape_01.jpg"); n is not None and (P.hold(*P.center(n)), shot("full_dual_selected"), back())
    landscape(True); shot("full_dual_landscape"); list_clickables("full dual landscape")
    # drag from one panel to the other
    n = P.find(".*\\.jpg.*", exact=True)
    if n is not None:
        a = P.center(n); b = (P.W - a[0] if a[0] < P.W / 2 else P.W * .25, P.H * .6); t = drag(line(a, b)); shot("full_dual_dragging"); t.up(*b); time.sleep(1.2); shot("full_dual_dropped"); back(2)
    menu(); shot("full_dual_menu"); back(); landscape(False); shot("full_dual_end")
    go(); options(); n = P.scroll_to("Dual panel in landscape", 5, ymin=0, ymax=P.H); shot("dual_options_state")
    option("Full dual panel"); option("Dual panel in landscape")
def s_swipes():
    go("Pictures"); view("Detailed"); P.swipe(W * .5, H * .35, W * .5, H * .6, 400); shot("pull_down"); 
    P.swipe(W * .85, H * .6, W * .1, H * .6, 220); time.sleep(1); shot("swipe_left_last_tab"); P.swipe(W * .1, H * .6, W * .9, H * .6, 220); time.sleep(1); shot("swipe_right_1"); P.swipe(W * .1, H * .6, W * .9, H * .6, 220); time.sleep(1); shot("swipe_right_2"); back()
    P.restart(4)
def s_scroll_bar():
    go("Many"); view("Detailed"); P.swipe(W * .5, H * .7, W * .5, H * .3, 200); shot("fast_scroll_handle"); t = drag(line((W - 8, H * .3), (W - 8, H * .6)), first=.05); time.sleep(.3); shot("fast_scroll_dragging"); t.up(W - 8, H * .6)
def s_hide_bars():
    go("Many"); option("Show-hide bars by scrolling"); P.up(); time.sleep(.6); shot("bars_hidden"); P.down(); time.sleep(.6); shot("bars_back"); option("Show-hide bars by scrolling")
s = P.step
for n, f in (("folder pictures", s_folder_pictures), ("columns", s_columns), ("pinch grid", s_pinch_grid), ("pinch detailed", s_pinch_detailed), ("pinch gallery", s_pinch_gallery), ("pinch home", s_pinch_home), ("pinch live", s_pinch_live),
             ("drag", s_drag), ("drag places", s_drag_places), ("multi select", s_multi_select), ("swipes", s_swipes), ("scroll bar", s_scroll_bar), ("hide bars", s_hide_bars), ("dual", s_dual)): s(n, f)
L("done", P.n, "screenshots")
