package ww.android.controls;

/** Renewable, fail-closed lease read by the Simple Voice Chat microphone thread. */
public final class TouchPtt {
    private static volatile Long renewedAt;
    private static final long LEASE_NS = 350_000_000L;

    private TouchPtt() {}

    public static void update(boolean held, long now) { renewedAt = held ? now : null; }

    public static boolean heldAt(long now) {
        Long previous = renewedAt;
        return previous != null && now - previous >= 0 && now - previous < LEASE_NS;
    }

    public static boolean held() { return heldAt(System.nanoTime()); }
}
