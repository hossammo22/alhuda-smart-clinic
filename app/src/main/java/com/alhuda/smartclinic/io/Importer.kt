package com.alhuda.smartclinic.io

import com.alhuda.smartclinic.data.CaseEntity
import com.alhuda.smartclinic.data.DoctorEntity
import com.alhuda.smartclinic.data.NoteEntity
import com.alhuda.smartclinic.data.PaymentEntity
import com.alhuda.smartclinic.data.ServiceEntity
import com.alhuda.smartclinic.data.VisitEntity
import com.alhuda.smartclinic.logic.Ar
import com.alhuda.smartclinic.logic.Dates
import com.alhuda.smartclinic.logic.Money
import org.json.JSONArray
import org.json.JSONObject

typealias Row = Map<String, Any?>   // مفاتيح مطبّعة بـ Ar.key

class Expected(
    val cases: Int? = null, val visits: Int? = null, val payments: Int? = null,
    val previous: Double? = null, val paid: Double? = null, val remaining: Double? = null,
) {
    val isEmpty get() = cases == null && visits == null && payments == null && previous == null && paid == null && remaining == null
}

class ImportMeta(
    val title: String? = null,
    val exportedAt: String? = null,
    val dataThrough: String? = null,
    val note: String? = null,
    val expected: Expected = Expected(),
    val metadataJson: String? = null,
    val summaryJson: String? = null,
    val settingsJson: String? = null,
    val restoreJson: String? = null,
    val derivedJson: String? = null,
)

class ParsedData(
    val sourceName: String,
    val format: String,
    val cases: List<CaseEntity>,
    val visits: List<VisitEntity>,
    val payments: List<PaymentEntity>,
    val doctors: List<DoctorEntity>,
    val services: List<ServiceEntity>,
    val notes: List<NoteEntity>,
    val meta: ImportMeta,
    val warnings: List<String>,
)

object Importer {

    private fun keys(vararg a: String): List<String> = a.map { Ar.key(it) }.distinct()

    // ---- أسماء الحقول المقبولة (JSON المساحة + شيتات Super Al Huda + بدائل شائعة) ----
    val FILE = keys("file_number", "fileNumber", "file_no", "fileNo", "file", "رقم الملف", "رقم_الملف", "الملف", "ملف", "رقم المريض", "كود المريض", "كود")
    val NAME = keys("name", "case_name", "patient_name", "patient", "الاسم", "الإسم", "اسم المريض", "اسم الحالة", "المريض")
    val PHONE = keys("phone", "mobile", "tel", "phone_number", "الهاتف", "رقم الهاتف", "التليفون", "تليفون", "الموبايل", "موبايل", "رقم الموبايل", "المحمول")
    val CLASS = keys("classification", "category", "type", "التصنيف", "تصنيف", "النوع", "الفئة", "القسم")
    val LAST_ATT = keys("last_attendance", "lastAttendance", "last_visit", "آخر حضور", "اخر حضور", "تاريخ آخر حضور", "تاريخ اخر حضور")
    val LAST_DOC = keys("last_doctor", "lastDoctor", "آخر دكتور", "اخر دكتور", "دكتور آخر حضور", "طبيب آخر حضور")
    val VISITS_COUNT = keys("visits_count", "visitsCount", "عدد الزيارات", "الزيارات", "عدد الحجوزات")
    val PAYMENTS_COUNT = keys("payments_count", "paymentsCount", "عدد المدفوعات", "عدد الدفعات", "عدد الإيصالات")
    val PREVIOUS = keys("previous_amount_egp", "previous_amount", "previous", "السابق", "المبلغ السابق", "المبلغ السابق ج", "السابق ج", "اجمالي السابق", "الإجمالي", "المطلوب")
    val PAID = keys("paid_amount_egp", "paid_amount", "paid", "المدفوع", "المدفوع ج", "إجمالي المدفوع", "اجمالي المدفوع")
    val REMAINING = keys("remaining_amount_egp", "remaining_amount", "remaining", "balance", "المتبقي", "المتبقي ج", "الباقي", "الرصيد")
    val EXCLUDED = keys("excluded_from_totals", "خارج الإجماليات", "خارج الاجماليات")
    val FIRST_DOC = keys("first_doctor", "firstDoctor", "أول دكتور", "اول دكتور", "الدكتور الأول")
    val RESP_DOC = keys("responsible_doctor", "responsibleDoctor", "الدكتور المسؤول", "الطبيب المسؤول", "المسؤول")
    val OPEN_DATE = keys("open_date", "openDate", "file_date", "registration_date", "تاريخ فتح الملف", "تاريخ الفتح", "تاريخ التسجيل")
    val FOLLOW = keys("follow_status", "followStatus", "حالة المتابعة", "المتابعة")

    val BOOKING = keys("booking_number", "bookingNumber", "booking_no", "booking", "رقم الحجز", "الحجز")
    val V_DATE = keys("booking_date", "visit_date", "date", "التاريخ", "تاريخ الحجز", "تاريخ الزيارة", "اليوم")
    val V_STATUS = keys("booking_status", "status", "الحالة", "حالة الحجز", "حالة الزيارة")
    val DOCTOR = keys("doctor", "doctor_name", "الدكتور", "الطبيب", "اسم الدكتور", "دكتور")
    val SPECIALTY = keys("specialty", "التخصص", "تخصص")
    val SERVICE = keys("service", "service_name", "الخدمة", "خدمة", "الخدمات")
    val TIME = keys("appointment_time", "time", "الوقت", "الميعاد", "موعد", "وقت الحجز")

    val P_DATE = keys("date", "payment_date", "receipt_date", "التاريخ", "تاريخ الدفع", "تاريخ الإيصال", "تاريخ الايصال")
    val RECEIPT = keys("receipt_number", "receiptNumber", "receipt_no", "receipt", "رقم الإيصال", "رقم الايصال", "الإيصال", "الايصال", "رقم السند")
    val AMOUNT = keys("amount_egp", "amount", "value", "المبلغ", "المبلغ ج", "القيمة", "المدفوع")
    val METHOD = keys("payment_method", "method", "طريقة الدفع", "وسيلة الدفع")
    val NOTES = keys("notes", "note", "ملاحظات", "ملاحظة")

    val CODE = keys("code", "كود", "الكود", "كود الخدمة")
    val DEPT = keys("department", "القسم")
    val PRICE = keys("price_egp", "price", "السعر", "سعر")

    // ---- أدوات ----
    private fun Row.pick(k: List<String>): Any? {
        for (a in k) if (containsKey(a)) { val v = this[a]; if (v != null && !(v is String && v.isBlank())) return v }
        return null
    }

    private fun str(v: Any?): String? = when (v) {
        null -> null
        is Number -> { val d = v.toDouble(); if (d == Math.floor(d) && Math.abs(d) < 1e15) d.toLong().toString() else d.toString() }
        else -> v.toString().trim().ifEmpty { null }
    }

    private fun idStr(v: Any?): String? = str(v)?.let { Ar.latinDigits(it).trim() }

    private fun phoneStr(v: Any?): String? {
        val s = str(v) ?: return null
        val p = Ar.phone(s)
        return if (p.length >= 7) p else s
    }

    private fun intOf(v: Any?): Int? = Money.parse(v)?.toInt()

    private fun bool(v: Any?): Boolean = when (v) {
        is Boolean -> v
        is Number -> v.toInt() != 0
        is String -> Ar.norm(v) in setOf("true", "نعم", "1", "yes", "صح")
        else -> false
    }

    private fun jsonToRow(o: JSONObject): Row {
        val m = HashMap<String, Any?>()
        val it = o.keys()
        while (it.hasNext()) {
            val k = it.next()
            val v = o.opt(k)
            m[Ar.key(k)] = if (v == JSONObject.NULL) null else v
        }
        m[RAW] = o.toString()
        return m
    }

    /** يحوّل قسم JSON (مصفوفة كائنات، مصفوفة صفوف بعنوان، أو كائن مفهرس) إلى صفوف */
    private fun sectionRows(v: Any?, keyField: String? = null): List<Row> {
        val out = ArrayList<Row>()
        when (v) {
            is JSONArray -> {
                if (v.length() > 0 && v.opt(0) is JSONArray) {
                    val head = v.getJSONArray(0)
                    val hk = (0 until head.length()).map { Ar.key(head.optString(it)) }
                    for (i in 1 until v.length()) {
                        val r = v.optJSONArray(i) ?: continue
                        val m = HashMap<String, Any?>()
                        hk.forEachIndexed { c, k -> val x = r.opt(c); m[k] = if (x == JSONObject.NULL) null else x }
                        out.add(m)
                    }
                } else for (i in 0 until v.length()) {
                    val o = v.optJSONObject(i) ?: continue
                    out.add(jsonToRow(o))
                }
            }
            is JSONObject -> {
                for (w in listOf("rows", "data", "items", "records", "list")) {
                    if (v.has(w)) return sectionRows(v.opt(w), keyField)
                }
                val it = v.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    val o = v.optJSONObject(k) ?: continue
                    val r = HashMap(jsonToRow(o))
                    if (keyField != null && !r.containsKey(keyField)) r[keyField] = k
                    out.add(r)
                }
            }
        }
        return out
    }

    private fun findSection(root: JSONObject, vararg names: String): Any? {
        val wanted = names.map { Ar.key(it) }.toSet()
        val it = root.keys()
        while (it.hasNext()) {
            val k = it.next()
            if (Ar.key(k) in wanted) return root.opt(k)
        }
        root.optJSONObject("data")?.let { return findSection(it, *names) }
        return null
    }

    // ---- JSON ----
    fun parseJson(text: String, sourceName: String): ParsedData {
        val root = JSONObject(text.trimStart('\uFEFF'))
        val warnings = ArrayList<String>()
        val caseRows = sectionRows(findSection(root, "cases", "patients", "الحالات", "الحالات والأرصدة"), FILE.first())
        val visitRows = sectionRows(findSection(root, "visits", "bookings", "appointments", "الزيارات", "كل الزيارات"))
        val payRows = sectionRows(findSection(root, "payments", "receipts", "المدفوعات", "كل المدفوعات"))
        val docRows = sectionRows(findSection(root, "doctors", "الدكاترة", "الأطباء"), NAME.first())
        val srvRows = sectionRows(findSection(root, "services", "الخدمات"))
        val noteRows = sectionRows(findSection(root, "local_notes", "notes_local", "ملاحظات المتابعة"))

        val metaObj = findSection(root, "metadata", "meta") as? JSONObject
        val summaryObj = findSection(root, "summary", "الملخص") as? JSONObject
        val settingsObj = findSection(root, "settings", "الإعدادات") as? JSONObject
        val restoreObj = findSection(root, "restore", "الاسترداد") as? JSONObject
        val derivedObj = findSection(root, "derived") as? JSONObject

        val flat = HashMap<String, Any?>()
        metaObj?.let { flatten(it, "", flat) }
        restoreObj?.let { flatten(it, "restore.", flat) }
        fun num(vararg paths: String): Double? {
            for (p in paths) Money.parse(flat[p])?.let { return it }
            return null
        }
        val expected = Expected(
            cases = num("counts.cases", "restore.verifyafterrestore.cases", "casescount", "counts.casescount")?.toInt(),
            visits = num("counts.visits", "restore.verifyafterrestore.visits", "visitscount")?.toInt(),
            payments = num("counts.payments", "restore.verifyafterrestore.payments", "paymentscount")?.toInt(),
            previous = num("approvedtotalsegp.previousamountegp", "restore.verifyafterrestore.approvedpreviousegp", "totals.previous"),
            paid = num("approvedtotalsegp.paidamountegp", "restore.verifyafterrestore.approvedpaidegp", "totals.paid"),
            remaining = num("approvedtotalsegp.remainingamountegp", "restore.verifyafterrestore.approvedremainingegp", "totals.remaining"),
        )
        fun mstr(vararg paths: String): String? {
            for (p in paths) str(flat[p])?.let { return it }
            return null
        }
        val meta = ImportMeta(
            title = mstr("title", "spacename"),
            exportedAt = Dates.iso(mstr("exportedat", "exportdate", "exported", "تاريختصدير", "تاريخالتصدير")),
            dataThrough = Dates.iso(mstr("datathrough", "dataasof", "asof", "datauntil", "البياناتحتي")),
            note = mstr("note"),
            expected = expected,
            metadataJson = metaObj?.toString(),
            summaryJson = summaryObj?.toString(),
            settingsJson = settingsObj?.toString(),
            restoreJson = restoreObj?.toString(),
            derivedJson = derivedObj?.toString(),
        )
        return build(sourceName, "JSON", caseRows, visitRows, payRows, docRows, srvRows, noteRows, meta, warnings, rawFromJson = true)
    }

    private fun flatten(o: JSONObject, prefix: String, out: HashMap<String, Any?>) {
        val it = o.keys()
        while (it.hasNext()) {
            val k = it.next()
            val v = o.opt(k)
            val path = prefix + Ar.key(k)
            when (v) {
                is JSONObject -> flatten(v, "$path.", out)
                JSONObject.NULL -> out[path] = null
                is JSONArray -> {}
                else -> out[path] = v
            }
        }
    }

    // ---- Excel (Super Al Huda) ----
    fun parseXlsx(sheets: Map<String, List<List<Any?>>>, sourceName: String): ParsedData {
        val warnings = ArrayList<String>()
        var caseRows: List<Row> = emptyList()
        var visitRows: List<Row> = emptyList()
        var payRows: List<Row> = emptyList()
        var docRows: List<Row> = emptyList()
        var srvRows: List<Row> = emptyList()
        var noteRows: List<Row> = emptyList()
        for ((name, rows) in sheets) {
            val n = Ar.key(name)
            when {
                n.contains("ملاحظات") -> noteRows = tableRows(rows, FILE + NOTES)
                n.contains("مدفوعات") || n.contains("ايصالات") || n.contains("دفعات") || n.contains("payments") ->
                    payRows = tableRows(rows, FILE + RECEIPT + AMOUNT + P_DATE)
                n.contains("زيارات") || n.contains("حجوزات") || n.contains("visits") ->
                    visitRows = tableRows(rows, FILE + BOOKING + V_DATE + V_STATUS)
                n.contains("حالات") || n.contains("ارصده") || n.contains("cases") ->
                    caseRows = tableRows(rows, FILE + NAME + PHONE + PREVIOUS + PAID + REMAINING)
                n.contains("دكاتره") || n.contains("اطباء") || n.contains("doctors") ->
                    docRows = tableRows(rows, NAME + DOCTOR + SPECIALTY)
                n.contains("خدمات") || n.contains("services") ->
                    srvRows = tableRows(rows, NAME + CODE + PRICE + SERVICE)
            }
        }
        if (caseRows.isEmpty()) warnings.add("لم يتم العثور على شيت «الحالات والأرصدة» في الملف")
        if (visitRows.isEmpty()) warnings.add("لم يتم العثور على شيت «كل الزيارات»")
        if (payRows.isEmpty()) warnings.add("لم يتم العثور على شيت «كل المدفوعات»")
        // الدكاترة/الخدمات في الشيتات قد يكون عمودها «الدكتور»/«الخدمة» بدل «الاسم»
        docRows = docRows.map { r -> if (r.keys.none { it in NAME }) HashMap(r).apply { put(NAME.first(), r.pick(DOCTOR)) } else r }
        srvRows = srvRows.map { r -> if (r.keys.none { it in NAME }) HashMap(r).apply { put(NAME.first(), r.pick(SERVICE)) } else r }
        return build(sourceName, "Excel", caseRows, visitRows, payRows, docRows, srvRows, noteRows, ImportMeta(), warnings, rawFromJson = false)
    }

    private fun tableRows(rows: List<List<Any?>>, known: List<String>): List<Row> {
        val knownSet = known.toSet()
        var headerIdx = -1
        var best = 1
        for (i in 0 until minOf(15, rows.size)) {
            val score = rows[i].count { c -> c != null && Ar.key(c.toString()) in knownSet }
            if (score > best) { best = score; headerIdx = i }
        }
        if (headerIdx < 0) return emptyList()
        val head = rows[headerIdx].map { it?.let { h -> Ar.key(h.toString()) } }
        val out = ArrayList<Row>()
        for (i in headerIdx + 1 until rows.size) {
            val r = rows[i]
            if (r.all { it == null || it.toString().isBlank() }) continue
            val m = HashMap<String, Any?>()
            head.forEachIndexed { c, k -> if (k != null && k.isNotEmpty() && !m.containsKey(k)) m[k] = r.getOrNull(c) }
            out.add(m)
        }
        return out
    }

    // ---- التحويل المشترك إلى الجداول ----
    private fun build(
        sourceName: String, format: String,
        caseRows: List<Row>, visitRows: List<Row>, payRows: List<Row>, docRows: List<Row>, srvRows: List<Row>, noteRows: List<Row>,
        meta: ImportMeta, warnings: MutableList<String>, rawFromJson: Boolean,
    ): ParsedData {
        var badRemaining = 0
        var skipped = 0
        val casesMap = LinkedHashMap<String, CaseEntity>()
        for (r in caseRows) {
            val file = idStr(r.pick(FILE)) ?: run { skipped++; null } ?: continue
            val paid = Money.parse(r.pick(PAID)) ?: 0.0
            val remFile = Money.parse(r.pick(REMAINING))
            val prev = Money.parse(r.pick(PREVIOUS)) ?: (if (remFile != null) remFile + paid else 0.0)
            val rem = prev - paid   // القاعدة: المتبقي = السابق − المدفوع
            if (remFile != null && Math.abs(remFile - rem) > 0.5) badRemaining++
            val excluded = bool(r.pick(EXCLUDED)) || r.entries.any { (k, v) -> k.startsWith("isnew") && v == true }
            if (casesMap.containsKey(file)) warnings.add("رقم ملف مكرر في الملف: $file (تم الاحتفاظ بآخر سطر)")
            casesMap[file] = CaseEntity(
                fileNo = file,
                fileNum = file.filter { it.isDigit() }.take(15).toLongOrNull() ?: Long.MAX_VALUE,
                name = str(r.pick(NAME)) ?: "—",
                phone = phoneStr(r.pick(PHONE)),
                classification = str(r.pick(CLASS)),
                lastAttendanceFile = Dates.iso(r.pick(LAST_ATT)),
                lastDoctorFile = str(r.pick(LAST_DOC)),
                visitsCountFile = intOf(r.pick(VISITS_COUNT)),
                paymentsCountFile = intOf(r.pick(PAYMENTS_COUNT)),
                previous = prev, paid = paid, remaining = rem,
                excludedFromTotals = excluded,
                firstDoctor = str(r.pick(FIRST_DOC)),
                responsibleDoctor = str(r.pick(RESP_DOC)),
                openDate = Dates.iso(r.pick(OPEN_DATE)),
                followStatus = str(r.pick(FOLLOW)),
            )
        }
        if (badRemaining > 0) warnings.add("$badRemaining حالة متبقيها في الملف لا يساوي (السابق − المدفوع)؛ التطبيق اعتمد السابق − المدفوع")
        if (skipped > 0) warnings.add("$skipped سطر حالات بلا رقم ملف تم تجاهله")

        val visits = ArrayList<VisitEntity>(visitRows.size)
        val vKeys = HashMap<String, Int>()
        var vSkipped = 0
        for (r in visitRows) {
            val file = idStr(r.pick(FILE)) ?: run { vSkipped++; null } ?: continue
            val booking = idStr(r.pick(BOOKING))
            val date = Dates.iso(r.pick(V_DATE))
            val service = str(r.pick(SERVICE))
            var key = "$file|${booking ?: ""}|${date ?: ""}|${service ?: ""}"
            val n = (vKeys[key] ?: 0) + 1
            vKeys[key] = n
            if (n > 1) key += "#$n"
            visits.add(VisitEntity(key, file, booking, date, str(r.pick(V_STATUS)), str(r.pick(DOCTOR)), str(r.pick(SPECIALTY)), service, str(r.pick(TIME)), str(r.pick(NAME))))
        }
        if (vSkipped > 0) warnings.add("$vSkipped زيارة بلا رقم ملف تم تجاهلها")

        val payments = ArrayList<PaymentEntity>(payRows.size)
        val pKeys = HashMap<String, Int>()
        var pSkipped = 0
        for (r in payRows) {
            val file = idStr(r.pick(FILE)) ?: run { pSkipped++; null } ?: continue
            val amount = Money.parse(r.pick(AMOUNT)) ?: 0.0
            val date = Dates.iso(r.pick(P_DATE))
            val receipt = idStr(r.pick(RECEIPT))
            val service = str(r.pick(SERVICE))
            var key = if (receipt != null) "$file|R$receipt" else "$file|${date ?: ""}|${Money.fmt(amount)}|${service ?: ""}"
            val n = (pKeys[key] ?: 0) + 1
            pKeys[key] = n
            if (n > 1) key += "#$n"
            payments.add(PaymentEntity(key, file, date, amount, receipt, str(r.pick(DOCTOR)), service, str(r.pick(METHOD)), str(r.pick(CLASS)), str(r.pick(NOTES)), str(r.pick(NAME))))
        }
        if (pSkipped > 0) warnings.add("$pSkipped مدفوعة بلا رقم ملف تم تجاهلها")

        val doctors = LinkedHashMap<String, DoctorEntity>()
        for (r in docRows) {
            val name = str(r.pick(NAME)) ?: continue
            doctors[name] = DoctorEntity(name, str(r.pick(SPECIALTY + CLASS)), rawJson(r))
        }
        for (v in visits) v.doctor?.let { d -> if (!doctors.containsKey(d)) doctors[d] = DoctorEntity(d, v.specialty, null) }

        val services = LinkedHashMap<String, ServiceEntity>()
        for (r in srvRows) {
            val name = str(r.pick(NAME)) ?: continue
            val code = idStr(r.pick(CODE))
            val key = code?.let { "C$it" } ?: "N$name"
            services[key] = ServiceEntity(key, code, name, str(r.pick(DEPT)), str(r.pick(SPECIALTY)), Money.parse(r.pick(PRICE)), rawJson(r))
        }

        val notes = ArrayList<NoteEntity>()
        for (r in noteRows) {
            val file = idStr(r.pick(FILE)) ?: continue
            val text = str(r.pick(keys("note", "text", "ملاحظات", "ملاحظة"))) ?: ""
            val st = str(r.pick(keys("local_status", "الحالة", "حالة المتابعة")))
            val at = Money.parse(r.pick(keys("updated_at")))?.toLong() ?: System.currentTimeMillis()
            if (text.isNotBlank() || st != null) notes.add(NoteEntity(file, text, st, at))
        }

        if (casesMap.isEmpty() && visits.isEmpty() && payments.isEmpty())
            warnings.add("الملف لا يحتوي على حالات أو زيارات أو مدفوعات قابلة للقراءة")

        return ParsedData(sourceName, format, casesMap.values.toList(), visits, payments, doctors.values.toList(), services.values.toList(), notes, meta, warnings)
    }

    private const val RAW = "__raw"

    private fun rawJson(r: Row): String? = (r[RAW] as? String) ?: try {
        val o = JSONObject()
        r.forEach { (k, v) -> if (k != RAW) o.put(k, v ?: JSONObject.NULL) }
        o.toString()
    } catch (e: Exception) { null }
}
