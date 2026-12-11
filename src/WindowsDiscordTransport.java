import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.HexFormat;
import java.util.concurrent.*;
import java.io.*;

/** Windows transport for the packaged and hash-checked Discord Social SDK sidecar. */
public final class WindowsDiscordTransport implements DiscordPresence.Transport {
    static final String GATE = "VOIDWATCH_DISCORD_ALLOW_LIVE_TEST";
    static final String GATE_VALUE = "I_UNDERSTAND_THIS_SHARES_ACTIVITY";
    static final String PUBLIC_ID = "1579647405186621528";
    static final String HELPER = "VoidWatchDiscordSdkQa.exe";
    static final String HELPER_SHA = "683b50148adf0cb84bb0dd5f28c04dc0f2b8313185ea0f80cdaacfdffdeb9ce1";
    static final String DLL_SHA = "0688b44b738148cb0df9beca00a64f2b8b351f87a7af39035bc378008df34f0d";
    private Process sidecar;

    private long gamePid;
    private long gameStart;

    @Override public boolean publish(String id,String label,URI link,Process game) throws Exception {
        if (game==null || !game.isAlive()) return false;
        var started=game.info().startInstant();
        if (started.isEmpty()) return false;
        gamePid=game.pid();
        gameStart=started.get().toEpochMilli();
        return publish(id,label,link);
    }


    static boolean armed(String gate, String id, String label, URI link) {
        return GATE_VALUE.equals(gate) && PUBLIC_ID.equals(id) && "Наш Discord".equals(label)
            && DiscordPresence.COMMUNITY.equals(link);
    }

    static Path verifyHelper(Path requested) throws Exception {
        Path exe=requested.toRealPath();
        if (!HELPER.equals(exe.getFileName().toString()) || !matches(exe, HELPER_SHA)
            || !matches(exe.resolveSibling("discord_partner_sdk.dll"), DLL_SHA))
            throw new IOException("Unexpected Discord QA helper or SDK hash");
        return exe;
    }

    static boolean matches(Path file, String expected) throws Exception {
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) return false;
        MessageDigest sha=MessageDigest.getInstance("SHA-256");
        try (DigestInputStream stream=new DigestInputStream(Files.newInputStream(file),sha)) {
            stream.transferTo(OutputStream.nullOutputStream());
        }
        return expected.equals(HexFormat.of().formatHex(sha.digest()));
    }


    static Path embedded(Path base) throws Exception {
        Path parent=base.toAbsolutePath().normalize();
        Files.createDirectories(parent);
        if (!parent.toRealPath().equals(parent)) throw new IOException("Unexpected Discord runtime directory");
        Path root=parent.resolve(HELPER_SHA);
        Files.createDirectories(root);
        if (!root.toRealPath().equals(root)) throw new IOException("Unexpected Discord runtime path");
        extract(root,HELPER,HELPER_SHA);
        extract(root,"discord_partner_sdk.dll",DLL_SHA);
        return verifyHelper(root.resolve(HELPER));
    }

    private static void extract(Path root,String name,String sha) throws Exception {
        Path dst=root.resolve(name);
        if(matches(dst,sha))return;
        if(Files.exists(dst,LinkOption.NOFOLLOW_LINKS)&&!Files.isRegularFile(dst,LinkOption.NOFOLLOW_LINKS))
            throw new IOException("Invalid Discord runtime file");
        Path tmp=Files.createTempFile(root,"runtime-",".tmp");
        try (InputStream content=WindowsDiscordTransport.class.getResourceAsStream("/discord-runtime/"+name)) {
            if(content==null)throw new IOException("Missing integrated Discord runtime");
            Files.copy(content,tmp,StandardCopyOption.REPLACE_EXISTING);
            if(!matches(tmp,sha))throw new IOException("Unexpected integrated Discord runtime hash");
            Files.move(tmp,dst,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        } finally { Files.deleteIfExists(tmp); }
    }


    public boolean publish(String id, String label, URI link) throws Exception {
        if (!LauncherSettings.discordActivityEnabled() || !armed(GATE_VALUE,id,label,link)) return false;
        Path exe=embedded(LauncherUpdates.home().resolve("discord-runtime"));
        var command=new java.util.ArrayList<String>();
        command.add(exe.toString());
        if (gamePid>0 && gameStart>0) { command.add("--armed-game"); command.add(Long.toString(gamePid)); command.add(Long.toString(gameStart)); }
        else return false;
        var start=new ProcessBuilder(command)
            .directory(exe.getParent().toFile())
            .redirectError(ProcessBuilder.Redirect.DISCARD);
        start.environment().put(GATE,GATE_VALUE);
        sidecar=start.start();
        Process running=sidecar;
        FutureTask<String> line=new FutureTask<>(() -> {
            try (var input=running.inputReader(StandardCharsets.US_ASCII)) { return input.readLine(); }
        });
        Thread thread=new Thread(line,"voidwatch-discord-qa-handshake");
        thread.setDaemon(true);
        thread.start();
        try {
            if ("READY".equals(line.get(4200,TimeUnit.MILLISECONDS))) return true;
            clear();
            return false;
        } catch (Exception e) {
            clear();
            throw e;
        }
    }

    public void clear() throws Exception {
        Process running=sidecar;
        sidecar=null;
        if (running==null) return;
        try (OutputStream out=running.getOutputStream()) {
            out.write("CLEAR\n".getBytes(StandardCharsets.US_ASCII));
        } catch (IOException alreadyExited) {
            // Broken pipe also tells us there is no helper session to control.
        }
        if (!running.waitFor(1500,TimeUnit.MILLISECONDS)) {
            running.destroyForcibly();
            running.waitFor(700,TimeUnit.MILLISECONDS);
        }
    }
}
