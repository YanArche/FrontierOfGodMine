package net.kdt.pojavlaunch;
import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;

public final class MobilePackUpdateChecks {
    static final String JAR="mods/simplerkeybinds-1.0.0+1.21.1.jar";
    static final String NEW="mods/ZombifiedPlayer-2.0.1-NeoForge-mc1.21.1.jar";
    static final String REMOVE="mods/GrandTeleport-old.jar";
    static final String CFG="config/zombifiedplayer-server.toml";
    static final String OLD="{\"id\":\"frontier-of-god\",\"format\":1}";
    static final String REV="043ab5808bd3af52ba68f61185bdc7bc0cac92f7";
    public static void main(String[] args)throws Exception{
        Path parent=Paths.get(args[0]);
        for(String scenario:new String[]{"normal","modified_option_preserved","interrupted","staged_damage","modified_managed","other_version","path_escape","pinned_revision","other_revision"}){
            Path game=parent.resolve(scenario+"/live");
            Path stage=parent.resolve(scenario+"/stage");
            JsonObject before=JsonParser.parseString(OLD).getAsJsonObject();
            String oldRev="1111111111111111111111111111111111111111";
            if(scenario.equals("pinned_revision"))before.addProperty("sourceRevision",oldRev);
            if(scenario.equals("other_revision"))before.addProperty("sourceRevision","2222222222222222222222222222222222222222");
            String oldMarker=before.toString();
            write(game,"frontier-mobile.json",oldMarker);
            write(game,JAR,scenario.equals("interrupted")?"client2":"client1");
            write(game,"saves/Test/level.dat","test-world");
            write(game,"options.txt","guiScale:5");
            write(game,"mods/user-extra.jar","third-party");
            write(game,REMOVE,"known old mod");
            write(stage,JAR,"client2");
            write(stage,NEW,"zombified");
            write(stage,CFG,"dropLoot=false");
            JsonObject delta=new JsonObject();
            String old=MobilePackUpdate.hash(write(stage,"old-client.bin","client1"));
            put(delta,JAR,old,MobilePackUpdate.hash(stage.resolve(JAR)));
            put(delta,NEW,null,MobilePackUpdate.hash(stage.resolve(NEW)));
            put(delta,CFG,null,MobilePackUpdate.hash(stage.resolve(CFG)));
            put(delta,REMOVE,MobilePackUpdate.hash(game.resolve(REMOVE)),null);
            if(scenario.equals("staged_damage"))write(stage,NEW,"corrupt");
            if(scenario.equals("modified_managed"))write(game,JAR,"user-edited");
            if(scenario.equals("other_version"))write(game,"mods/ZombifiedPlayer-1.0.jar","other");
            if(scenario.equals("path_escape"))put(delta,"mods/../../oops.jar",null,MobilePackUpdate.hash(stage.resolve(CFG)));
            JsonObject marker=new JsonObject();
            marker.addProperty("format",2);
            marker.addProperty("id","frontier-of-god");
            marker.addProperty("sourceRevision",REV);
            if(scenario.endsWith("_revision"))marker.addProperty("baseRevision",oldRev);
            marker.add("managedUpdates",delta);
            write(stage,"frontier-mobile.json",marker.toString());
            boolean pass=scenario.equals("normal")||scenario.equals("modified_option_preserved")||scenario.equals("interrupted")||scenario.equals("pinned_revision");
            try{MobilePackUpdate.update(game,stage); if(!pass)throw new AssertionError("Unexpected update: "+scenario);}
            catch(IOException expected){if(pass)throw expected;}
            if(pass){
                eq(game,JAR,"client2"); eq(game,NEW,"zombified"); eq(game,CFG,"dropLoot=false");
                if(Files.exists(game.resolve(REMOVE)))throw new AssertionError("Retired mod not removed");
                if(!MobilePackUpdate.revision(MobilePackUpdate.json(game.resolve("frontier-mobile.json"))).equals(REV))
                    throw new AssertionError("Missing new revision");
            }else{
                eq(game,"frontier-mobile.json",oldMarker);
                eq(game,REMOVE,"known old mod");
                eq(game,JAR,scenario.equals("modified_managed")?"user-edited":"client1");
                if(Files.exists(game.resolve(NEW))||Files.exists(game.resolve(CFG)))
                    throw new AssertionError("Partial update after preflight failure");
            }
            eq(game,"saves/Test/level.dat","test-world");
            eq(game,"mods/user-extra.jar","third-party");
            eq(game,"options.txt","guiScale:5");
            System.out.println("PASS "+scenario);
        }
    }
    static void put(JsonObject object,String path,String old,String target){
        JsonObject entry=new JsonObject();
        entry.add("old",old==null?JsonNull.INSTANCE:new JsonPrimitive(old));
        entry.add("new",target==null?JsonNull.INSTANCE:new JsonPrimitive(target));
        object.add(path,entry);
    }
    static Path write(Path root,String name,String text)throws IOException{
        Path file=root.resolve(name);Files.createDirectories(file.getParent());Files.writeString(file,text);return file;
    }
    static void eq(Path root,String name,String expected)throws IOException{
        if(!Files.readString(root.resolve(name)).equals(expected))throw new AssertionError(name);
    }
}
