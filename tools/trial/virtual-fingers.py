"""Writes a script for Android's `uinput` tool: two made-up fingers spreading apart or closing in.

usage: pinch.py out.json cx cy from_gap to_gap
Coordinates are as seen on the screen held sideways (2560 x 1600); the fingers move across.
"""
import json
import sys

out, cx, cy, gap_from, gap_to = sys.argv[1], *map(int, sys.argv[2:6])
NATURAL_W, NATURAL_H = 1600, 2560


def natural(x, y):
    return NATURAL_W - 1 - y, x


def info(minimum, maximum):
    return {"value": 0, "minimum": minimum, "maximum": maximum, "fuzz": 0, "flat": 0, "resolution": 0}


lines = [{
    "id": 2, "command": "register", "name": "Trial Fingers", "vid": 6353, "pid": 20353, "bus": "bluetooth",
    "configuration": [
        {"type": "UI_SET_EVBIT", "data": ["EV_KEY", "EV_ABS"]},
        {"type": "UI_SET_KEYBIT", "data": ["BTN_TOUCH"]},
        {"type": "UI_SET_ABSBIT", "data": ["ABS_MT_SLOT", "ABS_MT_TRACKING_ID", "ABS_MT_POSITION_X", "ABS_MT_POSITION_Y"]},
        {"type": "UI_SET_PROPBIT", "data": ["INPUT_PROP_DIRECT"]},
    ],
    "abs_info": [
        {"code": "ABS_MT_SLOT", "info": info(0, 9)},
        {"code": "ABS_MT_TRACKING_ID", "info": info(0, 65535)},
        {"code": "ABS_MT_POSITION_X", "info": info(0, NATURAL_W - 1)},
        {"code": "ABS_MT_POSITION_Y", "info": info(0, NATURAL_H - 1)},
    ],
}, {"id": 2, "command": "delay", "duration": 2500}]


def finger(slot, x, y, tracking=None):
    nx, ny = natural(x, y)
    events = ["EV_ABS", "ABS_MT_SLOT", slot]
    if tracking is not None:
        events += ["EV_ABS", "ABS_MT_TRACKING_ID", tracking]
    return events + ["EV_ABS", "ABS_MT_POSITION_X", nx, "EV_ABS", "ABS_MT_POSITION_Y", ny]


def inject(events):
    lines.append({"id": 2, "command": "inject", "events": events + ["EV_SYN", "SYN_REPORT", 0]})
    lines.append({"id": 2, "command": "delay", "duration": 16})


half = gap_from // 2
inject(finger(0, cx - half, cy, tracking=11) + finger(1, cx + half, cy, tracking=12) + ["EV_KEY", "BTN_TOUCH", 1])
STEPS = 30
for k in range(1, STEPS + 1):
    half = (gap_from + (gap_to - gap_from) * k // STEPS) // 2
    inject(finger(0, cx - half, cy) + finger(1, cx + half, cy))
lines.append({"id": 2, "command": "delay", "duration": 150})
inject(["EV_ABS", "ABS_MT_SLOT", 0, "EV_ABS", "ABS_MT_TRACKING_ID", -1,
        "EV_ABS", "ABS_MT_SLOT", 1, "EV_ABS", "ABS_MT_TRACKING_ID", -1, "EV_KEY", "BTN_TOUCH", 0])
lines.append({"id": 2, "command": "delay", "duration": 700})
open(out, 'w', newline='\n').write('\n'.join(json.dumps(l) for l in lines) + '\n')
