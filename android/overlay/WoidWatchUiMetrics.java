package net.kdt.pojavlaunch;

/** Launcher-only sizing in density-independent units; text remains subject to Android font scale. */
public enum WoidWatchUiMetrics {
    LARGE(64,20,60,15,54,17,52,14,30,16,56,12,18,20,15,300,760),
    COMPACT(48,16,48,12,48,14,48,12,26,13,46,10,15,17,13,205,700);

    public static final int COMPACT_HEIGHT_DP=500;
    public final int playHeight,playText,navHeight,navText,secondaryHeight,secondaryText,
        footHeight,footText,brandIcon,brandText,heroTitle,eyebrowText,taglineText,controlsTitle,
        controlsDescription,previewHeight,dialogMaxHeight;

    WoidWatchUiMetrics(int playHeight,int playText,int navHeight,int navText,int secondaryHeight,
            int secondaryText,int footHeight,int footText,int brandIcon,int brandText,int heroTitle,
            int eyebrowText,int taglineText,int controlsTitle,int controlsDescription,int previewHeight,
            int dialogMaxHeight) {
        this.playHeight=playHeight;this.playText=playText;this.navHeight=navHeight;this.navText=navText;
        this.secondaryHeight=secondaryHeight;this.secondaryText=secondaryText;this.footHeight=footHeight;
        this.footText=footText;this.brandIcon=brandIcon;this.brandText=brandText;this.heroTitle=heroTitle;
        this.eyebrowText=eyebrowText;this.taglineText=taglineText;this.controlsTitle=controlsTitle;
        this.controlsDescription=controlsDescription;this.previewHeight=previewHeight;this.dialogMaxHeight=dialogMaxHeight;
    }

    public static WoidWatchUiMetrics forWindowHeight(int usableHeightDp){
        return usableHeightDp>0&&usableHeightDp<COMPACT_HEIGHT_DP?COMPACT:LARGE;
    }

    public boolean compact(){return this==COMPACT;}
    public int quickText(){return compact()?13:15;}
    public boolean inlineActions(int usableWidthDp){return compact()&&usableWidthDp>=460;}
    public int dialogInset(){return compact()?12:18;}
    public int detailText(int baseSp){return compact()?baseSp:baseSp+(baseSp>=20?3:2);}
    public int heroMinimum(int contentHeightDp){
        int minimum=compact()?136:286;
        int maximum=compact()?172:380;
        return Math.max(minimum,Math.min(maximum,Math.round(contentHeightDp*.49f)));
    }
}
