package com.alhuda.smartclinic.ui

import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.alhuda.smartclinic.R
import com.alhuda.smartclinic.data.Store
import com.alhuda.smartclinic.security.Lock
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // منع لقطات الشاشة وظهور البيانات في قائمة التطبيقات الأخيرة
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        AppState.themeMode = getSharedPreferences("ui", MODE_PRIVATE).getInt("theme", 0)
        setContent {
            AlhudaTheme(AppState.themeMode) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { Root() }
            }
        }
    }

    override fun onStop() {
        super.onStop()
        Lock.lock()   // قفل تلقائي عند الخروج من التطبيق
    }
}

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("dashboard", "اللوحة", Icons.Filled.Dashboard),
    Tab("search", "البحث", Icons.Filled.Search),
    Tab("cases", "الحالات", Icons.Filled.People),
    Tab("followup", "المتابعة", Icons.Filled.PhoneInTalk),
    Tab("settings", "الإعدادات", Icons.Filled.Settings),
)

object Routes {
    fun case(file: String) = "case/" + Uri.encode(file)
    fun doctor(name: String) = "doctor/" + Uri.encode(name)
    fun month(ym: String) = "month/$ym"
    fun followup(preset: String) = "followup?preset=$preset"
}

@Composable
private fun Root() {
    val snap by Store.snapshot.collectAsState()
    val nav = rememberNavController()
    val ctx = LocalContext.current
    val snack = remember { SnackbarHostState() }

    LaunchedEffect(Unit) { while (true) { Lock.tick(); delay(15_000) } }
    LaunchedEffect(AppState.message) { AppState.message?.let { snack.showSnackbar(it); AppState.message = null } }

    if (snap == null) { Splash(); return }

    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route?.substringBefore('?')
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            if (tabs.any { it.route == route }) NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                tabs.forEach { t ->
                    NavigationBarItem(
                        selected = route == t.route,
                        onClick = { nav.navigate(t.route) { popUpTo("dashboard") { saveState = true }; launchSingleTop = true; restoreState = true } },
                        icon = { Icon(t.icon, t.label) }, label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = LocalPalette.current.goldSoft),
                    )
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad)) { Nav(nav) }
    }

    if (AppState.pinRequest) PinDialog { AppState.pinRequest = false }
    ExportHost()
    AppState.busy?.let { BusyDialog(it) }
}

@Composable
private fun Nav(nav: NavHostController) {
    val back: () -> Unit = { nav.popBackStack() }
    NavHost(nav, startDestination = "dashboard") {
        composable("dashboard") { DashboardScreen(nav) }
        composable("search") { SearchScreen(nav) }
        composable("cases") { CasesScreen(nav) }
        composable("followup?preset={preset}", arguments = listOf(navArgument("preset") { type = NavType.StringType; nullable = true; defaultValue = null })) { e -> FollowupScreen(nav, e.arguments?.getString("preset")) }
        composable("settings") { SettingsScreen(nav) }
        composable("case/{file}") { e -> CaseScreen(nav, Uri.decode(e.arguments?.getString("file") ?: ""), back) }
        composable("doctor/{name}") { e -> DoctorCasesScreen(nav, Uri.decode(e.arguments?.getString("name") ?: ""), back) }
        composable("months") { MonthsScreen(nav, back) }
        composable("month/{ym}") { e -> MonthCasesScreen(nav, e.arguments?.getString("ym") ?: "", back) }
        composable("newexams") { NewExamsScreen(nav, back) }
        composable("doctors") { DoctorsServicesScreen(nav, back) }
        composable("finance") { FinanceScreen(back) }
        composable("import") { ImportScreen(nav, back) }
        composable("logs") { LogsScreen(back) }
    }
}

@Composable
private fun Splash() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(painterResource(R.drawable.app_logo), null, Modifier.size(140.dp))
            Spacer(Modifier.height(16.dp))
            CircularProgressIndicator(color = LocalPalette.current.gold)
            Spacer(Modifier.height(8.dp))
            Text("جاري فتح قاعدة البيانات المشفرة…", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun BusyDialog(text: String) {
    AlertDialog(onDismissRequest = {}, confirmButton = {}, text = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(28.dp), color = LocalPalette.current.gold)
            Spacer(Modifier.width(14.dp))
            Text(text)
        }
    })
}

@Composable
private fun ExportHost() {
    val ctx = LocalContext.current
    val file = AppState.pendingExport ?: return
    val mime = mimeOf(file.name)
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        if (uri != null) {
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } }
                AppState.message = "تم حفظ الملف"
            } catch (e: Exception) { AppState.message = "تعذر الحفظ: ${e.message}" }
        }
        AppState.pendingExport = null
    }
    AlertDialog(
        onDismissRequest = { AppState.pendingExport = null },
        title = { Text("الملف جاهز") },
        text = { Text("${file.name}\n${"%.1f".format(file.length() / 1024.0)} ك.ب\n\nالملف يحتوي بيانات مرضى — شاركه فقط مع من يلزم.") },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { saver.launch(file.name) }) { Text("حفظ في الهاتف") }
                TextButton(onClick = { shareFile(ctx, file, mime); AppState.pendingExport = null }) { Text("مشاركة") }
            }
        },
        dismissButton = { TextButton(onClick = { AppState.pendingExport = null }) { Text("إغلاق") } },
    )
}
