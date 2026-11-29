package ww;

import java.util.function.IntBinaryOperator;

public final class SkinGeometry {
    private SkinGeometry(){}

    public static boolean isSlim(int width,int height,IntBinaryOperator pixel){
        if(width!=64||height!=64)return false;
        for(int y=0;y<12;y++){
            if((pixel.applyAsInt(54,20+y)>>>24)!=0||(pixel.applyAsInt(55,20+y)>>>24)!=0
                ||(pixel.applyAsInt(46,52+y)>>>24)!=0||(pixel.applyAsInt(47,52+y)>>>24)!=0)
                return false;
        }
        return true;
    }
}
