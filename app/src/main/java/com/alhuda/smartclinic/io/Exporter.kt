package com.alhuda.smartclinic.io

import android.content.Context
import android.util.JsonWriter
import com.alhuda.smartclinic.data.NoteEntity
import com.alhuda.smartclinic.logic.CaseView
import com.alhuda.smartclinic.logic.Dates
import com.alhuda.smartclinic.logic.Meta
import com.alhuda.smartclinic.logic.Money
import com.alhuda.smartclinic.logic.Snapshot
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.time.LocalDate

object Exporter {

    private fun JsonWriter.num(name: String, d: Double?) {
        name(name)
        if (d == null) nullValue()
        else if (d == Math.floor(d) && Math.abs(d) < 1e15) value(d.toLong()) else value(d)
    }

    private fun JsonWriter.str(name: String, s: String?) { name(name); if (s == null) nullValue() else value(s) }

    private fun JsonWriter.id(name: String, s: String?) {
        name(name)
        val l = s?.takeIf { it.isNotEmpty() && it.length < 16 && it.all { c -> c.isDigit() } && !(it.length > 1 && it.startsWith("0")) }?.toLongOrNull()
        when {
            l != null -> value(l)
            s == null -> nullValue()
            else -> value(s)
        }
    }

    /** يكتب قيمة org.json داخل JsonWriter (لإعادة كتابة الأقسام المخزنة كما هي) */
    private fun JsonWriter.raw(v: Any?) {
        when (v) {
            null, JSONObject.NULL -> nullValue()
            is JSONObject -> { beginObject(); val it = v.keys(); while (it.hasNext()) { val k = it.next(); name(k); raw(v.opt(k)) }; endObject() }
            is JSONArray -> { beginArray(); for (i in 0 until v.length()) raw(v.opt(i)); endArray() }
            is Boolean -> value(v)
            is Int -> value(v.toLong())
            is Long -> value(v)
            is Number -> { val d = v.toDouble(); if (d == Math.floor(d) && Math.abs(d) < 1e15) value(d.toLong()) else value(d) }
            else -> value(v.toString())
        }
    }

    private fun parseObj(s: String?): JSONObject? = try { s?.let { JSONObject(it) } } catch (e: Exception) { null }

    /** نسخة كاملة JSON بنفس بنية ملف مساحة الهدى سمارت */
    fun fullJson(out: OutputStream, s: Snapshot, notes: Collection<NoteEntity>) {
        val w = JsonWriter(OutputStreamWriter(out, Charsets.UTF_8))
        w.setIndent(" ")
        val a = s.approved; val all = s.all
        val today = LocalDate.now().toString()
        w.beginObject()

        // metadata: نبدأ من الأصل المخزن ثم نحدّث الأرقام
        val meta = parseObj(s.meta[Meta.METADATA_JSON]) ?: JSONObject()
        meta.put("title", s.meta[Meta.TITLE] ?: meta.optString("title", "alhuda"))
        meta.put("space_name", meta.optString("space_name", "الهدى سمارت"))
        meta.put("exported_at", today)
        meta.put("exported_at_timezone", "Africa/Cairo")
        meta.put("exported_by", "Alhuda Smart Clinic (Android, offline)")
        s.dataThrough?.let { meta.put("data_through", it) }
        meta.put("excluded_fields", JSONArray(listOf("national_id", "birth_date", "address", "secret_lock_code")))
        meta.put("counts", JSONObject().apply {
            put("cases", s.cases.size); put("approved_cases", s.cases.size - s.excludedCount)
            put("excluded_from_totals", s.excludedCount)
            put("visits", s.visitsCount); put("payments", s.paymentsCount)
            put("doctors", s.rawDoctors.size); put("services", s.rawServices.size)
        })
        fun totalsObj(t: com.alhuda.smartclinic.logic.Totals) = JSONObject().apply {
            put("previous_amount_egp", t.previous); put("paid_amount_egp", t.paid); put("remaining_amount_egp", t.remaining)
            put("positive_remaining_cases", t.posCount); put("positive_remaining_egp", t.posSum)
            put("credit_cases", t.creditCount); put("credit_egp", t.creditSum); put("zero_remaining_cases", t.zeroCount)
        }
        meta.put("approved_totals_egp", totalsObj(a))
        meta.put("all_cases_totals_egp", totalsObj(all))
        meta.put("payments_total_egp", s.allPayments.sumOf { it.amount })
        meta.put("offers", JSONObject().apply { put("cases", a.offers); put("net_remaining_egp", a.offersNet) })
        w.name("metadata"); w.raw(meta)

        // summary
        val sum = parseObj(s.meta[Meta.SUMMARY_JSON]) ?: JSONObject()
        sum.put("تاريخ الإعداد", Dates.pretty(today))
        sum.put("الحالات المعتمدة", s.cases.size - s.excludedCount)
        sum.put("الزيارات/الحجوزات", s.visitsCount)
        sum.put("الدفعات", s.paymentsCount)
        sum.put("المبلغ السابق (تعاقدات وخدمات) ج", a.previous)
        sum.put("المدفوع ج", a.paid)
        sum.put("صافي المتبقي ج", a.remaining)
        sum.put("متبقي موجب ج / حالات", "${Money.fmt(a.posSum)} / ${a.posCount}")
        sum.put("رصيد دائن ج / حالات", "${Money.fmt(a.creditSum)} / ${a.creditCount}")
        sum.put("متبقي صفر (حالات)", a.zeroCount)
        sum.put("حالات العروض / صافي متبقيها ج", "${a.offers} / ${Money.fmt(a.offersNet)}")
        sum.put("الدكاترة", s.rawDoctors.size)
        sum.put("الخدمات بالكتالوج", s.rawServices.size)
        w.name("summary"); w.raw(sum)

        w.name("settings"); w.raw(parseObj(s.meta[Meta.SETTINGS_JSON]) ?: JSONObject().apply {
            put("new_consult_conversion_rule", "أكثر من 250 ج = «اقتنع واشتغل»، 250 ج أو أقل = «كشف ومشي»")
        })

        w.name("restore"); w.beginObject()
        w.str("how", "لاسترداد البيانات: استورد هذا الملف في تطبيق Alhuda Smart Clinic (استبدال كامل) أو سلّمه لمساحة «الهدى سمارت»؛ ثم تحقق من الأعداد والإجماليات أدناه وأعد ضبط كود القفل يدويًا (غير موجود في الملف).")
        w.name("verify_after_restore"); w.beginObject()
        w.name("cases").value(s.cases.size.toLong()); w.name("visits").value(s.visitsCount.toLong()); w.name("payments").value(s.paymentsCount.toLong())
        w.num("approved_previous_egp", a.previous); w.num("approved_paid_egp", a.paid); w.num("approved_remaining_egp", a.remaining)
        w.endObject(); w.endObject()

        w.name("cases"); w.beginArray()
        for (v in s.cases) {
            val c = v.c
            if (c.classification == "(بدون سطر في جدول الحالات)") continue
            w.beginObject()
            w.id("file_number", c.fileNo); w.str("name", c.name); w.str("phone", c.phone); w.str("classification", c.classification)
            w.str("last_attendance", Dates.toDmy(v.lastDate)); w.str("last_doctor", v.lastDoctor)
            w.name("visits_count").value((if (v.visits.isNotEmpty()) v.visits.size else (c.visitsCountFile ?: 0)).toLong())
            w.name("payments_count").value((if (v.payments.isNotEmpty()) v.payments.size else (c.paymentsCountFile ?: 0)).toLong())
            w.num("previous_amount_egp", c.previous); w.num("paid_amount_egp", c.paid); w.num("remaining_amount_egp", c.remaining)
            w.name("excluded_from_totals").value(c.excludedFromTotals)
            c.firstDoctor?.let { w.str("first_doctor", it) }
            c.responsibleDoctor?.let { w.str("responsible_doctor", it) }
            c.openDate?.let { w.str("open_date", it) }
            c.followStatus?.let { w.str("follow_status", it) }
            w.endObject()
        }
        w.endArray()

        w.name("visits"); w.beginArray()
        for (v in s.allVisits) {
            w.beginObject()
            w.str("booking_date", Dates.toDmy(v.date)); w.id("booking_number", v.bookingNo); w.id("file_number", v.fileNo)
            w.str("case_name", v.caseName); w.str("doctor", v.doctor); w.str("specialty", v.specialty); w.str("service", v.service)
            w.str("booking_status", v.status); w.str("appointment_time", v.time)
            w.endObject()
        }
        w.endArray()

        w.name("payments"); w.beginArray()
        for (p in s.allPayments) {
            w.beginObject()
            w.str("date", p.date); w.id("receipt_number", p.receiptNo); w.id("file_number", p.fileNo); w.str("case_name", p.caseName)
            w.str("doctor", p.doctor); w.str("service", p.service); w.num("amount_egp", p.amount); w.str("classification", p.classification)
            w.str("notes", p.notes)
            p.method?.let { w.str("payment_method", it) }
            w.endObject()
        }
        w.endArray()

        w.name("doctors"); w.beginArray()
        for (d in s.rawDoctors) {
            val o = parseObj(d.rawJson)
            if (o != null) w.raw(o) else { w.beginObject(); w.str("name", d.name); w.str("specialty", d.category); w.endObject() }
        }
        w.endArray()

        w.name("services"); w.beginArray()
        for (x in s.rawServices) {
            val o = parseObj(x.rawJson)
            if (o != null) w.raw(o) else {
                w.beginObject(); w.id("code", x.code); w.str("name", x.name); w.str("department", x.department)
                w.str("specialty", x.specialty); w.num("price_egp", x.price); w.endObject()
            }
        }
        w.endArray()

        w.name("derived"); w.beginObject()
        w.name("top_100_positive_remaining_file_numbers"); w.beginArray()
        s.cases.filter { !it.c.excludedFromTotals && it.remaining > 0 }.sortedByDescending { it.remaining }.take(100).forEach { w.raw(it.fileNo.toLongOrNull() ?: it.fileNo) }
        w.endArray()
        w.name("deepest_50_credit_file_numbers"); w.beginArray()
        s.cases.filter { !it.c.excludedFromTotals && it.remaining < 0 }.sortedBy { it.remaining }.take(50).forEach { w.raw(it.fileNo.toLongOrNull() ?: it.fileNo) }
        w.endArray()
        w.endObject()

        w.name("local_notes"); w.beginArray()
        for (n in notes) {
            w.beginObject(); w.id("file_number", n.fileNo); w.str("note", n.text); w.str("local_status", n.localStatus)
            w.name("updated_at").value(n.updatedAt); w.endObject()
        }
        w.endArray()

        w.endObject()
        w.flush()
    }

    // ---------------- Excel ----------------
    fun exportDir(ctx: Context): File = File(ctx.cacheDir, "exports").apply { mkdirs() }

    fun writeXlsx(ctx: Context, fileName: String, sheets: List<XlsxSheet>): File {
        val f = File(exportDir(ctx), fileName)
        f.outputStream().use { XlsxWriter.write(it, sheets) }
        return f
    }

    fun writeJson(ctx: Context, fileName: String, s: Snapshot, notes: Collection<NoteEntity>): File {
        val f = File(exportDir(ctx), fileName)
        f.outputStream().buffered().use { fullJson(it, s, notes) }
        return f
    }

    /** نسخة Excel كاملة بنفس شيتات Super Al Huda (قابلة لإعادة الاستيراد) */
    fun fullExcelSheets(s: Snapshot, notes: Collection<NoteEntity>): List<XlsxSheet> {
        val cases = XlsxSheet("الحالات والأرصدة",
            listOf("رقم الملف", "الاسم", "الهاتف", "التصنيف", "آخر حضور", "آخر دكتور", "عدد الزيارات الفعلية", "السابق", "المدفوع", "المتبقي", "خارج الإجماليات"),
            s.cases.filter { it.c.classification != "(بدون سطر في جدول الحالات)" }.map { v ->
                listOf(v.fileNo.toLongOrNull() ?: v.fileNo, v.c.name, v.c.phone, v.c.classification, Dates.toDmy(v.lastDate), v.lastDoctor,
                    v.actualCount, v.c.previous, v.c.paid, v.c.remaining, if (v.c.excludedFromTotals) "نعم" else "لا")
            }, listOf(10, 28, 14, 22, 12, 22, 10, 12, 12, 12, 10))
        val pays = XlsxSheet("كل المدفوعات",
            listOf("رقم الملف", "الاسم", "التاريخ", "رقم الإيصال", "المبلغ", "الدكتور", "الخدمة", "طريقة الدفع", "التصنيف", "ملاحظات"),
            s.allPayments.sortedBy { it.date ?: "" }.map { p ->
                listOf(p.fileNo.toLongOrNull() ?: p.fileNo, p.caseName, p.date, p.receiptNo?.toLongOrNull() ?: p.receiptNo, p.amount,
                    p.doctor, p.service, p.method ?: "غير متاح", p.classification, p.notes)
            }, listOf(10, 26, 12, 10, 10, 22, 26, 12, 14, 20))
        val visits = XlsxSheet("كل الزيارات",
            listOf("رقم الملف", "الاسم", "رقم الحجز", "التاريخ", "الحالة", "الدكتور", "التخصص", "الخدمة", "الوقت"),
            s.allVisits.sortedBy { it.date ?: "" }.map { v ->
                listOf(v.fileNo.toLongOrNull() ?: v.fileNo, v.caseName, v.bookingNo?.toLongOrNull() ?: v.bookingNo, v.date, v.status,
                    v.doctor, v.specialty, v.service, v.time)
            }, listOf(10, 26, 10, 12, 12, 22, 14, 26, 10))
        val docs = XlsxSheet("الدكاترة", listOf("الاسم", "التخصص", "الحجوزات", "الحضور الفعلي", "عدد الحالات المعالجة", "المدفوعات المنسوبة ج"),
            s.doctors.map { listOf(it.name, it.category, it.bookings, it.actual, it.cases, it.paidSum) }, listOf(26, 16, 10, 12, 14, 16))
        val srv = XlsxSheet("الخدمات", listOf("الكود", "الاسم", "القسم", "التخصص", "السعر"),
            s.rawServices.map { listOf(it.code?.toLongOrNull() ?: it.code, it.name, it.department, it.specialty, it.price) }, listOf(8, 34, 16, 16, 10))
        val list = arrayListOf(cases, pays, visits, docs, srv)
        if (notes.isNotEmpty()) list += XlsxSheet("ملاحظات المتابعة", listOf("رقم الملف", "ملاحظات", "الحالة"),
            notes.map { listOf(it.fileNo.toLongOrNull() ?: it.fileNo, it.text, it.localStatus) }, listOf(10, 50, 16))
        return list
    }

    /** قائمة متابعة للموظفات: بدون المتبقي افتراضيًا، مع أعمدة متابعة فارغة */
    fun followupSheet(title: String, list: List<CaseView>, ref: String, showRemaining: Boolean): XlsxSheet {
        val head = arrayListOf("م", "رقم الملف", "الاسم", "الهاتف", "آخر حضور", "أيام الغياب", "آخر دكتور", "الدكتور المسؤول",
            "زيارات فعلية", "المدفوع ج")
        if (showRemaining) head += "المتبقي ج"
        head += listOf("حجز قادم", "الخدمات", "تم الاتصال", "النتيجة", "موعد جديد", "ملاحظات")
        val rows = list.mapIndexed { i, v ->
            val r = arrayListOf<Any?>(i + 1, v.fileNo.toLongOrNull() ?: v.fileNo, v.c.name, v.c.phone, Dates.toDmy(v.lastDate),
                v.daysAbsent(ref), v.lastDoctor, v.responsible, v.actualCount, v.paySum)
            if (showRemaining) r += v.remaining
            r.addAll(listOf(v.nextBooking?.date?.let { Dates.toDmy(it) } ?: "", v.services.take(4).joinToString("، "), "", "", "", ""))
            r
        }
        val widths = arrayListOf(5, 10, 28, 14, 12, 10, 22, 22, 10, 12)
        if (showRemaining) widths += 12
        widths += listOf(12, 30, 12, 20, 14, 24)
        return XlsxSheet(title, head, rows, widths)
    }

    fun casesSheet(title: String, list: List<CaseView>): XlsxSheet = XlsxSheet(title,
        listOf("رقم الملف", "الاسم", "الهاتف", "التصنيف", "آخر حضور", "آخر دكتور", "زيارات فعلية", "السابق", "المدفوع", "المتبقي"),
        list.map { v -> listOf(v.fileNo.toLongOrNull() ?: v.fileNo, v.c.name, v.c.phone, v.c.classification, Dates.toDmy(v.lastDate),
            v.lastDoctor, v.actualCount, v.c.previous, v.c.paid, v.c.remaining) },
        listOf(10, 28, 14, 22, 12, 22, 10, 12, 12, 12))

    fun newExamSheets(month: String, list: List<CaseView>, byDoctor: List<Triple<String, Int, Int>>): List<XlsxSheet> {
        val conv = list.filter { it.convinced }
        val left = list.filter { !it.convinced }
        fun sheet(t: String, l: List<CaseView>, label: String) = XlsxSheet(t,
            listOf("م", "رقم الملف", "الاسم", "الهاتف", "أول نشاط", "أول دكتور", "إجمالي المدفوعات ج", "التصنيف", "تم الاتصال", "النتيجة", "موعد جديد"),
            l.mapIndexed { i, v -> listOf(i + 1, v.fileNo.toLongOrNull() ?: v.fileNo, v.c.name, v.c.phone, Dates.toDmy(v.firstActivity),
                v.firstDoctor, v.paySum, label, "", "", "") },
            listOf(5, 10, 28, 14, 12, 22, 14, 14, 12, 20, 14))
        val total = list.size
        val summary = XlsxSheet("ملخص ${Dates.monthLabel(month)}", listOf("الدكتور", "جديد", "اقتنع واشتغل", "كشف ومشي", "نسبة التحويل"),
            byDoctor.map { (d, n, c) -> listOf(d, n, c, n - c, if (n > 0) "${Math.round(c * 100.0 / n)}%" else "—") } +
                listOf(listOf("الإجمالي", total, conv.size, left.size, if (total > 0) "${Math.round(conv.size * 100.0 / total)}%" else "—")),
            listOf(26, 10, 14, 12, 12))
        return listOf(summary, sheet("اقتنع واشتغل", conv, "اقتنع واشتغل"), sheet("كشف ومشي", left, "كشف ومشي"))
    }
}
