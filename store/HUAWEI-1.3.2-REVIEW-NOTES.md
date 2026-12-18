# مأمورياتي 1.3.2 — رد على ملاحظات مراجعة AppGallery

Package: `com.maamouriyati.app` · versionName **1.3.2** · versionCode **37**
APK: `maamouriyati-1.3.2.apk` · موقّع بمفتاح الإصدار الرسمي (SHA-256: 26:59:CA:BA:75:F9:CB:8B:8B:A5:CF:23:E6:B7:7B:97:7A:4B:43:A4:31:87:4D:94:52:D8:8E:16:86:B6:C7:B9)

## الرد المختصر (انسخه في خانة ملاحظات المراجعة)

Version 1.3.2 (versionCode 37) fixes all five issues from the review report of 1.0.6:

1. **App icon differs from the installed icon — fixed.** The launcher icon is now generated from the exact same 512×512 store icon file, and the adaptive-icon layers were removed, so the icon displayed after installation is identical to the submitted icon. The store icon itself is unchanged.

2. **In-app update pop-up — fixed.** The app performs no update check and shows no update prompt when it is installed from an app store. The app detects the installer package and disables the update feature entirely in that case; nothing is downloaded and no installer is opened.

3. **Personal data collected before the privacy policy is accepted — fixed.** Analytics collection is disabled by default in the manifest. On first launch the app shows the full privacy policy (Arabic and English) with two explicit choices: "I agree" and "I don't agree". Data collection is enabled only after the user taps "I agree". The user can switch analytics off at any time in Settings > Privacy.

4. **Privacy policy missing permission and data-type descriptions — fixed.** The policy (shown in-app and at https://tawfikoffice.pages.dev/maamouriyati-privacy) now describes every permission and data type with purpose, method and scope, including contacts: the permission is requested only when the user taps "pick from contacts", the system contact picker returns only the single number the user selects, that number is stored only in the user's local client record, the address book is never read in bulk, and nothing is uploaded. The analytics section states the purpose, the method (Firebase Analytics library) and the scope (no custom events, no client/task/expense content, no advertising ID).

5. **Prompts for permissions that are not required — fixed.** No runtime permission is requested at launch. The notification permission is requested only when the user creates their first reminder, the exact-alarm permission only at that same moment, and the contacts permission only when the user taps the contacts button. The HIGH_SAMPLING_RATE_SENSORS permission added by the analytics library was removed from the manifest.

Notes: WAKE_LOCK and MODIFY_AUDIO_SETTINGS are declared by the embedded browser engine used by the T TAX screen (the Egyptian Tax Authority portal). They cause no prompt and collect no data.

## إيه اللي اتغيّر في الكود

| الملاحظة | التغيير |
|---|---|
| ١ الأيقونة | أيقونات التطبيق اتولّدت من نفس ملف أيقونة المتجر (store/icon-512.png)، وطبقات الأيقونة التكيفية اتشالت، فالشكل بعد التثبيت = الشكل المرفوع |
| ٢ نافذة التحديث | فحص التحديث وشريط التحديث بيتوقفوا تمامًا لو التطبيق متثبت من متجر (com.huawei.appmarket وغيرها) |
| ٣ الجمع قبل الموافقة | `firebase_analytics_collection_enabled=false` في المانيفست + شاشة موافقة أول تشغيل (عربي/إنجليزي) + مفتاح إيقاف الإحصاءات في الإعدادات |
| ٤ نص السياسة | سياسة كاملة جوه التطبيق (شاشة + PRIVACY.md) فيها كل صلاحية بالغرض والطريقة والنطاق، وجهات الاتصال بالتفصيل |
| ٥ الأذونات | إذن الإشعارات والمنبه الدقيق بقوا بيتطلبوا وقت أول تذكير، وجهات الاتصال وقت الضغط على الزرار بس، وصلاحية HIGH_SAMPLING_RATE_SENSORS اتشالت |
