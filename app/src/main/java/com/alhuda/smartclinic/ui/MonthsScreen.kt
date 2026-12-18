@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.alhuda.smartclinic.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
fun MonthsScreen(nav: NavController, onBack: () -> Unit) {
    val s = Store.snapshot.collectAsState().value ?: return
    val p = LocalPalette.current
    val months = remember(s) {
        val first = s.lastByMonth.keys.minOrNull() ?: s.refMonth
        val l = ArrayList<String>()
        var m = Dates.addMonths(s.refMonth, 6)
        while (m >= first) { l.add(m); m = Dates.addMonths(m, -1) }
        l
    }
    val max = (s.lastByMonth.values.maxOfOrNull { it.size } ?: 1).coerceAtLeast(1)
    ScreenScaffold("آخر حضور بالشهر", onBack) {
        Text("آخر حضور محسوب على مستوى العيادة كلها (حضور/انهى) ثم مقسم بالشهر. الشهور الستة القادمة ظاهرة وتتملى مع الاستيراد اليومي.",
            style = MaterialTheme.typography.bodySmall, color = p.muted, modifier = Modifier.padding(horizontal = 12.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(months, key = { it }) { ym ->
                val n = s.lastByMonth[ym]?.size ?: 0
                val up = s.upcomingByMonth[ym] ?: 0
                val future = ym > s.refMonth
                GoldCard(onClick = { nav.navigate(Routes.month(ym)) }, pad = 10) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Dates.monthLabel(ym), style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(120.dp))
                        LinearProgressIndicator(progress = { n.toFloat() / max }, modifier = Modifier.weight(1f).height(6.dp), color = p.gold, trackColor = p.goldSoft)
                        Spacer(Modifier.width(10.dp))
                        Text(if (future && n == 0) "قادم" else Money.int(n), style = MaterialTheme.typography.titleSmall)
                    }
                    if (up > 0) Text("حجوزات مسجلة في الشهر: $up", style = MaterialTheme.typography.labelSmall, color = p.muted)
                }
            }
        }
    }
}

@Composable
fun MonthCasesScreen(nav: NavController, ym: String, onBack: () -> Unit) {
    val s = Store.snapshot.collectAsState().value ?: return
    val ctx = LocalContext.current
    var doctor by remember { mutableStateOf("") }
    val all = s.lastByMonth[ym].orEmpty()
    val list = remember(all, doctor) { (if (doctor.isEmpty()) all else all.filter { it.lastDoctor == doctor }).sortedByDescending { it.lastDate } }
    val docs = remember(all) { all.mapNotNull { it.lastDoctor }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value } }
    ScreenScaffold("آخر حضور ${Dates.monthLabel(ym)}", onBack, actions = {
        IconButton(onClick = {
            AppState.export("تجهيز ملف Excel…") {
                Exporter.writeXlsx(ctx, "آخر-حضور-$ym-${Dates.fileStamp()}.xlsx", listOf(Exporter.followupSheet("آخر حضور ${Dates.monthLabel(ym)}", list, s.refDate, false)))
            }
        }) { Icon(Icons.Filled.FileDownload, "تصدير") }
    }) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            Picker("آخر دكتور", listOf("" to "الكل (${all.size})") + docs.map { it.key to "${it.key} (${it.value})" }, doctor, { doctor = it })
            Text("${Money.int(list.size)} حالة", style = MaterialTheme.typography.labelMedium)
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.fileNo }) { v -> CaseRow(v, onClick = { nav.navigate(Routes.case(v.fileNo)) }, showRemaining = false) }
        }
    }
}
