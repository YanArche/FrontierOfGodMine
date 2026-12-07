import net.kdt.pojavlaunch.WoidWatchUiMetrics;

public final class WoidWatchUiMetricsChecks {
    private static void must(boolean condition,String failure){
        if(!condition)throw new AssertionError(failure);
    }
    public static void main(String[] args){
        WoidWatchUiMetrics phone=WoidWatchUiMetrics.forWindowHeight(800);
        WoidWatchUiMetrics rotated=WoidWatchUiMetrics.forWindowHeight(360);
        WoidWatchUiMetrics multiWindow=WoidWatchUiMetrics.forWindowHeight(260);
        must(!phone.compact(),"Redmi portrait should use larger controls");
        must(phone.playHeight>=64&&phone.playText>=20,"portrait Play size");
        must(phone.navHeight>=60&&phone.navText>=15,"portrait navigation size");
        must(phone.previewHeight>=290&&phone.secondaryHeight>=54,"larger portrait wardrobe");
        must(phone.detailText(14)>rotated.detailText(14),"dialog copy grows only on tall viewports");
        must(rotated.compact()&&multiWindow.compact(),"short windows need compact pinned Play");
        must(rotated.playHeight==48&&rotated.navHeight==48,"compact targets stay usable without growing chrome");
        must(rotated.heroMinimum(360)<=172&&multiWindow.heroMinimum(260)>=136,"bounded compact hero");
        must(phone.heroMinimum(1000)==380,"large hero leaves room for fixed actions");
        must(WoidWatchUiMetrics.forWindowHeight(499).compact()&&!WoidWatchUiMetrics.forWindowHeight(500).compact(),
            "adaptive cutoff has no gap");
        must(rotated.inlineActions(520)&&!multiWindow.inlineActions(400)&&!phone.inlineActions(520),
            "inline quick actions only in short and wide windows");
        System.out.println("PASS: Redmi portrait, compact landscape and short-window sizing");
    }
}
