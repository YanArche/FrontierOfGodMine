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
    private static final String FRONTIER_FILE = "frontier-touch-v1.json";
    private static final String FRONTIER_ASSET = "woidwatch/" + FRONTIER_FILE;

    private WoidWatchControls() {}

    static String resolve(Context context, String profileMap, String configuredMap) {
        if (profileMap != null) return new File(Tools.CTRLMAP_PATH, profileMap).getPath();
        try {
            File stock = new File(Tools.CTRLDEF_FILE);
            if (!new File(configuredMap).getCanonicalFile().equals(stock.getCanonicalFile())) return configuredMap;
            // Do not reinterpret a user's modified legacy default.json as unmodified starter controls.
            if (stock.exists() && !isStock(context, stock.toPath())) return configuredMap;
            Path target = new File(Tools.CTRLMAP_PATH, FRONTIER_FILE).toPath();
            if (!Files.isRegularFile(target)) {
                Files.createDirectories(target.getParent());
                try (InputStream asset = context.getAssets().open(FRONTIER_ASSET)) {
                    // Nothing here overwrites a file saved by the player's layout editor.
                    try { Files.copy(asset, target); }
                    catch (FileAlreadyExistsException concurrentCreation) {
                        if (!Files.isRegularFile(target)) return configuredMap;
                    }
                }
            }
            return target.toString();
        } catch (IOException | RuntimeException unavailable) {
            Log.w("WoidWatchControls", "Using the selected layout without migration", unavailable);
            return configuredMap;
        }
    }

    private static boolean isStock(Context context, Path local) throws IOException {
        try (InputStream a = Files.newInputStream(local); InputStream b = context.getAssets().open(STOCK_ASSET)) {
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
