@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.alhuda.smartclinic.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alhuda.smartclinic.data.Store
import com.alhuda.smartclinic.logic.Ar
import com.alhuda.smartclinic.logic.Money
import kotlinx.coroutines.delay

@Composable
fun SearchScreen(nav: NavController) {
    val s = Store.snapshot.collectAsState().value ?: return
    var q by rememberSaveableString("search_q")
    var debounced by remember { mutableStateOf(q) }
    LaunchedEffect(q) { delay(90); debounced = q }
    val res = remember(debounced, s) { s.search(debounced) }
    val p = LocalPalette.current

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(12.dp)) {
            SearchField(q, { q = it }, "اسم، رقم ملف، هاتف، أو دكتور…")
            if (debounced.isNotBlank())
                Text("${Money.int(res.cases.size)} نتيجة" + if (res.cases.size >= 80) " (أول 80)" else "", style = MaterialTheme.typography.bodySmall, color = p.muted,
                    modifier = Modifier.padding(top = 4.dp))
        }
        if (s.isEmpty) { EmptyState("لا توجد بيانات", "استورد ملف البيانات أولًا من الإعدادات."); return@Column }
        LazyColumn(Modifier.fillMaxSize()) {
            if (res.doctorHits.isNotEmpty()) item {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    SectionTitle("دكاترة")
                    Tags { res.doctorHits.forEach { d -> AssistChip(onClick = { nav.navigate(Routes.doctor(d)) }, label = { Text(d) }) } }
                }
            }
            if (res.didYouMean.isNotEmpty()) item {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    SectionTitle("هل تقصد؟")
                    Tags { res.didYouMean.forEach { n -> SuggestionChip(onClick = { q = n }, label = { Text(n) }) } }
                }
            }
            if (debounced.isBlank()) item {
                EmptyState("بحث فوري", "اكتب جزء من الاسم (الهمزات والتاء المربوطة والياء لا تفرق)، أو رقم الملف، أو رقم الهاتف بأي صيغة (+20 / 01…)، أو اسم الدكتور لعرض كل الحالات اللي عالجها.")
            }
            items(res.cases, key = { it.fileNo }) { v -> CaseRow(v, onClick = { nav.navigate(Routes.case(v.fileNo)) }) }
            if (debounced.isNotBlank() && res.cases.isEmpty() && res.doctorHits.isEmpty() && res.didYouMean.isEmpty()) item {
                EmptyState("لا توجد نتائج", "جرّب جزء أقصر من الاسم أو آخر أرقام الهاتف.")
            }
        }
    }
}

/** نص محفوظ أثناء التنقل بين التبويبات */
@Composable
fun rememberSaveableString(key: String): MutableState<String> =
    androidx.compose.runtime.saveable.rememberSaveable(key = key) { mutableStateOf("") }

@Composable
fun DoctorCasesScreen(nav: NavController, doctor: String, onBack: () -> Unit) {
    val s = Store.snapshot.collectAsState().value ?: return
    val list = remember(s, doctor) { s.casesOfDoctor(doctor) }
    var q by remember { mutableStateOf("") }
    val filtered = remember(list, q) { val n = Ar.norm(q); if (n.isEmpty()) list else list.filter { it.first.nName.contains(n) || it.first.fileNo.startsWith(n) } }
    ScreenScaffold(doctor, onBack) {
        Column(Modifier.padding(horizontal = 12.dp)) {
            SearchField(q, { q = it }, "بحث داخل حالات الدكتور")
            Text("${Money.int(list.size)} حالة مرتبطة بالدكتور تاريخيًا", style = MaterialTheme.typography.bodySmall, color = LocalPalette.current.muted)
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(filtered, key = { it.first.fileNo }) { (v, rel) ->
                CaseRow(v, onClick = { nav.navigate(Routes.case(v.fileNo)) }) { Tags { rel.forEach { Tag(it.label, filled = true) } } }
            }
        }
    }
}
