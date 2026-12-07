"""Wire press-and-hold voice input into the exact Android engine."""

def apply_ptt(source, edit):
    controls = source / "java/net/kdt/pojavlaunch/customcontrols"
    data = controls / "ControlData.java"
    edit(data, "SPECIALBTN_FRONTIER_PTT = -14",
         "    private static ControlData[] SPECIAL_BUTTONS;",
         "    public static final int SPECIALBTN_FRONTIER_PTT = -14;\n\n    private static ControlData[] SPECIAL_BUTTONS;")
    swap = 'new ControlData("Сменить руку", new int[]{SPECIALBTN_FRONTIER_SWAP_HANDS}, "${margin}", "${margin}"),'
    edit(data, 'new ControlData("Голос (держать)"', swap,
         swap + '\n                    new ControlData("Голос (держать)", new int[]{SPECIALBTN_FRONTIER_PTT}, "${margin}", "${margin}"),')
    control = controls / "buttons/ControlButton.java"
    edit(control, "private int woidPttPointer = -1;", "    @SuppressLint(\"ClickableViewAccessibility\")",
         NATIVE_HANDLERS + "    @SuppressLint(\"ClickableViewAccessibility\")")
    edit(control, "return woidPttTouch(event);",
         "    public boolean onTouchEvent(MotionEvent event) {",
         "    public boolean onTouchEvent(MotionEvent event) {\n"
         "        if (!mControlLayout.getModifiable() && mProperties != null\n"
         "                && java.util.stream.IntStream.of(mProperties.keycodes).anyMatch(k -> k == ControlData.SPECIALBTN_FRONTIER_PTT))\n"
         "            return woidPttTouch(event);")
    edit(control, "case ControlData.SPECIALBTN_FRONTIER_PTT:",
         "            case ControlData.SPECIALBTN_FRONTIER_WHEEL:",
         "            case ControlData.SPECIALBTN_FRONTIER_PTT:\n"
         "                // Always handled by the held-pointer path; no toggle or swipe-to-talk.\n"
         "                break;\n\n"
         "            case ControlData.SPECIALBTN_FRONTIER_WHEEL:")
    edit(source / "java/org/lwjgl/glfw/CallbackBridge.java", "void sendFrontierPtt",
         "    public static void sendMouseButton(int button, boolean status) {",
         "    public static void sendFrontierPtt(boolean held) {\n"
         "        nativeSendKey(-1, 0x574F4B, held ? 1 : 0, 0);\n"
         "    }\n\n"
         "    public static void sendMouseButton(int button, boolean status) {")


NATIVE_HANDLERS = r'''
    private int woidPttPointer = -1;

    private boolean woidHasMicPermission() {
        return androidx.core.content.ContextCompat.checkSelfPermission(getContext(),
                android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED;
    }

    private boolean woidPttCanContinue() {
        return isShown() && hasWindowFocus() && getWindowVisibility() == VISIBLE
                && !mControlLayout.getModifiable() && CallbackBridge.isGrabbing() && woidHasMicPermission();
    }

    private final Runnable woidPttRefresh = new Runnable() {
        @Override public void run() {
            if (woidPttPointer == -1) return;
            if (!woidPttCanContinue()) {
                woidStopPtt();
                return;
            }
            CallbackBridge.sendFrontierPtt(true);
            postDelayed(this, 100);
        }
    };

    private void woidStopPtt() {
        if (woidPttPointer == -1) return;
        woidPttPointer = -1;
        removeCallbacks(woidPttRefresh);
        setPressed(false);
        CallbackBridge.sendFrontierPtt(false);
    }

    private boolean woidPttTouch(MotionEvent event) {
        final int index = event.getActionIndex();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                woidStopPtt();
                if (woidPttCanContinue()) {
                    woidPttPointer = event.getPointerId(index);
                    setPressed(true);
                    woidPttRefresh.run();
                } else if (CallbackBridge.isGrabbing() && !woidHasMicPermission()) {
                    android.widget.Toast.makeText(getContext(),
                        net.kdt.pojavlaunch.R.string.woid_ptt_permission_hint,
                        android.widget.Toast.LENGTH_SHORT).show();
                }
                break;
            case MotionEvent.ACTION_MOVE:
                int pointer = event.findPointerIndex(woidPttPointer);
                if (woidPttPointer != -1 && (pointer < 0 || event.getX(pointer) < 0
                        || event.getY(pointer) < 0 || event.getX(pointer) >= getWidth()
                        || event.getY(pointer) >= getHeight())) woidStopPtt();
                break;
            case MotionEvent.ACTION_POINTER_UP:
                if (event.getPointerId(index) == woidPttPointer) woidStopPtt();
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                woidStopPtt();
                break;
        }
        return true;
    }

    @Override public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) woidStopPtt();
    }

    @Override protected void onDetachedFromWindow() {
        woidStopPtt();
        super.onDetachedFromWindow();
    }

'''
