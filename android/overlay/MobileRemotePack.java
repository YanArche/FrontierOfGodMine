package net.kdt.pojavlaunch;

import com.google.gson.JsonObject;
import com.google.gson.JsonElement;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntConsumer;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/** Fetch exact upstream mod files, rather than bundling third-party mods into the APK. */
final class MobileRemotePack {
    private static final String REPO = "/YanArche/FrontierOfGodMine/95f4caf86f17e74e18ffd61d3470443d7e3b9fa6/";
    private static final Pattern FILE = Pattern.compile("mods/[a-zA-Z0-9_.+\\-]+[.]jar");
    private static final Pattern HASH = Pattern.compile("[a-f0-9]{64}");
    private static final long FILE_LIMIT = 256L * 1024 * 1024;
    private static final long TOTAL_LIMIT = 2L * 1024 * 1024 * 1024;
    private static final Set<String> HOSTS = new HashSet<>(Arrays.asList(
            "cdn.modrinth.com", "edge.forgecdn.net", "mediafilez.forgecdn.net"));
    private MobileRemotePack() {}

    static boolean allowed(URL u) {
        String host=u.getHost().toLowerCase(Locale.ROOT), path=u.getPath();
        if (!"https".equals(u.getProtocol()) || !(-1==u.getPort() || u.getPort()==443)
            || u.getUserInfo()!=null || u.getQuery()!=null || u.getRef()!=null || path.contains("..")) return false;
        if ("raw.githubusercontent.com".equals(host)) return path.startsWith(REPO) &&
            (path.startsWith(REPO+"pack/vendor/") || path.startsWith(REPO+"launcher/")) && path.endsWith(".jar");
        return HOSTS.contains(host) && !path.isEmpty() && path.startsWith("/");
    }

    private static final class Download {
        final URL url; final Path target; final long bytes; final String hash;
        Download(URL url, Path target, long bytes, String hash) {
            this.url=url; this.target=target; this.bytes=bytes; this.hash=hash;
        }
    }

    static void install(Path stage, String prior, IntConsumer progress) throws IOException {
        JsonObject marker=MobilePackUpdate.json(stage.resolve(MobilePackUpdate.MANIFEST));
        if(!marker.has("remoteMods"))return;
        if(!"frontier-of-god".equals(marker.get("id").getAsString())
             || marker.get("format").getAsInt()!=2)throw new IOException("Unknown remote Frontier format");
        JsonObject remote=marker.getAsJsonObject("remoteMods");
        if(remote.size()<1 || remote.size()>250)throw new IOException("Wrong remote mod count");
        JsonObject updates=null;
        if(prior!=null){
            JsonObject plans=marker.getAsJsonObject("upgradePlans");
            if(plans==null||!plans.has(prior)||!plans.get(prior).isJsonObject())
                throw new IOException("Нельзя безопасно обновить эту версию Frontier.");
            updates=plans.getAsJsonObject(prior);
        }
        List<Download> pending=new ArrayList<>();
        long total=0;
        for(Map.Entry<String,JsonElement> e:remote.entrySet()){
            String name=e.getKey();
            if(!FILE.matcher(name).matches())throw new IOException("Invalid download destination");
            if(updates!=null&&!updates.has(name))continue;
            JsonObject item=e.getValue().getAsJsonObject();
            String hash=item.get("sha256").getAsString();
            long bytes=item.get("bytes").getAsLong();
            URL url=new URL(item.get("url").getAsString());
            Path target=stage.resolve(name);
            if(!allowed(url)||!HASH.matcher(hash).matches()||bytes<1||bytes>FILE_LIMIT
                  ||Files.exists(target,LinkOption.NOFOLLOW_LINKS)||Files.isSymbolicLink(target.getParent()))
                throw new IOException("Invalid download specification for "+target.getFileName());
            total+=bytes;
            if(total>TOTAL_LIMIT)throw new IOException("Pack download exceeds limit");
            pending.add(new Download(url,target,bytes,hash));
        }
        if(pending.isEmpty())return;
        Files.createDirectories(stage.resolve("mods"));
        ExecutorService workers=Executors.newFixedThreadPool(Math.min(pending.size(),4));
        CompletionService<Void> complete=new ExecutorCompletionService<>(workers);
        try {
            for(Download request:pending)complete.submit(()->{fetch(request);return null;});
            for(int i=1;i<=pending.size();i++){
                complete.take().get();
                progress.accept((i*100)/pending.size());
            }
        } catch(InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Загрузка сборки прервана.",interrupted);
        } catch(ExecutionException failed) {
            throw new IOException(failed.getCause().getMessage(),failed.getCause());
        } finally {
            workers.shutdownNow();
            try {workers.awaitTermination(25,TimeUnit.SECONDS);}
            catch(InterruptedException interrupted){Thread.currentThread().interrupt();}
        }
    }

    private static void fetch(Download d) throws IOException {
        Path tmp=Files.createTempFile(d.target.getParent(),".frontier-download-",".part");
        try {
            URL url=d.url;
            for(int redirect=0;redirect<4;redirect++){
                if(!allowed(url))throw new IOException("Unsupported mod download origin");
                HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(12000);
                c.setReadTimeout(18000);
                c.setRequestProperty("User-Agent","WoidWatch-Android");
                try{
                    int code=c.getResponseCode();
                    if(code==301||code==302||code==303||code==307||code==308){
                        String location=c.getHeaderField("Location");
                        if(location==null)throw new IOException("Empty mod redirect");
                        url=new URL(url,location);
                        continue;
                    }
                    if(code!=200)throw new IOException("Не удалось скачать "+d.target.getFileName()+" (HTTP "+code+").");
                    long count=0;
                    try(InputStream in=c.getInputStream();OutputStream out=Files.newOutputStream(tmp)){
                        byte[] buffer=new byte[65536];
                        for(int n;(n=in.read(buffer))!=-1;){
                            if(Thread.currentThread().isInterrupted())throw new IOException("Загрузка прервана.");
                            count+=n;
                            if(count>d.bytes)throw new IOException("Размер мода превышает заявленный.");
                            out.write(buffer,0,n);
                        }
                    }
                    if(count!=d.bytes||!d.hash.equals(MobilePackUpdate.hash(tmp)))
                        throw new IOException("Контрольная сумма мода не совпала: "+d.target.getFileName());
                    Files.move(tmp,d.target);
                    return;
                }finally{c.disconnect();}
            }
            throw new IOException("Слишком много перенаправлений.");
        }finally{Files.deleteIfExists(tmp);}
    }
}
