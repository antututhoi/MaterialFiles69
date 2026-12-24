"""Saves the raw layout of some MiXplorer pages (where does it say its rows are?)."""
import sys, time, os
from ui69 import Phone
P = Phone(sys.argv[1], sys.argv[2], 10)
def raw(name):
    P.shot(name)
    open(os.path.join(sys.argv[1], name + "_xml.txt"), "w").write(P.d.dump_hierarchy(compressed=False))
P.first_run(); P.tree(); time.sleep(2); raw("home")
P.adb("shell", "input", "tap", str(P.W // 2), str(int(P.H * .245))); time.sleep(3); raw("after_tap_row1")
P.restart(4); P.d(textContains="Internal storage").exists and P.d(textContains="Internal storage").click(); time.sleep(3); raw("after_u2_click")
