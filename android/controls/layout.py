"""Generate Frontier's native touchscreen layout for the pinned engine's format v8."""
import json
from pathlib import Path

HERE = Path(__file__).resolve().parent


def button(name, key, width, height, x, y, *, game=True, menu=False, color=0xBC172436):
    signed = color - (1 << 32) if color > 0x7FFFFFFF else color
    return dict(name=name, keycodes=[key, 0, 0, 0], dynamicX=x, dynamicY=y,
                width=width, height=height, displayInGame=game, displayInMenu=menu,
                bgColor=signed, strokeColor=-9471107, strokeWidth=1.0, opacity=1.0,
                cornerRadius=26, isSwipeable=False, isToggle=False, passThruEnabled=False)


EDGE = "px(8) * ${preferred_scale} / 100"
GAP = "px(8) * ${preferred_scale} / 100"
# These shapes use actual control dimensions, so they remain aligned when touch scale changes.
right = lambda col: "${screen_width} - " + EDGE + f" - ${{width}} * {col + 1} - ({GAP}) * {col}"
bottom = lambda row: "${screen_height} - " + EDGE + f" - ${{height}} * {row + 1} - ({GAP}) * {row}"
left = lambda col: EDGE + f" + ${{width}} * {col} + ({GAP}) * {col}"
drawer_x = lambda col: "${screen_width} * 0.22 + " + left(col)
top = lambda row: EDGE + f" + ${{height}} * {row} + ({GAP}) * {row}"


def build():
    combat = [
        button("Удар", -3, 70, 60, right(1), bottom(0), color=0xC73A2026),
        button("Исп.", -4, 70, 60, right(0), bottom(0), color=0xC7263B54),
        button("Тихо", 340, 70, 60, right(1), bottom(1)),
        button("Прыг", 32, 70, 60, right(0), bottom(1)),
        button("Голос", -14, 70, 60, right(1), bottom(2), color=0xDE493453),
        button("Колесо", -12, 70, 60, right(0), bottom(2), color=0xDE214A46),
    ]
    system = [
        button("Меню", -9, 67, 45, right(0), top(0), menu=True),
        button("Пауза", 256, 67, 45, right(1), top(0), menu=True),
        button("Вещи", 69, 67, 45, right(2), top(0)),
    ]
    secondary = [button(label,key,63,45,drawer_x(col),top(row),menu=(key == -1))
                 for label,key,col,row in (
                   ("Вид", 294, 4, 1), ("Список", 258, 2, 0),
                   ("Руки ↔", -13, 0, 1), ("Блок", -6, 1, 1),
                   ("Чат", 84, 2, 1), ("Ввод", -1, 1, 0),
                   ("Бег", 341, 3, 1),
                 )]
    # The game world's movement joystick remains in the left thumb zone.
    stick = button("Движение", 0, 134, 134, left(0), bottom(0), color=0x801C2A3A)
    stick.update(absolute=False, forwardLock=False, cornerRadius=100)
    more = button("Ещё", 0, 63, 45, drawer_x(0), top(0), menu=True)
    return dict(mControlDataList=system+combat, mDrawerDataList=[
        dict(properties=more, buttonProperties=secondary, orientation="FREE")
    ], mJoystickDataList=[stick], scaledAt=100, version=8)


if __name__ == "__main__":
    (HERE/"frontier-touch-v3.json").write_text(json.dumps(build(), ensure_ascii=False, indent=2)+"\n", encoding="utf-8")
