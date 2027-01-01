<div dir="rtl" align="right">

# وثيقة التصميم المعماري: نسخة `VÆLITH 1.2.0 «نيون»` الكاملة لنظام لينكس

- **التاريخ:** `2026-12-31`
- **الحالة:** مسودة تصميم بانتظار المراجعة والاعتماد
- **المشروع المستهدف:** `desktop/` داخل مستودع `Moriyumi-v1-ui` (`VÆLITH`)
- **المسار المعماري المختار:** المسار 1 — توحيد وحدة `:desktop` عبر الأنظمة (`Windows 11` + `Linux`) مع حزم توزيع لينكس شاملة

---

## 1. الغرض والدافع (`Intent & Why`)

بعد إطلاق `VÆLITH 1.2.0` رسمياً على `Google Play` (أندرويد) و`Windows 11`، يهدف هذا المشروع إلى نقل **تطبيق سطح المكتب كاملاً بدون أي نقص في الميزات** إلى نظام **لينكس (`Linux x86_64`)** مع دعم أوسع مجموعة ممكنة من صيغ التوزيع (`AppImage`، `.deb`، `.rpm`، `.tar.gz`، بالإضافة إلى وصفات جاهزة لـ `Flatpak` و`Arch AUR`)، بحيث يستطيع مستخدم لينكس على أي توزيعة رئيسية تشغيل خزنته المشفّرة محلياً ونقلها بسلاسة بين أندرويد وويندوز ولينكس.

---

## 2. الأهداف، غير الأهداف، وما يُعدّ فشلاً (`Goals, Non-Goals & Anti-Goals`)

### الأهداف (`Goals`)
1. **تطابق كامل في الميزات (`100% Feature Parity`)** مع نسخة `Windows 11`: جميع الاستوديوهات (المحرر العربي/RTL، قارئ ومعلّق `PDF`، دفاتر الحبر، خريطة المعرفة، غابة الأفكار، المجموعة الشمسية `3D`، التقويم، كانبان، بطاقات `SM-2`، استوديو المؤلف، أصوات التركيز الـ `13`، الإنجازات والملصقات، الخزنة البديلة، كبسولة الزمن، الملاحظات السرية، والنسخ الاحتياطي المشفّر `MYV4`).
2. **خصوصية مطلقة دون اتصال (`100% Offline-First`)**: صفر اتصالات شبكة وقت التشغيل، وتشفير كامل لقاعدة البيانات عبر `SQLCipher` (`io.github.willena:sqlite-jdbc:3.53.4.0`).
3. **توافق كامل مع خزائن ونسخ أندرويد وويندوز**:
   - استعادة وتصدير ملفات `MYV4` المشفّرة وملفات `.vaelith` بدون أي تحويل.
   - فتح الخزائن المحمولة (`vault.key.portable`) والخزائن المحمية بـ `PIN` (`vault.key.pin`) مباشرة عند نقل المجلد بين ويندوز ولينكس.
4. **تكامل أصيل مع بيئات لينكس (`GNOME`, `KDE Plasma`, `XFCE`, `Cinnamon`, `Sway/Hyprland`)**: مسارات `XDG`، حماية مفاتيح عبر `Secret Service` مع تراجع آمن `0600`، مربعات حوار أصلية تدعم العربية، إشعارات `libnotify`، تشغيل تلقائي عبر `~/.config/autostart`، وملف `.desktop` لتفعيل «فتح باستخدام `VÆLITH`».
5. **بناء آلي موثوق على `GitHub Actions` (`ubuntu-latest`)** ينتج ويختبر الحزم الأربع تلقائياً (`AppImage`، `.deb`، `.rpm`، `.tar.gz`) دون أي تأثير على بناء ويندوز (`windows-ci.yml`) أو أندرويد (`ci.yml`).

### غير الأهداف (`Non-Goals`)
- دعم معمارية `ARM64` (`aarch64`) في هذه المرحلة (يمكن إضافتها لاحقاً في `linux-ci.yml` عبر مشغّل `ubuntu-24.04-arm` بعد التأكد من حزم `Skiko`/`SQLCipher`).
- بناء متجر سحابي أو مزامنة عبر خوادم خارجية.
- التقديم المباشر إلى مستودعات `Flathub` أو `AUR` من خلال `CI` (نجهّز ملفات التعريف الصحيحة فقط داخل المستودع ليعتمدها المطور عند النشر).

### ما يُعدّ فشلاً حتى لو اشتغل التطبيق تقنياً (`Anti-Goals`)
- كسر أو تراجع أي اختبار أو ميزة في نسخة `Windows 11` (`:desktop:test` `92/92` و`windows-ci.yml`).
- مسح أو إتلاف أو إعادة تهيئة `vaelith.db` أو ملفات المفاتيح عند فشل `Secret Service` أو إدخال `PIN` خاطئ.
- انهيار التطبيق (`Crash`) على بيئة لينكس بدون `SystemTray` (مثل `GNOME/Wayland`) أو بدون `zenity`/`notify-send`/`espeak-ng`/`ffplay` أو بدون بطاقة صوت.
- تشوّه الحروف العربية (`□□□`) في شريط القوائم أو مربعات الحوار أو مسارات الملفات.

---

## 3. القيود التقنية (`Constraints`)

- **المكدس الثابت:** `Kotlin 2.1.20`، `Compose Multiplatform 1.8.2`، `JDK 17 (Temurin)`، `SQLCipher (sqlite-jdbc 3.53.4.0)`، `Apache PDFBox 3.0.4`، `JNA 5.16.0`.
- **الخطوط العربية:** مضمّنة مسبقاً في `desktop/src/main/resources/fonts/` (`IBM Plex Sans Arabic` و`Readex Pro`) وتُحمّل مباشرة داخل `Skia/Compose`، بينما قوائم `Swing` (قائمة الأيقونة المصغّرة) تستخدم خطاً عربياً مدمجاً (`Font.createFont` من نفس مورد `ibm_plex_sans_arabic_regular.ttf`) بدلاً من الاعتماد على `Segoe UI` الغائب في لينكس.
- **بيئة التطوير والتحقق:** جهاز المطور الحالي يعمل بنظام ويندوز، لذلك تُشغّل اختبارات الوحدة المشتركة محلياً على `JVM`، بينما تُشغّل اختبارات التكامل الفعلية لنظام لينكس وبناء وفحص حزم `AppImage`/`.deb`/`.rpm`/`.tar.gz` داخل `GitHub Actions` على `ubuntu-latest`.

---

## 4. المسارات المعمارية التي دُرست (`Approaches`)

| المسار | الوصف | المقايضات | القرار |
| :--- | :--- | :--- | :--- |
| **المسار 1: توحيد `:desktop` + حزم لينكس الشاملة** | إبقاء وحدة `:desktop` واحدة مع جسور نظامية (`DesktopPlatform`) لـ `Windows` و`Linux`، وبناء `AppImage` + `.deb` + `.rpm` + `.tar.gz` + قوالب `Flatpak`/`AUR`. | يحتاج إعادة تنظيم نظيفة لـ `5` ملفات نظامية دون تكرار أي كود واجهة أو منطق أعمال. | **معتمد (اختيار المستخدم)** |
| **المسار 2: وحدة منفصلة `desktop-linux/`** | نسخ وحدة سطح المكتب لفصل لينكس عن ويندوز. | تكرار ~40 ملف واجهة واستوديو وتضاعف كلفة الصيانة والانحراف السريع بين النسختين. | مرفوض |
| **المسار 3: `Flatpak` فقط** | الاقتصار على حزمة `Flatpak` معزولة عبر `xdg-desktop-portal`. | يستبعد شريحة واسعة من مستخدمي `.deb`/`.rpm`/`AppImage` ويقيّد الوضع المحمول على فلاشة. | مرفوض (يُضمَّن `Flatpak` كمكمل فقط) |

---

## 5. التصميم المعماري التفصيلي (`Architecture & Components`)

### 5.1 طبقة اكتشاف النظام وتوحيد الجسور (`desktop/platform/`)
نضيف حزمة صغيرة ونظيفة `com.moryjin.vaelith.desktop.platform` دون كسر التوافق مع الاختبارات الحالية في `desktop/win32/` (تُبقى الأسماء العامة المتوقعة في الاختبارات أو تُحيل عبر Facade):

- **`DesktopOs` (`WINDOWS`, `LINUX`, `MACOS`, `OTHER`)**: يقرأ `os.name` بدقة مع قابلية الحقن في الاختبارات.
- **`DesktopPaths`**:
  - **الوضع المحمول (`PORTABLE`)**: يفحص `portable.flag` بجانب المسار التنفيذي الفعلي، وبجانب مسار ملف `.AppImage` (عبر متغير البيئة `$APPIMAGE` لأن `AppImage` يفك نفسه في `/tmp/.mount_*` المؤقت!)، وبجانب `user.dir`. عند وجوده يخزّن الخزنة في `<dir>/VaelithData`.
  - **الوضع القياسي (`STANDARD`) على لينكس**:
    1. إذا وُجدت خزنة قديمة في `~/.vaelith/vaelith.db` ولم توجد خزنة في مسار `XDG`، يستمر باستخدام `~/.vaelith` تلقائياً لمنع «اختفاء» بيانات أي مستخدم قديم.
    2. وإلا يعتمد معيار `XDG Base Directory`: `$XDG_DATA_HOME/vaelith` (افتراضياً `~/.local/share/vaelith`) لملفات الخزنة، و`$XDG_CONFIG_HOME/vaelith` (افتراضياً `~/.config/vaelith`) للإعدادات المساعدة.
    3. يضبط صلاحيات مجلد الخزنة على `0700` (`rwx------`) وملفات المفاتيح وقاعدة البيانات على `0600` (`rw-------`) عبر `PosixFilePermissions` على لينكس.
  - **الوضع القياسي على ويندوز**: يبقى مطابقاً حرفياً (`%APPDATA%\Vaelith`).

### 5.2 حماية مفاتيح الخزنة على لينكس (`LinuxSecretProtector` + `VaultKeyManager`)
- تحافظ `VaultKeyManager` على مبدأ عدم لمس `vaelith.db` أبداً عند الخطأ، وتفصل اسم ملف المفتاح المرتبط بنظام التشغيل:
  - على ويندوز: `vault.key.dpapi` (بواسطة `WindowsDpapiBridge` — دون أي تغيير على سلوك ويندوز الحالي).
  - على لينكس: `vault.key.linux` (بواسطة `LinuxSecretProtector` الذي يطبّق `SecretProtector`).
  - على كلا النظامين: `vault.key.pin` و`vault.key.portable` مشتركان `100%` بنفس تنسيق `PBKDF2-HMAC-SHA256` (`600,000` دورة) + `AES-256-GCM`.
- **آلية عمل `LinuxSecretProtector` (بترويسة ثنائية مُرقّمة لمنع أي التباس):**
  1. **التنسيق `VLS1` (الأولوية الأولى — `libsecret-1.so.0` عبر `JNA 5.16.0` مع تراجع إلى `secret-tool`):**
     - يتصل مباشرة بمكتبة النظام المثبّتة افتراضياً على أغلب توزيعات سطح المكتب (`libsecret-1.so.0` على `Ubuntu`/`Fedora`/`Debian`/`KDE`) عبر `JNA` (`secret_password_store_sync` / `secret_password_lookup_sync`) ليعمل التشفير عبر `GNOME Keyring` أو `KWallet` مباشرة حتى داخل `AppImage` و`.tar.gz` دون الحاجة لتثبيت `libsecret-tools`، مع تراجع ثانوي إلى `secret-tool` إن تعذّر تحميل المكتبة.
     - يولّد مفتاح تغليف عشوائي (`256-bit`) ويحفظه في سلسلة مفاتيح المستخدم تحت السمات: `application=vaelith`, `key=vault-master-key`, `vault_id=<sha256-prefix-of-vaultDir>`.
     - يشفّر البيانات (`plain`) بـ `AES-256-GCM` مع `IV` عشوائي `12` بايت وبيانات مصادقة `AAD = "VLS1"`.
  2. **التنسيق `VLF1` (تراجع آمن تلقائي فقط عند غياب خدمة `org.freedesktop.secrets` بالكامل مثل `i3`/`Sway`/`Hyprland` أو الجلسات الخفيفة):**
     - يولّد مفتاح تغليف عشوائي (`256-bit`) ويحفظه في `$XDG_CONFIG_HOME/vaelith/vault-master-<vaultId>.key` بصلاحيات `0600` صارمة داخل مجلد `0700`.
     - يمزجه بـ `SHA-256` مع معرّف الجهاز (`/etc/machine-id` أو `/var/lib/dbus/machine-id`) واسم المستخدم (`user.name`) لتوليد مفتاح التغليف، ثم يشفّر البيانات بـ `AES-256-GCM` (`AAD = "VLF1"`).
     - يعرض شارة واضحة في شاشة إعدادات الأمان توصي بتفعيل رمز `PIN` عند العمل على وضع `VLF1`.
  3. **معالجة قفل سلسلة المفاتيح (`KeyringLocked` — قابل للاسترداد، بدون خفض أمني صامت):**
     - نضيف حالة `UnlockResult.KeyringUnavailable(reason)` (منفصلة عن `CorruptedKeyFile`) بحيث إذا كانت خدمة `org.freedesktop.secrets` مقفلة مؤقتاً عند تشغيل الجهاز (`--minimized`) أو ألغى المستخدم نافذة فتح الـ `Keyring`، تعرض الشاشة رسالة واضحة مع زر **«إعادة المحاولة»** (دون إظهار رسالة تلف مزيفة للخزنة ودون لمس `vaelith.db`).
     - عند التهيئة أو إيقاف الـ `PIN`: إذا كانت خدمة `org.freedesktop.secrets` نشطة لكنها مقفلة/مرفوضة، يفشل الحفظ بأمان (`Fail Closed`) ويطلب إعادة المحاولة أو الإبقاء على رمز `PIN` بدلاً من الخفض الصامت إلى `VLF1`.
     - عند فك التشفير (`unprotect`): يقرأ أول `4` بايت (`VLS1` أو `VLF1`) ويفك بها حصراً؛ أي ترويسة مجهولة أو فشل مصادقة `AEADBadTagException` يُبلغ كـ `CorruptedKeyFile` دون مسح أو تعديل أي ملف.

### 5.3 مربعات اختيار الملفات والمجلدات (`DesktopFileDialogs` / تحديث `WindowsFileDialogs`)
- تبقى توقيعات الدوال الحالية (`pickOpenFile`, `pickSaveFile`, `pickDirectory`) متوافقة مع كل الاستوديوهات (`NotesWorkspaceStudio`, `PdfViewerStudio`, `SettingsAndBackupStudio`, `DesktopAuthorStudioSection`) لتقليل التعديلات وتجنب أي أخطاء.
- **سلسلة التنفيذ على لينكس (`LinuxFileDialogs`)**:
  1. **`zenity`** (الافتراضي في `GNOME`, `XFCE`, `Cinnamon`, `MATE`): يدعم `--file-selection`, `--save --confirm-overwrite`, `--directory`, `--file-filter` ومسارات `UTF-8` العربية الكاملة.
  2. **`kdialog`** (الافتراضي في `KDE Plasma`): يدعم `--getopenfilename`, `--getsavefilename`, `--getexistingdirectory` مع مرشّحات الصيغ.
  3. **التراجع الآمن (`Swing JFileChooser` / `AWT FileDialog`)**: عند غياب `zenity` و`kdialog`، مع استخدام الخط العربي المضمّن لتجنب المربعات الفارغة.
- **قواعد الأمان:** تشغيل العمليات عبر `ProcessBuilder` بمصفوفة معاملات مباشرة (دون `sh -c` أبداً لمنع حقن الأوامر)، وقراءة `stdout` بترميز `UTF-8` مع تفريغ متزامن لـ `stderr` ومهلة زمنية تمنع التعليق.

### 5.4 التشغيل التلقائي (`Autostart`)، الإشعارات، والأيقونة المصغّرة (`Tray`)
- **التشغيل التلقائي (`DesktopStartupManager` / تحديث `WindowsStartupRegistry`)**:
  - على ويندوز: يستمر باستخدام سجل `HKCU\...\Run` كما هو.
  - على لينكس: يقرأ/يكتب/يحذف `~/.config/autostart/vaelith.desktop` (`Type=Application`, `Name=VÆLITH`, `Exec="<resolved-exe>" --minimized`, `X-GNOME-Autostart-enabled=true`). يعتمد `$APPIMAGE` إن كان التطبيق يعمل من `AppImage` حتى لا يكتب مسار `/tmp/.mount_*` المؤقت!
- **الإشعارات والأيقونة (`WindowsTrayAndToast` → دعم لينكس أصيل)**:
  - **الإشعارات على لينكس:** استدعاء `notify-send` (`-a "VÆLITH" -i vaelith -- <title> <body>`) مع حماية `ProcessBuilder` (بدون `shell`) وتراجع صامت إلى `TrayIcon.displayMessage` إن توفر.
  - **الخط العربي في قائمة `JPopupMenu`:** تحميل `ibm_plex_sans_arabic_regular.ttf` من الموارد المدمجة كأولوية على لينكس (وكتراجع على ويندوز) بدلاً من `Segoe UI`.
  - **مقاومة `Wayland`/`GNOME`:** إذا كانت `SystemTray.isSupported()` ترجع `false` أو فشل `tray.add(icon)`، لا ينهار التطبيق أبداً؛ ويتحوّل زر إغلاق النافذة (`onCloseRequest`) تلقائياً إلى الإغلاق النظيف (`exitAppCleanly`) بدلاً من إخفاء النافذة بلا وسيلة لاسترجاعها!
- **تأثيرات النافذة (`DwmWindowEffects`)**:
  - تبقى Win32-only مع حماية `Platform.isWindows()` الصارمة، وتخفي شاشة الإعدادات خيار «خلفية ويندوز 11 (`Mica/Acrylic`)» تلقائياً على لينكس، وتعرض «التشغيل التلقائي مع لينكس» بدلاً من «ويندوز».

### 5.5 الوسائط والصوت والنطق على لينكس (`desktop/media/`)
- **توافق الصوتيات الجاهز:** `DesktopAmbientSoundEngine` (أصوات التركيز الـ `13`)، `DesktopAchievementSoundPlayer` (نغمات الإنجاز)، و`DesktopAudioRecorder` (تسجيل الملاحظات الصوتية) مبنية على `javax.sound.sampled` وتعمل أصلاً عبر `PipeWire`/`PulseAudio`/`ALSA` على لينكس (مع التأكد من معالجة غياب جهاز الصوت دون استثناء).
- **تشغيل الملاحظات الصوتية (`WindowsMediaFoundationPlayer` → إضافة مسار لينكس):**
  - لملفات `.wav`: تعمل مباشرة بـ `javax.sound.sampled.Clip` (مشترك بين ويندوز ولينكس).
  - لملفات `.m4a`/`.mp3`/`.aac` (القادمة من أندرويد): على لينكس يُشغّل مشغّل محلي متوفر بالترتيب (`ffplay -nodisp -autoexit -loglevel quiet` ← `mpv --no-video --really-quiet` ← `gst-play-1.0 --quiet` ← `paplay` للملفات المدعومة) مع إدارة دورة حياة العملية (`destroyForcibly()` عند `stop()`/`close()`) وعرض رسالة واضحة إن لم يوجد مشغّل `AAC` على النظام.
- **النطق النصي (`WindowsSapiTtsEngine` → إضافة مسار لينكس):**
  - على لينكس: يستدعي `spd-say` (مع `-l ar` للنص العربي أو `-l en` للإنجليزي) أو `espeak-ng` (`-v ar` / `-v en`) على خيط الخلفية نفسه مع إيقاف فوري للعملية عند `stop()` وتراجع صامت عند غيابهما.
- **الإملاء الصوتي (`WindowsSpeechToTextEngine` → رسالة وتوجيه مناسب للينكس):**
  - على لينكس: يعرض رسالة واضحة للمستخدم أن الإملاء المحلي التلقائي يحتاج محرك صوتي محلي (أو استخدام أداة الإملاء المدمجة في بيئة سطح المكتب)، دون ذكر «ويندوز فقط» أو `Win + H`.

### 5.6 ملف `.desktop` وربط الصيغ (`Open With VÆLITH`)
- إنشاء `desktop/packaging/linux/io.github.moryjin.Vaelith.desktop`:
  - `Exec=vaelith %F`
  - `MimeType=application/pdf;application/vnd.openxmlformats-officedocument.wordprocessingml.document;text/markdown;text/plain;application/x-vaelith-note;application/x-vaelith-vault;`
  - `StartupWMClass=com-moryjin-vaelith-desktop-app-MainKt` (لمنع ظهور أيقونة مكررة في شريط المهام على `GNOME`/`KDE`).
- إنشاء `desktop/packaging/linux/vaelith-mime.xml` لتسجيل امتدادَي `.vaelith` و`.mori` في قاعدة `shared-mime-info`.
- في `Main.kt` (`extractImportableFilePathsFromArgs` / `extractVaelithPackagePathFromArgs` / `extractMoriPathFromArgs`): معالجة روابط `file://` المرمّزة (`URI`) التي تمررها بعض مديري ملفات لينكس عند السحب أو «فتح باستخدام» وتحويلها إلى مسار `Path` عربي سليم.

### 5.7 التحزيم الشامل وبناء `GitHub Actions` (`desktop/packaging/linux/` + `.github/workflows/linux-ci.yml`)
1. **ضبط `desktop/build.gradle.kts`:**
   - دعم صيغ لينكس (`TargetFormat.Deb`, `TargetFormat.Rpm`, `TargetFormat.AppImage` أو `createDistributable`) مع إبقاء إعدادات ويندوز سليمة `100%` (اختيار الصيغ حسب نظام التشغيل المضيف حتى لا يفشل `Gradle` على ويندوز أو لينكس).
   - إضافة كتلة `linux { iconFile.set(...); packageName = "vaelith"; debMaintainer = "Moryjin"; menuGroup = "Office;Utility;"; appCategory = "Office" }`.
   - تمرير خاصية `-Dsun.java2d.xrender=true` عند الحاجة مع إبقاء `-Dfile.encoding=UTF-8` و`-XX:+UseG1GC -Xms64m -Xmx768m`.
2. **سكربت البناء الشامل `desktop/packaging/linux/build-linux-dist.sh`:**
   - يشغّل `./gradlew :desktop:createDistributable --no-daemon` لإنتاج `app-image` كامل يتضمن `JRE 17` المقلّص (`jlink`) و`Skiko Linux x64` و`SQLCipher Linux x64`.
   - يُنتج تلقائياً **الأربع حزم النهائية** داخل `desktop/build/release-assets-linux/`:
     1. **`Vaelith-1.2.0-Neon-x86_64.AppImage`**: يُبنى عبر `appimagetool-x86_64.AppImage` (`--appimage-extract-and-run` للعمل داخل حاويات `CI` بدون `FUSE`) من بنية `AppDir` كاملة (`AppRun`، `.desktop`، أيقونة `256×256`، `metainfo.xml`).
     2. **`vaelith_1.2.0_amd64.deb`**: يُبنى عبر `dpkg-deb --build` مع مسار تثبيت `/opt/vaelith`، رابط `/usr/bin/vaelith`، ملف `.desktop`، الأيقونة، `vaelith-mime.xml`، وسكربتات `postinst`/`postrm` لتحديث قواعد النظام.
     3. **`vaelith-1.2.0-1.x86_64.rpm`**: يُبنى عبر `rpmbuild -bb` من ملف `vaelith.spec` منظم بنفس البنية والاعتماديات الخفيفة (`libx11`, `libxext`, `libxrender`, `libxtst`, `libxi`, `alsa-lib`، وتوصية اختيارية لـ `libsecret` و`zenity` و`libnotify`).
     4. **`vaelith-v1.2.0-linux-x64-portable.tar.gz`**: أرشيف محمول جاهز يحتوي `portable.flag`، مشغّل `vaelith.sh`، سكربت اختياري `install-desktop-entry.sh`، و`README-Linux.txt`.
   - يُصدر **`SHA256SUMS-linux.txt`** لجميع الحزم الأربع.
3. **وصفات التوزيعات الإضافية داخل `desktop/packaging/linux/` (قرار التصميم المعتمد للبداية السريعة):**
   - `flatpak/io.github.moryjin.Vaelith.yml` + `io.github.moryjin.Vaelith.metainfo.xml` + `flatpak/README.md`: ملف `AppStream` قياسي (يُستخدم أيضاً داخل `AppImage`) مع **قالب `Flatpak` مبدئي لإعادة تحزيم حزمة `.tar.gz`** للتجربة المحلية بـ `flatpak-builder` (ملاحظة صريحة: التقديم الرسمي لاحقاً لمتجر `Flathub` يتطلب مرحلة منفصلة لبناء `Gradle` بدون إنترنت وتكامل بوابات `xdg-desktop-portal` عبر `D-Bus`).
   - `aur/PKGBUILD`: قالب جاهز لـ `Arch Linux` (`vaelith-bin`) مبني على حزمة `.tar.gz` الرسمية.
4. **مسار `.github/workflows/linux-ci.yml` على `ubuntu-latest`:**
   - يُفعَّل عند الدفع لـ `main` (تعديلات `desktop/**`, `core/**`, `gradle/**`, `.github/workflows/linux-ci.yml`) أو `workflow_dispatch` (مع خيار `release_tag` للرفع اليدوي فقط — لا ينشر تلقائياً بدون أمر صريح).
   - يشغّل جميع الاختبارات (`:core:model:test`, `:core:security:test`, `:core:data:test`, `:desktop:test`) على لينكس الحقيقي للتحقق الفعلي من تحميل `SQLCipher .so` و`LinuxSecretProtector` و`SingleInstanceBridge` و`DesktopPaths` على لينكس!
   - يبني الحزم الأربع، ويفحصها آلياً (`dpkg-deb --info`، `rpm -qpi`، `tar -tzf`، وفحص تنفيذ `AppRun` / استخراج `AppImage`)، ثم يرفعها كـ `CI Artifact` باسم `vaelith-v1-linux-x64-releases`.

---

## 6. ما يُترك للمُنفّذ (`Left to the Builder`)

- تفاصيل تسمية الدوال المساعدة الداخلية (`internal`) وهيكل اختبارات الوحدة لـ `LinuxSecretProtector` و`LinuxFileDialogs` و`LinuxAutostart` و`DesktopPaths` و`file://` URI decoding.
- اختيار نسخة `appimagetool` المثبتة ببصمة `SHA-256` في `linux-ci.yml` لضمان بناء حتمي آمن (`pinned SHA256`).
- التحقق من عدم وجود أي تحذيرات `Compose/Gradle` جديدة على كل من `windows-latest` و`ubuntu-latest`.

</div>
