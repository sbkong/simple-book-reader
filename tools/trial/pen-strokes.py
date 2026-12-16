"""Writes a `uinput` script for a made-up pen that draws several strokes on a Galaxy Tab A11+ held sideways.

usage: pen-strokes.py out.json 'wave x1 x2 y amp waves' 'ellipse cx cy rx ry' 'poly x y x y ...' ...
Screen coordinates are as seen sideways (1920 x 1200); the panel is 1200 x 1920 upright.
"""
import json, math, sys

NATURAL_W, NATURAL_H = 1200, 1920


def natural(x, y):
    return NATURAL_W - 1 - y, x


def path(spec):
    kind, *a = spec.split()
    a = [float(v) for v in a]
    if kind == 'wave':
        x1, x2, y, amp, waves = a
        n = 60
        return [(x1 + (x2 - x1) * i / n, y + amp * math.sin(2 * math.pi * waves * i / n)) for i in range(n + 1)]
    if kind == 'ellipse':
        cx, cy, rx, ry = a
        n = 60
        return [(cx + rx * math.cos(-2.4 + 2 * math.pi * 1.1 * i / n), cy + ry * math.sin(-2.4 + 2 * math.pi * 1.1 * i / n))
                for i in range(n + 1)]
    raw = list(zip(a[0::2], a[1::2]))
    pts = []
    for (xa, ya), (xb, yb) in zip(raw, raw[1:]):
        pts += [(xa + (xb - xa) * i / 10, ya + (yb - ya) * i / 10) for i in range(10)]
    return pts + [raw[-1]]


def info(maximum):
    return {"value": 0, "minimum": 0, "maximum": maximum, "fuzz": 0, "flat": 0, "resolution": 0}


lines = [{
    "id": 1, "command": "register", "name": "Trial Pen", "vid": 6353, "pid": 20352, "bus": "bluetooth",
    "configuration": [
        {"type": "UI_SET_EVBIT", "data": ["EV_KEY", "EV_ABS"]},
        {"type": "UI_SET_KEYBIT", "data": ["BTN_TOUCH", "BTN_TOOL_PEN", "BTN_TOOL_RUBBER", "BTN_STYLUS"]},
        {"type": "UI_SET_ABSBIT", "data": ["ABS_X", "ABS_Y", "ABS_PRESSURE"]},
        {"type": "UI_SET_PROPBIT", "data": ["INPUT_PROP_DIRECT"]},
    ],
    "abs_info": [{"code": "ABS_X", "info": info(NATURAL_W - 1)}, {"code": "ABS_Y", "info": info(NATURAL_H - 1)},
                 {"code": "ABS_PRESSURE", "info": info(4095)}],
}, {"id": 1, "command": "delay", "duration": 2500}]


def at(x, y, p):
    nx, ny = natural(int(x), int(y))
    return ["EV_ABS", "ABS_X", nx, "EV_ABS", "ABS_Y", ny, "EV_ABS", "ABS_PRESSURE", p]


def inject(events, wait=12):
    lines.append({"id": 1, "command": "inject", "events": events + ["EV_SYN", "SYN_REPORT", 0]})
    lines.append({"id": 1, "command": "delay", "duration": wait})


for spec in sys.argv[2:]:
    pts = path(spec)
    inject(["EV_KEY", "BTN_TOOL_PEN", 1] + at(*pts[0], 0), 60)
    inject(["EV_KEY", "BTN_TOUCH", 1] + at(*pts[0], 1500))
    n = len(pts)
    for i, p in enumerate(pts[1:], 1):
        inject(at(*p, int(1500 + 1500 * math.sin(math.pi * i / n))))
    inject(["EV_KEY", "BTN_TOUCH", 0] + at(*pts[-1], 0))
    inject(["EV_KEY", "BTN_TOOL_PEN", 0], 250)
lines.append({"id": 1, "command": "delay", "duration": 700})
open(sys.argv[1], 'w', newline='\n').write('\n'.join(json.dumps(l) for l in lines) + '\n')
