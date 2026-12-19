<div dir="rtl" align="right">

# دليل هندسة تطبيقات ويندوز 11 لـ `VÆLITH Desktop 1.2 «NEON»`

> خلاصة تقنية ومعمارية موثّقة لاختيار أفضل تقنية لتطوير تطبيقات سطح مكتب ويندوز أوفلاين (`Offline-First`)، وما تم تطبيقه فعليًا في وحدة `:desktop` داخل `VÆLITH 1.2.0 «نيون»`.

---

## 1. مقارنة معماريات تطبيقات ويندوز الحديثة (`2025–2026`)

| المعيار | `Compose Multiplatform Desktop` (**خيار VÆLITH المعتمد**) | `Tauri 2 (Rust + WebView2)` | `WinUI 3 (C# / Windows App SDK)` |
| :--- | :--- | :--- | :--- |
| **مشاركة الشيفرة مع أندرويد** | **`100%` لنواة `:core:model` + `:core:security` + `:core:data`** (`Kotlin` واحد بلا ازدواج) | `0%` (إعادة كتابة المنطق بـ `Rust/TS`) | `0%` (إعادة كتابة كاملة بـ `C#`) |
| **محرك الرسم والأداء** | `Skia GPU` (`DirectX / OpenGL` عبر `Skiko`) — رسم `60fps` للكرة `3D` والحبر | `WebView2` (`Chromium`) | `DirectComposition / Win32` أصلي |
| **دعم العربية و`RTL`** | أصيل عبر `LocalLayoutDirection` + خطوط مضمّنة (`Readex Pro` + `IBM Plex Sans Arabic`) | ممتاز عبر `Chromium` | أصيل عبر `DirectWrite` |
| **استهلاك `RAM` بعد الضبط** | `~90–180 MB` مع ضبط `G1GC` وسقف `-Xmx768m` + `UseStringDeduplication` | `~45–80 MB` | `~50–90 MB` |
| **مظهر ويندوز `11` (`Mica / Snap`)** | يُفعَّل أصليًا عبر جسر `JNA` ← `dwmapi.dll` (`DwmSetWindowAttribute`) | عبر `Win32` في `Rust` | مدمج افتراضيًا |
| **الخصوصية والعمل أوفلاين** | `SQLCipher` مشفّر + `DPAPI` + `0` شبكة + `Inno Setup 6` (`HKCU`) | `SQLite/SQLx` + `0` شبكة | `SQLite` + `MSIX` |

**لماذا `Compose Multiplatform Desktop (Kotlin)` هو القرار الهندسي الأفضل لـ `VÆLITH`؟**
1. كل محرك جديد يُبنى لـ `1.2 «NEON»` في `:core:data` و`:core:security` (مثل خلاط الأصوات الثلاثي، مصحّح قارات الكرة الأرضية `EarthGlobeClipper`، الترقيم مثل وورد `SmartListEngine`، التشكيل والشعر العربي، ترقيم الإملاء الصوتي `VoicePunctuationProcessor`، وصيغة `.vaelith` المشفّرة) يعمل **فوراً على أندرويد وويندوز معاً من نفس السطر البرمجي!**
2. تلافي فجوة النسخة القديمة (`desktop-windows` C#/WebView2) التي كانت تتأخر عن أندرويد وتضاعف جهد الصيانة والأخطاء.

---

## 2. أفضل ممارسات هندسة ويندوز `11` المطبّقة في `VÆLITH Desktop 1.2`

1. **تكامل `Win32 DWM` أصلي (`DwmWindowEffects.kt`):**
   - `DWMWA_USE_IMMERSIVE_DARK_MODE (20)`: شريط عنوان وإطار داكن حقيقي متوافق مع ويندوز `10/11`.
   - `DWMWA_WINDOW_CORNER_PREFERENCE (33) = DWMWCP_ROUND`: زوايا نافذة دائرية أصلية لويندوز `11`.
   - `DWMWA_BORDER_COLOR (34)` و`DWMWA_CAPTION_COLOR (35)`: تلوين حدود النافذة بالبنفسجي الملكي (`Royal Amethyst`) المتناغم مع شعار `A1` الجديد.
   - `DWMWA_SYSTEMBACKDROP_TYPE (38)`: دعم `Mica` (`DWMSBT_MAINWINDOW`) و`Mica Alt` و`Acrylic` مع سقوط آمن تلقائي على ويندوز `10`.
   - `isWindowsSystemDarkTheme()`: قراءة تفضيل النظام مباشرة من `HKCU\...\Personalize\AppsUseLightTheme` عبر `JNA Advapi32Util`.
2. **ضبط ذاكرة الـ `JVM` واستقرار `Skiko` (`desktop/build.gradle.kts`):**
   - `-XX:+UseG1GC` و`-XX:MaxGCPauseMillis=20`: تقليل توقفات جامع الذاكرة لإبقاء حركة `Skia` ناعمة على `60fps`.
   - `-XX:+UseStringDeduplication` و`-Xms64m -Xmx768m`: خفض بصمة الذاكرة مع الروايات والملاحظات الضخمة.
   - `-Dsun.java2d.dpiaware=true`: حدة نصوص كاملة على شاشات `HiDPI` (`125% / 150% / 200%`).
3. **ربط الصيغ المزدوج في ويندوز بلا صلاحيات مسؤول (`HKCU` في `vaelith-setup.iss`):**
   - تسجيل `.vaelith` (`Vaelith.NotePackage`) إلى جانب `.mori` (`Vaelith.EncryptedVault`) تحت `HKCU\Software\Classes` (يدعم مسارات المستخدمين العربية `UTF-16` بلا أخطاء `ANSI`).
   - توجيه النقر المزدوج تلقائيًا إلى النسخة العاملة عبر `SingleInstanceBridge` دون فتح نوافذ مكررة.
4. **بناء الحزم والتوزيع الآمن (`jpackage + Inno Setup 6`):**
   - وضع `Portable` محمول عبر `portable.flag` يحفظ الخزنة داخل `./VaelithData/` مع تشفير `SQLCipher` و`PIN` مستقل (`USB-ready`).
   - وضع مثبّت قياسي `Vaelith-1.2.0-Neon-Setup.exe` مع دعم العربية والإنجليزية وتوليد `SHA256SUMS.txt`.

</div>
