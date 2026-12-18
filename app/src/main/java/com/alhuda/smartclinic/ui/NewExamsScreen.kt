@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.alhuda.smartclinic.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alhuda.smartclinic.data.Store
import com.alhuda.smartclinic.io.Exporter
import com.alhuda.smartclinic.logic.Dates
import com.alhuda.smartclinic.logic.Money

@Composable
fun NewExamsScreen(nav: NavController, onBack: () -> Unit) {
    val s = Store.snapshot.collectAsState().value ?: return
    val ctx = LocalContext.current
    val p = LocalPalette.current
    val months = remember(s) { s.newByMonth.keys.sortedDescending() }
    var month by remember { mutableStateOf(if (s.newByMonth.containsKey(s.refMonth)) s.refMonth else months.firstOrNull() ?: s.refMonth) }
    var doctor by remember { mutableStateOf("") }
    var show by remember { mutableIntStateOf(0) } // 0 الكل، 1 اقتنع، 2 مشي
    var noOffers by remember { mutableStateOf(false) }
    val base = remember(s, month, noOffers) { s.newByMonth[month].orEmpty().filter { !noOffers || !it.isOffer }.sortedByDescending { it.firstActivity } }
    val byDoctor = remember(base) {
        base.groupBy { it.firstDoctor ?: "—" }.map { (d, l) -> Triple(d, l.size, l.count { it.convinced }) }.sortedByDescending { it.second }
    }
    val list = remember(base, doctor, show) {
        base.filter { doctor.isEmpty() || (it.firstDoctor ?: "—") == doctor }
            .filter { when (show) { 1 -> it.convinced; 2 -> !it.convinced; else -> true } }
    }
    val conv = base.count { it.convinced }
    ScreenScaffold("الكشوفات الجديدة", onBack, actions = {
        IconButton(onClick = {
            AppState.export("تجهيز ملف الكشوفات…") {
                Exporter.writeXlsx(ctx, "كشوفات-$month-${Dates.fileStamp()}.xlsx", Exporter.newExamSheets(month, base, byDoctor))
            }
        }) { Icon(Icons.Filled.FileDownload, "تصدير Excel") }
    }) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    months.take(24).forEach { m -> FilterChip(selected = month == m, onClick = { month = m; doctor = "" }, label = { Text("${Dates.monthLabel(m)} (${s.newByMonth[m]?.size ?: 0})") }) }
                }
            }
            item {
                GoldCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Metric("جديد", Money.int(base.size))
                        Metric("اقتنع واشتغل", Money.int(conv), p.credit)
                        Metric("كشف ومشي", Money.int(base.size - conv), p.owed)
                        Metric("التحويل", if (base.isNotEmpty()) "${Math.round(conv * 100.0 / base.size)}%" else "—", p.gold)
                    }
                    Text("الكشف الجديد = حالة أول نشاط لها (أول حضور أو أول دفعة) في الشهر. الحكم بإجمالي مدفوعات الحالة: أكثر من 250 ج اقتنع واشتغل، 250 أو أقل كشف ومشي — ولا يُحسب من أسماء الخدمات.",
                        style = MaterialTheme.typography.bodySmall, color = p.muted)
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(noOffers, { noOffers = it }); Text("استبعاد حالات العروض", style = MaterialTheme.typography.bodySmall) }
                }
            }
            item { SectionTitle("حسب أول دكتور") }
            items(byDoctor, key = { "d" + it.first }) { (d, n, c) ->
                GoldCard(onClick = { doctor = if (doctor == d) "" else d }, pad = 10) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(d, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text("$n جديد · $c اقتنع · ${n - c} مشي · ${if (n > 0) Math.round(c * 100.0 / n) else 0}%", style = MaterialTheme.typography.bodySmall)
                    }
                    if (doctor == d) Text("مُفلتر على هذا الدكتور — اضغط للإلغاء", style = MaterialTheme.typography.labelSmall, color = p.gold)
                }
            }
            item {
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("الكل", "اقتنع واشتغل", "كشف ومشي").forEachIndexed { i, l -> FilterChip(selected = show == i, onClick = { show = i }, label = { Text(l) }) }
                }
            }
            items(list, key = { it.fileNo }) { v ->
                CaseRow(v, onClick = { nav.navigate(Routes.case(v.fileNo)) }, showRemaining = false) {
                    Tags {
                        Tag(if (v.convinced) "اقتنع واشتغل" else "كشف ومشي", if (v.convinced) p.credit else p.owed, true)
                        Tag("أول نشاط ${Dates.pretty(v.firstActivity)}")
                        v.firstDoctor?.let { Tag(it, p.muted) }
                    }
                }
            }
        }
    }
}
