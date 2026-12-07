package ww.android.controls;

public final class TouchWheel {
    public static final int UNKNOWN_KEY = -1;
    public static final int TOUCH_SCAN = 0x574F49; // Foreign scancodes and real key mappings are unaffected.
    public static final int PRESS = 1;
    private static boolean queued;

    private TouchWheel() {}

    public interface ScreenMode {
        void woidwatchEnableTouch();
    }

    public static boolean isSignal(int key, int scan) {
        return key == UNKNOWN_KEY && scan == TOUCH_SCAN;
    }

    public static void request() { queued = true; }

    public static boolean consume() {
        boolean result = queued;
        queued = false;
        return result;
    }

    public record Rect(int x, int y, int width, int height) {
        public boolean hit(double px, double py) {
            return px >= x && px < x + width && py >= y && py < y + height;
        }
    }

    public static Rect arrow(int screenWidth, int screenHeight, boolean next) {
        int radius = Math.max(26, Math.min(96, Math.min(screenWidth, screenHeight) / 2 - 30));
        int available = screenWidth / 2 - radius - 5;
        int buttonWidth = Math.max(24, Math.min(56, available - 4));
        int x = next ? screenWidth / 2 + radius + 5 : screenWidth / 2 - radius - 5 - buttonWidth;
        // Narrow fallback: top corners, clear of the centered wheel sectors.
        if (x < 2 || x + buttonWidth > screenWidth - 2)
            return new Rect(next ? screenWidth - buttonWidth - 2 : 2, 2, buttonWidth, 24);
        return new Rect(x, screenHeight / 2 - 14, buttonWidth, 28);
    }
}
