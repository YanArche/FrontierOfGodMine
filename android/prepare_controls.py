"""Install native Frontier controls without replacing the engine's default.json."""
from pathlib import Path
from prepare_ptt import apply_ptt
import shutil

HERE = Path(__file__).resolve().parent


def apply_controls(source, edit):
    package = source / "java/net/kdt/pojavlaunch"
    assets = source / "assets/woidwatch"
    assets.mkdir(parents=True, exist_ok=True)
    for name in ("frontier-touch-v1.json", "frontier-touch-v2.json", "frontier-touch-v3.json"):
        shutil.copyfile(HERE / "controls" / name, assets / name)

    main = package / "MainActivity.java"
    tag = "WoidWatchControls.resolve(this, minecraftProfile.controlFile"
    # This pinned expression occurs twice: initial play and exit from the touch editor.
    text = main.read_text(encoding="utf-8")
    if tag not in text:
        before = '''mControlLayout.loadLayout(
                    minecraftProfile.controlFile == null
                            ? LauncherPreferences.PREF_DEFAULTCTRL_PATH
                            : Tools.CTRLMAP_PATH + "/" + minecraftProfile.controlFile);'''
        if text.count(before) != 2:
            raise RuntimeError("Pinned play/editor control paths changed")
        text = text.replace(before, '''mControlLayout.loadLayout(WoidWatchControls.resolve(this, minecraftProfile.controlFile,
                    LauncherPreferences.PREF_DEFAULTCTRL_PATH));''')
        main.write_text(text, encoding="utf-8")

    edit(main, "WoidWatchControls.resolve(this, minecraftProfile.controlFile, LauncherPreferences.PREF_DEFAULTCTRL_PATH)",
         "                mControlLayout.loadLayout(LauncherPreferences.PREF_DEFAULTCTRL_PATH);",
         "                mControlLayout.loadLayout(WoidWatchControls.resolve(this, minecraftProfile.controlFile, LauncherPreferences.PREF_DEFAULTCTRL_PATH));")
    edit(package / "CustomControlsActivity.java", "WoidWatchControls.resolve(this, null, LauncherPreferences.PREF_DEFAULTCTRL_PATH)",
         "mControlLayout.loadLayout(LauncherPreferences.PREF_DEFAULTCTRL_PATH);",
         "mControlLayout.loadLayout(WoidWatchControls.resolve(this, null, LauncherPreferences.PREF_DEFAULTCTRL_PATH));")

    control = package / "customcontrols/ControlData.java"
    edit(control, "SPECIALBTN_FRONTIER_WHEEL = -12",
         "    private static ControlData[] SPECIAL_BUTTONS;",
         "    public static final int SPECIALBTN_FRONTIER_WHEEL = -12;\n\n    private static ControlData[] SPECIAL_BUTTONS;")
    edit(control, 'new ControlData("Колесо Frontier"',
         'new ControlData("FWD", new int[]{SPECIALBTN_MOUSEFWD}, "${margin}", "${margin}"),',
         'new ControlData("FWD", new int[]{SPECIALBTN_MOUSEFWD}, "${margin}", "${margin}"),\n'
         '                    new ControlData("Колесо Frontier", new int[]{SPECIALBTN_FRONTIER_WHEEL}, "${margin}", "${margin}"),')

    edit(package / "customcontrols/buttons/ControlButton.java", "case ControlData.SPECIALBTN_FRONTIER_WHEEL:",
         "            case ControlData.SPECIALBTN_MOUSEFWD:",
         "            case ControlData.SPECIALBTN_FRONTIER_WHEEL:\n"
         "                if(isDown && CallbackBridge.isGrabbing()) CallbackBridge.sendFrontierWheelTouch();\n"
         "                break;\n\n"
         "            case ControlData.SPECIALBTN_MOUSEFWD:")
    callback = source / "java/org/lwjgl/glfw/CallbackBridge.java"
    edit(callback, "public static void sendFrontierWheelTouch()",
         "    public static void sendMouseButton(int button, boolean status) {",
         "    public static void sendFrontierWheelTouch() {\n"
         "        // GLFW_UNKNOWN on a WoidWatch-only scan marker; never occupies a real key.\n"
         "        nativeSendKey(-1, 0x574F49, 1, 0);\n"
         "        nativeSendKey(-1, 0x574F49, 0, 0);\n"
         "    }\n\n"
         "    public static void sendMouseButton(int button, boolean status) {")

    edit(control, "SPECIALBTN_FRONTIER_SWAP_HANDS = -13",
         "    private static ControlData[] SPECIAL_BUTTONS;",
         "    public static final int SPECIALBTN_FRONTIER_SWAP_HANDS = -13;\n\n    private static ControlData[] SPECIAL_BUTTONS;")
    edit(control, 'new ControlData("Сменить руку"',
         'new ControlData("Колесо Frontier", new int[]{SPECIALBTN_FRONTIER_WHEEL}, "${margin}", "${margin}"),',
         'new ControlData("Колесо Frontier", new int[]{SPECIALBTN_FRONTIER_WHEEL}, "${margin}", "${margin}"),\n'
         '                    new ControlData("Сменить руку", new int[]{SPECIALBTN_FRONTIER_SWAP_HANDS}, "${margin}", "${margin}"),')
    edit(package / "customcontrols/buttons/ControlButton.java", "case ControlData.SPECIALBTN_FRONTIER_SWAP_HANDS:",
         "            case ControlData.SPECIALBTN_FRONTIER_WHEEL:",
         "            case ControlData.SPECIALBTN_FRONTIER_SWAP_HANDS:\n"
         "                if(isDown && CallbackBridge.isGrabbing()) CallbackBridge.sendFrontierSwapHandsTouch();\n"
         "                break;\n\n"
         "            case ControlData.SPECIALBTN_FRONTIER_WHEEL:")
    edit(callback, "public static void sendFrontierSwapHandsTouch()",
         "    public static void sendMouseButton(int button, boolean status) {",
         "    public static void sendFrontierSwapHandsTouch() {\n"
         "        nativeSendKey(-1, 0x574F4A, 1, 0);\n"
         "        nativeSendKey(-1, 0x574F4A, 0, 0);\n"
         "    }\n\n"
         "    public static void sendMouseButton(int button, boolean status) {")

    # A wheel entry remains available even if a player opts to keep an older personal map.
    edit(main, "case 6: CallbackBridge.sendFrontierWheelTouch(); break;",
         "                    case 5: WoidWatchVoice.open(MainActivity.this, woidVoicePermission); break;",
         "                    case 5: WoidWatchVoice.open(MainActivity.this, woidVoicePermission); break;\n"
         "                    case 6: CallbackBridge.sendFrontierWheelTouch(); break;")
    edit(source / "res/values/headings_array.xml", "Колесо действий Frontier",
         '        <item>@string/woid_voice_title</item>',
         '        <item>@string/woid_voice_title</item>\n        <item>Колесо действий Frontier</item>')

    apply_ptt(source, edit)
