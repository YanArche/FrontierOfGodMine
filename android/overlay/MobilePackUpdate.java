package net.kdt.pojavlaunch;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.regex.Pattern;

final class MobilePackUpdate {
    static final String MANIFEST="frontier-mobile.json";
    private static final Pattern SHA=Pattern.compile("[a-f0-9]{64}");
    private static final Pattern MOD=Pattern.compile("mods/[a-zA-Z0-9_.+\\-]+[.]jar");
    private static final Set<String> CONFIGS=Collections.singleton("config/zombifiedplayer-server.toml");
    private MobilePackUpdate(){}

    static JsonObject json(Path file)throws IOException{
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||Files.size(file)>1048576)
            throw new IOException("Missing or invalid pack manifest");
        try{return JsonParser.parseString(new String(Files.readAllBytes(file),StandardCharsets.UTF_8)).getAsJsonObject();}
        catch(RuntimeException e){throw new IOException("Invalid pack manifest",e);}
    }

    static String revision(JsonObject data){
        if(!data.has("sourceRevision"))return "";
        return data.get("sourceRevision").getAsString();
    }

    static String hash(Path path)throws IOException{
        try{
            MessageDigest digest=MessageDigest.getInstance("SHA-256");
            byte[] buf=new byte[65536];
            try(InputStream input=Files.newInputStream(path)){
                for(int n;(n=input.read(buf))!=-1;)digest.update(buf,0,n);
            }
            byte[] raw=digest.digest();
            char[] hex="0123456789abcdef".toCharArray(), output=new char[raw.length*2];
            for(int i=0;i<raw.length;i++){
                output[i*2]=hex[(raw[i]&255)>>>4];
                output[i*2+1]=hex[raw[i]&15];
            }
            return new String(output);
        }catch(NoSuchAlgorithmException e){throw new IOException("SHA-256 unavailable",e);}
    }

    private static boolean present(Path file){
        return Files.exists(file,LinkOption.NOFOLLOW_LINKS);
    }
    private static void mustMatch(Path file,String expected)throws IOException{
        if(!Files.isRegularFile(file,LinkOption.NOFOLLOW_LINKS)||!hash(file).equals(expected))
            throw new IOException("Modified or invalid pack file: "+file.getFileName());
    }
    private static void move(Path from,Path to)throws IOException{
        try{Files.move(from,to,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
        catch(AtomicMoveNotSupportedException local){Files.move(from,to,StandardCopyOption.REPLACE_EXISTING);}
    }
    private static final class Change {
        final Path from,to; Path backup; final boolean existed;
        Change(Path from,Path to,boolean existed){this.from=from;this.to=to;this.existed=existed;}
    }

    static void update(Path game,Path staging)throws IOException{
        Path oldMarker=game.resolve(MANIFEST),newMarker=staging.resolve(MANIFEST);
        JsonObject prior=json(oldMarker), next=json(newMarker);
        if(!"frontier-of-god".equals(prior.get("id").getAsString())||
           !"frontier-of-god".equals(next.get("id").getAsString())||
           next.get("format").getAsInt()!=2||!revision(next).matches("[a-f0-9]{40}"))
            throw new IOException("Unknown Frontier profile version");
        if(revision(prior).equals(revision(next)))return;
        String installedRevision=revision(prior);
        JsonObject updates=next.getAsJsonObject("managedUpdates");
        if(next.has("upgradePlans")){
            JsonObject plans=next.getAsJsonObject("upgradePlans");
            if(plans==null||plans.size()<1||plans.size()>8||!installedRevision.matches("[a-f0-9]{40}")||
               !plans.has(installedRevision)||!plans.get(installedRevision).isJsonObject())
                throw new IOException("No verified update path from installed pack");
            updates=plans.getAsJsonObject(installedRevision);
        }else if(!installedRevision.isEmpty()){
            String base=next.has("baseRevision")?next.get("baseRevision").getAsString():"";
            if(!base.matches("[a-f0-9]{40}")||!installedRevision.equals(base))
                throw new IOException("No safe upgrade from installed pack revision");
        }
        if(updates==null||updates.size()<1||updates.size()>160)throw new IOException("Invalid pack update list");
        if(Files.isSymbolicLink(game))throw new IOException("Invalid profile folder");
        List<Change> pending=new ArrayList<>();
        for(Map.Entry<String,com.google.gson.JsonElement> entry:updates.entrySet()){
            String path=entry.getKey();
            if(!MOD.matcher(path).matches()&&!CONFIGS.contains(path))throw new IOException("Refusing to overwrite "+path);
            Path from=staging.resolve(path), to=game.resolve(path);
            if(Files.isSymbolicLink(to.getParent()))throw new IOException("Invalid pack subfolder");
            JsonObject spec=entry.getValue().getAsJsonObject();
            String old=spec.get("old").isJsonNull()?null:spec.get("old").getAsString();
            String want=spec.get("new").isJsonNull()?null:spec.get("new").getAsString();
            String alternate=spec.has("oldAlso") ? spec.get("oldAlso").getAsString() : "";
            if(!alternate.isEmpty()&&(!path.equals("mods/woidwatch-wardrobe.jar")||!SHA.matcher(alternate).matches()))
                throw new IOException("Unexpected legacy alternate: "+path);
            if((want!=null&&!SHA.matcher(want).matches())||(old!=null&&!SHA.matcher(old).matches()))
                throw new IOException("Invalid SHA in pack update");
            boolean exists=present(to);
            if(want==null){
                if(old==null||!path.startsWith("mods/GrandTeleport-"))
                    throw new IOException("Unexpected managed removal: "+path);
                if(exists){mustMatch(to,old);pending.add(new Change(null,to,true));}
                continue;
            }
            mustMatch(from,want);
            if(exists){
                if(Files.isRegularFile(to,LinkOption.NOFOLLOW_LINKS)&&hash(to).equals(want))continue;
                if(old==null)throw new IOException("A user file blocks the pack update: "+path);
                if(!Files.isRegularFile(to,LinkOption.NOFOLLOW_LINKS))
                    throw new IOException("Invalid managed pack file: "+path);
                String actual=hash(to);
                if(!actual.equals(old)&&!actual.equals(alternate))
                    throw new IOException("Modified managed pack file: "+path);
            }
            if(!exists&&path.startsWith("mods/ZombifiedPlayer-")&&Files.isDirectory(to.getParent())){
                try(DirectoryStream<Path> mods=Files.newDirectoryStream(to.getParent())){
                    for(Path candidate:mods)if(candidate.getFileName().toString().toLowerCase(Locale.ROOT).startsWith("zombifiedplayer-"))
                        throw new IOException("Remove the other Zombified Player version before updating");
                }
            }
            pending.add(new Change(from,to,exists));
        }
        // Verify all targets before changing any; change the revision marker only after the remaining files.
        pending.add(new Change(newMarker,oldMarker,true));
        Path backup=Files.createTempDirectory(staging,"rollback-");
        for(int i=0;i<pending.size();i++){
            Change change=pending.get(i);
            if(change.existed){
                change.backup=backup.resolve(Integer.toString(i));
                Files.copy(change.to,change.backup);
            }
        }
        List<Change> done=new ArrayList<>();
        try{
            for(Change change:pending){
                Files.createDirectories(change.to.getParent());
                if(change.from==null)Files.delete(change.to);
                else move(change.from,change.to);
                done.add(change);
            }
        }catch(IOException failure){
            Collections.reverse(done);
            for(Change change:done)try{
                if(change.existed)move(change.backup,change.to);
                else Files.deleteIfExists(change.to);
            }catch(IOException restore){failure.addSuppressed(restore);}
            throw failure;
        }
    }
}
