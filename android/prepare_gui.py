"""Apply the stock-renderer companion rule to Android touch hitboxes."""
from pathlib import Path
import shutil

HERE = Path(__file__).resolve().parent

def apply_gui(source, edit):
    java = source / "java"
    package = java / "net/kdt/pojavlaunch"
    shared = "ww/android/gui/GameGuiScale.java"
    (java / shared).parent.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(HERE / "gui" / shared, java / shared)
    edit(package / "utils/MCOptionUtils.java", "public static double getTouchGuiScale()",
         "    public static int getMcScale() {",
         """    public static double getTouchGuiScale() {
        String option = get("guiScale");
        int request = 0;
        if(option != null) {
            try { request = Integer.parseInt(option); }
            catch(NumberFormatException ignored) {}
        }
        return ww.android.gui.GameGuiScale.auto(windowWidth, windowHeight, request,
                Boolean.parseBoolean(get("forceUnicodeFont")));
    }

    public static int getMcScale() {""")
    hotbar = package / "customcontrols/mouse/HotbarView.java"
    edit(hotbar, "CallbackBridge.sendFrontierSwapHandsTouch();",
         "CallbackBridge.sendKeyPress(LwjglGlfwKeycode.GLFW_KEY_F);",
         "CallbackBridge.sendFrontierSwapHandsTouch();")
    edit(hotbar, "private double mGuiScale;", "private int mGuiScale;", "private double mGuiScale;")
    edit(hotbar, "double scale = MCOptionUtils.getTouchGuiScale();",
         "int scale = MCOptionUtils.getMcScale();", "double scale = MCOptionUtils.getTouchGuiScale();")
    text = hotbar.read_text(encoding="utf-8")
    old = "mGuiScale = MCOptionUtils.getMcScale();"
    if old in text:
        if text.count(old)!=2:
            raise RuntimeError("Pinned HotbarView resizing paths changed")
        hotbar.write_text(text.replace(old,"mGuiScale = MCOptionUtils.getTouchGuiScale();"),encoding="utf-8")
    gamepad = package / "customcontrols/gamepad/Gamepad.java"
    edit(gamepad, "import static net.kdt.pojavlaunch.utils.MCOptionUtils.getTouchGuiScale;",
         "import static net.kdt.pojavlaunch.utils.MCOptionUtils.getMcScale;",
         "import static net.kdt.pojavlaunch.utils.MCOptionUtils.getTouchGuiScale;")
    edit(gamepad, "notifyGUISizeChange(getTouchGuiScale())",
         "notifyGUISizeChange(getMcScale())", "notifyGUISizeChange(getTouchGuiScale())")
    edit(gamepad, "22 * getTouchGuiScale()", "22 * getMcScale()", "22 * getTouchGuiScale()")
    edit(gamepad, "notifyGUISizeChange(double newSize)", "notifyGUISizeChange(int newSize)",
         "notifyGUISizeChange(double newSize)")
