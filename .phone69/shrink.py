"""big PNG screenshots -> small JPG files (out69/crawl/*.png -> out69/shots/*.jpg)"""
import glob, os, sys
from PIL import Image
d = sys.argv[1]; os.makedirs(d + "/shots", exist_ok=True)
for p in sorted(glob.glob(d + "/crawl/*.png")):
    try:
        im = Image.open(p).convert("RGB"); w = 1000 if im.width > im.height else 480
        im.resize((w, int(im.height * w / im.width)), Image.LANCZOS).save(f"{d}/shots/{os.path.basename(p)[:-4]}.jpg", quality=86)
    except Exception as e: print("skipped", p, e)
    os.remove(p)
print(len(glob.glob(d + "/shots/*.jpg")), "pictures")
