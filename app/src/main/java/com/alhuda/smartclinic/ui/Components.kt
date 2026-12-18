@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.alhuda.smartclinic.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.alhuda.smartclinic.logic.CaseView
import com.alhuda.smartclinic.logic.Dates
import com.alhuda.smartclinic.logic.Money
import com.alhuda.smartclinic.security.Lock

val CardShape = RoundedCornerShape(14.dp)

@Composable
fun GoldCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, pad: Int = 14, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    var m = modifier.fillMaxWidth().clip(CardShape).background(p.card).border(0.8.dp, p.border, CardShape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(pad.dp), content = content)
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).height(18.dp).background(LocalPalette.current.gold, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun Tag(text: String, color: Color = LocalPalette.current.gold, filled: Boolean = false) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape).background(if (filled) color.copy(alpha = 0.14f) else Color.Transparent)
            .border(0.7.dp, color.copy(alpha = 0.7f), shape).padding(horizontal = 8.dp, vertical = 1.dp)
    ) { Text(text, fontSize = 11.sp, color = color, maxLines = 1) }
}

@Composable
fun remainingColor(v: Double): Color {
    val p = LocalPalette.current
    return when { v > 0.005 -> p.owed; v < -0.005 -> p.credit; else -> p.muted }
}

@Composable
fun MoneyText(v: Double?, modifier: Modifier = Modifier, colored: Boolean = false, big: Boolean = false) {
    Text(
        Money.egp(v), modifier = modifier,
        color = if (colored && v != null) remainingColor(v) else MaterialTheme.colorScheme.onSurface,
        style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold, maxLines = 1,
    )
}

/** مبلغ إجمالي مخفي خلف القفل */
@Composable
fun LockedMoney(v: Double?, colored: Boolean = false, big: Boolean = true) {
    if (Lock.unlocked) MoneyText(v, colored = colored, big = big)
    else Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable { AppState.pinRequest = true }.padding(2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("• • • • •", style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium, color = LocalPalette.current.muted)
        Spacer(Modifier.width(6.dp))
        Icon(Icons.Filled.Lock, null, Modifier.size(16.dp), tint = LocalPalette.current.gold)
    }
}

@Composable
fun StatTile(label: String, modifier: Modifier = Modifier, sub: String? = null, onClick: (() -> Unit)? = null, value: @Composable () -> Unit) {
    GoldCard(modifier, onClick = onClick, pad = 12) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        value()
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = LocalPalette.current.muted, maxLines = 2)
    }
}

@Composable
fun BigNumber(text: String, color: Color = MaterialTheme.colorScheme.onSurface) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = color, maxLines = 1)
}

@Composable
fun ScreenScaffold(title: String, onBack: (() -> Unit)? = null, actions: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "رجوع") } },
                actions = { actions() },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad -> Column(Modifier.fillMaxSize().padding(pad), content = content) }
}

@Composable
fun SearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value, onValueChange = onChange, modifier = modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, maxLines = 1) }, singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, null) },
        trailingIcon = { if (value.isNotEmpty()) IconButton(onClick = { onChange("") }) { Icon(Icons.Filled.Close, "مسح") } },
        shape = RoundedCornerShape(14.dp),
    )
}

@Composable
fun <T> Picker(label: String, options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { open = true }, shape = RoundedCornerShape(12.dp)) {
            val cur = options.firstOrNull { it.first == selected }?.second ?: "—"
            Text("$label: $cur", maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Filled.ArrowDropDown, null)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (k, l) -> DropdownMenuItem(text = { Text(l) }, onClick = { onSelect(k); open = false }) }
        }
    }
}

@Composable
fun CaseRow(v: CaseView, onClick: () -> Unit, showRemaining: Boolean = true, extra: @Composable (() -> Unit)? = null) {
    val p = LocalPalette.current
    GoldCard(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), onClick = onClick, pad = 11) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(v.c.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("ملف ${v.fileNo}" + (v.c.phone?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall, color = p.muted)
            }
            if (showRemaining) MoneyText(v.remaining, colored = true)
            else MoneyText(v.paySum)
        }
        Text(
            "آخر حضور: ${Dates.pretty(v.lastDate)}" + (v.lastDoctor?.let { " · $it" } ?: ""),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1,
        )
        if (extra != null) { Spacer(Modifier.height(4.dp)); extra() }
    }
}

@Composable
fun Tags(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
}

@Composable
fun EmptyState(title: String, body: String, action: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = LocalPalette.current.muted)
        if (action != null) { Spacer(Modifier.height(14.dp)); action() }
    }
}

@Composable
fun ConfirmDialog(title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(body) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}

/** حوار القفل: إنشاء كود أول مرة أو فتحه */
@Composable
fun PinDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val creating = !Lock.hasPin(ctx)
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.Lock, null, tint = LocalPalette.current.gold) },
        title = { Text(if (creating) "إنشاء كود سري للإجماليات" else "إظهار الإجماليات") },
        text = {
            Column {
                if (creating) Text("الكود يُخفي الإجماليات العامة فقط، ومبالغ الحالات الفردية تبقى ظاهرة. القفل إخفاء عرض؛ الحماية الحقيقية هي قفل الهاتف وعدم مشاركة الملفات.",
                    style = MaterialTheme.typography.bodySmall, color = LocalPalette.current.muted)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(pin, { pin = it.filter { c -> c.isDigit() }.take(12); err = null }, label = { Text("الكود (4 أرقام أو أكثر)") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                if (creating) OutlinedTextField(pin2, { pin2 = it.filter { c -> c.isDigit() }.take(12); err = null }, label = { Text("تأكيد الكود") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (creating) {
                    when {
                        pin.length < 4 -> err = "الكود لازم يكون 4 أرقام على الأقل"
                        pin != pin2 -> err = "الكودان غير متطابقين"
                        else -> { Lock.setPin(ctx, pin); onDismiss() }
                    }
                } else when (val r = Lock.verify(ctx, pin)) {
                    is Lock.Result.Ok -> onDismiss()
                    is Lock.Result.Wrong -> { err = "كود غير صحيح — متبقي ${r.left} محاولات"; pin = "" }
                    is Lock.Result.Blocked -> { err = "محاولات كثيرة. حاول بعد ${r.seconds} ثانية"; pin = "" }
                }
            }) { Text(if (creating) "حفظ وفتح" else "فتح") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } },
    )
}

fun shareFile(ctx: Context, file: java.io.File, mime: String) {
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
    val i = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    ctx.startActivity(Intent.createChooser(i, "مشاركة الملف").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun mimeOf(name: String) = if (name.endsWith(".json")) "application/json" else "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
