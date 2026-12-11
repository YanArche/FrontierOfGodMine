import java.net.URI;
import java.util.Objects;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/** Desktop presence for the client process spawned by this launcher, not for the launcher itself. */
public final class DiscordPresence {
    static final URI COMMUNITY = URI.create("https://discord.gg/zsQffdzPwP");
    private static final Pattern CLIENT_READY = Pattern.compile(
        "^(?:\\[[^\\]\\r\\n]{1,48}\\] )?\\[Render thread/INFO\\] "
        + "\\[(?:net\\.minecraft\\.client\\.renderer\\.texture\\.TextureAtlas/?|minecraft/TextureAtlas)\\]: "
        + "Created: [0-9]{1,5}x[0-9]{1,5}x[0-9]{1,3} minecraft:textures/atlas/gui\\.png-atlas$");
    private static final Executor WORKER = Executors.newSingleThreadExecutor(job -> {
        Thread thread = new Thread(job, "voidwatch-discord-presence");
        thread.setDaemon(true);
        return thread;
    });

    public interface Transport {
        boolean publish(String applicationId, String buttonLabel, URI community) throws Exception;
        default boolean publish(String id, String label, URI link, Process game) throws Exception {
            return publish(id, label, link);
        }
        void clear() throws Exception;
    }

    private static final Session OFF = new Session(null, null, null, null);
    // Optional transport has a single owner; an old child may not clear a newer session.
    // These tracks share WORKER in the launcher. Access in tests is also serial.
    private static Session owner;
    private DiscordPresence() {}

    static boolean isGameReadyLine(String line) {
        return line != null && line.length() < 450 && CLIENT_READY.matcher(line).matches();
    }

    static Session track(Process game, boolean verificationOnly) {
        if (verificationOnly || !System.getProperty("os.name", "").startsWith("Windows")) return OFF;
        if (!LauncherSettings.discordActivityEnabled()) return OFF;
        return track(game, WindowsDiscordTransport.PUBLIC_ID, false, WORKER, DiscordPresence::loadTransport);
    }

    static Session track(Process game, String id, boolean verificationOnly, Executor worker,
                         Supplier<Transport> findTransport) {
        if (verificationOnly || !validId(id)) return OFF;
        Session s = new Session(id, Objects.requireNonNull(worker), Objects.requireNonNull(findTransport),
            Objects.requireNonNull(game));
        game.onExit().thenRun(s::exited);
        return s;
    }

    private static Transport loadTransport() {
        return ServiceLoader.load(Transport.class).findFirst().orElse(null);
    }

    static Session session(String applicationId, boolean verificationOnly, Executor executor,
                           Supplier<Transport> transport) {
        if (verificationOnly || !validId(applicationId)) return OFF;
        return new Session(applicationId, Objects.requireNonNull(executor), Objects.requireNonNull(transport), null);
    }

    private static boolean validId(String id) {
        if (id == null || !id.matches("[1-9][0-9]{16,19}")) return false;
        try { Long.parseUnsignedLong(id); return true; }
        catch (NumberFormatException invalid) { return false; }
    }

    static final class Session {
        private final String id;
        private final Executor worker;
        private final Supplier<Transport> findTransport;
        private final Process game;
        private volatile boolean exited;
        private boolean queued;
        private Transport cleanupTransport;

        private Session(String id, Executor worker, Supplier<Transport> findTransport, Process game) {
            this.id=id; this.worker=worker; this.findTransport=findTransport; this.game=game;
        }

        private boolean active() { return !exited && (game == null || game.isAlive()); }

        synchronized void ready() {
            if (worker == null || !active() || queued) return;
            queued=true;
            submit(() -> {
                if (!active()) return;
                try {
                    Transport candidate=findTransport.get();
                    if (candidate == null || !active()) return;
                    synchronized (DiscordPresence.class) {
                        if (!active()) return;
                        if (owner != null && owner != this) {
                            if (owner.active()) return; // Do not steal another live game's card.
                            owner.clearOwned();
                        }
                        owner=this;cleanupTransport=candidate;
                        if (!candidate.publish(id,"Наш Discord",COMMUNITY,game)) {
                            cleanupTransport=null;owner=null;
                        }
                    }
                } catch (Exception | LinkageError | ServiceConfigurationError ignored) {
                    // Failure in optional Discord code must never affect Minecraft.
                }
            });
        }

        synchronized void exited() {
            if (worker == null || exited) return;
            exited=true;
            if (queued) submit(() -> {
                synchronized (DiscordPresence.class) { if (owner == this) clearOwned(); }
            });
        }

        private void clearOwned() {
            Transport candidate=cleanupTransport;
            cleanupTransport=null;
            if (owner==this) owner=null;
            if (candidate!=null) {
                try { candidate.clear(); }
                catch (Exception | LinkageError | ServiceConfigurationError ignored) {}
            }
        }

        private void submit(Runnable work) {
            try { worker.execute(work); } catch (RuntimeException ignored) {}
        }
    }
}
