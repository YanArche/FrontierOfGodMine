import ww.android.gui.ContainerGuiFit;
public final class ContainerGuiFitChecks {
    public static void main(String[] args) {
        if(ContainerGuiFit.scale(2,1038,486,176,166)!=2)throw new AssertionError("Normal inventory changed");
        for(int[] shape:new int[][]{{184,262},{238,276},{238,314},{276,332}}) {
            double scale=ContainerGuiFit.scale(2,1038,486,shape[0],shape[1]);
            if(scale>=2||scale<=1||scale*(shape[1]+16)>486||scale*(shape[0]+16)>1038)
                throw new AssertionError("Tall container clips");
        }
        if(ContainerGuiFit.scale(2,1920,1080,276,332)!=2)throw new AssertionError("Large room changed");
        if(ContainerGuiFit.scale(1,1038,486,276,332)!=1)throw new AssertionError("Explicit small setting changed");
        System.out.println("PASS: tall Iron Chest class dimensions fit; normal screens and smaller settings stay unchanged");
    }
}
