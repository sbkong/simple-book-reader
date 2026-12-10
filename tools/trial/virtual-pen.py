"""Writes a script for Android's `uinput` tool: a made-up pen that draws one line on the tablet.

usage: pen.py out.json x1 y1 x2 y2 [button] [eraser]
Coordinates are as seen on the screen held sideways (2560 x 1600).
"""
import json
import sys

out, x1, y1, x2, y2 = sys.argv[1], *map(int, sys.argv[2:6])
button = 'button' in sys.argv[6:]
rubber = 'eraser' in sys.argv[6:]
tool = 'BTN_TOOL_RUBBER' if rubber else 'BTN_TOOL_PEN'
NATURAL_W, NATURAL_H = 1600, 2560


def natural(x, y):
    # The screen is turned a quarter: what is across on screen runs down the panel.
    return NATURAL_W - 1 - y, x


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
    "abs_info": [
        {"code": "ABS_X", "info": info(NATURAL_W - 1)},
        {"code": "ABS_Y", "info": info(NATURAL_H - 1)},
        {"code": "ABS_PRESSURE", "info": info(4095)},
    ],
}, {"id": 1, "command": "delay", "duration": 2500}]


def at(x, y, pressure):
    nx, ny = natural(x, y)
    return ["EV_ABS", "ABS_X", nx, "EV_ABS", "ABS_Y", ny, "EV_ABS", "ABS_PRESSURE", pressure]


def inject(events):
    lines.append({"id": 1, "command": "inject", "events": events + ["EV_SYN", "SYN_REPORT", 0]})
    lines.append({"id": 1, "command": "delay", "duration": 16})


# The pen comes near, with its button already held if it is to be held, then touches.
inject(["EV_KEY", tool, 1] + (["EV_KEY", "BTN_STYLUS", 1] if button else []) + at(x1, y1, 0))
inject(["EV_KEY", "BTN_TOUCH", 1] + at(x1, y1, 1800))
STEPS = 30
ramp = 'ramp' in sys.argv[6:]
for k in range(1, STEPS + 1):
    # With "ramp" the pen presses lightly at first and hard at the end.
    pressure = 300 + 3700 * k // STEPS if ramp else 2000
    inject(at(x1 + (x2 - x1) * k // STEPS, y1 + (y2 - y1) * k // STEPS, pressure))
inject(["EV_KEY", "BTN_TOUCH", 0] + at(x2, y2, 0))
inject((["EV_KEY", "BTN_STYLUS", 0] if button else []) + ["EV_KEY", tool, 0])
lines.append({"id": 1, "command": "delay", "duration": 700})
open(out, 'w', newline='\n').write('\n'.join(json.dumps(l) for l in lines) + '\n')
