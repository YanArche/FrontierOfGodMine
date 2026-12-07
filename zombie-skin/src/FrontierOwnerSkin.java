package ww.frontier.zombieskin;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/** Client-only, read-only reuse of the WoidWatch/vanilla texture caches. */
public final class FrontierOwnerSkin {
    private static final String MC = "net.minecraft.client.Minecraft";
    private static final Pattern NAME = Pattern.compile("[A-Za-z0-9_]{1,16}");
    private static final ClassValue<ConcurrentHashMap<String, Method>> METHODS = new ClassValue<>() {
        @Override protected ConcurrentHashMap<String, Method> computeValue(Class<?> ignored) {
            return new ConcurrentHashMap<>();
        }
    };
    private FrontierOwnerSkin() {}

    private static volatile java.lang.reflect.Constructor<?> rendererConstructor;
    private static volatile boolean rendererUnavailable;

    /** Builds only the renderer's private, stateless skin record; never modifies a GameProfile. */
    public static Object rendererSkin(Object zombie) {
        if (rendererUnavailable) return null;
        Object[] resolved = resolve(zombie);
        if (resolved == null) return null;
        try {
            var c = rendererConstructor;
            if (c == null) {
                c = type("net.petemc.zombifiedplayer.client.render.ZombifiedPlayerRenderer$Skin")
                    .getDeclaredConstructor(type("net.minecraft.resources.ResourceLocation"), boolean.class);
                if (!c.trySetAccessible()) {
                    rendererUnavailable = true;
                    return null;
                }
                rendererConstructor = c;
            }
            return c.newInstance(resolved[0], resolved[1]);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            rendererUnavailable = true;
            return null;
        }
    }
    public static Object[] resolve(Object zombie) {
        try {
            Object owner = call(zombie, "getGameProfile");
            if (owner == null || !(call(owner, "getId") instanceof UUID uuid)) return null;
            String name = (String) call(owner, "getName");
            Object mc = method(type(MC), "getInstance").invoke(null);
            if (mc == null || !Boolean.TRUE.equals(call(mc, "isSameThread"))) return null;
            if (name != null && NAME.matcher(name).matches() && !uuid.equals(UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(java.nio.charset.StandardCharsets.UTF_8))) && inCommunity(mc)) {
                Object[] custom = custom(name);
                if (custom != null) return custom;
            }
            Object connection = call(mc, "getConnection");
            if (connection != null) {
                try {
                    Object info = method(connection.getClass(), "getPlayerInfo", UUID.class).invoke(connection, uuid);
                    if (info != null && uuid.equals(call(call(info, "getProfile"), "getId"))) {
                        Object[] present = playerSkin(call(info, "getSkin"));
                        if (present != null) return present;
                    }
                } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
                    // Older/different packet implementations still get the owner-profile and upstream fallback.
                }
            }
            try {
                Object props = call(owner, "getProperties");
                if (props != null && Boolean.TRUE.equals(method(props instanceof java.util.Map ? java.util.Map.class : type("com.google.common.collect.Multimap"), "containsKey", Object.class).invoke(props, "textures"))) {
                    Object manager = call(mc, "getSkinManager");
                    Object skin = method(manager.getClass(), "getInsecureSkin", type("com.mojang.authlib.GameProfile")).invoke(manager, owner);
                    return playerSkin(skin);
                }
            } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
                // A missing texture property is normal for WoidWatch logins.
            }
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            // No profile, client classes/wardrobe absent, or optional integration unavailable.
        }
        return null;
    }

    private static Object[] custom(String name) {
        try {
            Object look = method(type("ww.Client"), "lookup", String.class).invoke(null, name);
            if (look == null) return null;
            Object skin = call(look, "skin");
            if (skin == null || !skin.toString().startsWith("woidwatch_wardrobe:skin/" + name.toLowerCase(Locale.ROOT) + "/")) return null;
            return new Object[]{skin, Boolean.TRUE.equals(call(look, "slim"))};
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return null;
        }
    }

    private static Object[] playerSkin(Object skin) throws ReflectiveOperationException {
        if (skin == null) return null;
        Object texture = call(skin, "texture");
        if (texture == null || texture.toString().startsWith("minecraft:textures/entity/player/")) return null;
        Object model = call(skin, "model");
        return new Object[]{texture, model instanceof Enum<?> e && "SLIM".equals(e.name())};
    }

    private static boolean inCommunity(Object mc) {
        String expected = System.getProperty("woidwatch.community", "").trim();
        if (expected.isEmpty()) return false;
        try {
            Object entry = call(mc, "getCurrentServer");
            if (entry == null) return false;
            Object addr = entry.getClass().getField("ip").get(entry);
            return addr instanceof String actual && comparable(expected).equals(comparable(actual));
        } catch (ReflectiveOperationException | LinkageError | RuntimeException ignored) {
            return false;
        }
    }

    private static String comparable(String value) {
        String v = value.trim().toLowerCase(Locale.ROOT);
        if (v.endsWith(":25565")) v = v.substring(0, v.length() - 6);
        if (v.endsWith(".")) v = v.substring(0, v.length() - 1);
        return v;
    }

    private static Class<?> type(String name) throws ClassNotFoundException {
        try { return Class.forName(name, false, FrontierOwnerSkin.class.getClassLoader()); }
        catch (ClassNotFoundException e) {
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            if (loader == null || loader == FrontierOwnerSkin.class.getClassLoader()) throw e;
            return Class.forName(name, false, loader);
        }
    }

    private static Object call(Object object, String name) throws ReflectiveOperationException {
        if (object == null) return null;
        return method(object.getClass(), name).invoke(object);
    }

    private static Method method(Class<?> cls, String name, Class<?>... args) throws NoSuchMethodException {
        var cache = METHODS.get(cls);
        String key = name + (args.length == 0 ? "" : ":" + args[0].getName());
        Method old = cache.get(key);
        if (old != null) return old;
        Method fresh = cls.getMethod(name, args);
        cache.putIfAbsent(key, fresh);
        return fresh;
    }
}
