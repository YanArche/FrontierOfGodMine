# Android Simple Voice Chat

The Android launcher uses the native microphone only after the user opts in via Android's permission dialog (in Minecraft: **Menu → Voice chat and microphone**; it is also available in launcher settings). Choosing this menu or declining the permission does not capture audio, start a voice chat, alter notification preferences, or change the device microphone state. Use Simple Voice Chat's own microphone test and push-to-talk. If it already attempted capture before the permission was granted, relaunch Minecraft.

The bundled OpenAL Soft ARM64 binary includes OpenSL recording, but Simple Voice Chat 2.6.22 requests float32 input, for which the OpenSL backend does not have the ordinary PCM fallback. This separate client-only mixin keeps the mod unmodified and uses standard mono PCM16 capture instead in the Android process; it converts the samples back to the existing mod input format. The mod controls actual capture/network transmission. No server, codec, desktop, playback or external assistant change. Do not copy this sidecar into the desktop or server pack.

Build with a Java 21+ JDK, the pack's Sponge Mixin jar and an engine LWJGL OpenAL jar:

    python android/voice/build.py --jdk-bin <bin> --mixin <mixin-jar> --lwjgl-openal <lwjgl-openal-jar> --out <woidwatch-android-voice-1.0.0.jar>

The Android pack lists the resulting sidecar only for the matching voicechat-neoforge-1.21.1-2.6.22.jar. Before release, use the actual phone to confirm the permission request, real microphone test level, push-to-talk, and receive audio with a consenting second player. Check the phone's global microphone toggle and unmute only WoidWatch if playback was muted for testing.
