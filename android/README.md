# WoidWatch Android

Экспериментальный Android-порт. Основа — Amethyst Android, преемник PojavLauncher. Точная ревизия движка закреплена в prepare_engine.py. Исходники и лицензия движка остаются в его рабочей копии. При распространении APK приложите соответствующий исходный код движка с изменениями, лицензии и уведомления.

## Сборка

1. Нужен dist/client.zip, соответствующий pack/index.json. Это клиентский payload.zip из настольного комплекта той же версии.
2. Выполните python android/build_pack.py. Скрипт проверит SHA-256 каждого файла и запишет dist/Frontier-Android.zip.
3. Выполните python android/prepare_engine.py <отдельная-папка-Amethyst> --pack dist/Frontier-Android.zip. Скрипт добавит экран WoidWatch и встроит пакет Frontier в приложение.
4. Из папки Amethyst выполните git submodule update --init --recursive. Собирайте :app_pojavlauncher:assembleDebug с JDK 21, JDK 8 для MioLibPatcher, Android SDK и NDK из требований закреплённой ревизии. Для этого исходного дерева указаны compileSdk 37 и NDK 27.3.13750724 и CMake 3.22.1. Сверьте порядок подготовки ресурсов и JRE с файлом .github/workflows/android.yml в Amethyst.
5. На Android откройте плитку WoidWatch и нажмите «Подготовить сборку». При первом запуске экран подгружает ARM64 Java 21 и открывает встроенный установщик NeoForge 21.1.267. По завершении вернитесь в WoidWatch и запустите выбранный профиль Frontier of God. Для установки Java и компонентов игры нужен интернет.

## Подписанный APK для Redmi Note 13 Pro 4G

После сборки используйте `android/package-apk.ps1` с путём до debug APK и каталога Android Build Tools. Скрипт создаёт или переиспользует отдельный ключ Windows-пользователя, выравнивает, подписывает и проверяет готовый APK. Храните каталог `%LOCALAPPDATA%/WoidWatch Android Signing` и его резервную копию в защищённом месте. Подпись должна совпадать при последующих обновлениях.

## Профиль телефона

Профиль использует 30 FPS, обзор и симуляцию 5 чанков, уменьшенную дальность сущностей и включённые субтитры. Minecraft 1.21.1 отклоняет симуляцию в 4 чанка. Мобильная комплектация исключает Iris, Distant Horizons, Essential, CustomSkinLoader и Create Better FPS. В уже установленном профиле WoidWatch переносит прежний Create Better FPS в папку `woidwatch-disabled`. Миры, настройки и пользовательские моды остаются в каталоге профиля.

На Redmi Note 13 Pro 4G и 5G нужно отдельно проверить рендерер и масштаб разрешения. Начните с 60% и 30 FPS, замерьте время кадра и нагрев после 20 минут в сгенерированном мире и при генерации новых чанков. На устройстве с 8 ГБ RAM начальный ориентир для Java — 3–4 ГБ, с корректировкой по фактическому расходу и выгрузкам приложения Android.

## Что требуется до релиза

- Собрать и установить APK на реальное устройство, проверить импорт, загрузку Java 21 и NeoForge, вход в мир, управление касанием и совместимость модов.
- Провести проверку модов и производительности на конкретном устройстве.
- Проверить живой вход WoidWatch на телефоне и подключение к серверу. Сессия хранится через Android Keystore, при запуске Frontier выдаются отдельные игровые билеты. Гардероб принимает PNG 64 × 64 для базового скина. Предметы выдаются из каталога.
- Проверить подключение к выделенному серверу после развёртывания службы аккаунтов. Совместные миры через ретранслятор зависят от ещё не готовой общей функции WoidWatch.

## Канал обновлений Android

После проверки подписи APK и его `versionCode` подготовьте манифест командой `tools/sign-launcher.ps1 -Build <versionCode> -AndroidApk <signed-apk>`. Для этого нужен закрытый ключ сертификата `launcher/release.cer` в хранилище текущего пользователя Windows. В согласованном релизе `android-v<versionCode>` имя APK должно быть `WoidWatch.apk`. Публикуйте `android/stable.json` после появления APK в релизе.

На вкладке «Аккаунт» WoidWatch проверяет подпись манифеста, размер и SHA-256 APK, версию, имя пакета и сертификат установленного приложения. Установку подтверждает пользователь в системном окне Android.

## Experimental performance check (debug package only)

- Keep the render scale fixed at 40% for an A/B pass. Take baseline samples after the world is fully visible; the game-ready log occurs before terrain finishes loading.
- Send only one of `light`, `geometry`, `light+geometry`, `restore` in the debug app's private `files/woidwatch-graphics-mode` file before launching Minecraft. The launcher consumes the command in the Frontier profile before game launch. With no file it does not touch graphics. MobileGraphicsProbeChecks verifies the patch/restore behavior on ordinary and exact-pack fixtures.
- `light` tests dynamic item lights off, flat Flywheel lighting, and simplified Sable dynamic shading. `geometry` tests 4 rendered chunks and 50% entity rendering distance. It does not change simulation distance, key bindings, mods, saves or the server. Compare one group at a time; restore between runs unless intentionally measuring the combined group.
- Run `android/measure_render_probe.ps1 -Adb <path-to-adb> -Seconds 60 -RotateCamera -Label <variant>` from the exact same position and camera heading after warmup. Capture a second sample after sustained play and test travel/loading separately. Note the thermal state, five-second FPS buckets and p95/p99 frame times. Do not mix samples taken in a menu or while entering the server.
- Treat scores as observed results, not release claims. Reference: Redmi Note 13 Pro 4G, 10000008 staging, 2560 MB Java heap, MobileGlues, 40% scale: 17.08 FPS averaged across 57.33 seconds on the server at the base during camera turns (p95 92.4 ms). Stable 25–30 FPS has not been demonstrated.
