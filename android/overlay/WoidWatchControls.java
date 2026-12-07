package net.kdt.pojavlaunch;

import android.content.Context;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

final class WoidWatchControls {
    private static final String STOCK_ASSET = "default.json";
    private static final String[] PREVIOUS_FILES = {"frontier-touch-v2.json", "frontier-touch-v1.json"};
    private static final String FRONTIER_FILE = "frontier-touch-v3.json";
    private static final String FRONTIER_ASSET = "woidwatch/" + FRONTIER_FILE;

    private WoidWatchControls() {}

    static String resolve(Context context, String profileMap, String configuredMap) {
        File selected = profileMap == null ? new File(configuredMap) : new File(Tools.CTRLMAP_PATH, profileMap);
        try {
            File stock = new File(Tools.CTRLDEF_FILE);
            File bundled = new File(Tools.CTRLMAP_PATH, FRONTIER_FILE);
            File selectedCanonical = selected.getCanonicalFile();
            boolean eligible = profileMap == null && selectedCanonical.equals(stock.getCanonicalFile());
            Path target = bundled.toPath();
            // Always make the alternative visible in the editor's file selector, unless a
            // pre-existing personal selection reserves that name even when its file is missing.
            if (!selectedCanonical.equals(bundled.getCanonicalFile())) makeAvailable(context, target);
            if (!eligible) return selected.getPath();
            // A user-modified legacy default is personal too; never reinterpret or overwrite it.
            if (stock.exists() && !matchesAsset(context, stock.toPath(), STOCK_ASSET)) return selected.getPath();
            for (String previousName : PREVIOUS_FILES) {
                Path previous = new File(Tools.CTRLMAP_PATH, previousName).toPath();
                // Former auto-selected layouts can be edited. A symlink is always personal.
                if (Files.exists(previous, java.nio.file.LinkOption.NOFOLLOW_LINKS)
                        && (Files.isSymbolicLink(previous) || !matchesAsset(context, previous, "woidwatch/" + previousName))) {
                    return previous.toString();
                }
            }
            return Files.isRegularFile(target) ? target.toString() : selected.getPath();
        } catch (IOException | RuntimeException unavailable) {
            Log.w("WoidWatchControls", "Using the selected layout without migration", unavailable);
            return selected.getPath();
        }
    }

    private static void makeAvailable(Context context, Path target) throws IOException {
        if (Files.exists(target, java.nio.file.LinkOption.NOFOLLOW_LINKS)) return;
        Files.createDirectories(target.getParent());
        try (InputStream asset = context.getAssets().open(FRONTIER_ASSET)) {
            // With no replace option, a concurrently saved edit always wins.
            try { Files.copy(asset, target); }
            catch (FileAlreadyExistsException concurrentCreation) { /* Another activity seeded it first. */ }
        }
    }

    private static boolean matchesAsset(Context context, Path local, String asset) throws IOException {
        try (InputStream a = Files.newInputStream(local); InputStream b = context.getAssets().open(asset)) {
            return Arrays.equals(digest(a), digest(b));
        }
    }

    private static byte[] digest(InputStream input) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] chunk = new byte[8192];
            for (int n; (n = input.read(chunk)) != -1;) digest.update(chunk, 0, n);
            return digest.digest();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
