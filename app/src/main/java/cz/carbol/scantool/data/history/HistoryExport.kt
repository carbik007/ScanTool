package cz.carbol.scantool.data.history

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object HistoryExport {
    fun csv(items: List<ScanHistoryEntity>): String = buildString {
        appendLine("id;value;format;scannedAt")
        items.forEach { appendLine("${it.id};\"${it.value.replace("\"", "\"\"")}\";\"${it.format.replace("\"", "\"\"")}\";${it.scannedAt}") }
    }

    fun writeXlsx(items: List<ScanHistoryEntity>, output: OutputStream) {
        ZipOutputStream(output).use { zip ->
            fun entry(name: String, text: String) { zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() }
            entry("[Content_Types].xml", """<?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""")
            entry("_rels/.rels", """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
            entry("xl/workbook.xml", """<?xml version="1.0" encoding="UTF-8"?><workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Historie" sheetId="1" r:id="rId1"/></sheets></workbook>""")
            entry("xl/_rels/workbook.xml.rels", """<?xml version="1.0" encoding="UTF-8"?><Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
            fun esc(v: String) = v.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            val rows = buildString {
                append("<row r=\"1\"><c t=\"inlineStr\"><is><t>Hodnota</t></is></c><c t=\"inlineStr\"><is><t>Formát</t></is></c><c t=\"inlineStr\"><is><t>Čas</t></is></c></row>")
                items.forEachIndexed { i, x -> append("<row r=\"${i+2}\"><c t=\"inlineStr\"><is><t>${esc(x.value)}</t></is></c><c t=\"inlineStr\"><is><t>${esc(x.format)}</t></is></c><c><v>${x.scannedAt}</v></c></row>") }
            }
            entry("xl/worksheets/sheet1.xml", """<?xml version="1.0" encoding="UTF-8"?><worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>$rows</sheetData></worksheet>""")
        }
    }
}
