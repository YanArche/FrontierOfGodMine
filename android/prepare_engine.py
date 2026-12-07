"""Prepare the pinned Amethyst source checkout for WoidWatch Android."""
import argparse
import json
import shutil
import subprocess
import zipfile
from pathlib import Path
from prepare_voice import apply_voice
from prepare_controls import apply_controls
from prepare_gui import apply_gui
from prepare_ptt import apply_ptt
from prepare_keyboard import apply_keyboard

HERE=Path(__file__).resolve().parent
UPSTREAM="https://github.com/AngelAuraMC/Amethyst-Android.git"
REV="9423d6054115767b56de7ed0b83ed18fc1eba3c2"

def edit(path, marker, old, new):
    text=path.read_text(encoding="utf-8")
    if marker in text:
        return
    if text.count(old)!=1:
        raise RuntimeError(f"Pinned upstream layout changed: {path}")
    path.write_text(text.replace(old,new),encoding="utf-8")

def prepare(target, pack):
    if not target.exists():
        subprocess.run(["git","clone",UPSTREAM,str(target)],check=True)
        subprocess.run(["git","-C",str(target),"checkout","--detach",REV],check=True)
    rev=subprocess.check_output(["git","-C",str(target),"rev-parse","HEAD"],text=True).strip()
    if rev!=REV:
        raise RuntimeError("Use a checkout at the pinned Amethyst revision")
    app=target/"app_pojavlauncher"
    source=app/"src/main"
    package=source/"java/net/kdt/pojavlaunch"
    for source_file in sorted((HERE/"overlay").glob("*.java")):
        shutil.copyfile(source_file,package/source_file.name)
    assets=source/"assets/woidwatch"
    assets.mkdir(parents=True,exist_ok=True)
    shutil.copyfile(HERE.parent/"launcher/art/frontier.jpg",assets/"frontier.jpg")
    for n in range(1, 5):
        name=f"cape_{n}.png"
        shutil.copyfile(HERE.parent/"launcher/art/wardrobe"/name,assets/name)
    shutil.copyfile(HERE.parent/"launcher/release.cer",assets/"release.cer")
    shutil.copyfile(HERE.parent/"launcher/woidwatch-wardrobe.jar",assets/"woidwatch-wardrobe.jar")
    if pack is not None:
        with zipfile.ZipFile(pack) as archive:
            manifest=json.loads(archive.read("frontier-mobile.json"))
            pack_rev=manifest.get("sourceRevision","")
            if manifest.get("format") != 2 or len(pack_rev)!=40 or any(c not in "0123456789abcdef" for c in pack_rev):
                raise ValueError("Expected the validated current mobile pack with an exact sourceRevision")
            (assets/"pack-revision.txt").write_text(pack_rev+"\n",encoding="ascii")
            import hashlib
            sodium="sodium-neoforge-0.8.13+mc1.21.1.jar"
            if "mods/"+sodium in archive.namelist():
                performance_blob=archive.read("mods/"+sodium)
                if hashlib.sha256(performance_blob).hexdigest() != "575d187b15328d7bddd8a9b1bee64333c22c14735f5780ec49eac0cd5503c08d":
                    raise ValueError("Unexpected Sodium artifact in performance probe")
                (assets/"perf").mkdir(exist_ok=True)
                (assets/"perf"/sodium).write_bytes(performance_blob)
            else:
                (assets/"perf"/sodium).unlink(missing_ok=True)
        shutil.copyfile(pack,assets/"Frontier-Android.zip")
    layout=source/"res/layout/activity_pojav_launcher.xml"
    edit(layout,'@+id/woidwatch_library',
        '    <!-- Holding most of the dynamic content -->',
        """    <Button
        android:id="@+id/woidwatch_library"
        android:layout_width="0dp"
        android:layout_height="48dp"
        android:text="WoidWatch · Frontier of God"
        android:textAllCaps="false"
        android:textColor="#92F0D2"
        android:backgroundTint="#243D43"
        app:layout_constraintStart_toStartOf="parent"
        app:layout_constraintEnd_toEndOf="parent"
        app:layout_constraintTop_toBottomOf="@id/account_spinner" />

    <!-- Holding most of the dynamic content -->""")
    edit(layout,'app:layout_constraintTop_toBottomOf="@id/woidwatch_library"',
        'app:layout_constraintTop_toBottomOf="@+id/account_spinner" />',
        'app:layout_constraintTop_toBottomOf="@id/woidwatch_library" />')
    # The original launcher is engine infrastructure, not a second front end.
    brand=HERE/"branding"
    shutil.copyfile(brand/"MainMenuFragment.java",package/"fragments/MainMenuFragment.java")
    for mode in ("layout","layout-land"):
        shutil.copyfile(brand/"fragment_launcher.xml",source/f"res/{mode}/fragment_launcher.xml")
    shutil.copyfile(brand/"woidwatch.xml",source/"res/values/woidwatch.xml")
    layout_text=layout.read_text(encoding="utf-8")
    if 'android:visibility="gone"\n        android:text="WoidWatch' not in layout_text:
        layout.write_text(layout_text.replace('android:text="WoidWatch', 'android:visibility="gone"\n        android:text="WoidWatch'),encoding="utf-8")
    import re
    for strings in (source/"res").glob("values*/strings.xml"):
        current=strings.read_text(encoding="utf-8")
        updated=re.sub(r'https://discord[.]gg/[^<"\s]+',"https://discord.gg/zsQffdzPwP",current)
        # Keep upstream identities in the embedded credits, not user-facing crashes and banners.
        updated=updated.replace("Amethyst Foreground Service","WoidWatch Foreground Service").replace("Amethyst has unexpectedly crashed","WoidWatch has unexpectedly crashed")
        updated=re.sub(r"(?i)pojav(?:launcher|lancher|luancher)","WoidWatch",updated)
        for key in ("app_name","app_short_name","error_fatal","lazy_service_default_title"):
            updated=re.sub(r'(<string name="'+key+r'"[^>]*>)([^<]*)(</string>)',
                lambda m:m.group(1)+m.group(2).replace("Amethyst","WoidWatch")+m.group(3),updated)
        if current!=updated:strings.write_text(updated,encoding="utf-8")
    tools=package/"Tools.java"
    body=tools.read_text(encoding="utf-8")
    body=body.replace('public static String APP_NAME = "Amethyst";','public static String APP_NAME = "WoidWatch";')
    body=body.replace('public static final String URL_HOME = "https://wiki.angelauramc.dev";','public static final String URL_HOME = "https://discord.gg/zsQffdzPwP";')
    tools.write_text(body,encoding="utf-8")
    for rel in ("PojavApplication.java","MainActivity.java"):
        f=package/rel
        data=f.read_text(encoding="utf-8")
        f.write_text(data.replace("Amethyst crash report","WoidWatch crash report")
            .replace("Amethyst-Android does NOT support this mod","WoidWatch's Android runtime does not support this mod"),encoding="utf-8")
    notices=["WoidWatch / Frontier of God — Android runtime notices",
             "Amethyst Android, modified at source revision "+REV,
             "https://github.com/AngelAuraMC/Amethyst-Android",
             "PojavLauncher contributors and inherited runtime work, as credited by Amethyst.",
             "WoidWatch changes provide a branded launcher, Frontier installer and project UI.",
             "The bundled engine is not an affiliation or endorsement. Licenses follow.", ""]
    for part in ("", "MioLibPatcher","androidnsbypass"):
        where=target/part
        for license in sorted(where.glob("LICENSE*")):
            if license.is_file():
                notices.extend(["", "***** "+(part or "Amethyst Android")+" / "+license.name+" *****",
                                license.read_text(encoding="utf-8",errors="replace")])
    (assets/"OSS-NOTICES.txt").write_text("\n".join(notices),encoding="utf-8")
    gradle=app/"build.gradle"
    gradle.write_text(gradle.read_text(encoding="utf-8")
        .replace("org.angelauramc.amethyst","win.noboredgames.woidwatch")
        .replace("minSdkVersion 21","minSdkVersion 26")
        .replace("versionCode 10000000\n","versionCode 10000003\n")
        .replace("versionCode 10000001\n","versionCode 10000003\n")
        .replace("versionCode 10000002\n","versionCode 10000003\n")
        .replace("versionCode 10000003\n","versionCode 10000004\n")
        .replace("versionCode 10000004\n","versionCode 10000005\n")
        .replace("versionCode 10000005\n","versionCode 10000006\n")
        .replace("versionCode 10000006\n","versionCode 10000007\n")
        .replace("versionCode 10000007\n","versionCode 10000008\n")
        .replace("versionCode 10000008\n","versionCode 10000009\n")
        .replace("versionCode 10000009\n","versionCode 10000010\n")
        .replace("versionCode 10000010\n","versionCode 10000011\n")
        .replace("versionCode 10000011\n","versionCode 10000012\n")
        .replace("versionCode 10000012\n","versionCode 10000013\n")
        .replace("versionCode 10000013\n","versionCode 10000014\n")
        .replace("versionCode 10000014\n","versionCode 10000015\n")
        .replace("versionCode 10000015\n","versionCode 10000017\n")
        .replace("versionCode 10000016\n","versionCode 10000017\n")
        .replace('versionName "1.1.9-android"', 'versionName "1.1.11-android"')
        .replace('versionName "1.1.8-android"', 'versionName "1.1.11-android"')
        .replace('versionName "1.1.10-android"', 'versionName "1.1.11-android"')
        .replace("versionName getVersionName()", 'versionName "1.1.11-android"')
        .replace('resValue "string", "app_name", "Amethyst (Debug)"','resValue "string", "app_name", "WoidWatch Launcher"')
        .replace('resValue "string", "app_short_name", "Amethyst (Debug)"','resValue "string", "app_short_name", "WoidWatch"'),encoding="utf-8")
    icons=source/"res/drawable-nodpi"
    icons.mkdir(parents=True,exist_ok=True)
    shutil.copyfile(HERE.parent/"launcher/art/eye.png",icons/"woidwatch_icon.png")
    manifest=source/"AndroidManifest.xml"
    edit(manifest,"android.permission.REQUEST_INSTALL_PACKAGES",
        '    <uses-permission android:name="android.permission.INTERNET" />',
        '    <uses-permission android:name="android.permission.INTERNET" />\n'
        '    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />')
    edit(manifest,'android:authorities="${applicationId}.updates"',
        '        <provider\n            android:name=".scoped.FolderProvider"',
        """        <provider android:name="androidx.core.content.FileProvider"
            android:authorities="${applicationId}.updates"
            android:exported="false" android:grantUriPermissions="true">
            <meta-data android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/woidwatch_update_paths" />
        </provider>
        <provider
            android:name=".scoped.FolderProvider" """.rstrip())
    paths=source/"res/xml"
    paths.mkdir(parents=True,exist_ok=True)
    (paths/"woidwatch_update_paths.xml").write_text(
        '<paths><cache-path name="updates" path="woidwatch-updates/" /></paths>\n',encoding="utf-8")
    edit(manifest,'android:icon="@drawable/woidwatch_icon"',
        'android:icon="@mipmap/ic_launcher"','android:icon="@drawable/woidwatch_icon"')
    edit(manifest,'android:roundIcon="@drawable/woidwatch_icon"',
        'android:roundIcon="@mipmap/ic_launcher_round"','android:roundIcon="@drawable/woidwatch_icon"')
    edit(app/"build.gradle","abiFilters 'arm64-v8a'",
        '        minSdkVersion 26',"        minSdkVersion 26\n        ndk { abiFilters 'arm64-v8a' }")
    edit(app/"build.gradle","WoidWatch 4G only",
        "            useLegacyPackaging = true",
        "            useLegacyPackaging = true\n"
        "            // WoidWatch 4G only: AARs can still supply non-ARM64 libraries.\n"
        "            excludes += ['lib/armeabi/**', 'lib/armeabi-v7a/**', 'lib/x86/**', 'lib/x86_64/**', 'lib/mips/**', 'lib/mips64/**']")
    edit(source/"AndroidManifest.xml",'android:label="WoidWatch Launcher"',
        'android:label="@string/app_name"','android:label="WoidWatch Launcher"')
    # The hidden legacy launcher button isn't present in landscape. The visible
    # play action already calls prepareOnly(), so remove the redundant mount
    # including from engine worktrees prepared with older overlays.
    launcher=package/"LauncherActivity.java"
    launcher_text=launcher.read_text(encoding="utf-8")
    launcher_text=launcher_text.replace("\n        WoidWatchSetup.mount(this);", "")
    launcher.write_text(launcher_text, encoding="utf-8")
    edit(package/"LauncherActivity.java","woidwatchPickBugImage(WoidWatchBugReport report)",
        "    private final ExtraListener<Boolean> mLaunchGameListener",
        """    private WoidWatchBugReport woidwatchBugTarget;
    private final androidx.activity.result.ActivityResultLauncher<String> woidwatchBugPicker =
        registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(), uri -> {
            WoidWatchBugReport report = woidwatchBugTarget;
            woidwatchBugTarget = null;
            if (report != null) report.importScreenshot(uri);
        });
    void woidwatchPickBugImage(WoidWatchBugReport report) {
        woidwatchBugTarget = report;
        woidwatchBugPicker.launch("image/*");
    }

    private final ExtraListener<Boolean> mLaunchGameListener""")
    edit(package/"LauncherActivity.java","woidwatchPickSkin(WoidWatchScreens screens)",
        "    private final ExtraListener<Boolean> mLaunchGameListener",
        """    private WoidWatchScreens woidwatchSkinTarget;
    private final androidx.activity.result.ActivityResultLauncher<String> woidwatchSkinPicker =
        registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.GetContent(), uri -> {
            WoidWatchScreens screens = woidwatchSkinTarget;
            woidwatchSkinTarget = null;
            if (screens != null) screens.importSkin(uri);
        });

    void woidwatchPickSkin(WoidWatchScreens screens) {
        woidwatchSkinTarget = screens;
        woidwatchSkinPicker.launch("image/png");
    }

    private final ExtraListener<Boolean> mLaunchGameListener""")
    edit(package/"LauncherActivity.java","public void woidPrimary()",
        "    private WoidWatchScreens woidwatchSkinTarget;",
        """    private boolean woidResolving;
    public void woidPrimary() {
        if (woidResolving) return;
        if (!WoidWatchApi.hasSession(this)) {
            woidCommunity();
            return;
        }
        if (!WoidWatchSetup.selectReadyProfile(this)) {
            WoidWatchSetup.prepareOnly(this);
            return;
        }
        woidResolving = true;
        new Thread(() -> {
            String address = null;
            try { address = WoidWatchApi.community(this); }
            catch (Exception unavailable) { /* No fallback to a different server. */ }
            final String result = address;
            runOnUiThread(() -> {
                woidResolving = false;
                if (isFinishing() || isDestroyed()) return;
                if (result == null || result.isEmpty()) {
                    android.widget.Toast.makeText(this, "Не удалось подключиться к Frontier. Попробуй ещё раз.", android.widget.Toast.LENGTH_LONG).show();
                    return;
                }
                woidwatchLaunchServer(result);
            });
        }, "woid-community-launch").start();
    }

    public void woidCommunity() { WoidWatchScreens.open(this); }

    private WoidWatchScreens woidwatchSkinTarget;""")
    edit(package/"LauncherActivity.java","private boolean woidResolving;",
        '    public void woidPrimary() {\n        if(WoidWatchSetup.selectReadyProfile(this))woidwatchLaunchServer(null);\n        else WoidWatchSetup.prepareOnly(this);\n    }\n\n',
        '    private boolean woidResolving;\n    public void woidPrimary() {\n        if (woidResolving) return;\n        if (!WoidWatchApi.hasSession(this)) {\n            woidCommunity();\n            return;\n        }\n        if (!WoidWatchSetup.selectReadyProfile(this)) {\n            WoidWatchSetup.prepareOnly(this);\n            return;\n        }\n        woidResolving = true;\n        new Thread(() -> {\n            String address = null;\n            try { address = WoidWatchApi.community(this); }\n            catch (Exception unavailable) { /* No fallback to a different server. */ }\n            final String result = address;\n            runOnUiThread(() -> {\n                woidResolving = false;\n                if (isFinishing() || isDestroyed()) return;\n                if (result == null || result.isEmpty()) {\n                    android.widget.Toast.makeText(this, "Не удалось подключиться к Frontier. Попробуй ещё раз.", android.widget.Toast.LENGTH_LONG).show();\n                    return;\n                }\n                woidwatchLaunchServer(result);\n            });\n        }, "woid-community-launch").start();\n    }\n\n')
    edit(package/"utils/JREUtils.java",'WoidWatch: start the heap small',
        '        userArgs.add("-Xms" + LauncherPreferences.PREF_RAM_ALLOCATION + "M");',
        '        // WoidWatch: start the heap small on phones.\n        userArgs.add("-Xms512M");')
    edit(package/"LauncherActivity.java","boolean woidwatchAccount",
        "        if(mAccountSpinner.getSelectedAccount() == null){",
        "        boolean woidwatchAccount = WoidWatchSetup.handlesProfile(this, selectedProfile);\n"
        "        if(!woidwatchAccount && mAccountSpinner.getSelectedAccount() == null){")
    edit(package/"LauncherActivity.java","void woidwatchLaunchServer(String address)",
        "    private final TaskCountListener mDoubleLaunchPreventionListener",
        """    private String woidwatchServer;

    void woidwatchLaunchServer(String address) {
        woidwatchServer = address;
        try {
            mLaunchGameListener.onValueSet(ExtraConstants.LAUNCH_GAME, true);
        } finally {
            woidwatchServer = null;
        }
    }

    private final TaskCountListener mDoubleLaunchPreventionListener""")
    edit(package/"LauncherActivity.java","normalizedVersionId, this.woidwatchServer)",
        "new ContextAwareDoneListener(this, normalizedVersionId)",
        "new ContextAwareDoneListener(this, normalizedVersionId, this.woidwatchServer)")
    listener=package/"lifecycle/ContextAwareDoneListener.java"
    edit(listener,"private final String woidwatchServer;",
        """    public ContextAwareDoneListener(Context baseContext, String versionId) {
        this.mErrorString""",
        """    private final String woidwatchServer;

    public ContextAwareDoneListener(Context baseContext, String versionId) {
        this(baseContext, versionId, null);
    }

    public ContextAwareDoneListener(Context baseContext, String versionId, String server) {
        this.woidwatchServer = server;
        this.mErrorString""")
    edit(listener,'putExtra("woidwatch.server"',
        "        mainIntent.putExtra(INTENT_MINECRAFT_VERSION, mNormalizedVersionid);",
        "        mainIntent.putExtra(INTENT_MINECRAFT_VERSION, mNormalizedVersionid);\n"
        '        if (woidwatchServer != null) mainIntent.putExtra("woidwatch.server", woidwatchServer);')
    edit(package/"LauncherActivity.java","woidwatchAccount || mAccountSpinner",
        "                    if (mAccountSpinner.getSelectedAccount().isLocal() || !isOnline(this)){",
        "                    if (woidwatchAccount || mAccountSpinner.getSelectedAccount().isLocal() || !isOnline(this)){")
    edit(package/"LauncherActivity.java","!woidwatchAccount && mAccountSpinner.getSelectedAccount().isDemo()",
        "        if (mAccountSpinner.getSelectedAccount().isDemo()) {",
        "        if (!woidwatchAccount && mAccountSpinner.getSelectedAccount().isDemo()) {")
    edit(package/"Tools.java","WoidWatchApi.launchAccount",
        "        String[] launchArgs = getMinecraftClientArgs(minecraftAccount, versionInfo, gamedir);",
        "        List<String> woidwatchArgs = new ArrayList<>();\n"
        "        minecraftAccount = WoidWatchApi.launchAccount(activity, gamedir, minecraftAccount, woidwatchArgs);\n"
        "        String[] launchArgs = getMinecraftClientArgs(minecraftAccount, versionInfo, gamedir);")
    edit(package/"Tools.java","javaArgList.addAll(woidwatchArgs);",
        "        getCacioJavaArgs(javaArgList, runtime.javaVersion == 8, activity);",
        "        javaArgList.addAll(woidwatchArgs);\n"
        "        getCacioJavaArgs(javaArgList, runtime.javaVersion == 8, activity);")
    edit(package/"Tools.java","WoidWatchApi.quickPlay",
        "        String[] launchArgs = getMinecraftClientArgs(minecraftAccount, versionInfo, gamedir);",
        "        String[] launchArgs = WoidWatchApi.quickPlay(activity, gamedir,\n"
        "            getMinecraftClientArgs(minecraftAccount, versionInfo, gamedir));")
    bypass=target/"androidnsbypass/build.gradle.kts"
    if bypass.is_file():
        edit(bypass,'ndkVersion = "27.3.13750724"',
            "    compileSdk {\n        version = release(36) {\n            minorApiLevel = 1\n        }\n    }",
            '    compileSdk = 37\n    ndkVersion = "27.3.13750724"')
    apply_voice(source, edit)
    apply_controls(source, edit)
    apply_gui(source, edit)
    apply_ptt(source, edit)
    apply_keyboard(source, edit)
    edit(package / "prefs/LauncherPreferences.java", "WoidWatchDisplayDefaults.RENDER_PERCENT",
         'DEFAULT_PREF.getInt("resolutionRatio", findBestResolution(ctx, isDevicePowerful))/100f;',
         'DEFAULT_PREF.getInt("resolutionRatio", net.kdt.pojavlaunch.WoidWatchDisplayDefaults.RENDER_PERCENT)/100f;')
    print(f"WoidWatch overlay applied to {rev}")

if __name__=="__main__":
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("checkout",type=Path)
    parser.add_argument("--pack",type=Path)
    args=parser.parse_args()
    prepare(args.checkout.resolve(),args.pack)
