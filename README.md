# مأمورياتي — Maamouriyati

تطبيق أندرويد عربي لإدارة المأموريات والإجراءات الحكومية والضريبية للمحاسبين القانونيين والمحامين.
بيشتغل أوفلاين بالكامل، وكل البيانات محلية على الجهاز.

## صور من التطبيق

لقطات من جوه التطبيق نفسه ببيانات تجريبية.

| | |
|---|---|
| <img src="docs/screenshots/maam-01-home.png" width="230"> | <img src="docs/screenshots/maam-02-tasks.png" width="230"> |
| الرئيسية | المهام |
| <img src="docs/screenshots/maam-03-task-detail.png" width="230"> | <img src="docs/screenshots/maam-04-clients.png" width="230"> |
| تفاصيل المهمة | العملاء |
| <img src="docs/screenshots/maam-05-client-detail.png" width="230"> | <img src="docs/screenshots/maam-06-expenses.png" width="230"> |
| كارت العميل | المصروفات |
| <img src="docs/screenshots/maam-07-templates.png" width="230"> | <img src="docs/screenshots/maam-08-settings.png" width="230"> |
| القوالب | الإعدادات |
| <img src="docs/screenshots/maam-09-about.png" width="230"> | <img src="docs/screenshots/maam-10-ttax.png" width="230"> |
| عن التطبيق | استعلام |

## الفكرة

المحاسب أو المحامي بيفتح «تاسك» لكل إجراء (فتح ملف ضريبي، تأسيس شركة، رفع دعوى…)،
وتحت كل تاسك بيسجّل الخطوات: إيه اللي اتعمل فعلاً، وإيه اللي لسه متبقي، مع المواعيد
والمنبهات والمكان ورقم المسؤول، والمصروفات اللي اتصرفت على كل خطوة، والإجمالي في الآخر.

## اللي شغال في النسخة 1.0.0

- **عملاء**: بيانات كاملة، حذف ناعم، إجمالي مصروفات ومحصّل لكل عميل.
- **شركات**: لكل عميل شركة أو أكثر، سجل تجاري ورقم ضريبي وشكل قانوني.
- **تاسكات**: عميل (إجباري) + شركة (اختياري)، جهة، تواريخ، مسؤول، أولوية، ٦ حالات،
  «متأخر» محسوب تلقائياً من الموعد النهائي.
- **خطوات**: غير محدودة لكل تاسك، ترتيب ونسخ وحذف، تاريخ ووقت ومكان ورابط خرائط،
  مستندات مطلوبة ومقدَّمة، ولكل خطوة قسمان: **إجراءات منفذة** و**إجراءات متبقية**.
- **مصروفات**: جدول واحد مربوط بالتاسك وبالخطوة (اختياري)، تصنيفات وطرق دفع،
  مدفوع/مستحق، وإجماليات على مستوى الخطوة والتاسك والعميل والشركة.
- **أتعاب ومبالغ محصّلة** منفصلة عن المصروفات، وصافي التاسك.
- **مكتبة قوالب**: ٣١ قالب مأمورية جاهز في ٨ تصنيفات، ونسخ خطوات القالب داخل التاسك
  (snapshot — تعديل القالب لا يغيّر تاسكات شغالة)، وزرار «اعمل قالب من التاسك».
- **منبهات**: إشعار محلي فيه «تم» و«تأجيل ١٠ دقايق»، وإعادة جدولة بعد ريستارت الجهاز.
- **مرفقات**: صور من الكاميرا أو المعرض، محفوظة في مساحة التطبيق الخاصة عبر FileProvider.
- **نسخ احتياطي**: تصدير/استيراد كل البيانات كملف JSON.
- **بحث** شامل + لوحة إحصائيات + واجهة عربية RTL.

## اللي لسه مش موجود

تقارير وتصدير PDF/Excel، خرائط تفاعلية داخل التطبيق (بس بيفتح المكان في تطبيق الخرائط)،
تعدد مستخدمين، قفل بالبصمة/PIN، تنبيهات متكررة.

> خطوات القوالب تقديرية: الرسوم والمستندات بتختلف من مأمورية لمأمورية ومن محافظة لمحافظة.

## البناء

محتاج JDK 17 + Android SDK 34.

```bash
bash setup.sh                      # يجهّز JDK وGradle وSDK من الصفر
export JAVA_HOME=$HOME/maam/jdk
export ANDROID_HOME=$HOME/maam/android-sdk
./gradlew assembleDebug
```

الملف الناتج: `app/build/outputs/apk/debug/app-debug.apk`

## البنية

```
app/src/main/java/com/maamouriyati/app/
├── MainActivity.kt          نقطة الدخول + RTL
├── data/
│   ├── Models.kt            الكيانات + الثوابت + تحويل الفلوس (قروش)
│   ├── Db.kt                SQLite: الجداول، المفاتيح الأجنبية، الفهارس، الترقيات
│   ├── Repo.kt              كل الاستعلامات + النسخ الاحتياطي JSON
│   └── Seed.kt              مكتبة القوالب
├── notify/                  منبهات AlarmManager + الإشعارات
├── util/                    ملفات المرفقات + FileProvider
└── ui/                      شاشات Jetpack Compose (عربي RTL)
```

- الفلوس متخزنة `Long` بالقروش، مش `Double`.
- الإجماليات بتتحسب بـ`SUM` من جدول المصروفات، مش عمود مخزّن.
- الحذف الناعم للعملاء فقط؛ الباقي بيتحذف بالـCASCADE من التاسك لتحت.

## إزاي تعمل Fork وتساهم

1. اعمل Fork من صفحة الريبو على GitHub.
2. `git clone https://github.com/<اسمك>/maamouriyati.git`
3. اعمل فرع: `git checkout -b feature/اسم-الميزة`
4. ابنِ واختبر: `./gradlew assembleDebug`
5. `git commit -m "وصف التغيير"` ثم `git push origin feature/اسم-الميزة`
6. افتح Pull Request.

## الترخيص

MIT — شوف [LICENSE](LICENSE).

## بناء نسخة الإصدار (Release)

```bash
export JAVA_HOME=/path/to/jdk17
export ANDROID_HOME=/path/to/android-sdk    # platform 34 + build-tools 34
./gradlew :app:assembleRelease
```

- الملف الناتج: `app/build/outputs/apk/release/app-release.apk`.
- التوقيع بيقرأ من `keystore.properties` في جذر المشروع (مش مرفوع في الريبو):
  `storeFile`, `storePassword`, `keyAlias`, `keyPassword`.
- **GeckoView**: شاشة الدخول على بوابة الفاتورة الإلكترونية بتستخدم محرك GeckoView
  (محرك فايرفوكس) لأن WebView بتاع النظام مش بيرسم صفحة البوابة على بعض الأجهزة.
  المكتبة بتتحمّل من `maven.mozilla.org` (معرّفة في `settings.gradle.kts`)، والنسخة
  الحالية arm64 فقط (`abiFilters`)، وده اللي بيخلي حجم الـAPK حوالي 81 ميجا.
- **T TAX**: الدخول بيحصل جوه صفحة البوابة، والتطبيق بيقرا `access_token` من لينك
  الرجوع (`https://invoicing.eta.gov.eg/login#access_token=…`)، وبعدها بيجيب بيانات
  الممول من `https://api-portal.invoicing.eta.gov.eg/api/v1/taxpayers/core/{rin}`.
  مفيش كلمة مرور ولا توكن بيتخزنوا على الجهاز.

## موديول تجريبي

`geckotest/` تطبيق منفصل صغير (شاشة واحدة) بيستخدم GeckoView لاختبار رسم صفحة
البوابة على جهاز معيّن. مش جزء من التطبيق ومش بيتبني مع `:app`.
