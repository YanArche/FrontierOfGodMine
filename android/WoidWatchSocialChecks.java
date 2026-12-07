package net.kdt.pojavlaunch;

public final class WoidWatchSocialChecks {
    private static void check(boolean condition){if(!condition)throw new AssertionError();}
    private static void rejects(Runnable test){
        try{test.run();throw new AssertionError("Unexpected value accepted");}
        catch(IllegalArgumentException expected){}
    }
    public static void main(String[] args){
        check("/desktop/social".equals(WoidWatchSocial.ROUTE));
        check("/wardrobe/player/Test_Name".equals(WoidWatchSocial.profilePath("Test_Name")));
        rejects(()->WoidWatchSocial.profilePath("../me"));
        rejects(()->WoidWatchSocial.profilePath("John/Token"));
        check("Привет 🙂".equals(WoidWatchSocial.message("  Привет 🙂　")));
        StringBuilder emoji=new StringBuilder();for(int i=0;i<500;i++)emoji.appendCodePoint(0x1f642);
        check(WoidWatchSocial.message(emoji.toString()).length()==1000);
        rejects(()->WoidWatchSocial.message(emoji+"x"));
        rejects(()->WoidWatchSocial.message(" "));
        rejects(()->WoidWatchSocial.message("a\nb"));
        rejects(()->WoidWatchSocial.message("x"+(char)0xd800));
        check(WoidWatchSocial.HISTORY_BYTES>=100*(500*12+100));
        System.out.println("PASS: safe profile routes, Unicode length, HTTP history bound and valid drafts.");
    }
}
