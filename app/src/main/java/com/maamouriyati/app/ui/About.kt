package com.maamouriyati.app.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maamouriyati.app.data.I18n
import com.maamouriyati.app.data.Updater

/**
 * صفحة «عن التطبيق»: اسم التطبيق، رقم النسخة المثبتة، وزرار «ابحث عن تحديث».
 * الفحص بيشتغل في الخيط الخلفي، والنتيجة بتظهر تحت الزرار.
 * مفيش تحميل ولا تثبيت تلقائي — الزرار بيفتح صفحة الريلز في المتصفح بس.
 */
@Composable
fun AboutScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val version = remember { Updater.installedVersion(ctx) }
    var checking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf("") }
    var newer by remember { mutableStateOf<String?>(null) }

    fun check() {
        if (Updater.isStoreInstall(ctx)) {
            result = I18n.t("التحديثات بتيجي من المتجر اللي نزّلت منه التطبيق.")
            return
        }
        if (checking) return
        checking = true
        result = ""
        newer = null
        vm.checkUpdateNow { tag ->
            checking = false
            when {
                tag == null -> result = I18n.t("مش قادر أتأكد من التحديث. اتأكد من الإنترنت وجرّب تاني.")
                Updater.isNewer(tag, version) -> newer = tag
                else -> result = I18n.t("أنت على آخر نسخة") + " (" + tag + ")"
            }
        }
    }

    Screen(title = I18n.t("عن التطبيق"), onBack = { vm.back() }) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(12.dp)
        ) {
            // الهوية: لوجو، اسم التطبيق، ورقم الإصدار تحته مباشرة
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(com.maamouriyati.app.R.drawable.about_logo),
                        contentDescription = null,
                        modifier = Modifier.size(96.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(I18n.t("مأمورياتي"), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        I18n.t("الإصدار") + " " + version.ifBlank { "-" },
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("بيانات المطوّر")) {
                InfoRow(I18n.t("تصميم"), I18n.t("المحاسب القانوني أحمد توفيق"))
                InfoRow(I18n.t("المكان"), I18n.t("الإسكندرية"))
                InfoRow(I18n.t("موبايل"), "01270180195")
                LinkRow(I18n.t("الإيميل"), "ebnalex@gmail.com", "mailto:ebnalex@gmail.com")
                LinkRow("GitHub", "github.com/tefaalexandria", "https://github.com/tefaalexandria")
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("التحديثات")) {
                Text(
                    if (Updater.isStoreInstall(ctx)) I18n.t("التحديثات بتيجي من المتجر اللي نزّلت منه التطبيق.")
                    else I18n.t("التطبيق بيدوّر على تحديث لوحده عند الفتح، ولو لقى نسخة أحدث بيقولك. مفيش تحميل ولا تثبيت تلقائي."),
                    fontSize = 12.sp
                )
                if (!Updater.isStoreInstall(ctx)) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { check() },
                        enabled = !checking,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (checking) I18n.t("بيدوّر...") else I18n.t("ابحث عن تحديث"))
                    }
                }
                if (result.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(result, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                }
                val tag = newer
                if (tag != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        I18n.t("فيه نسخة جديدة") + ": " + tag,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { vm.startUpdate() },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(I18n.t("نزّل وثبّت النسخة الجديدة")) }
                }
            }
            Spacer(Modifier.height(10.dp))
            SectionCard(I18n.t("عن البرنامج")) {
                Text(
                    """تطبيق «مأمورياتي» هو أداة عمل عملية صُممت لمساعدة المحاسبين القانونيين والمحامين في مصر على تنظيم ومتابعة المأموريات والخدمات الحكومية وإدارتها بصورة واضحة ومنظمة، بدايةً من معرفة الإجراءات المطلوبة وحتى إتمام الخدمة.

يضم التطبيق مكتبة من القوالب الجاهزة التي تغطي ١٥ خدمة موزعة على أربعة أقسام رئيسية: الضرائب، والسجل التجاري، والتأمينات الاجتماعية، والتوقيع والختم الإلكتروني. ويتضمن كل قالب تسلسل الخطوات المطلوبة، والمستندات اللازمة، والجهة المختصة بتقديم الطلب.

كما يتيح التطبيق إدارة العملاء والشركات وربط كل مأمورية بصاحبها، مع إمكانية متابعة المهام خطوة بخطوة، ومعرفة ما تم تنفيذه وما تبقى، وتسجيل المصروفات على مستوى كل خطوة أو المأمورية بالكامل.

ويوفر «مأمورياتي» إمكانية تصدير البيانات إلى Excel، وإنشاء نسخة احتياطية كاملة، ومشاركة الملفات بسهولة.

سواء كنت تدير أعمال عدة عملاء أو تتابع أكثر من مأمورية في الوقت نفسه، يساعدك التطبيق على تنظيم إجراءاتك، وضبط مصروفاتك، وتقليل احتمالات نسيان الخطوات أو المستندات المطلوبة، من خلال واجهة عربية بالكامل تدعم اتجاه الكتابة من اليمين إلى الشمال.

المزايا:
• ١٥ قالب خدمة جاهز: إجراءات الضرائب والسجل التجاري والتأمينات والتوقيع والختم الإلكتروني.
• إدارة العملاء والشركات: ربط كل مأمورية بالعميل أو الشركة المعنية.
• متابعة دقيقة للمهام: معرفة الخطوات المنفذة والمتبقية لكل مأمورية.
• إدارة المصروفات: تسجيل ومتابعة تكلفة كل خطوة وإجمالي تكلفة المأمورية.
• تصدير ومشاركة البيانات: تصدير إلى Excel، وإنشاء نسخ احتياطية، ومشاركة الملفات.""",
                    fontSize = 13.sp
                )
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}
