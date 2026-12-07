import ww.android.controls.TouchPtt;

public final class TouchPttCheck {
    private static void needs(boolean yes) {
        if (!yes) throw new AssertionError("Unexpected touch PTT state");
    }

    public static void main(String[] args) {
        long start = 10_000_000_000L;
        needs(!TouchPtt.heldAt(start)); // no press (including denied permission)
        TouchPtt.update(true, start);
        needs(TouchPtt.heldAt(start));
        needs(TouchPtt.heldAt(start + 300_000_000L));
        TouchPtt.update(true, start + 300_000_000L);
        needs(TouchPtt.heldAt(start + 600_000_000L));
        needs(!TouchPtt.heldAt(start + 650_000_000L)); // dropped release/UI frozen
        TouchPtt.update(true, start + 700_000_000L);
        TouchPtt.update(false, start + 800_000_000L);
        needs(!TouchPtt.heldAt(start + 800_000_000L)); // prompt release or cancellation
        System.out.println("PASS: PTT hold/renewal, immediate stop, and dropped-release timeout");
    }
}
