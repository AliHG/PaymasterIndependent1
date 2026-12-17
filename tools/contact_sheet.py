"""Builds labelled contact sheets from build/screenshots/<variant>/*.png."""
import sys, glob, os
from PIL import Image, ImageDraw
src, out, cols = sys.argv[1], sys.argv[2], int(sys.argv[3]) if len(sys.argv) > 3 else 6
files = sorted(glob.glob(os.path.join(src, "*.png")))
if len(sys.argv) > 4: files = [f for f in files if any(k in os.path.basename(f) for k in sys.argv[4].split(","))]
w = 300
thumbs = []
for f in files:
    im = Image.open(f).convert("RGB"); h = int(im.height * w / im.width)
    thumbs.append((os.path.basename(f)[:-4], im.resize((w, h))))
th = max(t[1].height for t in thumbs) + 22
rows = (len(thumbs) + cols - 1) // cols
sheet = Image.new("RGB", (cols * (w + 8), rows * th), "white")
d = ImageDraw.Draw(sheet)
for i, (n, im) in enumerate(thumbs):
    x, y = (i % cols) * (w + 8), (i // cols) * th
    sheet.paste(im, (x, y + 20)); d.text((x + 4, y + 4), n, fill="black")
sheet.save(out)
print(out, sheet.size)
