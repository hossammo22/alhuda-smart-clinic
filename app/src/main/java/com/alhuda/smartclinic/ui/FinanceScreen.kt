@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.alhuda.smartclinic.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alhuda.smartclinic.data.Store
import com.alhuda.smartclinic.logic.Dates
import com.alhuda.smartclinic.logic.Money
import com.alhuda.smartclinic.logic.Totals
import com.alhuda.smartclinic.security.Lock

@Composable
fun FinanceScreen(onBack: () -> Unit) {
    val s = Store.snapshot.collectAsState().value ?: return
    val p = LocalPalette.current
    ScreenScaffold("المالية", onBack) {
        if (!Lock.unlocked) {
            EmptyState("المالية مقفولة", "الإجماليات العامة مخفية خلف الكود السري. القفل إخفاء عرض فقط؛ الحماية الحقيقية هي قفل الهاتف وعدم مشاركة الملفات.") {
                Button(onClick = { AppState.pinRequest = true }) { Icon(Icons.Filled.Lock, null); Spacer(Modifier.width(6.dp)); Text("فتح") }
            }
            return@ScreenScaffold
        }
        val byMonth = remember(s) { s.allPayments.filter { it.date != null }.groupBy { it.date!!.substring(0, 7) }.mapValues { e -> e.value.sumOf { it.amount } }.toSortedMap().entries.toList().takeLast(18).reversed() }
        val maxM = (byMonth.maxOfOrNull { it.value } ?: 1.0).coerceAtLeast(1.0)
        val byMethod = remember(s) { s.allPayments.groupBy { it.method ?: "غير متاح" }.mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value } }
        val byDoc = remember(s) { s.doctors.filter { it.paidSum > 0 }.sortedByDescending { it.paidSum } }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp)) {
            TotalsCard("الإجماليات المعتمدة" + if (s.excludedCount > 0) " (بدون ${s.excludedCount} حالات خارج الإجماليات)" else "", s.approved)
            if (s.excludedCount > 0) { Spacer(Modifier.height(8.dp)); TotalsCard("كل الحالات", s.all) }
            SectionTitle("العروض")
            GoldCard { InfoLine("حالات العروض", Money.int(s.approved.offers)); InfoLine("صافي متبقي العروض", Money.egp(s.approved.offersNet)) }
            SectionTitle("المدفوعات بالشهر")
            GoldCard {
                byMonth.forEach { (m, v) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 2.dp)) {
                        Text(Dates.monthLabel(m), style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(110.dp))
                        LinearProgressIndicator(progress = { (v / maxM).toFloat() }, modifier = Modifier.weight(1f).height(6.dp), color = p.gold, trackColor = p.goldSoft)
                        Spacer(Modifier.width(8.dp))
                        Text(Money.fmt(v), style = MaterialTheme.typography.bodySmall, modifier = Modifier.width(86.dp))
                    }
                }
            }
            SectionTitle("المدفوعات المنسوبة للدكاترة")
            GoldCard { byDoc.forEach { InfoLine(it.name, "${Money.egp(it.paidSum)} · ${it.payCount} إيصال") } }
            SectionTitle("طريقة الدفع")
            GoldCard { byMethod.forEach { InfoLine(it.key, Money.egp(it.value)) } }
            Spacer(Modifier.height(8.dp))
            Text("المتبقي الموجب تعاقدات/خدمات مسجلة، وليس كله ديون تحصيل مؤكدة.", style = MaterialTheme.typography.bodySmall, color = p.muted)
        }
    }
}

@Composable
private fun TotalsCard(title: String, t: Totals) {
    GoldCard {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        InfoLine("عدد الحالات", Money.int(t.cases))
        InfoLine("السابق", Money.egp(t.previous))
        InfoLine("المدفوع", Money.egp(t.paid))
        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
            Text("صافي المتبقي", style = MaterialTheme.typography.bodyMedium, color = LocalPalette.current.muted, modifier = Modifier.width(150.dp))
            MoneyText(t.remaining, colored = true)
        }
        InfoLine("متبقي موجب", "${Money.egp(t.posSum)} · ${Money.int(t.posCount)} حالة")
        InfoLine("رصيد دائن", "${Money.egp(t.creditSum)} · ${Money.int(t.creditCount)} حالة")
        InfoLine("متبقي صفر", "${Money.int(t.zeroCount)} حالة")
    }
}
