package com.maamouriyati.app.data

import android.content.Context

/**
 * سياسة الخصوصية والموافقة عليها.
 *
 * القاعدة: مفيش أي جمع بيانات قبل ما المستخدم يقرا السياسة ويوافق.
 * جمع الإحصاءات (Firebase Analytics) مقفول من المانيفست، وبيتفتح بس بعد
 * الموافقة، والمستخدم يقدر يوقفه في أي وقت من الإعدادات.
 */
object Privacy {
    private const val PREFS = "privacy"
    private const val KEY_ASKED = "asked_v1"
    private const val KEY_ACCEPTED = "accepted_v1"
    private const val KEY_ANALYTICS = "analytics_on"

    const val POLICY_URL = "https://tawfikoffice.pages.dev/maamouriyati-privacy"

    private fun prefs(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** المستخدم شاف شاشة الموافقة ورد (بموافقة أو رفض). */
    fun asked(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ASKED, false)

    /** المستخدم وافق على السياسة. */
    fun accepted(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ACCEPTED, false)

    fun answer(ctx: Context, acceptedNow: Boolean) {
        prefs(ctx).edit()
            .putBoolean(KEY_ASKED, true)
            .putBoolean(KEY_ACCEPTED, acceptedNow)
            .apply()
        applyAnalytics(ctx, acceptedNow && analyticsOn(ctx))
    }

    /** هل الإحصاءات مفعّلة باختيار المستخدم؟ (الافتراضي: مفعّلة لو وافق) */
    fun analyticsOn(ctx: Context): Boolean = prefs(ctx).getBoolean(KEY_ANALYTICS, true)

    fun setAnalyticsOn(ctx: Context, value: Boolean) {
        prefs(ctx).edit().putBoolean(KEY_ANALYTICS, value).apply()
        applyAnalytics(ctx, value && accepted(ctx))
    }

    /** تشغيل/إيقاف جمع الإحصاءات فعليًا في Firebase. */
    fun applyAnalytics(ctx: Context, enabled: Boolean) {
        try {
            com.google.firebase.analytics.FirebaseAnalytics.getInstance(ctx)
                .setAnalyticsCollectionEnabled(enabled)
        } catch (e: Throwable) {
            // لو مكتبة الإحصاءات مش متاحة، التطبيق بيكمل عادي
        }
    }

    fun bodyAr(): String = """
سياسة الخصوصية — مأمورياتي
آخر تحديث: 18 ديسمبر 2026

مين المسؤول
المطوّر: أحمد توفيق، محاسب قانوني — الإسكندرية، مصر.
للتواصل: ebnalex@gmail.com — 01270180195
الكود المصدري: github.com/tefaalexandria/maamouriyati
السياسة كاملة على: tawfikoffice.pages.dev/maamouriyati-privacy

١) بياناتك اللي إنت بتدخلها
العملاء والشركات والمهام والخطوات والمصروفات والأتعاب والملاحظات وصور المرفقات بتتخزن في قاعدة بيانات محلية جوه مساحة التطبيق على جهازك. مفيش حساب، ومفيش سيرفر تابع للتطبيق، ومفيش مزامنة سحابية، والبيانات دي مبتترفعش لأي مكان. ملفات Excel والنسخة الاحتياطية إنت اللي بتعملها وبتشاركها بنفسك. لو مسحت التطبيق أو مسحت بياناته، البيانات المحلية بتروح ومفيش نسخة عندنا نرجّعها.

٢) الإحصاءات — مش بتشتغل غير بموافقتك
التطبيق بيستخدم Firebase Analytics من جوجل، ومقفول افتراضيًا لحد ما توافق.
اللي بيتبعت بعد الموافقة: أحداث استخدام تلقائية (أول فتح ونشاط الجلسة)، ومعرّف تثبيت خاص بالتطبيق، وبيانات أساسية عن الجهاز (الموديل، إصدار أندرويد، اللغة، الدولة التقريبية).
الغرض: معرفة عدد المستخدمين الفعليين وتحسين التطبيق.
الطريقة: مكتبة Firebase Analytics جوه التطبيق بتبعت الأحداث لجوجل.
النطاق: مفيش أحداث مخصصة، ومفيش أي محتوى من العملاء أو المهام أو المصروفات أو الملاحظات، ومعرّف الإعلانات (AD_ID) مش مستخدم وصلاحيته متشالة من التطبيق.
تقدر ترفض من غير أي تأثير على استخدام التطبيق، وتقدر توقفها في أي وقت من: الإعدادات ← الخصوصية ← الإحصاءات مقفولة.
جوجل بتعالج البيانات حسب شروط Firebase: firebase.google.com/support/privacy

٣) فحص التحديث
على نسخة جيت هاب بس، التطبيق بيسأل واجهة إصدارات جيت هاب العامة لو فيه نسخة أحدث: طلب ويب عادي بيوصل عنوان الـIP لجيت هاب ومفيهوش أي بيانات منك. النسخة اللي بتتثبت من متجر التطبيقات مبتعملش الفحص ده، والتحديث بييجي من المتجر نفسه.

٤) استعلام — بوابة الضرائب
الشاشة بتفتح بوابة مصلحة الضرائب المصرية (الفاتورة الإلكترونية) جوه محرك متصفح مدمج. إنت اللي بتكتب إيميلك وكلمة المرور في صفحة البوابة نفسها. التطبيق مش بيحفظهم إلا لو إنت علّمت «احفظ كلمة المرور»؛ ساعتها بيتحفظوا مشفّرين بمفتاح جوه Android Keystore على جهازك بس، ومش بيتنقلوا في أي نسخة احتياطية، وتقدر تمسحهم في أي وقت بإلغاء العلامة. لو ضغطت «أضيفه كعميل»، بيتحفظ الاسم ورقم التسجيل والتليفون والعنوان في قايمة عملائك على جهازك بس.

٥) الصلاحيات: الغرض والطريقة والنطاق
• الإنترنت — الغرض: الإحصاءات بعد موافقتك، وفحص التحديث (نسخة جيت هاب)، وصفحة البوابة. الطريقة: طلبات HTTPS مباشرة. النطاق: مفيش رفع لبياناتك.
• الإشعارات — الغرض: تنبيهات المواعيد اللي إنت بتظبطها. الطريقة: التطبيق بيطلبها وقت ما تضيف أول تذكير، مش عند فتح التطبيق. النطاق: تنبيهات المهام والخطوات بس.
• المنبهات الدقيقة — الغرض: إن التنبيه ييجي في نفس الدقيقة. الطريقة: إذن من إعدادات النظام وقت أول تذكير. النطاق: مواعيد التذكيرات بس.
• التشغيل بعد إعادة التشغيل — الغرض: إعادة جدولة التذكيرات بعد ريستارت الموبايل. النطاق: التذكيرات اللي إنت ظبطتها.
• جهات الاتصال — الغرض: تختار رقم تليفون تحطه في خانة العميل أو المسؤول بدل ما تكتبه بإيدك. الطريقة: الإذن بيتطلب لحظة ما تدوس زرار «اختيار من جهات الاتصال»، والتطبيق بيفتح دفتر تليفونات النظام وإنت اللي بتختار الرقم. النطاق: الرقم الواحد اللي إنت اخترته بس، بيتخزن في بيانات العميل على جهازك، ومفيش قراءة لدفتر التليفونات كله ومفيش رفع لأي مكان.
• الصور والملفات — الغرض: مرفقات المستندات اللي إنت بتختارها. النطاق: الملفات اللي إنت بتختارها بس.
• تثبيت التطبيقات — الغرض: تحديث التطبيق من صفحة إصداراته الرسمية على جيت هاب (نسخة جيت هاب بس). الطريقة: بتفتح مثبّت أندرويد العادي بعد ما تدوس «تثبيت»، ومش بتتطلب على نسخة المتجر. النطاق: ملف تحديث التطبيق نفسه، ومش بيثبّت أي تطبيق تاني.

٦) الأطفال
التطبيق مش موجه للأطفال، ومفيهوش محتوى للكبار ولا مقامرة ولا مشتريات داخلية.

٧) حقوقك
تشوف وتعدّل وتمسح أي بيانات من جوه التطبيق في أي وقت. تصدّر كل حاجة Excel أو نسخة ZIP من الإعدادات. تمسح كل البيانات بمسح تخزين التطبيق أو إلغاء تثبيته. توقف الإحصاءات من الإعدادات أو ترفضها من الأول. لأي طلب يخص بياناتك: ebnalex@gmail.com.

٨) تغييرات على السياسة
لو السياسة اتغيّرت، بنحدّث التاريخ فوق وننشر النسخة الجديدة على نفس اللينك، ولو التغيير جوهري بنسألك توافق من جديد.
""".trim()

    fun bodyEn(): String = """
Privacy Policy — Maamouriyati
Last updated: 18 December 2026

Who is responsible
Developer: Ahmed Tawfik, chartered accountant, Alexandria, Egypt.
Contact: ebnalex@gmail.com — +201270180195
Source code: github.com/tefaalexandria/maamouriyati
Full policy: tawfikoffice.pages.dev/maamouriyati-privacy

1) Data you enter
Clients, companies, tasks, steps, expenses, fees, notes and photo attachments are stored in a local database inside the app's private storage on your device. There is no account, no server belonging to the app, no cloud sync, and this data is never uploaded. Excel exports and ZIP backups are files you create and share yourself. If you clear the app's storage or uninstall it, that local data is gone.

2) Analytics — off until you agree
The app uses Google Firebase Analytics and it is disabled by default until you agree.
After you agree it sends: automatic usage events (first open, session activity), an app installation identifier, and basic device information (model, Android version, language, approximate country).
Purpose: to know how many people actually use the app and to improve it.
Method: the Firebase Analytics library inside the app sends these events to Google.
Scope: no custom events and no client, task, expense or note content. The advertising ID (AD_ID) is not used and its permission is removed.
You can decline with no effect on using the app, and you can turn it off at any time in Settings > Privacy > Analytics off.
Google processes the data under the Firebase privacy terms: firebase.google.com/support/privacy

3) Update check
On the GitHub build only, the app asks GitHub's public releases API whether a newer version exists. That is an ordinary web request that carries your IP address to GitHub and nothing from your data. A build installed from an app store does not run this check; the store delivers updates.

4) Inquiry — tax portal
This screen opens the Egyptian Tax Authority e-invoicing portal inside an embedded browser engine. You type your email and password on the portal's own page; the app does not save them. If you tap "add as client", the name, registration number, phone and address are saved in your client list on your device only.

5) Permissions: purpose, method and scope
- Internet: purpose — analytics after your consent, update check (GitHub build), and the portal page. Method — direct HTTPS requests. Scope — your data is never uploaded.
- Notifications: purpose — the reminders you set. Method — requested when you add your first reminder, not at app launch. Scope — task and step reminders only.
- Exact alarms: purpose — the reminder fires at the exact minute. Method — system settings prompt when you set your first reminder. Scope — your reminder times only.
- Run after restart: purpose — reschedule reminders after a phone restart. Scope — the reminders you set.
- Contacts: purpose — to pick a phone number for a client or contact field instead of typing it. Method — the permission is requested at the moment you tap "pick from contacts", and the system contact picker lets you choose one number yourself. Scope — only the single number you pick, stored in that client's record on your device; the address book is never read in bulk and nothing is uploaded.
- Photos and files: purpose — the document attachments you choose. Scope — only the files you pick.
- Install packages: purpose — to update the app from its official GitHub releases page (GitHub build only). Method — opens the standard Android installer after you tap "install"; never requested on a store build. Scope — the app's own update file; it never installs other apps.

6) Children
The app is not directed to children and contains no adult content, gambling or in-app purchases.

7) Your rights
View, edit and delete any data inside the app at any time. Export everything to Excel or a ZIP backup from Settings. Erase all data by clearing the app's storage or uninstalling it. Turn analytics off in Settings or decline it from the start. For any data request: ebnalex@gmail.com.

8) Changes
If the policy changes we update the date above and publish the new version at the same link, and we ask for your consent again if the change is material.
""".trim()
}
