"""Expose the existing native IME from the in-game drawer."""
from pathlib import Path

def apply_keyboard(source, edit):
    main=source/"java/net/kdt/pojavlaunch/MainActivity.java"
    edit(main, "showWoidWatchKeyboardFromDrawer",
         "                switch(position) {\n                    case 0: dialogForceClose(MainActivity.this); break;",
         """                int action = position == 2 ? 7 : (position > 2 ? position - 1 : position);
                switch (action) {
                    case 7: showWoidWatchKeyboardFromDrawer(); break;
                    case 0: dialogForceClose(MainActivity.this); break;""")
    edit(main, "private void showWoidWatchKeyboardFromDrawer()",
         "    public static void switchKeyboardState() {",
         """    private void showWoidWatchKeyboardFromDrawer() {
        drawerLayout.postDelayed(() -> {
            if (isFinishing() || isDestroyed() || !hasWindowFocus() || touchCharInput == null) return;
            touchCharInput.enable();
        }, 220L);
    }

    public static void switchKeyboardState() {""")
    edit(source/"res/values/headings_array.xml", "@string/woidwatch_keyboard_menu",
        '        <item>@string/control_viewout</item>',
        '        <item>@string/control_viewout</item>\n        <item>@string/woidwatch_keyboard_menu</item>')
    # IME activation needs the real visible focused editable before requesting showSoftInput.
    char_input=source/"java/net/kdt/pojavlaunch/customcontrols/keyboard/TouchCharInput.java"
    edit(char_input, "if (hasFocus() && isEnabled() && hasWindowFocus())",
         """        imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT);
        setEnabled(true);
        setFocusable(true);
        setVisibility(VISIBLE);
        requestFocus();""",
         """        setEnabled(true);
        setFocusableInTouchMode(true);
        setVisibility(VISIBLE);
        requestFocus();
        post(() -> {
            if (hasFocus() && isEnabled() && hasWindowFocus())
                imm.showSoftInput(this, InputMethodManager.SHOW_IMPLICIT);
        });""")
    for mode,label in (("values","Keyboard"),("values-ru","Клавиатура")):
        folder=source/"res"/mode
        folder.mkdir(parents=True,exist_ok=True)
        (folder/"woidwatch_keyboard.xml").write_text(
            '<resources><string name="woidwatch_keyboard_menu">'+label+'</string></resources>\n',
            encoding="utf-8")
