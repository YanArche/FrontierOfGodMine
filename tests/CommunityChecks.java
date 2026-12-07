import java.nio.file.*;
import java.util.Arrays;

class CommunityChecks {
    public static void main(String[] args)throws Exception{
        Path game=Files.createTempDirectory("ww-servers-");
        ServerListFile.sync(game,"");if(Files.exists(game.resolve("servers.dat")))throw new AssertionError();
        String user="private.example:25566";
        ServerListFile.sync(game,user);
        Path marker=game.resolve(".frontier/community-server.txt");Files.delete(marker);
        Path list=game.resolve("servers.dat");byte[] original=Files.readAllBytes(list);
        ServerListFile.sync(game,"frontier.example");
        // Simulate an existing launcher-owned entry written before the branding fix.
        byte[] current=Files.readAllBytes(list);
        byte[] oldLabel="WoidWatch · Frontier of God".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        byte[] newLabel="VoidWatch · Frontier of God".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if(newLabel.length!=oldLabel.length)throw new AssertionError("fixture label size");
        int found=0;
        for(int i=0;i<=current.length-newLabel.length;i++){
            if(!Arrays.equals(current,i,i+newLabel.length,newLabel,0,newLabel.length))continue;
            // Do not touch the unrelated player's entry; use the leading owned item.
            System.arraycopy(oldLabel,0,current,i,oldLabel.length);found++;break;
        }
        if(found!=1)throw new AssertionError("fixture server missing");
        byte[] expectedBytes=Files.readAllBytes(list);
        Files.write(list,current);
        ServerListFile.sync(game,"frontier.example");
        if(!Arrays.equals(expectedBytes,Files.readAllBytes(list)))throw new AssertionError("legacy rename changed other data");
        if(!Files.readString(marker).equals("frontier.example"))throw new AssertionError("owned marker lost");
        byte[] once=Files.readAllBytes(list);ServerListFile.sync(game,"frontier.example");
        if(!Arrays.equals(once,Files.readAllBytes(list)))throw new AssertionError("duplicate");
        ServerListFile.sync(game,"[::1]:25566");ServerListFile.sync(game,"");
        if(!Arrays.equals(original,Files.readAllBytes(list)))throw new AssertionError("lost user server");
        for(String bad:new String[]{"https://example.net","a:99999","x:0","a/b"}){
            try{Community.address(bad);throw new AssertionError(bad);}catch(IllegalArgumentException expected){}
        }
        String key="a7d248_B-test";if(!WoidAccount.protect(WoidAccount.protect(key,true),false).equals(key))throw new AssertionError("vault");
        System.out.println("PASS: empty address, add/change/remove, player entries, idempotence, address validation, OS vault");
    }
}
