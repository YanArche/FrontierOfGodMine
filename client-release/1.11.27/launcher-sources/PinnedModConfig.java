import java.io.IOException;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.function.Consumer;
import java.util.regex.*;

/** Updating the individual DH JAR outside the signed pack would break its pinned mod set. */
final class PinnedModConfig {
    private static final String CONFIG="config/DistantHorizons.toml";
    private static final Pattern SECTION=Pattern.compile("(?m)^[ \\t]*\\[client\\.advanced\\.autoUpdater\\][ \\t]*(?:#[^\\r\\n]*)?\\r?$");
    private static final Pattern NEXT=Pattern.compile("(?m)^[ \\t]*\\[");
    static String disableUpdater(String text) throws IOException {
        Matcher header=SECTION.matcher(text);
        if(!header.find()) throw new IOException("Отсутствует секция автообновления Distant Horizons");
        int from=header.end();
        if(header.find())throw new IOException("Повтор секции автообновления Distant Horizons");
        Matcher next=NEXT.matcher(text);int to=next.find(from)?next.start():text.length();
        String body=text.substring(from,to);
        for(String key:new String[]{"enableAutoUpdater","enableSilentUpdates"}){
            Matcher assignments=Pattern.compile("(?m)^[ \\t]*"+key+"[ \\t]*=").matcher(body);
            if(!assignments.find()||assignments.find())throw new IOException("Неоднозначный параметр Distant Horizons: "+key);
            Pattern p=Pattern.compile("(?m)^([ \\t]*"+key+"[ \\t]*=[ \\t]*)(true|false)(?=[ \\t]*(?:#|\\r?$))");
            Matcher m=p.matcher(body);if(!m.find())throw new IOException("Неизвестный параметр Distant Horizons: "+key);
            int start=m.start(2),end=m.end(2);
            if(m.find())throw new IOException("Повтор параметра Distant Horizons: "+key);
            body=body.substring(0,start)+"false"+body.substring(end);
        }
        return text.substring(0,from)+body+text.substring(to);
    }
    static void disableDistantHorizonsUpdater(Path game,Consumer<String> log)throws Exception {
        // Do not touch unrelated installations or externally linked configuration paths.
        if(!Files.isRegularFile(game.resolve("mods/DistantHorizons-3.3.3-1.21.1-fabric-neoforge.jar"),LinkOption.NOFOLLOW_LINKS))return;
        Path config=game.resolve(CONFIG);
        if(!Files.exists(config,LinkOption.NOFOLLOW_LINKS))return;
        Path root=game.toRealPath();
        if(!Files.isRegularFile(config,LinkOption.NOFOLLOW_LINKS)||!config.toRealPath().startsWith(root)||Files.size(config)>1024*1024)
            throw new IOException("Некорректный путь настроек Distant Horizons");
        byte[] before=Files.readAllBytes(config);String old=Files.readString(config,StandardCharsets.UTF_8);
        String fixed=disableUpdater(old);if(old.equals(fixed))return;
        Path frontier=game.resolve(".frontier"); Files.createDirectories(frontier);
        if(!frontier.toRealPath().startsWith(root))throw new IOException("Некорректная папка резервных копий");
        Path folder=frontier.resolve("profile-backups");Files.createDirectories(folder);
        if(!folder.toRealPath().startsWith(root))throw new IOException("Некорректная папка резервных копий");
        String sha=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(before));
        Path backup=folder.resolve("DistantHorizons.toml."+sha+".bak");
        try{Files.write(backup,before,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);}
        catch(FileAlreadyExistsException exists){if(!Files.isRegularFile(backup,LinkOption.NOFOLLOW_LINKS)||!java.util.Arrays.equals(before,Files.readAllBytes(backup)))throw new IOException("Резервная копия Distant Horizons не соответствует исходнику");}
        if(!java.util.Arrays.equals(before,Files.readAllBytes(config)))throw new IOException("Настройки Distant Horizons изменились во время подготовки игры");
        Pack.write(config,fixed);
        log.accept("Обновления модов управляются лаунчером Frontier; остальная конфигурация Distant Horizons сохранена");
    }
}
