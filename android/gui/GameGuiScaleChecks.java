import ww.android.gui.GameGuiScale;
public final class GameGuiScaleChecks {
    private static void same(double expected, double value) {
        if (expected != value) throw new AssertionError(expected + " != " + value);
    }
    public static void main(String[] args) {
        same(1.5,GameGuiScale.auto(922,432,0,false));
        same(2.25,GameGuiScale.auto(1384,648,0,false));
        same(1.25,GameGuiScale.auto(768,360,0,false));
        same(1,GameGuiScale.auto(922,432,1,false));
        same(2,GameGuiScale.auto(922,432,0,true));
        same(1,GameGuiScale.auto(432,922,0,false));
        same(1,GameGuiScale.auto(500,200,0,false));
        for (int h = 240; h <= 1440; h++) {
            int w = h * 2;
            int stock = Math.max(1,Math.min(w/320,h/240));
            double frame = GameGuiScale.adjusted(w,h,0,false,stock);
            same(frame,GameGuiScale.auto(w,h,0,false));
        }
        // 216 high would clip a large chest in the 432px Redmi framebuffer.
        if (Math.ceil(432 / GameGuiScale.auto(922,432,0,false)) < 280)
            throw new AssertionError("Container/JEI vertical space");
        System.out.println("PASS: +50% Redmi UI at 40% framebuffer, hitbox parity, explicit and Unicode options unchanged");
    }
}
