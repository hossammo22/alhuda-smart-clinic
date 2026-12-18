@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.alhuda.smartclinic.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alhuda.smartclinic.R
import com.alhuda.smartclinic.data.Store
import com.alhuda.smartclinic.logic.Dates
import com.alhuda.smartclinic.logic.Money
import com.alhuda.smartclinic.logic.Snapshot
import com.alhuda.smartclinic.security.Lock

@Composable
fun DataStampBar(s: Snapshot) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().background(p.header).padding(horizontal = 14.dp, vertical = 8.dp)) {
        Text(
            "البيانات حتى: ${Dates.pretty(s.dataThrough)}" + (s.exportedAt?.let { " · التصدير: ${Dates.pretty(it)}" } ?: ""),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            "آخر استيراد: " + (s.lastImportAt?.let { Dates.stamp(it) } ?: "لم يتم بعد") + (s.lastImportFile?.let { " · $it" } ?: ""),
            style = MaterialTheme.typography.bodySmall, color = p.muted, maxLines = 1,
        )
    }
}

@Composable
fun DashboardScreen(nav: NavController) {
    val s = Store.snapshot.collectAsState().value ?: return
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().background(p.header).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.app_logo), null, Modifier.size(54.dp).clip(RoundedCornerShape(50)))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Alhuda Smart Clinic", style = MaterialTheme.typography.titleLarge, color = p.gold)
                Text("الهدى سمارت · متابعة الحالات أوفلاين", style = MaterialTheme.typography.bodySmall, color = p.muted)
            }
            IconButton(onClick = { if (Lock.unlocked) Lock.lock() else AppState.pinRequest = true }) {
                Icon(if (Lock.unlocked) Icons.Filled.LockOpen else Icons.Filled.Lock, "القفل", tint = p.gold)
            }
        }
        DataStampBar(s)

        if (s.isEmpty) {
            EmptyState(
                "التطبيق فارغ",
                "لا توجد أي بيانات مرضى على هذا الجهاز. ابدأ باستيراد ملف JSON المُصدَّر من مساحة الهدى سمارت أو ملف Excel بصيغة Super Al Huda.",
            ) { Button(onClick = { nav.navigate("import") }) { Icon(Icons.Filled.UploadFile, null); Spacer(Modifier.width(6.dp)); Text("استيراد ملف") } }
            return@Column
        }

        val a = s.approved
        Column(Modifier.padding(horizontal = 12.dp)) {
            SectionTitle("الحالات والأرصدة")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("إجمالي الحالات", Modifier.weight(1f), sub = if (s.excludedCount > 0) "معتمدة ${Money.int(a.cases)} · ${s.excludedCount} خارج الإجماليات" else null,
                    onClick = { nav.navigate("cases") }) { BigNumber(Money.int(s.cases.size)) }
                StatTile("صافي المتبقي", Modifier.weight(1f), sub = "السابق − المدفوع (معتمد)") { LockedMoney(a.remaining, colored = true) }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("موجب", Modifier.weight(1f), sub = "${Money.int(a.posCount)} حالة") { LockedMoney(a.posSum, colored = true, big = false) }
                StatTile("دائن", Modifier.weight(1f), sub = "${Money.int(a.creditCount)} حالة") { LockedMoney(a.creditSum, colored = true, big = false) }
                StatTile("صفر", Modifier.weight(1f), sub = "حالة") { BigNumber(Money.int(a.zeroCount)) }
            }
            if (!Lock.unlocked) Text("الإجماليات مخفية — اضغط القفل لإظهارها. مبالغ كل حالة ظاهرة داخل صفحتها.",
                style = MaterialTheme.typography.bodySmall, color = p.muted, modifier = Modifier.padding(top = 4.dp))

            // كشوفات الشهر
            val month = s.refMonth
            val news = s.newByMonth[month].orEmpty()
            val conv = news.count { it.convinced }
            SectionTitle("كشوفات ${Dates.monthLabel(month)}") { TextButton(onClick = { nav.navigate("newexams") }) { Text("التفاصيل") } }
            GoldCard(onClick = { nav.navigate("newexams") }) {
                Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Metric("جديد", Money.int(news.size))
                    Metric("اقتنع واشتغل", Money.int(conv), p.credit)
                    Metric("كشف ومشي", Money.int(news.size - conv), p.owed)
                    Metric("التحويل", if (news.isNotEmpty()) "${Math.round(conv * 100.0 / news.size)}%" else "—", p.gold)
                }
                Text("الحكم بإجمالي مدفوعات الحالة: أكثر من 250 ج = اقتنع، 250 أو أقل = مشي", style = MaterialTheme.typography.bodySmall, color = p.muted)
            }

            // آخر حضور بالشهر
            SectionTitle("آخر حضور بالشهر") { TextButton(onClick = { nav.navigate("months") }) { Text("كل الشهور") } }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (i in -5..6) {
                    val ym = Dates.addMonths(month, i)
                    val n = s.lastByMonth[ym]?.size ?: 0
                    val up = s.upcomingByMonth[ym] ?: 0
                    val future = i > 0
                    Column(
                        Modifier.width(96.dp).clip(CardShape).background(if (i == 0) p.goldSoft else MaterialTheme.colorScheme.surface)
                            .border(0.8.dp, p.border, CardShape).clickable { nav.navigate(Routes.month(ym)) }.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(Dates.monthLabel(ym), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        Text(if (future) "—" else Money.int(n), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(if (future || up > 0) "حجوزات $up" else "حالة", style = MaterialTheme.typography.labelSmall, color = p.muted)
                    }
                }
            }

            // تنبيهات المتأخرين
            val ref = s.refDate
            val late = s.cases.count { v -> v.daysAbsent(ref)?.let { it in 31..90 } == true && v.nextBooking == null }
            val gone = s.cases.count { v -> v.daysAbsent(ref)?.let { it in 91..365 } == true && v.nextBooking == null }
            val ortho = s.cases.count { v -> v.hasOrtho() && (v.daysAbsent(ref) ?: 0) in 46..365 && v.nextBooking == null && v.lastDate != null }
            SectionTitle("تنبيهات المتابعة")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("متأخرين 31–90 يوم", Modifier.weight(1f), sub = "بدون حجز قادم", onClick = { nav.navigate(Routes.followup("late")) }) { BigNumber(Money.int(late), p.owed) }
                StatTile("منقطعين 3–12 شهر", Modifier.weight(1f), sub = "بدون حجز قادم", onClick = { nav.navigate(Routes.followup("gone")) }) { BigNumber(Money.int(gone), p.owed) }
                StatTile("منقطعين تقويم", Modifier.weight(1f), sub = "+45 يوم", onClick = { nav.navigate(Routes.followup("ortho")) }) { BigNumber(Money.int(ortho), p.owed) }
            }

            SectionTitle("أقسام")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickLink("الكشوفات الجديدة", Icons.Filled.NewReleases) { nav.navigate("newexams") }
                QuickLink("آخر حضور بالشهر", Icons.Filled.CalendarMonth) { nav.navigate("months") }
                QuickLink("الدكاترة والخدمات", Icons.Filled.MedicalServices) { nav.navigate("doctors") }
                QuickLink("المالية", Icons.Filled.AccountBalanceWallet) { nav.navigate("finance") }
                QuickLink("استيراد تحديث", Icons.Filled.UploadFile) { nav.navigate("import") }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun Metric(label: String, value: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = LocalPalette.current.muted)
    }
}

@Composable
fun QuickLink(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(
        Modifier.clip(CardShape).background(MaterialTheme.colorScheme.surface).border(0.8.dp, p.border, CardShape)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = p.gold, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}
