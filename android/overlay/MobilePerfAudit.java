package net.kdt.pojavlaunch;

import android.content.Context;
import android.util.Log;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Locale;

final class MobilePerfAudit {
    private static final String TAG="WoidWatchPerf";
    static final String SODIUM="sodium-neoforge-0.8.13+mc1.21.1.jar";
    static final String SHA="575d187b15328d7bddd8a9b1bee64333c22c14735f5780ec49eac0cd5503c08d";
    private MobilePerfAudit() {}

    static void beforeLaunch(Context context, Path game) {
        if (!context.getPackageName().endsWith(".debug")) return;
        try {
            Path command=context.getFilesDir().toPath().resolve("woidwatch-bench-mode");
            String mode=Files.isRegularFile(command, LinkOption.NOFOLLOW_LINKS) && Files.size(command)<=24
                ? new String(Files.readAllBytes(command), StandardCharsets.US_ASCII).trim() : "audit";
            Path graphics=context.getFilesDir().toPath().resolve("woidwatch-graphics-mode");
            if (Files.isRegularFile(graphics, LinkOption.NOFOLLOW_LINKS) && Files.size(graphics)<=24) {
                String preset=new String(Files.readAllBytes(graphics), StandardCharsets.US_ASCII).trim();
                if (preset.equals("lights")) preset="light";
                if (preset.equals("light") || preset.equals("geometry") || preset.equals("light+geometry") || preset.equals("restore")) {
                    int changes=MobileGraphicsProbe.run(game,context.getFilesDir().toPath(),preset);
                    Files.delete(graphics);
                    Log.i(TAG,"graphics test mode="+preset+" changedKeys="+changes);
                }
            }
            Path mods=game.resolve("mods");
            if (!Files.isDirectory(mods,LinkOption.NOFOLLOW_LINKS) || Files.isSymbolicLink(game)) return;
            Path sodium=mods.resolve(SODIUM);
            boolean exact=Files.isRegularFile(sodium,LinkOption.NOFOLLOW_LINKS);
            boolean matching=exact && Files.size(sodium)<=8*1024*1024 && SHA.equals(MobilePackUpdate.hash(sodium));
            boolean alternate=false;
            try(DirectoryStream<Path> files=Files.newDirectoryStream(mods)) {
                for(Path f:files) {
                    String n=f.getFileName().toString().toLowerCase(Locale.ROOT);
                    if(n.startsWith("sodium-")&&n.endsWith(".jar")&&!f.equals(sodium)) alternate=true;
                }
            }
            Log.i(TAG,"sodium exact="+matching+" pathPresent="+exact+" alternate="+alternate);
            if ("repair".equals(mode) && !Files.exists(sodium,LinkOption.NOFOLLOW_LINKS) && !alternate) {
                Path temp=Files.createTempFile(mods,".ww-sodium-",".pending");
                try (InputStream input=context.getAssets().open("woidwatch/perf/"+SODIUM)) {
                    Files.copy(input,temp,StandardCopyOption.REPLACE_EXISTING);
                    if(!SHA.equals(MobilePackUpdate.hash(temp)))throw new IOException("Sodium hash mismatch");
                    if(!Files.exists(sodium,LinkOption.NOFOLLOW_LINKS))Files.move(temp,sodium);
                    Log.i(TAG,"sodium restored="+Files.isRegularFile(sodium,LinkOption.NOFOLLOW_LINKS));
                } finally {Files.deleteIfExists(temp);}
            }
        } catch (IOException|RuntimeException e) {
            Log.w(TAG,"Could not inspect optimization profile: "+e.getClass().getSimpleName());
        }
    }
}
