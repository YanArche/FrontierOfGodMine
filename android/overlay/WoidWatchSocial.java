package net.kdt.pojavlaunch;

final class WoidWatchSocial {
    static final String ROUTE="/desktop/social";
    static final int MAX_CHARS=500;
    // Flask may emit twelve ASCII characters for one supplementary code point.
    static final int HISTORY_BYTES=768*1024;
    private WoidWatchSocial(){}
    static boolean validName(String name){return name!=null&&name.matches("[A-Za-z0-9_]{3,16}");}
    static String profilePath(String name){
        if(!validName(name))throw new IllegalArgumentException("Invalid WoidWatch name");
        return "/wardrobe/player/"+name;
    }
    private static boolean whitespace(int c){
        return Character.isWhitespace(c)||Character.isSpaceChar(c)||c==0x85;
    }
    static String message(String raw){
        int a=0,b=raw.length();
        while(a<b){int c=raw.codePointAt(a);if(!whitespace(c))break;a+=Character.charCount(c);}
        while(b>a){int c=raw.codePointBefore(b);if(!whitespace(c))break;b-=Character.charCount(c);}
        String text=raw.substring(a,b);
        if(text.isEmpty()||text.codePointCount(0,text.length())>MAX_CHARS)
            throw new IllegalArgumentException("Сообщение должно содержать от 1 до 500 символов.");
        if(text.codePoints().anyMatch(c->c<32||(c>=0xd800&&c<=0xdfff)))
            throw new IllegalArgumentException("Используйте обычный текст без переносов строк.");
        return text;
    }
}
