@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.alhuda.smartclinic.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alhuda.smartclinic.data.Check
import com.alhuda.smartclinic.data.Compare
import com.alhuda.smartclinic.data.ImportMode
import com.alhuda.smartclinic.data.Store
import com.alhuda.smartclinic.io.Importer
import com.alhuda.smartclinic.io.ParsedData
import com.alhuda.smartclinic.io.XlsxReader
import com.alhuda.smartclinic.logic.Dates
import com.alhuda.smartclinic.logic.Money
import com.alhuda.smartclinic.security.Lock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream

private class Preview(val data: ParsedData, val compare: Compare, val checks: List<Check>)

@Composable
fun ImportScreen(nav: NavController, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    val snap = Store.snapshot.collectAsState().value
    var preview by remember { mutableStateOf<Preview?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var stage by remember { mutableStateOf<String?>(null) }
    var mode by remember { mutableStateOf(if (snap == null || snap.isEmpty) ImportMode.REPLACE else ImportMode.MERGE) }
    var force by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf<String?>(null) }

    fun load(uri: Uri) {
        preview = null; error = null; done = null; force = false
        stage = "قراءة الملف…"
        scope.launch {
            try {
                val name = withContext(Dispatchers.IO) {
                    ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    } ?: (uri.lastPathSegment ?: "ملف")
                }
                val parsed = withContext(Dispatchers.IO) {
                    val input = BufferedInputStream(ctx.contentResolver.openInputStream(uri) ?: throw IllegalStateException("تعذر فتح الملف"))
                    input.use { ins ->
                        ins.mark(4)
                        val head = ByteArray(2); ins.read(head); ins.reset()
                        val isZip = head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()
                        if (isZip || name.lowercase().endsWith(".xlsx")) {
                            withContext(Dispatchers.Main) { stage = "قراءة شيتات Excel…" }
                            Importer.parseXlsx(XlsxReader.read(ins), name)
                        } else {
                            val text = ins.readBytes().toString(Charsets.UTF_8)
                            withContext(Dispatchers.Main) { stage = "تحليل JSON…" }
                            Importer.parseJson(text, name)
                        }
                    }
                }
                stage = "مقارنة بالبيانات الحالية…"
                val pr = withContext(Dispatchers.Default) { Preview(parsed, Store.compare(parsed), Store.validate(parsed)) }
                preview = pr
                if (pr.compare.olderThanCurrent) mode = ImportMode.MERGE
            } catch (e: Throwable) {
                error = "تعذر قراءة الملف: ${e.message ?: e.javaClass.simpleName}"
            }
            stage = null
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) load(uri) }

    ScreenScaffold("استيراد البيانات", onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
            GoldCard {
                Text("اختر ملفًا من هاتفك:", style = MaterialTheme.typography.titleSmall)
                Text("• JSON مُصدَّر من مساحة الهدى سمارت (مثل alhuda-18.json)\n• Excel بصيغة Super Al Huda (الحالات والأرصدة، كل المدفوعات، كل الزيارات، الدكاترة، الخدمات)",
                    style = MaterialTheme.typography.bodySmall, color = p.muted)
                Spacer(Modifier.height(8.dp))
                Button(onClick = { picker.launch(arrayOf("application/json", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/octet-stream", "text/plain", "*/*")) },
                    enabled = stage == null) {
                    Icon(Icons.Filled.UploadFile, null); Spacer(Modifier.width(6.dp)); Text("اختيار ملف")
                }
            }
            stage?.let { Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(24.dp), color = p.gold); Spacer(Modifier.width(10.dp)); Text(it) } }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 10.dp)) }
            done?.let {
                Spacer(Modifier.height(10.dp))
                GoldCard {
                    Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Filled.CheckCircle, null, tint = p.credit); Spacer(Modifier.width(8.dp)); Text("تم الاستيراد", style = MaterialTheme.typography.titleMedium) }
                    Text(it, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { nav.navigate("dashboard") { popUpTo("dashboard") { inclusive = true } } }) { Text("فتح لوحة المتابعة") }
                }
            }

            val pr = preview
            if (pr != null && done == null) {
                val d = pr.data
                val appr = d.cases.filter { !it.excludedFromTotals }
                SectionTitle("معاينة قبل الاستيراد")
                GoldCard {
                    InfoLine("الملف", "${d.sourceName} (${d.format})")
                    d.meta.title?.let { InfoLine("العنوان", it) }
                    InfoLine("تاريخ التصدير", Dates.pretty(d.meta.exportedAt))
                    InfoLine("البيانات حتى", Dates.pretty(d.meta.dataThrough))
                    InfoLine("الحالات", Money.int(d.cases.size) + if (d.cases.size != appr.size) " (معتمدة ${Money.int(appr.size)})" else "")
                    InfoLine("الزيارات", Money.int(d.visits.size))
                    InfoLine("المدفوعات", Money.int(d.payments.size))
                    InfoLine("الدكاترة / الخدمات", "${d.doctors.size} / ${d.services.size}")
                    Spacer(Modifier.height(4.dp))
                    Row { Text("السابق", Modifier.width(150.dp), color = p.muted); LockedMoney(appr.sumOf { it.previous }, big = false) }
                    Row { Text("المدفوع", Modifier.width(150.dp), color = p.muted); LockedMoney(appr.sumOf { it.paid }, big = false) }
                    Row { Text("المتبقي", Modifier.width(150.dp), color = p.muted); LockedMoney(appr.sumOf { it.remaining }, colored = true, big = false) }
                    d.meta.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = p.muted, modifier = Modifier.padding(top = 4.dp)) }
                }
                SectionTitle("مقارنة بالموجود حاليًا")
                GoldCard {
                    CmpLine("الحالات", pr.compare.cases.added, pr.compare.cases.updated, pr.compare.cases.same)
                    CmpLine("الزيارات", pr.compare.visits.added, pr.compare.visits.updated, pr.compare.visits.same)
                    CmpLine("المدفوعات", pr.compare.payments.added, pr.compare.payments.updated, pr.compare.payments.same)
                    if (pr.compare.olderThanCurrent) Text("⚠ هذا الملف أقدم من البيانات الحالية — يُفضّل عدم استبدال الأحدث به.", color = p.owed, style = MaterialTheme.typography.bodySmall)
                }
                SectionTitle("التحقق من أرقام الملف (metadata)")
                GoldCard {
                    if (pr.checks.isEmpty()) Text("الملف لا يحتوي أرقام تحقق؛ راجع الأعداد أعلاه يدويًا.", style = MaterialTheme.typography.bodySmall, color = p.muted)
                    pr.checks.forEach { c ->
                        val money = c.label.contains("السابق") || c.label.contains("المدفوع") || c.label.contains("المتبقي")
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                            Icon(if (c.ok) Icons.Filled.CheckCircle else Icons.Filled.Warning, null, tint = if (c.ok) p.credit else p.owed, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(c.label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text(if (money && !Lock.unlocked) (if (c.ok) "مطابق" else "غير مطابق") else if (c.ok) c.actual else "${c.actual} ≠ ${c.expected}",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                if (d.warnings.isNotEmpty()) {
                    SectionTitle("ملاحظات على الملف")
                    GoldCard { d.warnings.take(12).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) } }
                }
                SectionTitle("طريقة الاستيراد")
                GoldCard {
                    ImportMode.entries.forEach { m ->
                        Row(Modifier.fillMaxWidth().selectable(mode == m, onClick = { mode = m }).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(mode == m, { mode = m })
                            Column {
                                Text(m.label, style = MaterialTheme.typography.titleSmall)
                                Text(if (m == ImportMode.REPLACE) "يمسح الحالات والزيارات والمدفوعات الحالية ويضع الملف مكانها (ملاحظات المتابعة المحلية تبقى)."
                                else "يضيف الجديد فقط ويحدّث الموجود (مثل حجز ← حضور). إعادة استيراد نفس الملف تضيف صفرًا.",
                                    style = MaterialTheme.typography.bodySmall, color = p.muted)
                            }
                        }
                    }
                }
                val allOk = pr.checks.all { it.ok }
                if (!allOk) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                    Checkbox(force, { force = it })
                    Text("أعداد/إجماليات الملف لا تطابق أرقام التحقق — أفهم ذلك وأريد الاستيراد", style = MaterialTheme.typography.bodySmall, color = p.owed)
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        stage = "جاري الاستيراد…"
                        scope.launch {
                            try {
                                done = Store.apply(d, mode, allOk) { st -> scope.launch(Dispatchers.Main) { stage = st } }
                                preview = null
                            } catch (e: Throwable) {
                                error = "فشل الاستيراد: ${e.message}"
                                Store.log(d.sourceName, mode.label, false, "فشل: ${e.message}")
                            }
                            stage = null
                        }
                    },
                    enabled = stage == null && (allOk || force) && (d.cases.isNotEmpty() || d.visits.isNotEmpty()),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("استيراد (${mode.label})") }
                Text("سيتم عمل نسخة احتياطية مشفرة تلقائيًا قبل الاستيراد.", style = MaterialTheme.typography.bodySmall, color = p.muted, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun CmpLine(label: String, added: Int, updated: Int, same: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, Modifier.width(90.dp), style = MaterialTheme.typography.bodyMedium)
        Text("جديد ${Money.int(added)} · محدّث ${Money.int(updated)} · مكرر ${Money.int(same)}", style = MaterialTheme.typography.bodySmall)
    }
}
