@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.alhuda.smartclinic.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alhuda.smartclinic.data.Store
import com.alhuda.smartclinic.io.Exporter
import com.alhuda.smartclinic.logic.Ar
import com.alhuda.smartclinic.logic.CaseView
import com.alhuda.smartclinic.logic.Dates
import com.alhuda.smartclinic.logic.Money

enum class FollowMode(val key: String, val label: String) {
    LATE("late", "متأخرين 31–90 يوم"), GONE("gone", "منقطعين 3–12 شهر"), ORTHO("ortho", "منقطعين تقويم"),
    MONTH("month", "بشهر آخر حضور"), CUSTOM("custom", "مخصص")
}

@Composable
fun FollowupScreen(nav: NavController, preset: String?) {
    val s = Store.snapshot.collectAsState().value ?: return
    val ctx = LocalContext.current
    val p = LocalPalette.current
    var mode by remember { mutableStateOf(FollowMode.entries.firstOrNull { it.key == preset } ?: FollowMode.LATE) }
    var doctor by remember { mutableStateOf("") }
    var serviceQ by remember { mutableStateOf("") }
    var minDays by remember { mutableStateOf("31") }
    var maxDays by remember { mutableStateOf("90") }
    var month by remember { mutableStateOf(Dates.addMonths(s.refMonth, -1)) }
    var excludeBooked by remember { mutableStateOf(true) }
    var showRemaining by remember { mutableStateOf(false) }
    var onlyOwing by remember { mutableStateOf(false) }
    val ref = s.refDate

    val list = remember(s, mode, doctor, serviceQ, minDays, maxDays, month, excludeBooked, onlyOwing) {
        val sq = Ar.norm(serviceQ)
        var l: List<CaseView> = s.cases.filter { it.lastDate != null }
        l = when (mode) {
            FollowMode.LATE -> l.filter { (it.daysAbsent(ref) ?: -1) in 31..90 }
            FollowMode.GONE -> l.filter { (it.daysAbsent(ref) ?: -1) in 91..365 }
            FollowMode.ORTHO -> l.filter { it.hasOrtho() && (it.daysAbsent(ref) ?: -1) in 46..365 }
            FollowMode.MONTH -> l.filter { Dates.ym(it.lastDate) == month }
            FollowMode.CUSTOM -> {
                val a = minDays.toLongOrNull() ?: 0; val b = maxDays.toLongOrNull() ?: Long.MAX_VALUE
                l.filter { (it.daysAbsent(ref) ?: -1) in a..b }
            }
        }
        if (doctor.isNotEmpty()) l = l.filter { it.lastDoctor == doctor || it.responsible == doctor }
        if (sq.isNotEmpty()) l = l.filter { v -> v.services.any { Ar.norm(it).contains(sq) } }
        if (excludeBooked) l = l.filter { it.nextBooking == null }
        if (onlyOwing) l = l.filter { it.remaining > 0.005 }
        l.sortedByDescending { it.lastDate }
    }
    val months = remember(s) { (0..18).map { Dates.addMonths(s.refMonth, -it) } }

    ScreenScaffold("المتأخرات والمتابعة", actions = {
        IconButton(onClick = {
            val title = when (mode) { FollowMode.MONTH -> "آخر حضور ${Dates.monthLabel(month)}"; else -> mode.label }
            AppState.export("تجهيز قائمة المتابعة…") {
                Exporter.writeXlsx(ctx, "متابعة-${mode.key}-${Dates.fileStamp()}.xlsx", listOf(Exporter.followupSheet(title, list, ref, showRemaining)))
            }
        }) { Icon(Icons.Filled.FileDownload, "تصدير Excel للموظفات") }
    }) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FollowMode.entries.forEach { m -> FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.label) }) }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Picker("الدكتور", listOf("" to "الكل") + s.doctorNames.map { it to it }, doctor, { doctor = it })
                if (mode == FollowMode.MONTH) Picker("الشهر", months.map { it to Dates.monthLabel(it) }, month, { month = it })
            }
            if (mode == FollowMode.CUSTOM) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(minDays, { minDays = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("غياب من (يوم)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(maxDays, { maxDays = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("إلى (يوم)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            OutlinedTextField(serviceQ, { serviceQ = it }, Modifier.fillMaxWidth(), label = { Text("خدمة تحتوي على (مثال: تقويم)") }, singleLine = true)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(excludeBooked, { excludeBooked = it }); Text("استبعاد من عنده حجز قادم", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.width(8.dp))
                Checkbox(onlyOwing, { onlyOwing = it }); Text("عليهم متبقي فقط", style = MaterialTheme.typography.bodySmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(showRemaining, { showRemaining = it })
                Spacer(Modifier.width(8.dp))
                Text("إظهار عمود المتبقي (افتراضيًا مخفي في قوائم الموظفات)", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            }
            Text("${Money.int(list.size)} حالة · الغياب محسوب حتى ${Dates.pretty(ref)}", style = MaterialTheme.typography.labelMedium, color = p.muted)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(list, key = { it.fileNo }) { v ->
                CaseRow(v, onClick = { nav.navigate(Routes.case(v.fileNo)) }, showRemaining = showRemaining) {
                    Tags {
                        Tag("غياب ${v.daysAbsent(ref) ?: "—"} يوم", p.owed)
                        Tag("زيارات ${v.actualCount}")
                        if (v.hasOrtho()) Tag("تقويم")
                        Store.notes.value[v.fileNo]?.localStatus?.let { Tag(it, p.credit, true) }
                    }
                }
            }
        }
    }
}
