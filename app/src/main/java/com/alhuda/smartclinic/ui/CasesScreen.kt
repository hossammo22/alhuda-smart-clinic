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
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alhuda.smartclinic.data.Store
import com.alhuda.smartclinic.io.Exporter
import com.alhuda.smartclinic.logic.Ar
import com.alhuda.smartclinic.logic.CaseView
import com.alhuda.smartclinic.logic.Dates
import com.alhuda.smartclinic.logic.Money

enum class CaseFilter(val label: String) { ALL("الكل"), POS("موجب"), CREDIT("دائن"), ZERO("صفر"), OFFERS("عروض"), NEW("جديدة هذا الشهر"), EXCLUDED("خارج الإجماليات") }
enum class CaseSort(val label: String) { HIGH("أعلى متبقي"), DEEP("أعمق دائن"), RECENT("آخر حضور الأحدث"), OLDEST("آخر حضور الأقدم"), FILE("رقم الملف"), NAME("الاسم"), PAID("الأعلى مدفوعًا"), VISITS("الأكثر زيارات") }

@Composable
fun CasesScreen(nav: NavController) {
    val s = Store.snapshot.collectAsState().value ?: return
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var q by rememberSaveableString("cases_q")
    var filter by remember { mutableStateOf(CaseFilter.ALL) }
    var sort by remember { mutableStateOf(CaseSort.HIGH) }
    val list = remember(s, q, filter, sort) {
        val n = Ar.norm(q)
        var l: List<CaseView> = s.cases
        if (n.isNotEmpty()) l = if (n.all { it.isDigit() }) l.filter { it.fileNo.startsWith(n) || it.nPhone.contains(n) } else n.split(' ').let { t -> l.filter { v -> t.all { v.nName.contains(it) } } }
        l = when (filter) {
            CaseFilter.ALL -> l
            CaseFilter.POS -> l.filter { it.remaining > 0.005 }
            CaseFilter.CREDIT -> l.filter { it.remaining < -0.005 }
            CaseFilter.ZERO -> l.filter { it.remaining in -0.005..0.005 }
            CaseFilter.OFFERS -> l.filter { it.isOffer }
            CaseFilter.NEW -> l.filter { Dates.ym(it.firstActivity) == s.refMonth }
            CaseFilter.EXCLUDED -> l.filter { it.c.excludedFromTotals }
        }
        when (sort) {
            CaseSort.HIGH -> l.sortedByDescending { it.remaining }
            CaseSort.DEEP -> l.sortedBy { it.remaining }
            CaseSort.RECENT -> l.sortedByDescending { it.lastDate ?: "" }
            CaseSort.OLDEST -> l.sortedBy { it.lastDate ?: "9999" }
            CaseSort.FILE -> l.sortedBy { it.c.fileNum }
            CaseSort.NAME -> l.sortedBy { it.nName }
            CaseSort.PAID -> l.sortedByDescending { it.c.paid }
            CaseSort.VISITS -> l.sortedByDescending { it.actualCount }
        }
    }
    ScreenScaffold("الحالات والأرصدة", actions = {
        IconButton(onClick = {
            AppState.export("تجهيز ملف Excel…") {
                Exporter.writeXlsx(ctx, "الحالات-${filter.label}-${Dates.fileStamp()}.xlsx", listOf(Exporter.casesSheet("الحالات - ${filter.label}", list)))
            }
        }) { Icon(Icons.Filled.FileDownload, "تصدير Excel") }
    }) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            SearchField(q, { q = it }, "بحث بالاسم أو رقم الملف أو الهاتف")
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CaseFilter.entries.forEach { f -> FilterChip(selected = filter == f, onClick = { filter = f }, label = { Text(f.label) }) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Picker("ترتيب", CaseSort.entries.map { it to it.label }, sort, { sort = it })
                Spacer(Modifier.weight(1f))
                Text("${Money.int(list.size)} حالة", style = MaterialTheme.typography.labelMedium)
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(list, key = { it.fileNo }) { v ->
                CaseRow(v, onClick = { nav.navigate(Routes.case(v.fileNo)) }) {
                    Tags {
                        Tag("زيارات ${v.actualCount}")
                        Tag("مدفوع ${Money.fmt(v.c.paid)}")
                        if (v.isOffer) Tag("عروض", LocalPalette.current.credit)
                        if (v.c.excludedFromTotals) Tag("خارج الإجماليات", LocalPalette.current.muted)
                    }
                }
            }
        }
    }
}
