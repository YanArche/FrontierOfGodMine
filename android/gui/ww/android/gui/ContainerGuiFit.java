package ww.android.gui;
/** Fit the fixed container background and its hitboxes within the framebuffer. */
public final class ContainerGuiFit {
    private ContainerGuiFit() {}
    public static double scale(double stock,int frameWidth,int frameHeight,int containerWidth,int containerHeight) {
        if(stock<=0||frameWidth<1||frameHeight<1||containerWidth<1||containerHeight<1)return stock;
        double max=Math.min(frameWidth/(containerWidth+16.0),frameHeight/(containerHeight+16.0));
        if(max>=stock)return stock;
        return Math.max(0.5,Math.floor(max*32.0)/32.0);
    }
}
