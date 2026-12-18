package com.alhuda.smartclinic.io

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.Writer
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** قارئ xlsx خفيف (بدون مكتبات خارجية). يرجع: اسم الشيت → صفوف → خلايا */
object XlsxReader {

    fun read(input: InputStream): LinkedHashMap<String, List<List<Any?>>> {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(input).use { z ->
            var e: ZipEntry? = z.nextEntry
            while (e != null) {
                val n = e.name
                if (!e.isDirectory && (n.endsWith(".xml") || n.endsWith(".rels"))) files[n] = z.readBytes()
                e = z.nextEntry
            }
        }
        val shared = files["xl/sharedStrings.xml"]?.let { parseShared(it) } ?: emptyList()
        val rels = files["xl/_rels/workbook.xml.rels"]?.let { parseRels(it) } ?: emptyMap()
        val sheets = files["xl/workbook.xml"]?.let { parseWorkbook(it) } ?: emptyList()
        val out = LinkedHashMap<String, List<List<Any?>>>()
        for ((name, rid) in sheets) {
            var target = rels[rid] ?: continue
            target = if (target.startsWith("/")) target.substring(1) else "xl/$target"
            val bytes = files[target] ?: continue
            out[name] = parseSheet(bytes, shared)
        }
        return out
    }

    private fun parser(bytes: ByteArray): XmlPullParser {
        val p = Xml.newPullParser()
        p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        p.setInput(bytes.inputStream(), "UTF-8")
        return p
    }

    private fun local(n: String?): String = n?.substringAfter(':') ?: ""

    private fun attr(p: XmlPullParser, name: String): String? {
        for (i in 0 until p.attributeCount) if (local(p.getAttributeName(i)) == name) return p.getAttributeValue(i)
        return null
    }

    private fun parseShared(bytes: ByteArray): List<String> {
        val p = parser(bytes)
        val list = ArrayList<String>()
        var sb: StringBuilder? = null
        var inT = false
        var inRph = false
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (local(p.name)) {
                    "si" -> sb = StringBuilder()
                    "t" -> inT = true
                    "rPh" -> inRph = true
                }
                XmlPullParser.TEXT -> if (inT && !inRph) sb?.append(p.text)
                XmlPullParser.END_TAG -> when (local(p.name)) {
                    "si" -> { list.add(sb?.toString() ?: ""); sb = null }
                    "t" -> inT = false
                    "rPh" -> inRph = false
                }
            }
            ev = p.next()
        }
        return list
    }

    private fun parseRels(bytes: ByteArray): Map<String, String> {
        val p = parser(bytes)
        val m = HashMap<String, String>()
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && local(p.name) == "Relationship") {
                val id = attr(p, "Id"); val t = attr(p, "Target")
                if (id != null && t != null) m[id] = t
            }
            ev = p.next()
        }
        return m
    }

    private fun parseWorkbook(bytes: ByteArray): List<Pair<String, String>> {
        val p = parser(bytes)
        val l = ArrayList<Pair<String, String>>()
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG && local(p.name) == "sheet") {
                val name = attr(p, "name") ?: ""
                var rid: String? = null
                for (i in 0 until p.attributeCount) {
                    val an = p.getAttributeName(i)
                    if (an.contains(':') && local(an) == "id") rid = p.getAttributeValue(i)
                }
                if (rid != null) l.add(name to rid)
            }
            ev = p.next()
        }
        return l
    }

    private fun colIndex(ref: String?): Int {
        if (ref == null) return -1
        var n = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') n = n * 26 + (ch - 'A' + 1) else break
        }
        return n - 1
    }

    private fun parseSheet(bytes: ByteArray, shared: List<String>): List<List<Any?>> {
        val p = parser(bytes)
        val rows = ArrayList<MutableList<Any?>>()
        var cur: MutableList<Any?>? = null
        var col = -1
        var type: String? = null
        var text: StringBuilder? = null
        var inValue = false
        var nextCol = 0
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (local(p.name)) {
                    "row" -> {
                        val r = attr(p, "r")?.toIntOrNull()
                        if (r != null) while (rows.size < r - 1) rows.add(ArrayList())
                        cur = ArrayList(); nextCol = 0
                    }
                    "c" -> {
                        col = colIndex(attr(p, "r")).let { if (it < 0) nextCol else it }
                        type = attr(p, "t"); text = null
                    }
                    "v", "t" -> { inValue = true; if (text == null) text = StringBuilder() }
                }
                XmlPullParser.TEXT -> if (inValue) text?.append(p.text)
                XmlPullParser.END_TAG -> when (local(p.name)) {
                    "v", "t" -> inValue = false
                    "c" -> {
                        val raw = text?.toString()
                        val value: Any? = when {
                            raw == null -> null
                            type == "s" -> raw.trim().toIntOrNull()?.let { shared.getOrNull(it) }
                            type == "inlineStr" || type == "str" -> raw
                            type == "b" -> raw == "1"
                            type == "e" -> null
                            else -> raw.toDoubleOrNull() ?: raw
                        }
                        val row = cur
                        if (row != null && col >= 0) {
                            while (row.size <= col) row.add(null)
                            row[col] = value
                        }
                        nextCol = col + 1
                    }
                    "row" -> { cur?.let { rows.add(it) }; cur = null }
                }
            }
            ev = p.next()
        }
        return rows
    }
}

class XlsxSheet(val name: String, val headers: List<String>, val rows: List<List<Any?>>, val widths: List<Int>? = null)

/** كاتب xlsx خفيف، عربي RTL، صف عناوين ثابت ومميز. */
object XlsxWriter {
    fun write(out: OutputStream, sheets: List<XlsxSheet>) {
        val zip = ZipOutputStream(out)
        val w: Writer = OutputStreamWriter(zip, Charsets.UTF_8)
        fun entry(name: String, body: (Writer) -> Unit) {
            zip.putNextEntry(ZipEntry(name)); body(w); w.flush(); zip.closeEntry()
        }
        entry("[Content_Types].xml") {
            it.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>""")
            sheets.indices.forEach { i -> it.write("""<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>""") }
            it.write("</Types>")
        }
        entry("_rels/.rels") {
            it.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
        }
        entry("xl/workbook.xml") {
            it.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""")
            val used = HashSet<String>()
            sheets.forEachIndexed { i, s ->
                var n = s.name.replace(Regex("[\\[\\]:*?/\\\\]"), " ").take(31).ifBlank { "Sheet${i + 1}" }
                while (!used.add(n)) n = (n.take(28) + "_" + i)
                it.write("""<sheet name="${esc(n)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""")
            }
            it.write("</sheets></workbook>")
        }
        entry("xl/_rels/workbook.xml.rels") {
            it.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""")
            sheets.indices.forEach { i -> it.write("""<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>""") }
            it.write("""<Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>""")
        }
        entry("xl/styles.xml") {
            it.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><numFmts count="1"><numFmt numFmtId="164" formatCode="#,##0"/></numFmts><fonts count="2"><font><sz val="11"/><name val="Arial"/></font><font><b/><sz val="11"/><color rgb="FF3A2E12"/><name val="Arial"/></font></fonts><fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FFEBDDB8"/><bgColor indexed="64"/></patternFill></fill></fills><borders count="2"><border><left/><right/><top/><bottom/><diagonal/></border><border><left style="thin"><color rgb="FFC9A961"/></left><right style="thin"><color rgb="FFC9A961"/></right><top style="thin"><color rgb="FFC9A961"/></top><bottom style="thin"><color rgb="FFC9A961"/></bottom><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="3"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf><xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>""")
        }
        sheets.forEachIndexed { i, s ->
            entry("xl/worksheets/sheet${i + 1}.xml") { wr ->
                wr.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetViews><sheetView rightToLeft="1" workbookViewId="0"><pane ySplit="1" topLeftCell="A2" activePane="bottomLeft" state="frozen"/></sheetView></sheetViews><cols>""")
                s.headers.forEachIndexed { c, h ->
                    val wdt = s.widths?.getOrNull(c) ?: (h.length + 6).coerceIn(10, 40)
                    wr.write("""<col min="${c + 1}" max="${c + 1}" width="$wdt" customWidth="1"/>""")
                }
                wr.write("</cols><sheetData>")
                writeRow(wr, 1, s.headers, header = true)
                s.rows.forEachIndexed { r, row -> writeRow(wr, r + 2, row, header = false) }
                wr.write("</sheetData></worksheet>")
            }
        }
        w.flush()
        zip.finish()
        zip.flush()
    }

    private fun colName(i: Int): String {
        var n = i + 1
        val sb = StringBuilder()
        while (n > 0) { val m = (n - 1) % 26; sb.insert(0, ('A' + m)); n = (n - 1) / 26 }
        return sb.toString()
    }

    private fun writeRow(w: Writer, r: Int, cells: List<Any?>, header: Boolean) {
        w.write("<row r=\"$r\">")
        cells.forEachIndexed { c, v ->
            val ref = colName(c) + r
            when {
                v == null -> {}
                v is Number && !header -> {
                    val d = v.toDouble()
                    val style = if (d == Math.floor(d) && Math.abs(d) >= 1000) " s=\"2\"" else ""
                    val txt = if (d == Math.floor(d) && Math.abs(d) < 1e15) d.toLong().toString() else d.toString()
                    w.write("<c r=\"$ref\"$style><v>$txt</v></c>")
                }
                else -> {
                    val style = if (header) " s=\"1\"" else ""
                    w.write("<c r=\"$ref\" t=\"inlineStr\"$style><is><t xml:space=\"preserve\">${esc(v.toString())}</t></is></c>")
                }
            }
        }
        w.write("</row>")
    }

    private fun esc(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (ch in s) when (ch) {
            '&' -> sb.append("&amp;"); '<' -> sb.append("&lt;"); '>' -> sb.append("&gt;")
            '"' -> sb.append("&quot;")
            else -> if (ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r') {} else sb.append(ch)
        }
        return sb.toString()
    }
}
