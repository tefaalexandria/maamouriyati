package com.maamouriyati.app.ui

import com.maamouriyati.app.data.I18n
import android.app.Application
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import com.maamouriyati.app.data.Updater
import com.maamouriyati.app.data.Repo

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
    data object TTax : Scr()
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    val repo = Repo(app)
    var scr by mutableStateOf<Scr>(Scr.Home)
        private set
    var tick by mutableStateOf(0)
        private set

    /** آخر tag لو فيه نسخة أحدث من المثبتة، وnull لو مفيش. */
    var updateTag by mutableStateOf<String?>(null)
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
        updateTag = null
    }

    /**
     * فحص صامت للتحديث في الخيط الخلفي عند أول فتح للتطبيق.
     * لو مفيش شبكة أو الرد مش مفهوم مفيش أي رسالة — الفتح مش بيتعطل.
     */
    fun checkForUpdateInBackground() {
        if (updateChecked) return
        updateChecked = true
        if (android.os.Build.FINGERPRINT.contains("robolectric")) return
        val ctx = getApplication<Application>()
        Thread {
            val tag = Updater.latestTag()
            if (tag != null && Updater.isNewer(tag, Updater.installedVersion(ctx))) {
                Handler(Looper.getMainLooper()).post { updateTag = tag }
            }
        }.apply { isDaemon = true }.start()
    }
}

@Composable
fun AppRoot(vm: AppViewModel) {
    vm.tick
    LaunchedEffect(Unit) { vm.checkForUpdateInBackground() }
    if (vm.scr !is Scr.Home) {
        BackHandler { vm.back() }
    }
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
        is Scr.TTax -> TTaxScreen(vm)
    }
    val updateTag = vm.updateTag
    if (updateTag != null) {
        UpdateDialog(updateTag) { vm.dismissUpdate() }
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
    }
}
