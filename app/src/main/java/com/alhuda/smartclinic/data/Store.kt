package com.alhuda.smartclinic.data

import android.content.Context
import androidx.room.withTransaction
import com.alhuda.smartclinic.io.Exporter
import com.alhuda.smartclinic.io.Importer
import com.alhuda.smartclinic.io.ParsedData
import com.alhuda.smartclinic.logic.Dates
import com.alhuda.smartclinic.logic.Meta
import com.alhuda.smartclinic.logic.Money
import com.alhuda.smartclinic.logic.Snapshot
import com.alhuda.smartclinic.security.Crypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.abs

enum class ImportMode(val label: String) { REPLACE("استبدال كامل"), MERGE("دمج وتحديث بدون تكرار") }

class Counts3(val added: Int, val updated: Int, val same: Int)
class Compare(val cases: Counts3, val visits: Counts3, val payments: Counts3, val olderThanCurrent: Boolean)
class Check(val label: String, val expected: String, val actual: String, val ok: Boolean)

object Store {
    lateinit var app: Context
        private set
    private var dbRef: ClinicDatabase? = null
    val db: ClinicDatabase
        get() = dbRef ?: synchronized(this) { dbRef ?: ClinicDatabase.open(app).also { dbRef = it } }

    val snapshot = MutableStateFlow<Snapshot?>(null)
    val notes = MutableStateFlow<Map<String, NoteEntity>>(emptyMap())
    val loadError = MutableStateFlow<String?>(null)
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun init(ctx: Context) {
        app = ctx.applicationContext
        scope.launch { reload() }
    }

    suspend fun reload() = withContext(Dispatchers.IO) {
        try {
            val d = db.dao()
            val cases = d.cases(); val visits = d.visits(); val payments = d.payments()
            val doctors = d.doctors(); val services = d.services(); val n = d.notes()
            val meta = d.meta().associate { it.k to it.v }
            val logs = d.logs()
            val snap = withContext(Dispatchers.Default) { Snapshot.build(cases, visits, payments, doctors, services, emptyList(), meta, logs) }
            notes.value = n.associateBy { it.fileNo }
            snapshot.value = snap
            loadError.value = null
        } catch (e: Throwable) {
            loadError.value = e.message ?: e.toString()
            if (snapshot.value == null) snapshot.value = Snapshot.build(emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyMap(), emptyList())
        }
    }

    // ---------------- مقارنة وتحقق قبل الاستيراد ----------------
    fun compare(p: ParsedData): Compare {
        val s = snapshot.value
        val cur = s?.byFile ?: emptyMap()
        var ca = 0; var cu = 0; var cs = 0
        for (c in p.cases) {
            val old = cur[c.fileNo]?.c
            when {
                old == null -> ca++
                old.copy(fileNum = c.fileNum) == c -> cs++
                else -> cu++
            }
        }
        val vMap = s?.allVisits?.associateBy { it.key } ?: emptyMap()
        var va = 0; var vu = 0; var vs = 0
        for (v in p.visits) { val o = vMap[v.key]; if (o == null) va++ else if (o == v) vs++ else vu++ }
        val pMap = s?.allPayments?.associateBy { it.key } ?: emptyMap()
        var pa = 0; var pu = 0; var ps = 0
        for (x in p.payments) { val o = pMap[x.key]; if (o == null) pa++ else if (o == x) ps++ else pu++ }
        val curT = s?.dataThrough
        val newT = p.meta.dataThrough
        val older = curT != null && newT != null && newT < curT
        return Compare(Counts3(ca, cu, cs), Counts3(va, vu, vs), Counts3(pa, pu, ps), older)
    }

    fun validate(p: ParsedData): List<Check> {
        val e = p.meta.expected
        val appr = p.cases.filter { !it.excludedFromTotals }
        val prev = appr.sumOf { it.previous }; val paid = appr.sumOf { it.paid }; val rem = appr.sumOf { it.remaining }
        val out = ArrayList<Check>()
        fun n(label: String, exp: Int?, act: Int) { if (exp != null) out.add(Check(label, Money.int(exp), Money.int(act), exp == act)) }
        fun m(label: String, exp: Double?, act: Double) { if (exp != null) out.add(Check(label, Money.fmt(exp), Money.fmt(act), abs(exp - act) < 1.0)) }
        n("عدد الحالات", e.cases, p.cases.size)
        n("عدد الزيارات", e.visits, p.visits.size)
        n("عدد المدفوعات", e.payments, p.payments.size)
        m("السابق (معتمد)", e.previous, prev)
        m("المدفوع (معتمد)", e.paid, paid)
        m("المتبقي (معتمد)", e.remaining, rem)
        return out
    }

    // ---------------- تنفيذ الاستيراد ----------------
    suspend fun apply(p: ParsedData, mode: ImportMode, checksOk: Boolean, onStage: (String) -> Unit): String = withContext(Dispatchers.IO) {
        val s = snapshot.value
        if (s != null && !s.isEmpty) { onStage("نسخة احتياطية قبل الاستيراد…"); createBackup("قبل-استيراد") }
        val d = db.dao()
        val cmp = compare(p)
        onStage("كتابة البيانات…")
        db.withTransaction {
            if (mode == ImportMode.REPLACE) {
                d.clearCases(); d.clearVisits(); d.clearPayments(); d.clearDoctors(); d.clearServices()
                d.upsertCases(p.cases)
                p.visits.chunked(2000).forEach { d.upsertVisits(it) }
                p.payments.chunked(2000).forEach { d.upsertPayments(it) }
            } else {
                d.upsertCases(p.cases)
                val vMap = s?.allVisits?.associateBy { it.key } ?: emptyMap()
                p.visits.filter { vMap[it.key] != it }.chunked(2000).forEach { d.upsertVisits(it) }
                val pMap = s?.allPayments?.associateBy { it.key } ?: emptyMap()
                p.payments.filter { pMap[it.key] != it }.chunked(2000).forEach { d.upsertPayments(it) }
            }
            d.upsertDoctors(p.doctors)
            d.upsertServices(p.services)
            // ملاحظات المتابعة المحلية لا تُمسح ولا تُستبدل
            val existing = d.notes().map { it.fileNo }.toSet()
            d.upsertNotes(p.notes.filter { it.fileNo !in existing })

            val curThrough = s?.dataThrough
            val takeMeta = mode == ImportMode.REPLACE || curThrough == null || (p.meta.dataThrough != null && p.meta.dataThrough >= curThrough)
            val metas = ArrayList<MetaEntity>()
            if (takeMeta) {
                metas += MetaEntity(Meta.DATA_THROUGH, p.meta.dataThrough)
                metas += MetaEntity(Meta.EXPORTED_AT, p.meta.exportedAt)
                metas += MetaEntity(Meta.TITLE, p.meta.title)
                metas += MetaEntity(Meta.NOTE, p.meta.note)
                p.meta.metadataJson?.let { metas += MetaEntity(Meta.METADATA_JSON, it) }
                p.meta.summaryJson?.let { metas += MetaEntity(Meta.SUMMARY_JSON, it) }
                p.meta.settingsJson?.let { metas += MetaEntity(Meta.SETTINGS_JSON, it) }
                p.meta.restoreJson?.let { metas += MetaEntity(Meta.RESTORE_JSON, it) }
                p.meta.derivedJson?.let { metas += MetaEntity(Meta.DERIVED_JSON, it) }
            }
            metas += MetaEntity(Meta.LAST_IMPORT_AT, System.currentTimeMillis().toString())
            metas += MetaEntity(Meta.LAST_IMPORT_FILE, p.sourceName)
            d.upsertMeta(metas)
        }
        val summary = if (mode == ImportMode.REPLACE)
            "استبدال: ${Money.int(p.cases.size)} حالة، ${Money.int(p.visits.size)} زيارة، ${Money.int(p.payments.size)} مدفوعة" + if (checksOk) " — مطابق لأرقام التحقق" else " — بتحذيرات"
        else
            "دمج: حالات +${cmp.cases.added} / محدّث ${cmp.cases.updated} · زيارات +${cmp.visits.added} / محدّث ${cmp.visits.updated} · مدفوعات +${cmp.payments.added} / محدّث ${cmp.payments.updated}"
        d.insertLog(ImportLogEntity(at = System.currentTimeMillis(), fileName = p.sourceName, mode = mode.label, ok = checksOk, summary = summary))
        onStage("تحديث الشاشات…")
        reload()
        summary
    }

    suspend fun log(fileName: String, mode: String, ok: Boolean, summary: String) = withContext(Dispatchers.IO) {
        db.dao().insertLog(ImportLogEntity(at = System.currentTimeMillis(), fileName = fileName, mode = mode, ok = ok, summary = summary))
    }

    // ---------------- الملاحظات المحلية ----------------
    suspend fun saveNote(fileNo: String, text: String, status: String?) = withContext(Dispatchers.IO) {
        if (text.isBlank() && status.isNullOrBlank()) {
            db.dao().deleteNote(fileNo)
            notes.value = notes.value - fileNo
        } else {
            val n = NoteEntity(fileNo, text.trim(), status, System.currentTimeMillis())
            db.dao().upsertNotes(listOf(n))
            notes.value = notes.value + (fileNo to n)
        }
    }

    // ---------------- النسخ الاحتياطي ----------------
    fun backupDir(): File = File(app.filesDir, "backups").apply { mkdirs() }

    fun backups(): List<File> = backupDir().listFiles { f -> f.name.endsWith(".bin") }?.sortedByDescending { it.lastModified() } ?: emptyList()

    suspend fun createBackup(reason: String): File? = withContext(Dispatchers.IO) {
        val s = snapshot.value ?: return@withContext null
        if (s.isEmpty) return@withContext null
        val bos = ByteArrayOutputStream()
        Exporter.fullJson(bos, s, notes.value.values)
        val f = File(backupDir(), "backup-${Dates.fileStamp()}-$reason.bin")
        f.writeBytes(Crypto.encryptBackup(app, bos.toByteArray()))
        backups().drop(5).forEach { it.delete() }
        f
    }

    suspend fun restore(f: File, onStage: (String) -> Unit): String = withContext(Dispatchers.IO) {
        onStage("فك تشفير النسخة…")
        val text = String(Crypto.decryptBackup(app, f.readBytes()), Charsets.UTF_8)
        onStage("قراءة النسخة…")
        val p = Importer.parseJson(text, "نسخة احتياطية: " + f.name)
        val ok = validate(p).all { it.ok }
        val r = apply(p, ImportMode.REPLACE, ok, onStage)
        db.dao().upsertNotes(p.notes)
        reload()
        r
    }

    suspend fun clearAll(alsoBackups: Boolean) = withContext(Dispatchers.IO) {
        if (!alsoBackups) createBackup("قبل-المسح")
        val d = db.dao()
        db.withTransaction {
            d.clearCases(); d.clearVisits(); d.clearPayments(); d.clearDoctors(); d.clearServices(); d.clearNotes(); d.clearMeta(); d.clearLogs()
        }
        if (alsoBackups) backupDir().listFiles()?.forEach { it.delete() }
        File(app.cacheDir, "exports").listFiles()?.forEach { it.delete() }
        reload()
    }
}
