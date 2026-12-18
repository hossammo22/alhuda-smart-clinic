package com.alhuda.smartclinic.logic

import com.alhuda.smartclinic.data.CaseEntity
import com.alhuda.smartclinic.data.DoctorEntity
import com.alhuda.smartclinic.data.ImportLogEntity
import com.alhuda.smartclinic.data.NoteEntity
import com.alhuda.smartclinic.data.PaymentEntity
import com.alhuda.smartclinic.data.ServiceEntity
import com.alhuda.smartclinic.data.VisitEntity
import java.time.LocalDate

enum class Rel(val label: String) {
    TREATING("معالج"), FIRST("أول دكتور"), ORTHO_START("بداية تقويم"), LAST("آخر دكتور"), RESPONSIBLE("المسؤول")
}

object Rules {
    const val CONVERT_THRESHOLD = 250.0
    private val ACTUAL = setOf(Ar.norm("حضور"), Ar.norm("انهى"), Ar.norm("انتهى"))
    private val UPCOMING = setOf(Ar.norm("حجز"), Ar.norm("تأكيد"), Ar.norm("تاكيد الحجز"), Ar.norm("تأكيد الحجز"))
    fun isActual(status: String?): Boolean = Ar.norm(status) in ACTUAL
    fun isUpcomingStatus(status: String?): Boolean = Ar.norm(status) in UPCOMING
    fun isOffer(c: CaseEntity): Boolean = Ar.norm(c.classification).contains(Ar.norm("عروض")) || Ar.norm(c.classification) == Ar.norm("عرض")
    fun isOrtho(service: String?): Boolean = Ar.norm(service).contains("تقويم")
}

class CaseView(
    val c: CaseEntity,
    val visits: List<VisitEntity>,        // الأحدث أولًا
    val payments: List<PaymentEntity>,    // الأحدث أولًا
    val actualCount: Int,
    val lastDate: String?,
    val lastDoctor: String?,
    val firstDoctor: String?,
    val firstActivity: String?,
    val paySum: Double,
    val isOffer: Boolean,
    val doctorRel: Map<String, Set<Rel>>,
    val services: List<String>,
    val nextBooking: VisitEntity?,
    val nName: String,
    val nPhone: String,
    var note: NoteEntity?,
) {
    val fileNo get() = c.fileNo
    val remaining get() = c.remaining
    val responsible get() = c.responsibleDoctor ?: lastDoctor
    /** حكم الكشف الجديد بإجمالي مدفوعات الحالة */
    val convinced get() = paySum > Rules.CONVERT_THRESHOLD
    fun daysAbsent(ref: String): Long? = lastDate?.let { Dates.daysBetween(it, ref) }
    fun hasOrtho(): Boolean = services.any { Rules.isOrtho(it) }
}

class Totals(
    val cases: Int, val previous: Double, val paid: Double, val remaining: Double,
    val posCount: Int, val posSum: Double, val creditCount: Int, val creditSum: Double, val zeroCount: Int,
    val offers: Int, val offersNet: Double,
) {
    companion object {
        fun of(list: Collection<CaseView>): Totals {
            var prev = 0.0; var paid = 0.0; var rem = 0.0
            var pc = 0; var ps = 0.0; var cc = 0; var cs = 0.0; var zc = 0; var oc = 0; var on = 0.0
            for (v in list) {
                prev += v.c.previous; paid += v.c.paid; rem += v.c.remaining
                when {
                    v.c.remaining > 0.005 -> { pc++; ps += v.c.remaining }
                    v.c.remaining < -0.005 -> { cc++; cs += v.c.remaining }
                    else -> zc++
                }
                if (v.isOffer) { oc++; on += v.c.remaining }
            }
            return Totals(list.size, prev, paid, rem, pc, ps, cc, cs, zc, oc, on)
        }
    }
}

class DoctorStat(val name: String, val category: String?, val bookings: Int, val actual: Int, val cases: Int, val paidSum: Double, val payCount: Int)
class ServiceStat(val s: ServiceEntity, val visits: Int, val payments: Int)

class Snapshot(
    val cases: List<CaseView>,
    val byFile: Map<String, CaseView>,
    val visitsCount: Int,
    val paymentsCount: Int,
    val doctors: List<DoctorStat>,
    val services: List<ServiceStat>,
    val rawDoctors: List<DoctorEntity>,
    val rawServices: List<ServiceEntity>,
    val allVisits: List<VisitEntity>,
    val allPayments: List<PaymentEntity>,
    val meta: Map<String, String?>,
    val logs: List<ImportLogEntity>,
) {
    val isEmpty get() = cases.isEmpty() && visitsCount == 0
    val approved: Totals = Totals.of(cases.filter { !it.c.excludedFromTotals })
    val all: Totals = Totals.of(cases)
    val excludedCount = cases.count { it.c.excludedFromTotals }
    val dataThrough: String? get() = meta[Meta.DATA_THROUGH]
    val exportedAt: String? get() = meta[Meta.EXPORTED_AT]
    val lastImportAt: Long? get() = meta[Meta.LAST_IMPORT_AT]?.toLongOrNull()
    val lastImportFile: String? get() = meta[Meta.LAST_IMPORT_FILE]

    /** تاريخ المرجع لحساب الغياب: «البيانات حتى» إن وُجد وإلا اليوم */
    val refDate: String get() = dataThrough ?: LocalDate.now().toString()
    val refMonth: String get() = refDate.substring(0, 7)

    val lastByMonth: Map<String, List<CaseView>> by lazy {
        cases.filter { it.lastDate != null }.groupBy { it.lastDate!!.substring(0, 7) }
    }
    val upcomingByMonth: Map<String, Int> by lazy {
        allVisits.filter { Rules.isUpcomingStatus(it.status) && it.date != null && it.date >= refDate }
            .groupingBy { it.date!!.substring(0, 7) }.eachCount()
    }
    val newByMonth: Map<String, List<CaseView>> by lazy {
        cases.filter { it.firstActivity != null }.groupBy { it.firstActivity!!.substring(0, 7) }
    }
    val doctorNames: List<String> by lazy { doctors.map { it.name } }

    companion object {
        fun build(
            cases: List<CaseEntity>, visits: List<VisitEntity>, payments: List<PaymentEntity>,
            doctors: List<DoctorEntity>, services: List<ServiceEntity>, notes: List<NoteEntity>,
            meta: Map<String, String?>, logs: List<ImportLogEntity>,
        ): Snapshot {
            val today = meta[Meta.DATA_THROUGH] ?: LocalDate.now().toString()
            val vBy = visits.groupBy { it.fileNo }
            val pBy = payments.groupBy { it.fileNo }
            val nBy = notes.associateBy { it.fileNo }
            val views = ArrayList<CaseView>(cases.size)
            val known = HashSet<String>()
            for (c in cases) {
                known.add(c.fileNo)
                views.add(view(c, vBy[c.fileNo].orEmpty(), pBy[c.fileNo].orEmpty(), nBy[c.fileNo], today))
            }
            // زيارات/مدفوعات لملفات غير موجودة في جدول الحالات → حالة مستنتجة (لا تضيع بيانات)
            val orphanFiles = (vBy.keys + pBy.keys).filter { it !in known }
            for (f in orphanFiles) {
                val vs = vBy[f].orEmpty(); val ps = pBy[f].orEmpty()
                val paid = ps.sumOf { it.amount }
                val c = CaseEntity(f, f.filter { it.isDigit() }.take(15).toLongOrNull() ?: Long.MAX_VALUE,
                    vs.firstNotNullOfOrNull { it.caseName } ?: ps.firstNotNullOfOrNull { it.caseName } ?: "—",
                    null, "(بدون سطر في جدول الحالات)", null, null, null, null, 0.0, paid, -paid, true, null, null, null, null)
                views.add(view(c, vs, ps, nBy[f], today))
            }
            views.sortWith(compareBy<CaseView> { it.c.fileNum }.thenBy { it.fileNo })

            val docStats = HashMap<String, IntArray>()
            val docCases = HashMap<String, HashSet<String>>()
            for (v in visits) {
                val d = v.doctor ?: continue
                val a = docStats.getOrPut(d) { IntArray(2) }
                a[0]++
                if (Rules.isActual(v.status)) { a[1]++; docCases.getOrPut(d) { HashSet() }.add(v.fileNo) }
            }
            val docPaid = HashMap<String, Double>(); val docPayN = HashMap<String, Int>()
            for (p in payments) { val d = p.doctor ?: continue; docPaid[d] = (docPaid[d] ?: 0.0) + p.amount; docPayN[d] = (docPayN[d] ?: 0) + 1 }
            val names = LinkedHashSet<String>().apply { doctors.forEach { add(it.name) }; addAll(docStats.keys) }
            val cat = doctors.associate { it.name to it.category }
            val dStats = names.map { n ->
                val a = docStats[n] ?: IntArray(2)
                DoctorStat(n, cat[n], a[0], a[1], docCases[n]?.size ?: 0, docPaid[n] ?: 0.0, docPayN[n] ?: 0)
            }.sortedByDescending { it.bookings }

            val vServ = visits.groupingBy { Ar.norm(it.service) }.eachCount()
            val pServ = payments.groupingBy { Ar.norm(it.service) }.eachCount()
            val sStats = services.map { s -> ServiceStat(s, vServ[Ar.norm(s.name)] ?: 0, pServ[Ar.norm(s.name)] ?: 0) }
                .sortedByDescending { it.visits + it.payments }

            return Snapshot(views, views.associateBy { it.fileNo }, visits.size, payments.size, dStats, sStats,
                doctors, services, visits, payments, meta, logs)
        }

        private fun view(c: CaseEntity, vs0: List<VisitEntity>, ps0: List<PaymentEntity>, note: NoteEntity?, today: String): CaseView {
            val vs = vs0.sortedWith(compareByDescending<VisitEntity> { it.date ?: "" }.thenByDescending { it.bookingNo?.toLongOrNull() ?: 0L })
            val ps = ps0.sortedByDescending { it.date ?: "" }
            val actual = vs.filter { Rules.isActual(it.status) }
            val lastV = actual.firstOrNull()
            val firstActual = actual.lastOrNull()
            val lastDate = lastV?.date ?: c.lastAttendanceFile
            val lastDoctor = if (lastV != null) lastV.doctor else c.lastDoctorFile
            val firstDoctor = c.firstDoctor ?: firstActual?.doctor ?: vs.lastOrNull()?.doctor
            val orthoStart = actual.lastOrNull { Rules.isOrtho(it.service) }?.doctor
            val firstAct = c.openDate ?: (actual.mapNotNull { it.date } + ps.mapNotNull { it.date }).minOrNull()
                ?: vs.mapNotNull { it.date }.minOrNull()
            val paySum = if (ps.isNotEmpty()) ps.sumOf { it.amount } else c.paid
            val rel = HashMap<String, MutableSet<Rel>>()
            for (v in actual) v.doctor?.let { rel.getOrPut(it) { LinkedHashSet() }.add(Rel.TREATING) }
            firstDoctor?.let { rel.getOrPut(it) { LinkedHashSet() }.add(Rel.FIRST) }
            orthoStart?.let { rel.getOrPut(it) { LinkedHashSet() }.add(Rel.ORTHO_START) }
            lastDoctor?.let { rel.getOrPut(it) { LinkedHashSet() }.add(Rel.LAST) }
            c.responsibleDoctor?.let { rel.getOrPut(it) { LinkedHashSet() }.add(Rel.RESPONSIBLE) }
            val services = LinkedHashSet<String>()
            vs.forEach { it.service?.let { s -> services.add(s) } }
            ps.forEach { it.service?.let { s -> s.split(',').forEach { x -> if (x.isNotBlank()) services.add(x.trim()) } } }
            val next = vs.lastOrNull { Rules.isUpcomingStatus(it.status) && it.date != null && it.date >= today }
                ?: vs.filter { Rules.isUpcomingStatus(it.status) && it.date != null && it.date >= today }.minByOrNull { it.date!! }
            return CaseView(c, vs, ps, actual.size, lastDate, lastDoctor, firstDoctor, firstAct, paySum, Rules.isOffer(c),
                rel, services.toList(), next, Ar.norm(c.name), Ar.phone(c.phone), note)
        }
    }

    // ---------- البحث ----------
    class SearchResult(val cases: List<CaseView>, val doctorHits: List<String>, val didYouMean: List<String>)

    fun search(q0: String, limit: Int = 80): SearchResult {
        val q = Ar.norm(q0)
        if (q.isEmpty()) return SearchResult(emptyList(), emptyList(), emptyList())
        val qd = Ar.digits(q)
        val isNumeric = qd.isNotEmpty() && q.replace(" ", "").all { it.isDigit() || it == '+' }
        val scored = ArrayList<Pair<Int, CaseView>>()
        if (isNumeric) {
            val qp = Ar.phone(qd)
            for (v in cases) {
                val s = when {
                    v.fileNo == qd -> 0
                    v.fileNo.startsWith(qd) -> 1
                    v.nPhone.isNotEmpty() && (v.nPhone == qp) -> 2
                    qd.length >= 3 && v.nPhone.contains(qd) -> 3
                    qp.length >= 3 && v.nPhone.contains(qp) -> 3
                    else -> -1
                }
                if (s >= 0) scored.add(s to v)
            }
        } else {
            val toks = q.split(' ').filter { it.isNotEmpty() }
            for (v in cases) {
                val n = v.nName
                if (toks.all { n.contains(it) }) {
                    val s = when {
                        n == q -> 0
                        n.startsWith(q) -> 1
                        n.split(' ').let { w -> toks.all { t -> w.any { it.startsWith(t) } } } -> 2
                        else -> 3
                    }
                    scored.add(s to v)
                }
            }
        }
        scored.sortWith(compareBy<Pair<Int, CaseView>> { it.first }.thenBy { it.second.c.fileNum })
        val docHits = if (!isNumeric && q.length >= 2) {
            val dq = Ar.doctorKey(q)
            doctorNames.filter { Ar.doctorKey(it).contains(dq) || Ar.norm(it).contains(q) }
        } else emptyList()
        val dym = if (scored.isEmpty() && docHits.isEmpty() && !isNumeric && q.length >= 3) didYouMean(q) else emptyList()
        return SearchResult(scored.take(limit).map { it.second }, docHits, dym)
    }

    private fun didYouMean(q: String): List<String> {
        val toks = q.split(' ').filter { it.length >= 2 }
        if (toks.isEmpty()) return emptyList()
        val best = ArrayList<Pair<Int, String>>()
        val seen = HashSet<String>()
        for (v in cases) {
            val words = v.nName.split(' ')
            var total = 0
            var ok = true
            for (t in toks) {
                val max = if (t.length <= 4) 1 else 2
                val d = words.minOfOrNull { w -> Ar.levenshtein(t, if (w.length > t.length + 2) w.substring(0, t.length) else w, max) } ?: (max + 1)
                if (d > max) { ok = false; break }
                total += d
            }
            if (ok && seen.add(v.c.name)) best.add(total to v.c.name)
        }
        for (d in doctorNames) {
            val dist = Ar.levenshtein(Ar.doctorKey(q), Ar.doctorKey(d), 2)
            if (dist <= 2 && seen.add(d)) best.add(dist to d)
        }
        return best.sortedBy { it.first }.take(5).map { it.second }
    }

    fun casesOfDoctor(doctor: String): List<Pair<CaseView, Set<Rel>>> =
        cases.mapNotNull { v -> v.doctorRel[doctor]?.let { v to it } }
            .sortedByDescending { it.first.lastDate ?: "" }
}

object Meta {
    const val DATA_THROUGH = "data_through"
    const val EXPORTED_AT = "exported_at"
    const val TITLE = "title"
    const val NOTE = "note"
    const val LAST_IMPORT_AT = "last_import_at"
    const val LAST_IMPORT_FILE = "last_import_file"
    const val METADATA_JSON = "metadata_json"
    const val SUMMARY_JSON = "summary_json"
    const val SETTINGS_JSON = "settings_json"
    const val RESTORE_JSON = "restore_json"
    const val DERIVED_JSON = "derived_json"
}
