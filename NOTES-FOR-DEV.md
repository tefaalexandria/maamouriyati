# ملاحظات للمطوّر (مش جزء من التطبيق)

## البيئة
- JDK 17: $HOME/maam/jdk
- Gradle 8.7: $HOME/maam/gradle-8.7 (وwrapper موجود: ./gradlew)
- Android SDK: $HOME/maam/android-sdk (platforms;android-34, build-tools;34.0.0)
- إعادة البناء من الصفر: `bash setup.sh`
- البناء: `export JAVA_HOME=$HOME/maam/jdk ANDROID_HOME=$HOME/maam/android-sdk && ./gradlew assembleDebug`
- الصندوق ١ CPU: أول بناء ~٣-٤ دقايق، والتالي ~٤٠ ثانية. لو أمر معيّن اتقطع بالـtimeout، أعِد نفس الأمر — المهام المكتملة بتتكاش.

## انحرافات مقصودة عن مراجعة المستشار
1. SQLite مباشرة (SQLiteOpenHelper + Repo) بدل Room — KSP كان هيضيف وقت وذاكرة على ١ CPU.
   الطبقة معزولة في Repo.kt، فالتحويل لـRoom لاحقاً سهل.
2. تنقل بـback stack في AppViewModel بدل Navigation Compose.
3. نصوص عربية داخل الكود مش strings.xml (تطبيق أحادي اللغة).
4. release بـminify=false حالياً. لو هنفعّل R8: مفيش reflection في الكود، بس لازم نتأكد إن الـAPK بيفتح.

## الخطوة الجاية المقترحة
- تقارير + تصدير PDF/Excel.
- migration حقيقية أول ما السكيما تتغير (Db.onUpgrade جاهزة).
- اختبار على جهاز حقيقي (مفيش محاكي هنا — لا KVM).
- ريبو GitHub + Release (متعطل: التكامل مالوش أداة push).
