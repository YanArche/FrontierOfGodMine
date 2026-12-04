import com.google.gson.*;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.security.*;
import java.time.Duration;
import java.util.*;
import java.util.function.Consumer;
import java.util.zip.*;

final class Pack {
    private static boolean retired(String key){
        return key.equals(RETIRED_GRAND_TELEPORT)
            ||key.matches("mods/(?i:essential[_-]).*\\.jar")
            ||key.matches("essential/Essential .*\\.jar(?:\\.meta)?");
    }
    private static final String RETIRED_GRAND_TELEPORT = "mods/GrandTeleport-NeoForge-1.21.1-neoforge-1.0.1.jar";
    static final String PROJECT = "YanArche/FrontierOfGodMine";
    static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(15)).build();
    final Path game, resources, state;
    final boolean server;
    final Consumer<String> log;
    Pack(Path game, Path resources, boolean server, Consumer<String> log) {
        this.game=game.toAbsolutePath().normalize(); this.resources=resources; this.server=server; this.log=log;
        this.state=this.game.resolve(".frontier");
    }
    static JsonObject read(Path p) throws IOException {return JsonParser.parseString(Files.readString(p)).getAsJsonObject();}
    static void move(Path a, Path b) throws IOException {
        Files.createDirectories(b.getParent());
        try {Files.move(a,b,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
        catch(AtomicMoveNotSupportedException e){Files.move(a,b,StandardCopyOption.REPLACE_EXISTING);}
    }
    static void write(Path p,String s) throws IOException {
        Files.createDirectories(p.getParent());Path tmp=Files.createTempFile(p.getParent(),"update-",".tmp");
        try{Files.writeString(tmp,s);move(tmp,p);}finally{Files.deleteIfExists(tmp);}
    }
    static String digest(Path p) throws Exception {
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(var in=new DigestInputStream(Files.newInputStream(p),md)){in.transferTo(OutputStream.nullOutputStream());}
        return HexFormat.of().formatHex(md.digest());
    }
    static void get(String url,Path target) throws Exception {
        var request=HttpRequest.newBuilder(URI.create(url)).header("User-Agent","FrontierOfGod-launcher").timeout(Duration.ofMinutes(10)).GET().build();
        var response=HTTP.send(request,HttpResponse.BodyHandlers.ofInputStream());
        try(var in=response.body()){
            if(response.statusCode()!=200)throw new IOException("HTTP "+response.statusCode()+" "+url);
            Files.copy(in,target,StandardCopyOption.REPLACE_EXISTING);
        }
    }
    static boolean managed(String key){
        return !key.contains("\\")&&!key.contains(":")&&!key.contains("..")&&
            (key.matches("mods/[^/]+\\.jar")||key.startsWith("config/")||key.startsWith("resourcepacks/")||
             key.startsWith("datapacks/")||key.startsWith("defaultconfigs/")||key.startsWith("shaderpacks/")||
             key.equals("options.txt")||key.matches("essential/[^/]+")||key.equals("CustomSkinLoader/CustomSkinLoader.json"));
    }
    static boolean personalProfileFile(String key){
        return key.equals("options.txt")||key.equals("config/DistantHorizons.toml")
            ||key.equals("config/simplerkeybinds.json")||key.equals("config/fzzy_config/keybinds.toml");
    }
    boolean preserveProfile(String key,Path target,JsonObject previous)throws Exception{
        if(!Files.exists(target,LinkOption.NOFOLLOW_LINKS))return false;
        if(personalProfileFile(key))return true;
        if(server||!key.startsWith("config/")||!Files.isRegularFile(target))return false;
        var entry=previous.get(key);
        if(entry==null||!entry.isJsonObject())return true;
        var sha=entry.getAsJsonObject().get("sha256");
        return sha==null||!sha.isJsonPrimitive()||!digest(target).equals(sha.getAsString());
    }
    static void seedClientProfile(String key,Path staged)throws IOException{
        if(key.equals("options.txt")){
            String source=Files.readString(staged);
            String mapping="key_key.simplerkeybinds.open:";
            String result=source.replaceAll("(?m)^"+java.util.regex.Pattern.quote(mapping)+"[^\\r\\n]*",mapping+"key.keyboard.j");
            if(result.lines().noneMatch(line->line.startsWith(mapping)))
                result+=(result.isEmpty()||result.endsWith("\n")?"":"\n")+mapping+"key.keyboard.j\n";
            if(result.lines().noneMatch(line->line.startsWith("key_key.push_to_talk:")))
                result+=(result.endsWith("\n")?"":"\n")+"key_key.push_to_talk:key.keyboard.left.alt\n";
            if(!result.equals(source))Files.writeString(staged,result);
        }else if(key.equals("config/DistantHorizons.toml")){
            String source=Files.readString(staged);
            String result=source.replaceAll("(?m)^(\\h*enableRendering\\h*=\\h*)true(?=\\h*(?:#|\\r?$))","$1false");
            if(!result.equals(source))Files.writeString(staged,result);
        }
    }
    Path safe(String key) throws IOException {
        if(!managed(key))throw new IOException("Недопустимый файл: "+key);
        Path p=game.resolve(key).normalize();
        if(!p.startsWith(game))throw new IOException(key);
        for(Path x=p;!x.equals(game);x=x.getParent())if(Files.isSymbolicLink(x))throw new IOException("Символическая ссылка: "+x);
        return p;
    }
    static void clean(Path p)throws IOException{
        if(!Files.exists(p))return;
        try(var paths=Files.walk(p)){for(Path f:paths.sorted(Comparator.reverseOrder()).toList())Files.delete(f);}
    }
    void recover(Path tx)throws IOException{
        Path journal=tx.resolve("journal.json");
        if(Files.exists(journal)){
            var actions=read(journal);
            for(String key:actions.keySet()){
                Path to=safe(key),backup=tx.resolve("old").resolve(key);
                if(actions.get(key).getAsBoolean()){
                    if(Files.exists(backup))move(backup,to);
                }else Files.deleteIfExists(to);
            }
        }
        clean(tx);
    }
    void update(boolean offline)throws Exception{
        Files.createDirectories(state);
        Path tx=state.resolve("transaction"),current=state.resolve("index.json"),seed=resources.resolve("index.json");
        recover(tx);Files.createDirectories(tx);
        Path next=tx.resolve("index.json");
        String raw=null;
        if(!offline){
            String pinned=System.getenv("FRONTIER_PACK_REVISION");
            if(pinned!=null&&!pinned.matches("[0-9a-f]{40}"))
                throw new IOException("FRONTIER_PACK_REVISION должен содержать полный SHA коммита Git.");
            try{
                String commit=pinned;
                if(commit==null){
                    Path ref=tx.resolve("ref");
                    get("https://api.github.com/repos/"+PROJECT+"/commits/main",ref);
                    commit=read(ref).get("sha").getAsString();
                    if(!commit.matches("[0-9a-f]{40}"))throw new IOException("Git revision");
                }
                raw="https://raw.githubusercontent.com/"+PROJECT+"/"+commit+"/";
                get(raw+"pack/index.json",next);
            }catch(Exception e){
                if(pinned!=null)throw new IOException("Не удалось получить индекс выбранного коммита "+pinned,e);
                log.accept("Канал обновления недоступен. "+e.getMessage());
                raw=null;
            }
        }
        if(raw==null)Files.copy(Files.exists(current)?current:seed,next,StandardCopyOption.REPLACE_EXISTING);
        JsonObject index=read(next);
        if(index.get("format").getAsInt()!=1 || !index.get("neoforge").getAsString().equals("21.1.267"))throw new IOException("Требуется новая версия приложения.");
        JsonObject files=index.getAsJsonObject("files"),old=Files.exists(current)?read(current).getAsJsonObject("files"):new JsonObject();
        JsonObject seeds=read(seed).getAsJsonObject("files"),changes=new JsonObject();
        // Old desktop archives may still seed this incompatible JAR, even without a cached index.
        var retiredKeys=new java.util.HashSet<String>();
        retiredKeys.add(RETIRED_GRAND_TELEPORT);
        for(String directory:new String[]{"mods","essential"}){
            Path folder=game.resolve(directory);
            if(Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS))try(var contents=Files.list(folder)){
                contents.filter(Files::isRegularFile).map(path->directory+"/"+path.getFileName())
                    .filter(Pack::retired).forEach(retiredKeys::add);
            }
        }
        files.keySet().removeIf(Pack::retired);
        write(next,JSON.toJson(index));
        for(String retired:retiredKeys)if(Files.isRegularFile(safe(retired)))changes.addProperty(retired,true);
        Path override=tx.resolve("overrides.zip"); ZipFile extras=null;
        try(var bundle=new ZipFile(resources.resolve("payload.zip").toFile())){
            for(var pair:files.entrySet()){
                String key=pair.getKey();var item=pair.getValue().getAsJsonObject();
                if(server&&!item.get("server").getAsBoolean())continue;
                Path target=safe(key);
                if(preserveProfile(key,target,old))continue;
                String hash=item.get("sha256").getAsString();
                if(Files.isRegularFile(target)&&digest(target).equals(hash))continue;
                log.accept("Обновление: "+key);
                Path staged=tx.resolve("new").resolve(key);Files.createDirectories(staged.getParent());
                var local=bundle.getEntry(key);
                if(local!=null&&seeds.has(key)&&seeds.getAsJsonObject(key).get("sha256").getAsString().equals(hash)){
                    try(var in=bundle.getInputStream(local)){Files.copy(in,staged);}
                }else if(raw==null)throw new IOException("Для восстановления "+key+" нужен интернет.");
                else if(item.has("url"))get(item.get("url").getAsString(),staged);
                else if(item.has("repo"))get(raw+item.get("repo").getAsString().replace(" ","%20"),staged);
                else{
                    if(extras==null){get(raw+"pack/overrides.zip",override);if(!digest(override).equals(index.get("overrides").getAsString()))throw new IOException("Хеш ресурсов");extras=new ZipFile(override.toFile());}
                    try(var in=extras.getInputStream(extras.getEntry(key))){Files.copy(in,staged);}
                }
                if(!digest(staged).equals(hash))throw new IOException("Хеш не совпал: "+key);
                if(!server&&!Files.exists(target))seedClientProfile(key,staged);
                changes.addProperty(key,Files.exists(target));
            }
        }finally{if(extras!=null)extras.close();}
        for(String key:old.keySet()){
            boolean removed=!files.has(key)||(server&&!files.getAsJsonObject(key).get("server").getAsBoolean());
            if(removed&&key.startsWith("mods/")&&Files.exists(safe(key)))changes.addProperty(key,true);
        }
        write(tx.resolve("journal.json"),JSON.toJson(changes));
        try{
            for(String key:changes.keySet()){
                Path target=safe(key),stage=tx.resolve("new").resolve(key);
                if(Files.exists(target))move(target,tx.resolve("old").resolve(key));
                if(Files.exists(stage))move(stage,target);
            }
            // Removing the journal commits the file set; a stale index is safe to replay.
            Files.delete(tx.resolve("journal.json"));move(next,current);
        }catch(Exception e){recover(tx);throw e;}
        clean(tx);log.accept("Файлы сборки проверены.");
    }
}
