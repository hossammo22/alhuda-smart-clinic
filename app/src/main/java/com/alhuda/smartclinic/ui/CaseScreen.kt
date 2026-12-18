@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.alhuda.smartclinic.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alhuda.smartclinic.data.Store
import com.alhuda.smartclinic.logic.Ar
import com.alhuda.smartclinic.logic.Dates
import com.alhuda.smartclinic.logic.Money
import com.alhuda.smartclinic.logic.Rules
import kotlinx.coroutines.launch

val FOLLOW_STATUSES = listOf("لم يتم الاتصال", "تم الاتصال", "لا يرد", "حجز موعد", "سيعاود الاتصال", "غير مهتم", "رقم خطأ")

@Composable
fun CaseScreen(nav: NavController, fileNo: String, onBack: () -> Unit) {
    val s = Store.snapshot.collectAsState().value ?: return
    val notes by Store.notes.collectAsState()
    val v = s.byFile[fileNo]
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val scope = rememberCoroutineScope()
    if (v == null) { ScreenScaffold("ملف $fileNo", onBack) { EmptyState("الحالة غير موجودة", "ربما تم حذفها في آخر استيراد.") }; return }
    var tab by remember { mutableIntStateOf(0) }
    val note = notes[fileNo]
    var noteText by remember(fileNo, note) { mutableStateOf(note?.text ?: "") }
    var noteStatus by remember(fileNo, note) { mutableStateOf(note?.localStatus ?: FOLLOW_STATUSES[0]) }

    ScreenScaffold(v.c.name, onBack) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                GoldCard {
                    Text(v.c.name, style = MaterialTheme.typography.titleLarge)
                    Text("ملف ${v.fileNo}" + (v.c.classification?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodyMedium, color = p.muted)
                    Spacer(Modifier.height(6.dp))
                    Tags {
                        if (v.isOffer) Tag("عروض", p.credit, true)
                        if (v.c.excludedFromTotals) Tag("خارج الإجماليات المعتمدة", p.muted, true)
                        if (v.hasOrtho()) Tag("تقويم", p.gold, true)
                        v.nextBooking?.let { Tag("حجز قادم ${Dates.pretty(it.date)}", p.credit, true) }
                    }
                    Spacer(Modifier.height(8.dp))
                    val phone = v.c.phone
                    if (!phone.isNullOrBlank()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(phone, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        FilledTonalButton(onClick = { dial(ctx, phone) }) { Icon(Icons.Filled.Call, null); Spacer(Modifier.width(4.dp)); Text("اتصال") }
                        FilledTonalButton(onClick = { whatsapp(ctx, phone) }) { Icon(Icons.AutoMirrored.Filled.Chat, null); Spacer(Modifier.width(4.dp)); Text("واتساب") }
                        IconButton(onClick = { copy(ctx, phone) }) { Icon(Icons.Filled.ContentCopy, "نسخ") }
                    } else Text("لا يوجد رقم هاتف", color = p.muted)
                }
            }
            item {
                GoldCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        LabeledMoney("السابق", v.c.previous)
                        LabeledMoney("المدفوع", v.c.paid)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("المتبقي", style = MaterialTheme.typography.labelMedium, color = p.muted)
                            MoneyText(v.remaining, colored = true, big = true)
                            Text(when { v.remaining > 0.005 -> "عليه"; v.remaining < -0.005 -> "دائن (له)"; else -> "صفر" }, style = MaterialTheme.typography.labelSmall, color = remainingColor(v.remaining))
                        }
                    }
                }
            }
            item {
                GoldCard {
                    InfoLine("آخر حضور", Dates.pretty(v.lastDate) + (v.lastDoctor?.let { " · $it" } ?: ""))
                    InfoLine("الزيارات الفعلية", "${v.actualCount} (من ${v.visits.size} حجز)")
                    InfoLine("أول نشاط", Dates.pretty(v.firstActivity))
                    InfoLine("أول دكتور", v.firstDoctor ?: "—")
                    InfoLine("الدكتور المسؤول", v.responsible ?: "—")
                    InfoLine("إجمالي المدفوعات (للكشف)", Money.egp(v.paySum) + if (v.convinced) " · اقتنع واشتغل" else " · كشف ومشي")
                    Spacer(Modifier.height(6.dp))
                    Text("الدكاترة المعالجون", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(4.dp))
                    v.doctorRel.forEach { (d, rel) ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                            TextButton(onClick = { nav.navigate(Routes.doctor(d)) }, contentPadding = PaddingValues(horizontal = 4.dp)) { Text(d) }
                            Tags { rel.forEach { Tag(it.label, filled = true) } }
                        }
                    }
                    if (v.services.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("الخدمات", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(4.dp))
                        Tags { v.services.take(30).forEach { Tag(it, p.muted) } }
                    }
                }
            }
            item {
                GoldCard {
                    Text("ملاحظات المتابعة (محلية على هذا الجهاز)", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(6.dp))
                    Picker("الحالة", FOLLOW_STATUSES.map { it to it }, noteStatus, { noteStatus = it })
                    OutlinedTextField(noteText, { noteText = it }, Modifier.fillMaxWidth(), placeholder = { Text("ملاحظة…") }, minLines = 2)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        note?.let { Text("آخر تعديل: ${Dates.stamp(it.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = p.muted, modifier = Modifier.weight(1f)) }
                            ?: Spacer(Modifier.weight(1f))
                        TextButton(onClick = { scope.launch { Store.saveNote(fileNo, noteText, noteStatus); AppState.message = "تم حفظ الملاحظة" } }) { Text("حفظ") }
                    }
                }
            }
            item {
                TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                    Tab(tab == 0, { tab = 0 }, text = { Text("الزيارات (${v.visits.size})") })
                    Tab(tab == 1, { tab = 1 }, text = { Text("المدفوعات (${v.payments.size})") })
                }
            }
            if (tab == 0) {
                items(v.visits, key = { it.key }) { x ->
                    val actual = Rules.isActual(x.status)
                    GoldCard(pad = 10) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(Dates.pretty(x.date) + (x.time?.let { " · $it" } ?: ""), style = MaterialTheme.typography.titleSmall)
                                Text((x.doctor ?: "—") + (x.service?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                x.bookingNo?.let { Text("حجز رقم $it", style = MaterialTheme.typography.labelSmall, color = p.muted) }
                            }
                            Tag(x.status ?: "—", if (actual) p.credit else if (Rules.isUpcomingStatus(x.status)) p.gold else p.muted, actual)
                        }
                    }
                }
                if (v.visits.isEmpty()) item { EmptyState("لا توجد زيارات", "") }
            } else {
                item { Text("المدفوعات معروضة من غير ربط مؤكد بزيارة.", style = MaterialTheme.typography.bodySmall, color = p.muted) }
                items(v.payments, key = { it.key }) { x ->
                    GoldCard(pad = 10) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(Dates.pretty(x.date) + (x.receiptNo?.let { " · إيصال $it" } ?: ""), style = MaterialTheme.typography.titleSmall)
                                Text((x.doctor ?: "—") + (x.service?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("طريقة الدفع: ${x.method ?: "غير متاح"}", style = MaterialTheme.typography.labelSmall, color = p.muted)
                            }
                            Text(Money.egp(x.amount), fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (v.payments.isEmpty()) item { EmptyState("لا توجد مدفوعات", "") }
            }
        }
    }
}

@Composable
private fun LabeledMoney(label: String, v: Double) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = LocalPalette.current.muted)
        MoneyText(v)
    }
}

@Composable
fun InfoLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = LocalPalette.current.muted, modifier = Modifier.width(150.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

fun dial(ctx: Context, phone: String) {
    try { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Ar.phone(phone)))) } catch (e: Exception) { AppState.message = "لا يوجد تطبيق اتصال" }
}

fun whatsapp(ctx: Context, phone: String) {
    val n = Ar.whatsapp(phone) ?: run { AppState.message = "رقم غير صالح"; return }
    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$n"))) } catch (e: Exception) { AppState.message = "واتساب غير مثبت" }
}

fun copy(ctx: Context, text: String) {
    (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("phone", text))
    AppState.message = "تم النسخ"
}
