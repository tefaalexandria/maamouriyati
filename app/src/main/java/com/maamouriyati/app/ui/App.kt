package com.maamouriyati.app.ui

import com.maamouriyati.app.data.I18n
import android.app.Application
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import com.maamouriyati.app.data.Updater
import com.maamouriyati.app.data.Repo
import java.io.File

sealed class Scr {
    data object Home : Scr()
    data object Clients : Scr()
    data class ClientDetail(val id: Long) : Scr()
    data class ClientForm(val id: Long) : Scr()
    data object ImportClients : Scr()
    data class CompanyForm(val clientId: Long, val id: Long) : Scr()
    data object Tasks : Scr()
    data class TaskForm(val id: Long, val clientId: Long, val templateId: Long) : Scr()
    data class TaskDetail(val id: Long) : Scr()
    data class StepDetail(val id: Long, val taskId: Long = 0) : Scr()
    data object Templates : Scr()
    data class TemplateDetail(val id: Long) : Scr()
    data class TemplateForm(val id: Long) : Scr()
    data object Expenses : Scr()
    data object Search : Scr()
    data object Settings : Scr()
    data object About : Scr()
    data object Privacy : Scr()
    data object TTax : Scr()
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repo(app)
    var scr by mutableStateOf<Scr>(Scr.Home)
        private set
    var tick by mutableStateOf(0)
        private set

    /**
     * حالة التحديث الجوه التطبيق:
     *  - None: مفيش نسخة أحدث (أو لسه مفيش فحص)
     *  - Available: فيه نسخة أحدث جاهزة للتنزيل
     *  - Downloading: بنزّل (progress 0..100، أو -1 لو الحجم مش معروف)
     *  - Ready: التنزيل خلص والملف متحقق — دوس تثبيت
     *  - Failed: حصلت مشكلة (رسالة عربية واضحة)
     */
    sealed interface UpdateState {
        data object None : UpdateState
        data class Available(val release: Updater.Release) : UpdateState
        data class Downloading(val progress: Int) : UpdateState
        data class Ready(val file: File, val release: Updater.Release) : UpdateState
        data class Failed(val message: String, val release: Updater.Release?) : UpdateState
    }

    var update by mutableStateOf<UpdateState>(UpdateState.None)
        private set
    private var updateChecked = false

    private val stack = ArrayList<Scr>()

    fun bump() {
        tick++
    }

    fun go(s: Scr) {
        stack.add(scr)
        scr = s
    }

    fun back() {
        scr = if (stack.isNotEmpty()) stack.removeAt(stack.size - 1) else Scr.Home
    }

    fun top() {
        stack.clear()
        scr = Scr.Home
    }

    fun dismissUpdate() {
        update = UpdateState.None
    }

    private fun hasNetwork(): Boolean = try {
        val cm = getApplication<Application>().getSystemService(android.content.Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        caps != null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (e: Exception) {
        false
    }

    /**
     * فحص صامت للتحديث أول ما التطبيق يفتح: على خيط لوحده، مرة كل نص ساعة بالكتير،
     * وبس لو فيه نت. مفيش أي رسالة لو الفحص فشل — فتح التطبيق مش بيتعطل.
     */
    fun checkForUpdateInBackground() {
        if (updateChecked) return
        updateChecked = true
        if (android.os.Build.FINGERPRINT.contains("robolectric")) return
        try {
            val ctx = getApplication<Application>()
            // نسخة المتجر بتتحدّث من المتجر: مفيش فحص ولا شريط تحديث جوه التطبيق
            if (Updater.isStoreInstall(ctx)) return
            if (!Updater.shouldCheckNow(ctx)) return
            if (!hasNetwork()) return
            Thread {
                // كل حاجة ملفوفة: أي استثناء في ثريد منفصل بيوقّع العملية كلها
                try {
                    Updater.markChecked(ctx)
                    val rel = Updater.latestRelease() ?: return@Thread
                    if (Updater.isNewer(rel.tag, Updater.installedVersion(ctx))) {
                        Handler(Looper.getMainLooper()).post {
                            try {
                                update = UpdateState.Available(rel)
                            } catch (e: Throwable) {
                                // لو تحديث الشريط فشل، التطبيق بيكمل عادي
                            }
                        }
                    }
                } catch (e: Throwable) {
                    // الفحص الصامت عمره ما يوقّع التطبيق
                }
            }.apply { isDaemon = true }.start()
        } catch (e: Throwable) {
            // تجاهل: فحص التحديث مش حرج
        }
    }

    /**
     * فحص فوري (من زرار «ابحث عن تحديث» في About). بترجع الـtag للمستخدم في
     * الـcallback، وبتحدّث حالة الشريط كمان لو فيه نسخة أحدث.
     */
    fun checkUpdateNow(onResult: (String?) -> Unit) {
        val ctx = getApplication<Application>()
        Thread {
            val rel = Updater.latestRelease()
            Handler(Looper.getMainLooper()).post {
                if (rel != null && Updater.isNewer(rel.tag, Updater.installedVersion(ctx))) {
                    update = UpdateState.Available(rel)
                }
                onResult(rel?.tag)
            }
        }.apply { isDaemon = true }.start()
    }

    /** بينزّل الـAPK ويتحقق من البصمة، وبعدين يبقى جاهز للتثبيت. */
    fun startUpdate() {
        val rel = (update as? UpdateState.Available)?.release
            ?: (update as? UpdateState.Failed)?.release
            ?: return
        if (update is UpdateState.Downloading) return
        val ctx = getApplication<Application>()
        update = UpdateState.Downloading(if (update is UpdateState.Failed) -1 else 0)
        Thread {
            val file = Updater.download(ctx, rel) { pct ->
                Handler(Looper.getMainLooper()).post { update = UpdateState.Downloading(pct) }
            }
            if (file == null) {
                Handler(Looper.getMainLooper()).post {
                    update = UpdateState.Failed(I18n.t("مش قادر أنزّل — دوس تاني"), rel)
                }
                return@Thread
            }
            val actual = Updater.sha256(file)
            if (!Updater.shaMatches(rel.sha256, actual)) {
                file.delete()
                Handler(Looper.getMainLooper()).post {
                    update = UpdateState.Failed(I18n.t("الملف اللي نزل مش مطابق للبصمة — دوس تاني"), rel)
                }
                return@Thread
            }
            Handler(Looper.getMainLooper()).post { update = UpdateState.Ready(file, rel) }
        }.apply { isDaemon = true }.start()
    }

    /**
     * بيفتح مثبّت أندرويد. لو إذن «تثبيت التطبيقات» مش ممنوح بنفتح شاشة الإذن
     * وبنسيب رسالة واضحة للمستخدم.
     */
    fun installUpdate() {
        val ready = update as? UpdateState.Ready ?: return
        val ctx = getApplication<Application>()
        if (!Updater.canInstall(ctx)) {
            Updater.openInstallPermission(ctx)
            update = UpdateState.Failed(I18n.t("سمح للتطبيق إنه يثبّت تطبيقات، وبعدها دوس تثبيت تاني"), ready.release)
            return
        }
        if (!Updater.installApk(ctx, ready.file)) {
            update = UpdateState.Failed(I18n.t("مش قادر أفتح المثبّت — دوس تاني"), ready.release)
        }
    }
}

@Composable
fun AppRoot(vm: AppViewModel) {
    vm.tick
    LaunchedEffect(Unit) {
        // بعد ما أول شاشة تظهر، وبعيد عن أي شغل ثقيل في الإقلاع
        kotlinx.coroutines.delay(1500)
        try {
            vm.checkForUpdateInBackground()
        } catch (e: Throwable) {
            // تجاهل
        }
    }
    if (vm.scr !is Scr.Home) {
        BackHandler { vm.back() }
    }
    Column(Modifier.fillMaxSize()) {
    UpdateBanner(vm)
    Box(Modifier.weight(1f)) {
    when (val s = vm.scr) {
        is Scr.Home -> HomeScreen(vm) { BottomNav(vm, 0) }
        is Scr.Clients -> ClientsScreen(vm) { BottomNav(vm, 2) }
        is Scr.ClientDetail -> ClientDetailScreen(vm, s.id)
        is Scr.ClientForm -> ClientFormScreen(vm, s.id)
        is Scr.ImportClients -> ImportClientsScreen(vm)
        is Scr.CompanyForm -> CompanyFormScreen(vm, s.clientId, s.id)
        is Scr.Tasks -> TasksScreen(vm) { BottomNav(vm, 1) }
        is Scr.TaskForm -> TaskFormScreen(vm, s.id, s.clientId, s.templateId)
        is Scr.TaskDetail -> TaskDetailScreen(vm, s.id)
        is Scr.StepDetail -> StepDetailScreen(vm, s.id, s.taskId)
        is Scr.Templates -> TemplatesScreen(vm) { BottomNav(vm, 3) }
        is Scr.TemplateDetail -> TemplateDetailScreen(vm, s.id)
        is Scr.TemplateForm -> TemplateFormScreen(vm, s.id)
        is Scr.Expenses -> ExpensesScreen(vm)
        is Scr.Search -> SearchScreen(vm)
        is Scr.Settings -> SettingsScreen(vm) { BottomNav(vm, 4) }
        is Scr.About -> AboutScreen(vm)
        is Scr.Privacy -> PrivacyScreen(vm)
        is Scr.TTax -> TTaxScreen(vm) { BottomNav(vm, 5) }
    }
    }
    }
}

/**
 * شريط أعلى الشاشة بحالة التحديث: نسخة جديدة / بنزّل / جاهز للتثبيت / فيه مشكلة.
 * الضغط بينزّل الـAPK جوه التطبيق ويتحقق من البصمة، وبعدها بيفتح مثبّت أندرويد.
 */
@Composable
fun UpdateBanner(vm: AppViewModel) {
    // على نسخة المتجر مفيش شريط تحديث جوه التطبيق
    if (Updater.isStoreInstall(androidx.compose.ui.platform.LocalContext.current)) return
    val state = vm.update
    if (state is AppViewModel.UpdateState.None) return
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            when (state) {
                is AppViewModel.UpdateState.Available -> {
                    Text(
                        I18n.t("فيه نسخة جديدة") + " " + state.release.tag + " — " + I18n.t("دوس تحديث"),
                        fontSize = 13.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.startUpdate() }) { Text(I18n.t("تحديث")) }
                        TextButton(onClick = { vm.dismissUpdate() }) { Text(I18n.t("لاحقًا")) }
                    }
                }
                is AppViewModel.UpdateState.Downloading -> {
                    val pct = state.progress
                    Text(
                        if (pct >= 0) I18n.t("بنزّل") + "… " + pct + "%" else I18n.t("بنزّل") + "…",
                        fontSize = 13.sp
                    )
                    Spacer(Modifier.height(6.dp))
                    if (pct >= 0) {
                        LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth())
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                is AppViewModel.UpdateState.Ready -> {
                    Text(I18n.t("التنزيل خلص — دوس تثبيت"), fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.installUpdate() }) { Text(I18n.t("تثبيت")) }
                        TextButton(onClick = { vm.dismissUpdate() }) { Text(I18n.t("لاحقًا")) }
                    }
                }
                is AppViewModel.UpdateState.Failed -> {
                    Text(state.message, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.startUpdate() }) { Text(I18n.t("تاني")) }
                        TextButton(onClick = { vm.dismissUpdate() }) { Text(I18n.t("لاحقًا")) }
                    }
                }
                is AppViewModel.UpdateState.None -> Unit
            }
        }
    }
}

@Composable
fun BottomNav(vm: AppViewModel, selected: Int) {
    NavigationBar {
        NavigationBarItem(
            selected = selected == 0,
            onClick = { vm.top() },
            icon = { Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(22.dp)) },
            label = { Text(I18n.t("الرئيسية"), fontSize = 11.sp) }
        )
        NavigationBarItem(
            selected = selected == 1,
            onClick = { vm.top(); vm.go(Scr.Tasks) },
            icon = { Icon(Icons.Default.List, contentDescription = null, modifier = Modifier.size(22.dp)) },
            label = { Text(I18n.t("المهام"), fontSize = 11.sp) }
        )
        NavigationBarItem(
            selected = selected == 2,
            onClick = { vm.top(); vm.go(Scr.Clients) },
            icon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(22.dp)) },
            label = { Text(I18n.t("العملاء"), fontSize = 11.sp) }
        )
        NavigationBarItem(
            selected = selected == 3,
            onClick = { vm.top(); vm.go(Scr.Templates) },
            icon = { Icon(Icons.Default.Star, contentDescription = null, modifier = Modifier.size(22.dp)) },
            label = { Text(I18n.t("القوالب"), fontSize = 11.sp) }
        )
        NavigationBarItem(
            selected = selected == 4,
            onClick = { vm.top(); vm.go(Scr.Settings) },
            icon = { Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(22.dp)) },
            label = { Text(I18n.t("الإعدادات"), fontSize = 11.sp) }
        )
        NavigationBarItem(
            selected = selected == 5,
            onClick = { vm.top(); vm.go(Scr.TTax) },
            icon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(22.dp)) },
            label = { Text(I18n.t("استعلام"), fontSize = 11.sp) }
        )
    }
}
