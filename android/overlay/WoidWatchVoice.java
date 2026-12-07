package net.kdt.pojavlaunch;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;

import org.lwjgl.glfw.CallbackBridge;

final class WoidWatchVoice {
    private WoidWatchVoice() {}

    static void open(MainActivity activity, ActivityResultLauncher<String> microphone) {
        if (ContextCompat.checkSelfPermission(activity, Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED) {
            new AlertDialog.Builder(activity)
                    .setTitle(R.string.woid_voice_title)
                    .setMessage(R.string.woid_voice_ready)
                    .setPositiveButton(R.string.woid_voice_minecraft, (d, w) ->
                            CallbackBridge.sendKeyPress(LwjglGlfwKeycode.GLFW_KEY_V))
                    .setNegativeButton(android.R.string.cancel, null)
                    .setNeutralButton(R.string.woid_voice_android_settings, (d, w) -> settings(activity))
                    .show();
            return;
        }
        new AlertDialog.Builder(activity)
                .setTitle(R.string.woid_voice_title)
                .setMessage(R.string.woid_voice_explanation)
                .setPositiveButton(R.string.woid_voice_opt_in, (d, w) ->
                        microphone.launch(Manifest.permission.RECORD_AUDIO))
                .setNegativeButton(android.R.string.cancel, null)
                .setNeutralButton(R.string.woid_voice_android_settings, (d, w) -> settings(activity))
                .show();
    }

    static void permissionResult(MainActivity activity, boolean allowed) {
        Toast.makeText(activity, allowed ? R.string.woid_voice_granted : R.string.woid_voice_denied,
                Toast.LENGTH_LONG).show();
    }

    private static void settings(MainActivity activity) {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", activity.getPackageName(), null));
        try {
            activity.startActivity(intent);
        } catch (android.content.ActivityNotFoundException ignored) {
            Toast.makeText(activity, R.string.woid_voice_denied, Toast.LENGTH_LONG).show();
        }
    }
}
