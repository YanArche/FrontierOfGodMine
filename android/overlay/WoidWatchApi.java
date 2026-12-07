package net.kdt.pojavlaunch;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONObject;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.List;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

public final class WoidWatchApi {
    public static final String ORIGIN="https://accounts.noboredgames.win";
    private static final String KEY="woidwatch-account-v1";
    private static final String COMMUNITY="https://raw.githubusercontent.com/YanArche/FrontierOfGodMine/main/launcher/community.json";

    private static synchronized SecretKey key()throws Exception{
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(store.containsAlias(KEY))return (SecretKey)store.getKey(KEY,null);
        KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());
        return generator.generateKey();
    }
    static void save(Context context,String token)throws Exception{
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
        String sealed=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(cipher.doFinal(token.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);
        if(!context.getSharedPreferences(KEY,0).edit().putString("session",sealed).commit())throw new IOException("Не удалось сохранить сессию.");
    }
    static void clear(Context context){context.getSharedPreferences(KEY,0).edit().remove("session").apply();}
    static boolean hasSession(Context context){
        return !context.getSharedPreferences(KEY,0).getString("session","").isEmpty();
    }
    static String token(Context context)throws Exception{
        String sealed=context.getSharedPreferences(KEY,0).getString("session","");
        if(sealed.isEmpty())return "";
        try{
            String[] parts=sealed.split(":",2);
            Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);
        }catch(Exception error){clear(context);throw new IOException("Сессия сброшена. Войдите снова.");}
    }
    static JSONObject request(String path,JSONObject body,String token)throws Exception{return fetch(ORIGIN+path,body,token);}
    private static JSONObject fetch(String url,JSONObject body,String token)throws Exception{
        HttpURLConnection connection=(HttpURLConnection)new URL(url).openConnection();
        connection.setConnectTimeout(4500);connection.setReadTimeout(5500);connection.setInstanceFollowRedirects(false);
        if(!token.isEmpty())connection.setRequestProperty("Authorization","Bearer "+token);
        try{
            if(body!=null){
                connection.setRequestMethod("POST");connection.setDoOutput(true);connection.setRequestProperty("Content-Type","application/json");
                try(OutputStream out=connection.getOutputStream()){out.write(body.toString().getBytes(StandardCharsets.UTF_8));}
            }
            int status=connection.getResponseCode();
            if(url.equals(ORIGIN+WoidWatchSocial.ROUTE)&&status==403)throw new IOException("Чат доступен только между друзьями.");
            if(url.equals(ORIGIN+WoidWatchSocial.ROUTE)&&status==404)throw new IOException("Игрок не найден.");
            if(status!=200)throw new IOException(status==401?"Сессия недействительна или неверный пароль.":status==503?"Служба VoidWatch ещё не запущена.":"VoidWatch вернул HTTP "+status+".");
            try(InputStream in=connection.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                int limit=url.equals(ORIGIN+WoidWatchSocial.ROUTE)&&body!=null&&
                    ("messages".equals(body.optString("op"))||"message".equals(body.optString("op")))
                    ?WoidWatchSocial.HISTORY_BYTES:131072;
                byte[] buffer=new byte[4096];
                for(int n;(n=in.read(buffer))!=-1;){if(out.size()+n>limit)throw new IOException("Слишком большой ответ.");out.write(buffer,0,n);}
                return new JSONObject(out.toString("UTF-8"));
            }
        }finally{connection.disconnect();}
    }
    static String community(Context context)throws Exception{
        String address=fetch(COMMUNITY,null,"").getString("address").trim();
        if(!address.isEmpty()){
            URI uri=new URI("tcp://"+address);
            if(uri.getHost()==null||uri.getPort()==0||uri.getPort()>65535||uri.getUserInfo()!=null||
                !uri.getPath().isEmpty()||uri.getQuery()!=null||uri.getFragment()!=null||address.endsWith(":"))
                throw new IOException("Некорректный адрес сообщества.");
        }
        context.getSharedPreferences(KEY,0).edit().putString("community",address).apply();
        return address;
    }
    public static net.kdt.pojavlaunch.value.MinecraftAccount launchAccount(Context context,File game,
        net.kdt.pojavlaunch.value.MinecraftAccount upstream,List<String> jvm)throws Exception{
        File root=new File(Tools.DIR_GAME_HOME,"WoidWatch/frontier-of-god");
        for(String key:new String[]{"WW_GAME_TICKET","WW_GAME_PROFILE","WW_COSMETICS"})android.system.Os.unsetenv(key);
        if(!root.getCanonicalFile().equals(game.getCanonicalFile()))return upstream;
        migratePack(context,game);
        String previous=context.getSharedPreferences(KEY,0).getString("community","");
        String address;
        try{address=community(context);}catch(Exception unavailable){
            address=context.getSharedPreferences(KEY,0).getString("community",null);
        }
        jvm.add("-Dwoidwatch.android=true");
        if(address!=null)jvm.add("-Dwoidwatch.community="+address);
        if(!previous.isEmpty())jvm.add("-Dwoidwatch.community.previous="+previous);
        String token=token(context);
        if(token.isEmpty()){
            if(upstream==null)throw new IOException("Войдите в VoidWatch или выберите аккаунт лаунчера.");
            return upstream;
        }
        JSONObject grant=request("/desktop/game-ticket",new JSONObject(),token);
        String profile=grant.getString("profile");
        String name=request("/me",null,token).getString("name");
        JSONObject cosmetics=request("/desktop/wardrobe/ticket",new JSONObject(),token);
        android.system.Os.setenv("WW_GAME_PROFILE",profile,true);
        android.system.Os.setenv("WW_GAME_TICKET",grant.getString("ticket"),true);
        android.system.Os.setenv("WW_COSMETICS",cosmetics.getString("ticket"),true);
        jvm.add("-Dminecraft.api.session.host="+ORIGIN);jvm.add("-Dminecraft.api.services.host="+ORIGIN);
        net.kdt.pojavlaunch.value.MinecraftAccount account=new net.kdt.pojavlaunch.value.MinecraftAccount();
        account.username=name;
        account.profileId=profile;
        return account;
    }

    static String[] quickPlay(android.app.Activity activity,File game,String[] args)throws IOException{
        String address=activity.getIntent().getStringExtra("woidwatch.server");
        if(address==null||!new File(Tools.DIR_GAME_HOME,"WoidWatch/frontier-of-god")
            .getCanonicalFile().equals(game.getCanonicalFile()))return args;
        if(!address.equals(activity.getSharedPreferences(KEY,0).getString("community","")))
            throw new IOException("Адрес сервера изменился. Откройте его заново из WoidWatch.");
        String[] result=java.util.Arrays.copyOf(args,args.length+2);
        result[args.length]="--quickPlayMultiplayer";
        result[args.length+1]=address;
        return result;
    }

    private static void migratePack(Context context,File game)throws IOException{
        java.nio.file.Path root=game.toPath();
        if(!java.nio.file.Files.isRegularFile(root.resolve("frontier-mobile.json")))return;
        java.nio.file.Path incompatible=root.resolve("mods/createbetterfps-1.21.1-1.1.5.jar");
        java.nio.file.Path backup=root.resolve("woidwatch-disabled");
        if(java.nio.file.Files.isRegularFile(incompatible)){
            java.nio.file.Files.createDirectories(backup);
            java.nio.file.Files.move(incompatible,backup.resolve(incompatible.getFileName()));
        }
        java.nio.file.Path mods=root.resolve("mods");
        java.nio.file.Path wardrobe=mods.resolve("woidwatch-wardrobe.jar");
        byte[] bundled;
        try(InputStream input=context.getAssets().open("woidwatch/woidwatch-wardrobe.jar");
            ByteArrayOutputStream data=new ByteArrayOutputStream()){
            byte[] buffer=new byte[4096];
            for(int n;(n=input.read(buffer))!=-1;)data.write(buffer,0,n);
            bundled=data.toByteArray();
        }
        if(java.nio.file.Files.isRegularFile(wardrobe)
            &&java.nio.file.Files.size(wardrobe)==bundled.length
            &&java.util.Arrays.equals(java.nio.file.Files.readAllBytes(wardrobe),bundled))return;
        java.nio.file.Files.createDirectories(mods);
        java.nio.file.Files.createDirectories(backup);
        java.nio.file.Path prior=backup.resolve("woidwatch-wardrobe-before-10000002.jar");
        if(java.nio.file.Files.isRegularFile(wardrobe)&&!java.nio.file.Files.exists(prior))
            java.nio.file.Files.copy(wardrobe,prior);
        java.nio.file.Path staging=java.nio.file.Files.createTempFile(mods,"wardrobe-",".tmp");
        try{
            java.nio.file.Files.write(staging,bundled);
            java.nio.file.Files.move(staging,wardrobe,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }finally{java.nio.file.Files.deleteIfExists(staging);}
    }
}
