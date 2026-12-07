package net.kdt.pojavlaunch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.regex.*;

/** Strictly local graphics A/B. It never changes mods, packs, accounts or gameplay settings. */
final class MobileGraphicsProbe {
    private static final long LIMIT = 512 * 1024;
    private static final Pattern CHAR_SEP = Pattern.compile("[\\r\\n]");
    private static final class Setting {
        final String path, key, separator, after;
        Setting(String path, String key, String separator, String after) {
            this.path = path; this.key = key; this.separator = separator; this.after = after;
        }
    }
    private static final List<Setting> LIGHT = Arrays.asList(
        new Setting("config/lambdynlights.toml", "mode", "=", "\"off\""),
        new Setting("config/flywheel-client.toml", "lightSmoothness", "=", "\"FLAT\""),
        new Setting("config/sable-client.toml", "sub_level_dynamic_shading", "=", "false"));
    private static final List<Setting> GEOMETRY = Arrays.asList(
        new Setting("options.txt", "renderDistance", ":", "4"),
        new Setting("options.txt", "entityDistanceScaling", ":", "0.5"));

    private MobileGraphicsProbe() {}

    static int run(Path profile, Path privateDir, String mode) throws IOException {
        final List<Setting> settings;
        switch (mode) {
            case "light": settings = LIGHT; break;
            case "geometry": settings = GEOMETRY; break;
            case "light+geometry":
            case "restore": settings = new ArrayList<>(LIGHT); settings.addAll(GEOMETRY); break;
            default: throw new IllegalArgumentException("Unrecognized profile");
        }
        if (!Files.isDirectory(profile, LinkOption.NOFOLLOW_LINKS)) return 0;
        Path config = profile.resolve("config");
        if (Files.isSymbolicLink(config)) throw new IOException("Unexpected config path");
        Path journalDir = privateDir.resolve("woidwatch-graphics-journal");
        Files.createDirectories(journalDir);
        if (!Files.isDirectory(journalDir, LinkOption.NOFOLLOW_LINKS)) throw new IOException("Unexpected journal path");
        int changed = 0;
        for (Setting s : settings) {
            Path journal = journalDir.resolve(s.key);
            Path file = profile.resolve(s.path);
            boolean restore = mode.equals("restore");
            if (restore && !Files.exists(journal, LinkOption.NOFOLLOW_LINKS)) continue;
            if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) || Files.size(file) > LIMIT) continue;
            String content = read(file);
            Pattern line = Pattern.compile("^([ \\t]*" + Pattern.quote(s.key) + "[ \\t]*"
                + Pattern.quote(s.separator) + "[ \\t]*)([^\\r\\n#]*?)([ \\t]*(?:#[^\\r\\n]*)?)(?=\\r?$)",
                Pattern.MULTILINE);
            Matcher found = line.matcher(content);
            if (!found.find()) continue;
            int start = found.start(2), end = found.end(2);
            String current = found.group(2);
            if (current.isEmpty() || found.find()) continue;
            if (restore) {
                String original = read(journal);
                if (original.isEmpty() || original.length() > 128 || CHAR_SEP.matcher(original).find())
                    throw new IOException("Invalid graphics journal");
                if (current.equals(s.after)) {
                    replace(file, content.substring(0, start) + original + content.substring(end));
                    changed++;
                }
                // A manual edit wins over the probe; never restore to a stale value.
                Files.delete(journal);
            } else if (!Files.exists(journal, LinkOption.NOFOLLOW_LINKS) && !current.equals(s.after)) {
                if (current.length() > 128) continue;
                Files.write(journal, current.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE_NEW);
                replace(file, content.substring(0,start) + s.after + content.substring(end));
                changed++;
            }
        }
        return changed;
    }

    private static String read(Path path) throws IOException {
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > LIMIT)
            throw new IOException("Unexpected graphics file");
        byte[] raw = Files.readAllBytes(path);
        String result = new String(raw, StandardCharsets.UTF_8);
        if (!Arrays.equals(raw, result.getBytes(StandardCharsets.UTF_8))) throw new IOException("Invalid UTF-8");
        return result;
    }

    private static void replace(Path file, String text) throws IOException {
        Path tmp = Files.createTempFile(file.getParent(), ".ww-graphics-", ".pending");
        try {
            Files.write(tmp, text.getBytes(StandardCharsets.UTF_8));
            // Same folder; no unsafe delete/copy fallback.
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally { Files.deleteIfExists(tmp); }
    }
}
