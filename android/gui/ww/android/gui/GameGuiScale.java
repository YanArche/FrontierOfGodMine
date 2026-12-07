package ww.android.gui;

/** One rule shared by Minecraft rendering and the native touch hit boxes. */
public final class GameGuiScale {
    private GameGuiScale() {}
    public static double adjusted(int width, int height, int requested, boolean unicode, double stock) {
        if (requested != 0 || unicode || width < height || height < 240) return stock;
        // A 432px render buffer becomes a 288-unit GUI, not a 216-unit cramped 2x GUI.
        double touchScale = Math.floor(Math.min(width / 384.0, height / 288.0) * 8.0) / 8.0;
        return Math.max(stock, touchScale);
    }
    public static double auto(int width, int height, int requested, boolean unicode) {
        int upper = Math.max(1, Math.min(width / 320, height / 240));
        int stock = requested <= 0 ? upper : Math.min(requested, upper);
        if (unicode && (stock & 1) != 0) stock++;
        return adjusted(width,height,requested,unicode,stock);
    }
}
