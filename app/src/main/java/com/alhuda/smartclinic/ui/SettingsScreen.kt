@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.alhuda.smartclinic.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alhuda.smartclinic.BuildConfig
import com.alhuda.smartclinic.data.Store
import com.alhuda.smartclinic.io.Exporter
import com.alhuda.smartclinic.logic.Dates
import com.alhuda.smartclinic.security.Lock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SettingsScreen(nav: NavController) {
    val s = Store.snapshot.collectAsState().value ?: return
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    var backups by remember { mutableStateOf(Store.backups()) }
    var confirmRestore by remember { mutableStateOf<File?>(null) }
    var clearStep by remember { mutableIntStateOf(0) }
    var clearText by remember { mutableStateOf("") }
    var alsoBackups by remember { mutableStateOf(false) }
    var removePin by remember { mutableStateOf(false) }

    ScreenScaffold("الإعدادات") {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
            DataStampBar(s)
            SectionTitle("البيانات")
            SettingItem(Icons.Filled.UploadFile, "استيراد ملف", "JSON من المساحة أو Excel بصيغة Super Al Huda — استبدال كامل أو دمج") { nav.navigate("import") }
            SettingItem(Icons.Filled.History, "سجل الاستيراد", "${s.logs.size} عملية") { nav.navigate("logs") }

            SectionTitle("التصدير")
            SettingItem(Icons.Filled.Save, "تصدير نسخة كاملة JSON", "نفس بنية ملف المساحة — للاسترداد في التطبيق أو المساحة") {
                AppState.export("تجهيز النسخة الكاملة…") { Exporter.writeJson(ctx, "alhuda-smart-clinic-${Dates.fileStamp()}.json", s, Store.notes.value.values) }
            }
            SettingItem(Icons.Filled.TableChart, "تصدير Excel كامل", "شيتات: الحالات والأرصدة، كل المدفوعات، كل الزيارات، الدكاترة، الخدمات") {
                AppState.export("تجهيز ملف Excel…") { Exporter.writeXlsx(ctx, "Super-Al-Huda-${Dates.fileStamp()}.xlsx", Exporter.fullExcelSheets(s, Store.notes.value.values)) }
            }

            SectionTitle("قفل الإجماليات")
            GoldCard {
                Text(if (Lock.hasPin(ctx)) "الكود السري مضبوط · ${if (Lock.unlocked) "مفتوح الآن" else "مقفول"}" else "لم يتم ضبط كود بعد",
                    style = MaterialTheme.typography.titleSmall)
                Text("يقفل تلقائيًا بعد 10 دقائق أو عند الخروج من التطبيق. الكود لا يُحفظ كنص صريح ولا يدخل أي ملف تصدير. القفل إخفاء عرض فقط؛ الحماية الحقيقية هي قفل الهاتف وعدم مشاركة الملفات.",
                    style = MaterialTheme.typography.bodySmall, color = p.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!Lock.hasPin(ctx)) Button(onClick = { AppState.pinRequest = true }) { Text("ضبط الكود") }
                    else {
                        if (Lock.unlocked) OutlinedButton(onClick = { Lock.lock() }) { Text("قفل الآن") }
                        else Button(onClick = { AppState.pinRequest = true }) { Text("فتح") }
                        TextButton(onClick = { if (Lock.unlocked) removePin = true else AppState.pinRequest = true }) { Text("تغيير الكود") }
                    }
                }
            }

            SectionTitle("النسخ الاحتياطي (داخل التطبيق، مشفر)")
            GoldCard {
                Text("يتم عمل نسخة تلقائية قبل كل استيراد أو مسح، ويُحتفظ بآخر 5 نسخ.", style = MaterialTheme.typography.bodySmall, color = p.muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        scope.launch { AppState.busy = "إنشاء نسخة…"; Store.createBackup("يدوي"); backups = Store.backups(); AppState.busy = null; AppState.message = "تم إنشاء النسخة" }
                    }, enabled = !s.isEmpty) { Text("نسخة الآن") }
                    Button(onClick = { confirmRestore = backups.firstOrNull() }, enabled = backups.isNotEmpty()) { Text("استرداد آخر نسخة") }
                }
                backups.forEach { f ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(f.name.removePrefix("backup-").removeSuffix(".bin"), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { confirmRestore = f }) { Text("استرداد") }
                    }
                }
            }

            SectionTitle("المظهر")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("حسب الهاتف", "فاتح لؤلؤي", "ليلي معدني").forEachIndexed { i, l ->
                    FilterChip(selected = AppState.themeMode == i, onClick = {
                        AppState.themeMode = i; ctx.getSharedPreferences("ui", 0).edit().putInt("theme", i).apply()
                    }, label = { Text(l) })
                }
            }

            SectionTitle("منطقة الخطر")
            SettingItem(Icons.Filled.DeleteForever, "مسح كل البيانات", "يحذف الحالات والزيارات والمدفوعات والملاحظات من الجهاز") { clearStep = 1 }

            SectionTitle("عن التطبيق")
            GoldCard {
                Text("Alhuda Smart Clinic · إصدار ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleSmall)
                Text("يعمل أوفلاين 100% — التطبيق لا يملك إذن إنترنت أصلًا، ولا حسابات ولا سحابة ولا تتبع. قاعدة البيانات مشفرة (SQLCipher) بمفتاح محفوظ في Android Keystore. لا رقم قومي ولا تاريخ ميلاد ولا عنوان في أي شاشة أو تصدير.",
                    style = MaterialTheme.typography.bodySmall, color = p.muted)
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    confirmRestore?.let { f ->
        ConfirmDialog("استرداد نسخة", "سيتم استبدال البيانات الحالية بالنسخة:\n${f.name}\n(تُحفظ نسخة من الوضع الحالي أولًا)", "استرداد", onConfirm = {
            confirmRestore = null
            scope.launch {
                try {
                    val r = Store.restore(f) { st -> AppState.busy = st }
                    AppState.message = "تم الاسترداد — $r"
                } catch (e: Throwable) { AppState.message = "فشل الاسترداد: ${e.message}" }
                AppState.busy = null
                backups = Store.backups()
            }
        }, onDismiss = { confirmRestore = null })
    }

    if (clearStep == 1) ConfirmDialog("مسح كل البيانات؟", "سيتم حذف كل بيانات المرضى من هذا الجهاز. تأكد إن عندك ملف تصدير JSON قبل المسح.", "متابعة",
        onConfirm = { clearStep = 2; clearText = "" }, onDismiss = { clearStep = 0 })
    if (clearStep == 2) AlertDialog(
        onDismissRequest = { clearStep = 0 },
        title = { Text("تأكيد نهائي") },
        text = {
            Column {
                Text("اكتب كلمة «مسح» للتأكيد:")
                OutlinedTextField(clearText, { clearText = it }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(alsoBackups, { alsoBackups = it }); Text("حذف النسخ الاحتياطية الداخلية أيضًا", style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = clearText.trim() == "مسح", onClick = {
                clearStep = 0
                scope.launch {
                    AppState.busy = "جاري المسح…"
                    Store.clearAll(alsoBackups)
                    backups = Store.backups()
                    AppState.busy = null; AppState.message = "تم مسح البيانات"
                }
            }) { Text("مسح نهائي", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { clearStep = 0 }) { Text("إلغاء") } },
    )
    if (removePin) ConfirmDialog("تغيير الكود", "سيتم حذف الكود الحالي ثم تطلب منك إنشاء كود جديد.", "متابعة", onConfirm = {
        removePin = false; Lock.removePin(ctx); AppState.pinRequest = true
    }, onDismiss = { removePin = false })
}

@Composable
fun SettingItem(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    GoldCard(Modifier.padding(vertical = 3.dp), onClick = onClick, pad = 12) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = LocalPalette.current.gold)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(sub, style = MaterialTheme.typography.bodySmall, color = LocalPalette.current.muted)
            }
        }
    }
}

@Composable
fun LogsScreen(onBack: () -> Unit) {
    val s = Store.snapshot.collectAsState().value ?: return
    ScreenScaffold("سجل الاستيراد", onBack) {
        if (s.logs.isEmpty()) EmptyState("لا توجد عمليات", "")
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(s.logs, key = { it.id }) { l ->
                GoldCard(pad = 10) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Dates.stamp(l.at), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Tag(if (l.ok) "مطابق" else "بتحذيرات", if (l.ok) LocalPalette.current.credit else LocalPalette.current.owed, true)
                    }
                    Text("${l.mode} · ${l.fileName}", style = MaterialTheme.typography.bodySmall, color = LocalPalette.current.muted)
                    Text(l.summary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
