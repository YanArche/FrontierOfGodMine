import java.awt.image.BufferedImage;
import ww.SkinGeometry;

final class SkinGeometryChecks {
    public static void main(String[] args) {
        var skin=new BufferedImage(64,64,BufferedImage.TYPE_INT_ARGB);
        for(int y=0;y<64;y++){
            for(int x=0;x<64;x++)skin.setRGB(x,y,0xff123456);
        }
        require(!SkinGeometry.isSlim(64,64,skin::getRGB),"standard arms");
        for(int y=0;y<12;y++){
            skin.setRGB(54,20+y,0);
            skin.setRGB(55,20+y,0);
            skin.setRGB(46,52+y,0);
            skin.setRGB(47,52+y,0);
        }
        require(SkinGeometry.isSlim(64,64,skin::getRGB),"slim arms");
        skin.setRGB(54,20,0xff123456);
        require(!SkinGeometry.isSlim(64,64,skin::getRGB),"visible pixel in the wide-arm region");
        require(!SkinGeometry.isSlim(64,32,skin::getRGB),"legacy skin uses standard arms");
        System.out.println("PASS: standard, slim and legacy skin layout detection");
    }

    private static void require(boolean condition,String scenario){
        if(!condition)throw new AssertionError(scenario);
    }
}
