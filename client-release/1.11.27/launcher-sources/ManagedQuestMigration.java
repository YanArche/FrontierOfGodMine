import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Consumer;

/** Complete, backed-up migration of managed quest definitions, never player progress. */
final class ManagedQuestMigration {
    private static final String PREFIX="config/ftbquests/quests/";
    private static String hash(byte[] bytes)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));}
    private static byte[] resource(String name)throws IOException {
        try(var in=ManagedQuestMigration.class.getResourceAsStream("/managed-quests/"+name)){
            if(in==null)throw new IOException("Отсутствует определение квеста обновления: "+name);
            byte[] data=in.readNBytes(1024*1024+1);if(data.length>1024*1024)throw new IOException("Слишком большой файл квестов");return data;
        }
    }
    private static Path safe(Path root,String relative)throws IOException{
        Path target=root.resolve(relative).normalize();if(!target.startsWith(root)||target.equals(root))throw new IOException("Недопустимый путь квестов");
        for(Path at=target;at!=null&&!at.equals(root);at=at.getParent())
            if(Files.isSymbolicLink(at)||(Files.exists(at,LinkOption.NOFOLLOW_LINKS)&&!at.toRealPath().startsWith(root)))throw new IOException("Ссылка за пределами сборки квестов");
        return target;
    }
    private static byte[] current(Path f)throws IOException{
        if(!Files.exists(f,LinkOption.NOFOLLOW_LINKS))return null;
        if(!Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS)||Files.size(f)>1024*1024)throw new IOException("Неверный файл квестов: "+f.getFileName());
        return Files.readAllBytes(f);
    }
    private static void writeAtomic(Path root,Path dest,byte[] bytes)throws IOException{
        Files.createDirectories(dest.getParent());if(!dest.getParent().toRealPath().startsWith(root))throw new IOException("Путь записи квестов выходит за пределы сборки");
        Path tmp=Files.createTempFile(dest.getParent(),"quest-migration-",".tmp");
        try{Files.write(tmp,bytes);Pack.move(tmp,dest);}finally{Files.deleteIfExists(tmp);}
    }
    private static void backup(Path root,Path dest,byte[] data)throws IOException{
        Files.createDirectories(dest.getParent());if(!dest.getParent().toRealPath().startsWith(root))throw new IOException("Недопустимая папка резервных копий квестов");
        if(Files.exists(dest,LinkOption.NOFOLLOW_LINKS)){
            if(!Files.isRegularFile(dest,LinkOption.NOFOLLOW_LINKS)||!Arrays.equals(data,Files.readAllBytes(dest)))throw new IOException("Существующая резервная копия квестов не совпадает");return;
        }
        Path tmp=Files.createTempFile(dest.getParent(),"quest-backup-",".tmp");
        try{Files.write(tmp,data);Files.move(tmp,dest,StandardCopyOption.ATOMIC_MOVE);}finally{Files.deleteIfExists(tmp);}
    }
    static void apply(Path game,Consumer<String> log)throws Exception {
        Path root=game.toRealPath(),index=safe(root,".frontier/index.json");if(!Files.isRegularFile(index,LinkOption.NOFOLLOW_LINKS))return;
        byte[] manifestBytes=resource("manifest.json");String revision=hash(manifestBytes);
        var manifest=JsonParser.parseString(new String(manifestBytes,StandardCharsets.UTF_8)).getAsJsonObject();if(manifest.size()!=17)throw new IOException("Неполный комплект квестов");
        var active=Pack.read(index).getAsJsonObject("files");if(active==null)return;
        // The signed launcher only migrates when the complete currently installed pack expects the exact target revision.
        for(var e:manifest.entrySet()){
            String key=e.getKey();if(!key.matches("config/ftbquests/quests/(?:chapters/[a-z0-9_]+|lang/(?:en_us|ru_ru))\\.snbt"))throw new IOException("Недопустимое определение квестов");
            var entry=active.getAsJsonObject(key);if(entry==null||!entry.has("sha256")||!entry.get("sha256").getAsString().equals(e.getValue().getAsString()))return;
        }
        Path marker=safe(root,".frontier/managed-quest-revision");byte[] markerBytes=current(marker);
        if(markerBytes!=null&&new String(markerBytes,StandardCharsets.US_ASCII).strip().equals(revision))return;
        Map<String,byte[]> before=new TreeMap<>(),desired=new TreeMap<>();Map<String,Path> targets=new TreeMap<>();JsonObject oldHashes=new JsonObject();List<String> changed=new ArrayList<>();
        for(var e:manifest.entrySet()){
            String key=e.getKey();byte[] exact=resource(key.substring(PREFIX.length()));if(!hash(exact).equals(e.getValue().getAsString()))throw new IOException("Неверная контрольная сумма квестов: "+key);
            Path target=safe(root,key);byte[] old=current(target);before.put(key,old);desired.put(key,exact);targets.put(key,target);
            oldHashes.addProperty(key,old==null?"MISSING":hash(old));if(!Arrays.equals(old,exact))changed.add(key);
        }
        if(changed.isEmpty()){writeAtomic(root,marker,(revision+"\n").getBytes(StandardCharsets.US_ASCII));return;}
        String backupId=hash(Pack.JSON.toJson(oldHashes).getBytes(StandardCharsets.UTF_8));String backupBase=".frontier/profile-backups/quests-"+backupId+"/";
        for(var e:before.entrySet())if(e.getValue()!=null)backup(root,safe(root,backupBase+e.getKey().substring(PREFIX.length())),e.getValue());
        backup(root,safe(root,backupBase+"manifest.json"),Pack.JSON.toJson(oldHashes).getBytes(StandardCharsets.UTF_8));
        List<String> installed=new ArrayList<>();
        try{
            for(String key:changed){Path f=safe(root,key);if(!Arrays.equals(current(f),before.get(key)))throw new IOException("Определение квеста изменилось во время подготовки");writeAtomic(root,f,desired.get(key));installed.add(key);}
            for(var e:desired.entrySet())if(!Arrays.equals(current(safe(root,e.getKey())),e.getValue()))throw new IOException("Неполная миграция квестов");
            writeAtomic(root,marker,(revision+"\n").getBytes(StandardCharsets.US_ASCII));
        }catch(Exception failure){
            Collections.reverse(installed);
            for(String key:installed)try{Path f=safe(root,key);byte[] old=before.get(key);if(!Arrays.equals(current(f),desired.get(key)))throw new IOException("Файл изменился после обновления");if(old==null)Files.deleteIfExists(f);else writeAtomic(root,f,old);}catch(Exception rollback){failure.addSuppressed(rollback);}
            throw failure;
        }
        log.accept("Обновлены определения квестов Frontier; прежние файлы сохранены в резервной копии. Миры и прогресс игроков не изменены.");
    }
}
