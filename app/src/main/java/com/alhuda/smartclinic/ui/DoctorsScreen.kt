@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.alhuda.smartclinic.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.alhuda.smartclinic.data.Store
import com.alhuda.smartclinic.logic.Ar
import com.alhuda.smartclinic.logic.Money

@Composable
fun DoctorsServicesScreen(nav: NavController, onBack: () -> Unit) {
    val s = Store.snapshot.collectAsState().value ?: return
    val p = LocalPalette.current
    var tab by remember { mutableIntStateOf(0) }
    var q by remember { mutableStateOf("") }
    val n = Ar.norm(q)
    ScreenScaffold("الدكاترة والخدمات", onBack) {
        TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
            Tab(tab == 0, { tab = 0 }, text = { Text("الدكاترة (${s.doctors.size})") })
            Tab(tab == 1, { tab = 1 }, text = { Text("الخدمات (${s.services.size})") })
        }
        SearchField(q, { q = it }, "بحث…", Modifier.padding(12.dp))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (tab == 0) {
                items(s.doctors.filter { n.isEmpty() || Ar.norm(it.name).contains(n) }, key = { it.name }) { d ->
                    GoldCard(onClick = { nav.navigate(Routes.doctor(d.name)) }, pad = 11) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(d.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            d.category?.let { Tag(it, p.muted) }
                        }
                        Text("حجوزات ${Money.int(d.bookings)} · حضور فعلي ${Money.int(d.actual)} · حالات ${Money.int(d.cases)}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("مدفوعات منسوبة: ${Money.int(d.payCount)} إيصال", style = MaterialTheme.typography.bodySmall, color = p.muted)
                    }
                }
            } else {
                items(s.services.filter { n.isEmpty() || Ar.norm(it.s.name).contains(n) || Ar.norm(it.s.department).contains(n) }, key = { it.s.key }) { x ->
                    GoldCard(pad = 10) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(x.s.name, style = MaterialTheme.typography.titleSmall)
                                Text(listOfNotNull(x.s.department, x.s.specialty, x.s.code?.let { "كود $it" }).joinToString(" · ").ifEmpty { "—" },
                                    style = MaterialTheme.typography.bodySmall, color = p.muted)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                x.s.price?.takeIf { it > 0 }?.let { Text(Money.egp(it), style = MaterialTheme.typography.labelLarge) }
                                Text("زيارات ${x.visits} · إيصالات ${x.payments}", style = MaterialTheme.typography.labelSmall, color = p.muted)
                            }
                        }
                    }
                }
            }
        }
    }
}
