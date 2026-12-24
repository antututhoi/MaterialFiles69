"""69 virtual phone: small helpers to use an app like a person and photograph every step."""
import subprocess, sys, os, re, time, xml.etree.ElementTree as ET
import uiautomator2 as u2

class Phone:
    def __init__(self, out, pkg, budget_min=60):
        self.out, self.pkg = out, pkg
        os.makedirs(out, exist_ok=True)
        self.t0, self.budget = time.time(), budget_min * 60
        self.n = 0
        self.log = open(os.path.join(out, "crawl.txt"), "w"); self.txt = open(os.path.join(out, "texts.txt"), "w")
        self.d = u2.connect()
        self.d.settings["wait_timeout"] = 3.0
        self.size()

    # ---- basics
    def L(self, *a):
        s = " ".join(str(x) for x in a); print(s, flush=True); self.log.write(s + "\n"); self.log.flush()
    def over(self): return time.time() - self.t0 > self.budget
    def adb(self, *a, out=False, t=60):
        try: r = subprocess.run(["adb", *a], stdin=subprocess.DEVNULL, capture_output=True, timeout=t)
        except Exception as e: return b"" if out else None
        return r.stdout if out else None
    def sh(self, cmd, t=60): return (self.adb("shell", cmd, out=True, t=t) or b"").decode(errors="ignore")
    def size(self):
        m = re.search(r"cur=(\d+)x(\d+)", self.sh("dumpsys window displays")); self.W, self.H = (int(m.group(1)), int(m.group(2))) if m else (1080, 2400)
    def tree(self):
        for k in range(4):
            try:
                r = ET.fromstring(self.d.dump_hierarchy(compressed=False)); break
            except Exception as e:
                if "not found" in repr(e) or "offline" in repr(e): self.L("the virtual phone is gone:", repr(e)[:90]); sys.exit(0)
                time.sleep(1); r = None
        if r is None: return ET.Element("hierarchy")
        t = self.texts(r)
        if any("isn't responding" in v or "keeps stopping" in v or "has stopped" in v for v in t):
            self.L("!! crash / not responding dialog:", [v for v in t if "respond" in v or "stopp" in v])
            for n in r.iter("node"):
                if (n.get("text") or "").strip() in ("Wait", "Close app", "OK"): self.tap(*self.center(n)); break
            return self.tree()
        if "AGREE" in t:   # welcome questions, can come late
            for n in r.iter("node"):
                if (n.get("text") or "").strip() == "AGREE": self.L("welcome question answered"); self.tap(*self.center(n), wait=2.5); break
            return self.tree()
        return r
    @staticmethod
    def bounds(e):
        m = re.match(r"\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", e.get("bounds", "")); return tuple(map(int, m.groups())) if m else (0, 0, 0, 0)
    def center(self, e): x1, y1, x2, y2 = self.bounds(e); return (x1 + x2) // 2, (y1 + y2) // 2
    @staticmethod
    def texts(e): return [t for t in ((n.get("text") or n.get("content-desc") or "").strip() for n in e.iter("node")) if t]
    def tap(self, x, y, wait=1.0): self.adb("shell", "input", "tap", str(int(x)), str(int(y))); time.sleep(wait)
    def hold(self, x, y, ms=900): self.adb("shell", "input", "swipe", str(int(x)), str(int(y)), str(int(x)), str(int(y)), str(ms)); time.sleep(1.1)
    def swipe(self, x1, y1, x2, y2, ms=300): self.adb("shell", "input", "swipe", *[str(int(v)) for v in (x1, y1, x2, y2, ms)]); time.sleep(0.8)
    def up(self): self.swipe(self.W * .5, self.H * .68, self.W * .5, self.H * .32, 350)
    def down(self): self.swipe(self.W * .5, self.H * .32, self.W * .5, self.H * .68, 350)
    def key(self, k, wait=1.0): self.adb("shell", "input", "keyevent", str(k)); time.sleep(wait)
    def back(self, n=1):
        for _ in range(n): self.key(4, 0.9)
    def type(self, s): self.adb("shell", "input", "text", s.replace(" ", "%s")); time.sleep(.6)

    # ---- find
    def find(self, rx, root=None, last=False, exact=True, ymin=0, ymax=99999):
        root = root if root is not None else self.tree(); hit = None
        for n in root.iter("node"):
            for a in ("text", "content-desc"):
                t = (n.get(a) or "").strip()
                # a row can be one label with several lines ("Internal storage\n942 MiB / 7.7 GiB")
                if t and (any(re.fullmatch(rx, x.strip(), re.I | re.S) for x in [t] + t.split("\n")) if exact else re.search(rx, t, re.I)):
                    y = self.center(n)[1]
                    if ymin <= y <= ymax:
                        hit = n
                        if not last: return n
        return hit
    def has(self, rx, **k): return self.find(rx, **k) is not None
    def wait(self, rx, sec=8, **k):
        """waits until the text is on screen"""
        end = time.time() + sec
        while True:
            n = self.find(rx, **k)
            if n is not None or time.time() > end: return n
            time.sleep(.5)
    def tap_t(self, rx, wait=1.2, sec=6, **k):
        n = self.wait(rx, sec, **k)
        if n is None: self.L("   (not on screen:", rx, ")"); return False
        self.tap(*self.center(n), wait=wait); return True
    def hold_t(self, rx, sec=6, **k):
        n = self.wait(rx, sec, **k)
        if n is None: self.L("   (not on screen:", rx, ")"); return False
        self.hold(*self.center(n)); return True
    def scroll_to(self, rx, maxn=8, **k):
        k.setdefault("ymax", self.H * .84); k.setdefault("ymin", self.H * .13)   # not behind the bars
        for i in range(maxn):
            n = self.find(rx, **k) if i else self.wait(rx, 2.5, **k)
            if n is not None: return n
            self.up()
        return None
    # ---- photographs
    def shot(self, name):
        self.n += 1
        fn = f"{self.n:03d}_" + re.sub(r"[^A-Za-z0-9_.-]+", "_", name)[:80]
        png = self.adb("exec-out", "screencap", "-p", out=True)
        open(os.path.join(self.out, fn + ".png"), "wb").write(png or b"")
        r = self.tree(); self.txt.write("## " + fn + "\n" + "\n".join(self.texts(r)) + "\n\n"); self.txt.flush()
        self.L("shot", fn); return r
    def pages(self, name, maxn=4):
        last = None
        for i in range(maxn):
            r = self.shot(f"{name}_p{i}"); s = "|".join(self.texts(r))
            if s == last: break
            last = s; self.up()
    def focus(self):
        try: return self.d.app_current().get("package", "")
        except Exception: return ""
    def first_run(self):
        """opens the app once and answers the welcome questions"""
        self.restart(6)
        for _ in range(30):   # the first start can take long
            if self.focus() == self.pkg and len(self.texts(self.tree())) > 8: break
            time.sleep(1)
        for _ in range(8):
            r = self.tree(); hit = None
            for n in r.iter("node"):
                t = (n.get("text") or "").strip().lower()
                if t in ("agree", "allow", "ok", "got it", "continue", "grant", "accept", "while using the app", "allow access to manage all files", "next", "done", "skip"): hit = n; break
            if hit is None: break
            self.L("first run:", hit.get("text")); self.tap(*self.center(hit), wait=2.0)
        self.shot("first_run")
    def restart(self, wait=4):
        self.adb("shell", "am", "force-stop", self.pkg); time.sleep(.5)
        self.adb("shell", "monkey", "-p", self.pkg, "-c", "android.intent.category.LAUNCHER", "1"); time.sleep(wait)
        for _ in range(12):
            if len(self.texts(self.tree())) > 12 and self.focus() == self.pkg: break
            time.sleep(1)
        self.size()
    def back_home(self):
        """MiXplorer: a new tab always starts at Home"""
        self.tap_t("Tab menu"); self.tap_t("Reset tabs"); time.sleep(1.5)
    def step(self, name, fn):
        if self.over(): self.L("-- out of time, skipping", name); return
        self.L("== step", name, f"({int(time.time() - self.t0)}s)")
        try: fn()
        except SystemExit: raise
        except Exception as e:
            self.L("   step failed:", repr(e)[:200])
            try: self.shot("FAILED_" + name)
            except SystemExit: raise
            except Exception: pass
