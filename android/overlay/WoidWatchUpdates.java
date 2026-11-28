package net.kdt.pojavlaunch;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import androidx.core.content.FileProvider;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.util.Arrays;
import java.util.Base64;
import javax.net.ssl.HttpsURLConnection;

final class WoidWatchUpdates {
    private static final String REPOSITORY="YanArche/FrontierOfGodMine";
    private static final String CHANNEL="https://raw.githubusercontent.com/"+REPOSITORY+"/main/android/stable.json";
    private static final long MAX_APK=2L*1024*1024*1024;

    static File stage(LauncherActivity activity)throws Exception{
        byte[] metadata;
        HttpsURLConnection channel=open(new URL(CHANNEL));
        try{
            if(channel.getResponseCode()==404)return null;
            if(channel.getResponseCode()!=200)throw new IOException("Канал обновлений недоступен.");
            try(java.io.InputStream input=channel.getInputStream()){
                java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
                byte[] buffer=new byte[4096];
                for(int n;(n=input.read(buffer))!=-1;){
                    if(bytes.size()+n>16384)throw new IOException("Слишком большой манифест обновления.");
                    bytes.write(buffer,0,n);
                }
                metadata=bytes.toByteArray();
            }
        }finally{channel.disconnect();}
        JSONObject envelope=new JSONObject(new String(metadata,StandardCharsets.UTF_8));
        byte[] manifest=Base64.getDecoder().decode(envelope.getString("manifest"));
        Signature signature=Signature.getInstance("SHA256withRSA");
        try(java.io.InputStream cert=activity.getAssets().open("woidwatch/release.cer")){
            signature.initVerify(CertificateFactory.getInstance("X.509").generateCertificate(cert));
        }
        signature.update(manifest);
        if(!signature.verify(Base64.getDecoder().decode(envelope.getString("signature"))))
            throw new IOException("Подпись манифеста обновления недействительна.");
        JSONObject release=new JSONObject(new String(manifest,StandardCharsets.UTF_8));
        int version=release.getInt("build");
        long size=release.getLong("bytes");
        String hash=release.getString("sha256");
        if(!"woidwatch-android".equals(release.getString("product"))||
            !activity.getPackageName().equals(release.getString("package"))||
            size<1||size>MAX_APK||version<1||!hash.matches("[a-f0-9]{64}"))
            throw new IOException("Некорректный манифест обновления.");
        PackageManager pm=activity.getPackageManager();
        PackageInfo current=pm.getPackageInfo(activity.getPackageName(),signingFlags());
        if(version<=version(current))return null;
        java.nio.file.Path directory=new File(activity.getCacheDir(),"woidwatch-updates").toPath();
        Files.createDirectories(directory);
        java.nio.file.Path target=directory.resolve("WoidWatch.apk");
        java.nio.file.Path staging=Files.createTempFile(directory,"download-",".apk");
        try{
            URL source=new URL("https://github.com/"+REPOSITORY+"/releases/download/android-v"+version+"/WoidWatch.apk");
            byte[] digest=download(source,staging,size);
            StringBuilder hex=new StringBuilder(64);
            for(byte b:digest)hex.append(String.format(java.util.Locale.ROOT,"%02x",b&255));
            if(!hash.contentEquals(hex))throw new IOException("Контрольная сумма APK не совпала.");
            PackageInfo candidate=pm.getPackageArchiveInfo(staging.toString(),signingFlags());
            android.content.pm.Signature[] trusted=signers(current);
            if(candidate==null||!current.packageName.equals(candidate.packageName)||version(candidate)!=version||
                trusted==null||trusted.length==0||!Arrays.equals(trusted,signers(candidate)))
                throw new IOException("APK подписан другим ключом или имеет неверную версию.");
            Files.move(staging,target,StandardCopyOption.REPLACE_EXISTING);
            return target.toFile();
        }finally{Files.deleteIfExists(staging);}
    }

    private static int signingFlags(){
        return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;
    }
    private static long version(PackageInfo info){
        return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
    }
    private static android.content.pm.Signature[] signers(PackageInfo info){
        return Build.VERSION.SDK_INT>=28&&info.signingInfo!=null?info.signingInfo.getApkContentsSigners():info.signatures;
    }
    private static HttpsURLConnection open(URL url)throws IOException{
        HttpsURLConnection result=(HttpsURLConnection)url.openConnection();
        result.setConnectTimeout(8000);
        result.setReadTimeout(20000);
        result.setInstanceFollowRedirects(false);
        return result;
    }
    private static byte[] download(URL url,java.nio.file.Path file,long size)throws Exception{
        MessageDigest hash=MessageDigest.getInstance("SHA-256");
        for(int redirect=0;redirect<4;redirect++){
            HttpsURLConnection connection=open(url);
            try{
                int code=connection.getResponseCode();
                if(code==301||code==302||code==303||code==307||code==308){
                    String location=connection.getHeaderField("Location");
                    if(location==null)throw new IOException("Не указан адрес загрузки APK.");
                    url=new URL(url,location);
                    if(!"https".equals(url.getProtocol())||
                        !java.util.Arrays.asList("github.com","release-assets.githubusercontent.com","objects.githubusercontent.com").contains(url.getHost()))
                        throw new IOException("Недопустимый адрес загрузки APK.");
                    continue;
                }
                if(code!=200)throw new IOException("Не удалось скачать APK обновления.");
                long count=0;
                try(java.io.InputStream input=connection.getInputStream();java.io.OutputStream output=Files.newOutputStream(file)){
                    byte[] buffer=new byte[65536];
                    for(int n;(n=input.read(buffer))!=-1;){
                        count+=n;
                        if(count>size)throw new IOException("Размер APK превышает заявленный.");
                        hash.update(buffer,0,n);
                        output.write(buffer,0,n);
                    }
                }
                if(count!=size)throw new IOException("APK загружен не целиком.");
                return hash.digest();
            }finally{connection.disconnect();}
        }
        throw new IOException("Слишком много перенаправлений при загрузке APK.");
    }
    static boolean install(LauncherActivity activity,File file){
        if(!activity.getPackageManager().canRequestPackageInstalls()){
            activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+activity.getPackageName())));
            return false;
        }
        Uri apk=FileProvider.getUriForFile(activity,activity.getPackageName()+".updates",file);
        activity.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(apk,"application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
        return true;
    }
}
