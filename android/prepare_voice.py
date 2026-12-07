"""Install WoidWatch's optional in-game voice permissions UI into the pinned engine."""
from pathlib import Path
import shutil

HERE = Path(__file__).resolve().parent


def apply_voice(source, edit):
    package = source / "java/net/kdt/pojavlaunch"
    for item in (HERE / "voice/android-res").glob("values*/woidwatch_voice.xml"):
        dest = source / "res" / item.parent.name / item.name
        dest.parent.mkdir(parents=True, exist_ok=True)
        shutil.copyfile(item, dest)

    manifest = source / "AndroidManifest.xml"
    if 'android.permission.RECORD_AUDIO' not in manifest.read_text(encoding="utf-8"):
        raise RuntimeError("The Android runtime lost its microphone permission declaration")

    main = package / "MainActivity.java"
    edit(main, "woidVoicePermission =", "    private ListView navDrawer;",
         """    private final androidx.activity.result.ActivityResultLauncher<String> woidVoicePermission =
        registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
            allowed -> WoidWatchVoice.permissionResult(this, allowed));

    private ListView navDrawer;""")
    edit(main, "WoidWatchVoice.open(MainActivity.this", "                    case 4: openCustomControls(); break;",
         """                    case 4: openCustomControls(); break;
                    case 5: WoidWatchVoice.open(MainActivity.this, woidVoicePermission); break;""")
    edit(source / "res/values/headings_array.xml", "@string/woid_voice_title",
         '        <item>@string/mcl_option_customcontrol</item>\n    </string-array>',
         '        <item>@string/mcl_option_customcontrol</item>\n'
         '        <item>@string/woid_voice_title</item>\n    </string-array>')

    launcher = package / "LauncherActivity.java"
    # Upstream reports microphone denial as a notification denial, incorrectly changing its setting.
    edit(launcher, "Toast.makeText(this, R.string.woid_voice_denied",
         """                    if(!isAllowed) handleNoNotificationPermission();
                    else {
                        Runnable runnable = Tools.getWeakReference(mRequestMicrophonePermissionRunnable);
                        if(runnable != null) runnable.run();
                    }""",
         """                    if(!isAllowed) Toast.makeText(this, R.string.woid_voice_denied, Toast.LENGTH_LONG).show();
                    else {
                        Runnable runnable = Tools.getWeakReference(mRequestMicrophonePermissionRunnable);
                        if(runnable != null) runnable.run();
                    }""")
    edit(source / "res/xml/pref_main.xml", "@string/woid_voice_launcher_summary",
         'android:summary="@string/preference_ask_for_microphone_description"',
         'android:summary="@string/woid_voice_launcher_summary"')
