"""A hand resting on the screen: one made-up touch that lands, shifts a little while it rests, and lifts."""
import json, sys
out, x, y, hold_ms = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), int(sys.argv[4])
W, H = 1600, 2560
def natural(x, y): return W - 1 - y, x
def info(lo, hi): return {"value": 0, "minimum": lo, "maximum": hi, "fuzz": 0, "flat": 0, "resolution": 0}
lines = [{"id": 3, "command": "register", "name": "Trial Palm", "vid": 6353, "pid": 20354, "bus": "bluetooth",
          "configuration": [{"type": "UI_SET_EVBIT", "data": ["EV_KEY", "EV_ABS"]},
                            {"type": "UI_SET_KEYBIT", "data": ["BTN_TOUCH"]},
                            {"type": "UI_SET_ABSBIT", "data": ["ABS_MT_SLOT", "ABS_MT_TRACKING_ID", "ABS_MT_POSITION_X", "ABS_MT_POSITION_Y"]},
                            {"type": "UI_SET_PROPBIT", "data": ["INPUT_PROP_DIRECT"]}],
          "abs_info": [{"code": "ABS_MT_SLOT", "info": info(0, 9)}, {"code": "ABS_MT_TRACKING_ID", "info": info(0, 65535)},
                       {"code": "ABS_MT_POSITION_X", "info": info(0, W - 1)}, {"code": "ABS_MT_POSITION_Y", "info": info(0, H - 1)}]},
         {"id": 3, "command": "delay", "duration": 2500}]
def put(x, y, tracking=None):
    nx, ny = natural(x, y)
    ev = ["EV_ABS", "ABS_MT_SLOT", 0] + (["EV_ABS", "ABS_MT_TRACKING_ID", tracking] if tracking is not None else [])
    return ev + ["EV_ABS", "ABS_MT_POSITION_X", nx, "EV_ABS", "ABS_MT_POSITION_Y", ny]
def inject(ev, wait):
    lines.append({"id": 3, "command": "inject", "events": ev + ["EV_SYN", "SYN_REPORT", 0]})
    lines.append({"id": 3, "command": "delay", "duration": wait})
inject(put(x, y, 21) + ["EV_KEY", "BTN_TOUCH", 1], 50)
steps = hold_ms // 100
for k in range(steps):  # a resting hand is never quite still
    inject(put(x + (k % 7) * 6, y + (k % 5) * 5), 100)
inject(["EV_ABS", "ABS_MT_SLOT", 0, "EV_ABS", "ABS_MT_TRACKING_ID", -1, "EV_KEY", "BTN_TOUCH", 0], 500)
open(out, 'w', newline='\n').write('\n'.join(json.dumps(l) for l in lines) + '\n')
