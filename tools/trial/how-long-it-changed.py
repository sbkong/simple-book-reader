"""Says how long the screen kept changing in a recording: from the first change to the last."""
import glob, sys
from PIL import Image, ImageChops
folder, fps = sys.argv[1], float(sys.argv[2])
frames = sorted(glob.glob(folder + '/mf_*.png'))
changed = []
prev = None
for i, f in enumerate(frames):
    im = Image.open(f).convert('L')
    im = im.crop((0, 16, im.width, im.height))  # without the status bar: its clock changes on its own
    if prev is not None:
        box = ImageChops.difference(im, prev).point(lambda v: 255 if v > 28 else 0).getbbox()
        if box and (box[2] - box[0]) * (box[3] - box[1]) > 40:
            changed.append(i)
    prev = im
if not changed:
    print('  nothing changed'); sys.exit()
# pauses longer than this between changes are told apart, so a slow step shows as its own stretch
runs = [[changed[0], changed[0]]]
for i in changed[1:]:
    if i - runs[-1][1] <= max(2, int(fps * 0.25)): runs[-1][1] = i
    else: runs.append([i, i])
total = (changed[-1] - changed[0]) / fps
print('  from first change to last: %.2fs   stretches of change (s): %s' % (
    total, ', '.join('%.2f-%.2f' % ((a - changed[0]) / fps, (b - changed[0]) / fps) for a, b in runs)))
