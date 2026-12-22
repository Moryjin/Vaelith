<div dir="rtl" align="right">

# الدروس المستفادة في مشروع `Moriyumi` (`Lessons_Learned.md`)

> سجل حي للأخطاء التي رُصدت أو تم تفاديها أثناء إعادة بناء `Moriyumi v2.0.0` لضمان عدم تكرارها مستقبلاً.

---

## 1. تجنب `Smart-Cast` عبر وحدات `Kotlin` المختلفة وعمليات `!!` غير الآمنة

- **الخطأ / الملاحظة (`Mistake`)**: استخدام `unlockedSticker!!` أو محاولة `smart-cast` لخصائص عامة قابلة للإلغاء (`nullable`) قادمة من وحدة `Gradle` أخرى (`:core:model`) يؤدي لفشل الترجمة في `Kotlin` أو مخاطرة استثناء وقت التشغيل.
- **السبب الجذري (`Root Cause`)**: المترجم لا يضمن ثبات خاصية عامة معرّفة في وحدة أخرى أو قيمة `Compose State` بين لحظة الفحص ولحظة القراءة.
- **بروتوكول الوقاية (`Future Prevention Protocol`)**: إسناد القيمة القابلة للإلغاء دائماً إلى متغير محلي `val item = stateValue` قبل فحص `if (item != null)` في جميع شاشات `Compose` ومحركات البيانات.

---

## 2. جودة الأصول البصرية في `Pillow` مع غياب `libraqm` على `Windows`

- **الخطأ / الملاحظة (`Mistake`)**: رسم نصوص عربية مباشرة عبر `Pillow` دون `libraqm` يسبب تقطع الحروف وعكس اتجاهها، كما أن رسم الأيقونات بدقة `1x` يترك حواف مسننة، وتفريغ الأشكال بدوائر مصمتة فوق التدرجات يفسد الانسجام البصري.
- **السبب الجذري (`Root Cause`)**: افتقار بيئة `Pillow` المحلية لمحرك تشكيل النصوص المعقدة (`HarfBuzz/Raqm`) وضعف تنعيم الحواف عند الدقة الأصلية.
- **بروتوكول الوقاية (`Future Prevention Protocol`)**:
  1. توليد الأيقونات بتقنية `4x Supersampling` (`2048px -> 512px LANCZOS`) والبانرات بدقة `2x`.
  2. استخدام قناع ألفا (`L mask`) لتفريغ تفاصيل الشعارات بدلاً من التغطية بلون ثابت.
  3. قياس أبعاد جميع كبسولات النصوص عبر `draw.textbbox(...)` وإخضاع كل أصل لفحص بصري مستقل (`Visual QA`) قبل الاعتماد.

---

## 3. حظر رفع ملفات `.env` أو الاعتماد على `localStorage` في تطبيقات الهاتف

- **الخطأ / الملاحظة (`Mistake`)**: احتوت النسخة القديمة `v1.0.0` على ملف `.env` مرفوع داخل المستودع واعتماد `noteService.ts` على `localStorage` غير الموجود أصلاً في بيئة `Android Native`.
- **السبب الجذري (`Root Cause`)**: الاعتماد على قوالب ويب مولّدة تلقائياً دون مراجعة أمنية أو اختبار حفظ فعلي على الجهاز.
- **بروتوكول الوقاية (`Future Prevention Protocol`)**: فرض بوابة فحص تلقائية في `.github/workflows/ci.yml` تفشل البناء فوراً عند وجود `.env` أو حزم إعلانات، واعتماد `Room SQLite` و`PBKDF2-SHA256` و`AES-256-GCM` كمعيار إلزامي.

---

## 4. فشل `WScript.Shell.CreateShortcut` مع أسماء الاختصارات العربية على ويندوز

- **الخطأ / الملاحظة (`Mistake`)**: فشل مثبّت `Moriyumi-v6.0.0-Remai-Setup.exe` عند نسبة `84%` برسالة `Unable to save shortcut "...\Moriyumi\????? ????? Moriyumi.lnk"`.
- **السبب الجذري (`Root Cause`)**: تمرير اسم اختصار عربي (`إلغاء تثبيت Moriyumi.lnk`) إلى `WScript.Shell.CreateShortcut` التي تعتمد صفحة الترميز القديمة `ANSI` فتستبدل الحروف العربية بـ `?` الممنوع في أسماء ملفات `NTFS`.
- **بروتوكول الوقاية (`Future Prevention Protocol`)**:
  1. عدم استخدام `WScript.Shell` نهائياً لإنشاء اختصارات `.lnk`؛ الاعتماد حصراً على واجهة ويندوز الأصلية `IShellLinkW + IPersistFile` (`UTF-16 Unicode`) التي تدعم المسارات العربية (بما فيها أسماء مستخدمي ويندوز بالعربية).
  2. تسمية ملفات `.lnk` بأسماء `ASCII` نظيفة وموحّدة (`Moriyumi.lnk` و`Uninstall Moriyumi.lnk`)، واختبار إنشاء الاختصارات فعلياً على ويندوز قبل النشر.

---

## 5. انهيار `Room onValidateSchema` عند ترقية `v6.0.0 → v7.0.0` بسبب فهارس غير معلنة في `@Entity`

- **الخطأ / الملاحظة (`Mistake`)**: عند تثبيت `Moriyumi v7.0.0` فوق `v6.0.0` على أندرويد، كانت الشاشة الرئيسية تظهر للحظة (`~300ms`) ثم يغلق التطبيق فوراً.
- **السبب الجذري (`Root Cause`)**: نفّذت `MIGRATION_5_6` أوامر `CREATE INDEX IF NOT EXISTS idx_notes_calendar / idx_notes_planet / idx_notes_country` (ومثلها سابقاً في `MIGRATION_2_3` و`MIGRATION_3_4`) بينما لم يُعلن `@Entity(tableName = "notes")` عن أي `indices`. عند فتح القاعدة بعد الترقية، تقارن `Room` مجموعة الفهارس المتوقعة الفارغة (`indices = []`) مع الفهارس الفعلية في `SQLite` فتطرح `IllegalStateException: Migration didn't properly handle: notes(...)`.
- **بروتوكول الوقاية (`Future Prevention Protocol`)**:
  1. عدم تنفيذ `CREATE INDEX` داخل أي `Migration` ما لم يكن الفهرس معلناً صراحةً ومطابقاً حرفياً في `@Entity(indices = [...])`.
  2. تنظيف أي فهارس قديمة غير معلنة عبر `DROP INDEX IF EXISTS` في الترقية.
  3. إلزامية اختبار `MoriyumiMigrationContractTest` داخل `:core:database` الذي يفحص جميع جمل `SQL` في الهجرات ضد حقول وفهارس `@Entity` في كل تشغيل `CI`.

---

## 6. خطأ `ART VerifyError` (`copy1 v12<-v281`) عند تضخّم دالة `@Composable` ضخمة بعد تغليف النصوص

- **الخطأ / الملاحظة (`Mistake`)**: انهار التطبيق عند فتح شاشة المحرر (`NoteEditorScreen`) على محاكي أندرويد برسالة `java.lang.VerifyError: copy1 v12<-v281 type=Reference: Composer`.
- **السبب الجذري (`Root Cause`)**: احتوت دالة `NoteEditorScreen` الواحدة على أكثر من `2,000` سطر؛ وعند تغليف عشرات النصوص الثابتة باستدعاءات `tr(...)` / `trf(...)`، تجاوز عدد سجلات `DEX` المحلية للدالة عتبة `v256` (`v281`) مما أدى لرفض `ART` للتحقق من الدالة وقت التشغيل.
- **بروتوكول الوقاية (`Future Prevention Protocol`)**:
  1. تفكيك أي دالة `@Composable` كبيرة إلى دوال فرعية متماسكة (`NoteEditorPropertiesSection`, `NoteEditorFormattingRibbon`, إلخ) لإبقاء عدد السجلات المحلية منخفضاً وتسريع إعادة التركيب.
  2. اختبار فتح الشاشات الرئيسية فعلياً على المحاكي + إجراء فحص بصري للّقطات (`Visual QA`) قبل أي إصدار لمتجر `Google Play`.

---

## 7. حجب اكتشاف `Google Drive` على أندرويد 11+ بسبب غياب `<queries>` في `AndroidManifest.xml`

- **الخطأ / الملاحظة (`Mistake`)**: كان زر **«نسخ إلى Drive»** يستدعي `baseIntent.resolveActivity(packageManager)` للتحقق من وجود `com.google.android.apps.docs`، لكنه كان يرجع `null` دائماً على أندرويد `11+` (`API 30–36`) مما يجبره على فتح قائمة المشاركة العامة بدلاً من فتح نافذة **«تحميل إلى Drive»** مباشرة.
- **السبب الجذري (`Root Cause`)**: منذ أندرويد `11`، يفرض النظام فلترة رؤية الحزم (`Package Visibility`) على `resolveActivity` ما لم يُعلن التطبيق صراحةً عن الحزمة المستهدفة داخل `<queries>` في `AndroidManifest.xml`.
- **بروتوكول الوقاية (`Future Prevention Protocol`)**:
  1. التصريح الصريح بـ `<queries><package android:name="com.google.android.apps.docs" /></queries>` داخل `AndroidManifest.xml` (صفر صلاحيات إضافية وصفر إذن إنترنت) مع حماية `runCatching` للرجوع إلى `Intent.createChooser` عند تعذّر التشغيل.
  2. التحقق الحي من استدعاء `UploadMenuActivity` على جهاز أندرويد حقيقي عند أي تعديل على مسار النسخ الاحتياطي.

---

## 8. انهيار `Android ICU PatternNative` بسبب `}` غير مُهرّبة داخل `Regex` في محرك `LaTeX` (نجح على `JVM` وانهار على `HONOR 200 Pro`)

- **الخطأ / الملاحظة (`Mistake`)**: عند فتح تبويب «الرياضيات و`LaTeX`» على الهاتف الحقيقي (`HONOR 200 Pro` · `Android 17`) انهار التطبيق فوراً بـ `java.util.regex.PatternSyntaxException: Syntax error in regexp pattern near index 17: \\frac\{([^{}]+)}\{([^{}]+)}` رغم نجاح جميع اختبارات `JVM` الـ `173` بنسبة `100%`.
- **السبب الجذري (`Root Cause`)**: محرك `OpenJDK` على سطح المكتب يتسامح مع حرف `}` غير المُهرّب خارج مكرّر الكمية `{n,m}`، بينما محرك `Android ICU` الأصلي (`com.android.icu.util.regex.PatternNative`) يرفض أي `}` حرفية غير مُهرّبة بـ `\}`.
- **بروتوكول الوقاية (`Future Prevention Protocol`)**:
  1. تهريب كل قوس إغلاق حرفي (`\}` و`\]`) صراحةً داخل جميع أنماط `Regex(...)` في الوحدات المشتركة (`:core:data` و`:app`).
  2. اختبار جميع التبويبات الحساسة فعلياً على هاتف أندرويد حقيقي (بنسخة `R8` مضغوطة) قبل أي إطلاق رسمي.

---

## 9. منع عبارات الميتا («أسلوب بشري» / `human style`) في رسائل الكوميت العلنية على `GitHub`

- **الخطأ / الملاحظة (`Mistake`)**: عند تحديث `README.md` و`README_EN.md` لإصدار `1.1.0` بصياغة طبيعية، احتوت رسالة الكوميت العلنية على `main` عبارة `in warm human style` مما يُفقد التعديل طبيعته فوراً أمام زوار `GitHub`.
- **السبب الجذري (`Root Cause`)**: نسخ هدف المستخدم الوصفي («أسلوب بشري») حرفياً إلى رسالة الكوميت بدلاً من كتابة رسالة مطوّر عادية تصف التغيير التقني نفسه.
- **بروتوكول الوقاية (`Future Prevention Protocol`)**: استخدام رسائل كوميت و`PR` وملاحظات إصدار طبيعية ومباشرة تصف التغيير الفعلي فقط (مثل `docs: refresh README for v1.1.0`) دون أي إشارة لـ `humanize` أو `human style` أو «إعادة كتابة بشرية».

</div>
