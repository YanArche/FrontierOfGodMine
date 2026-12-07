"""Run native layout bounds and exact pinned-engine overlay tests, with no Android device."""
import hashlib
import importlib
import json
from pathlib import Path
import re
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET

TOP = Path(__file__).resolve().parents[2]
sys.path[:0] = [str(TOP), str(TOP/"controls")]
from prepare_controls import apply_controls
from prepare_voice import apply_voice
from prepare_engine import edit
from layout import build

NAME = "frontier-touch-v3.json"
STOCK_FILES = {
    "java/net/kdt/pojavlaunch/MainActivity.java",
    "java/net/kdt/pojavlaunch/LauncherActivity.java",
    "java/net/kdt/pojavlaunch/CustomControlsActivity.java",
    "java/net/kdt/pojavlaunch/customcontrols/ControlData.java",
    "java/net/kdt/pojavlaunch/customcontrols/buttons/ControlButton.java",
    "java/org/lwjgl/glfw/CallbackBridge.java",
    "res/values/headings_array.xml", "res/xml/pref_main.xml", "AndroidManifest.xml",
}


def rectangle(button, w, h, scale):
    bw, bh = (button[k]*scale/100 for k in ("width","height"))
    values = dict(screen_width=w, screen_height=h, width=bw, height=bh, preferred_scale=scale)
    def evaluate(expression):
        # Expressions are trusted fixed output of our local native-layout generator.
        expr = re.sub(r"\$\{(\w+)\}", lambda m: str(values[m[1]]), expression)
        assert re.fullmatch(r"[0-9.px()*+/ -]+", expr)
        return eval(expr, {"__builtins__": {}}, {"px": lambda n:n})
    x, y = (evaluate(button[k]) for k in ("dynamicX","dynamicY"))
    return (x,y,x+bw,y+bh)


def check_layout():
    layout = json.loads((TOP / "controls" / NAME).read_bytes())
    assert layout == build()
    buttons = layout["mControlDataList"]
    drawer = layout["mDrawerDataList"][0]
    for w,h,s in [(873,393,100),(854,393,100),(800,360,115),(640,320,100),(873,393,130),(1000,500,130)]:
        for mode in ("displayInGame","displayInMenu"):
            shown = [i for i in buttons+[drawer["properties"]]+drawer["buttonProperties"]+
                     layout["mJoystickDataList"] if i[mode]]
            boxes = [(i["name"], rectangle(i,w,h,s)) for i in shown]
            for i,(name,rect) in enumerate(boxes):
                x,y,x2,y2 = rect
                assert 0 <= x < x2 <= w and 0 <= y < y2 <= h, (name,rect,w,h,s)
                for other,b in boxes[:i]:
                    assert min(x2,b[2]) <= max(x,b[0]) or min(y2,b[3]) <= max(y,b[1]), (name,other,w,h,s)
        # Actual Redmi frame puts Xaero and coordinates inside the left 20% of the game viewport.
        assert rectangle(drawer["properties"],w,h,s)[0] >= w * 0.22
    swap = [b for b in drawer["buttonProperties"] if b["keycodes"][0]==-13]
    assert len(swap)==1 and swap[0]["displayInGame"] and not swap[0]["displayInMenu"] and not swap[0]["isToggle"]
    assert all(70 not in b["keycodes"] for b in buttons+drawer["buttonProperties"])
    for label in ("Тихо", "Исп.", "Ввод", "Руки ↔"):
        assert any(b["name"]==label for b in buttons+drawer["buttonProperties"])
    ptt = [b for b in buttons if b["keycodes"][0]==-14]
    assert len(ptt)==1 and ptt[0]["displayInGame"] and not ptt[0]["displayInMenu"] and not ptt[0]["isToggle"]
    assert not ptt[0]["passThruEnabled"] and not ptt[0]["isSwipeable"]
    wheel = [b for b in buttons if b["keycodes"][0]==-12]
    assert len(wheel)==1 and wheel[0]["displayInGame"] and not wheel[0]["isToggle"]
    assert all(342 not in b["keycodes"] for b in buttons+drawer["buttonProperties"])


def check_engine(engine):
    with tempfile.TemporaryDirectory() as td:
        target = Path(td)
        for f in STOCK_FILES:
            p = target/f
            p.parent.mkdir(parents=True,exist_ok=True)
            p.write_bytes(subprocess.check_output(["git","-C", str(engine),"show",f"HEAD:app_pojavlauncher/src/main/{f}"]))
        apply_voice(target,edit)
        hashes = lambda:{p.relative_to(target):hashlib.sha256(p.read_bytes()).digest() for p in target.rglob("*") if p.is_file()}
        apply_controls(target,edit)
        first = hashes()
        apply_controls(target,edit)
        assert hashes()==first
        game = (target/"java/net/kdt/pojavlaunch/MainActivity.java").read_text(encoding="utf-8")
        assert game.count("WoidWatchControls.resolve(this, minecraftProfile.controlFile")==3
        assert "case 6: CallbackBridge.sendFrontierWheelTouch()" in game
        menu = ET.parse(target/"res/values/headings_array.xml").find("./string-array[@name='menu_ingame']")
        assert len(menu)==7 and menu[-1].text=="Колесо действий Frontier"
        control = (target/"java/net/kdt/pojavlaunch/customcontrols/buttons/ControlButton.java").read_text(encoding="utf-8")
        assert "if(isDown && CallbackBridge.isGrabbing()) CallbackBridge.sendFrontierWheelTouch()" in control
        bridge = (target/"java/org/lwjgl/glfw/CallbackBridge.java").read_text(encoding="utf-8")
        assert "nativeSendKey(-1, 0x574F49, 1, 0)" in bridge and "nativeSendKey(-1, 0x574F49, 0, 0)" in bridge
        assert "if(isDown && CallbackBridge.isGrabbing()) CallbackBridge.sendFrontierSwapHandsTouch()" in control
        assert "nativeSendKey(-1, 0x574F4A, 1, 0)" in bridge and "nativeSendKey(-1, 0x574F4A, 0, 0)" in bridge
        assert "nativeSendKey(-1, 0x574F4B, held ? 1 : 0, 0)" in bridge
        assert "checkSelfPermission(getContext()" in control and "onWindowFocusChanged" in control
        assert "ACTION_CANCEL:" in control and "sendFrontierPtt(false)" in control and "postDelayed(this, 100)" in control
        for layout in ("frontier-touch-v1.json", "frontier-touch-v2.json", NAME):
            assert (target/"assets/woidwatch"/layout).read_bytes() == (TOP/"controls"/layout).read_bytes()



if __name__=="__main__":
    check_layout()
    print("PASS: responsive hit boxes, no overlap, Russian labels and non-toggle unbound action wheel.")
    check_engine(Path(sys.argv[1]))
    print("PASS: exact stock engine voice+controls overlays, 3 play/editor paths, native scancode, migration idempotency.")
