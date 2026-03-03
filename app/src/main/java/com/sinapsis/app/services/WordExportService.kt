package com.sinapsis.app.services

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class WordExportService(private val context: Context) {

    suspend fun exportToWord(title: String, notes: String): File = withContext(Dispatchers.IO) {
        val exportDir = File(context.cacheDir, "exports")
        if (!exportDir.exists()) exportDir.mkdirs()

        val sanitizedTitle = title.replace(Regex("[^a-zA-Z0-9áéíóúñÁÉÍÓÚÑ\\s]"), "").take(50)
        val file = File(exportDir, "${sanitizedTitle}_apuntes.docx")

        val htmlContent = markdownToHtml(notes)
        createDocx(file, title, htmlContent)
        file
    }

    fun shareFile(file: File) {
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Compartir apuntes").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    private fun createDocx(outputFile: File, title: String, htmlContent: String) {
        ZipOutputStream(FileOutputStream(outputFile)).use { zip ->
            // [Content_Types].xml
            zip.putNextEntry(ZipEntry("[Content_Types].xml"))
            zip.write(contentTypesXml().toByteArray())
            zip.closeEntry()

            // _rels/.rels
            zip.putNextEntry(ZipEntry("_rels/.rels"))
            zip.write(relsXml().toByteArray())
            zip.closeEntry()

            // word/_rels/document.xml.rels
            zip.putNextEntry(ZipEntry("word/_rels/document.xml.rels"))
            zip.write(documentRelsXml().toByteArray())
            zip.closeEntry()

            // word/styles.xml
            zip.putNextEntry(ZipEntry("word/styles.xml"))
            zip.write(stylesXml().toByteArray())
            zip.closeEntry()

            // word/document.xml
            zip.putNextEntry(ZipEntry("word/document.xml"))
            zip.write(documentXml(title, htmlContent).toByteArray())
            zip.closeEntry()
        }
    }

    private fun markdownToHtml(markdown: String): String {
        var html = markdown
        // Headers
        html = html.replace(Regex("^### (.+)$", RegexOption.MULTILINE), "<h3>$1</h3>")
        html = html.replace(Regex("^## (.+)$", RegexOption.MULTILINE), "<h2>$1</h2>")
        html = html.replace(Regex("^# (.+)$", RegexOption.MULTILINE), "<h1>$1</h1>")
        // Bold
        html = html.replace(Regex("\\*\\*(.+?)\\*\\*"), "<b>$1</b>")
        // Italic
        html = html.replace(Regex("\\*(.+?)\\*"), "<i>$1</i>")
        // List items
        html = html.replace(Regex("^- (.+)$", RegexOption.MULTILINE), "<li>$1</li>")
        html = html.replace(Regex("^\\d+\\. (.+)$", RegexOption.MULTILINE), "<li>$1</li>")
        return html
    }

    private fun contentTypesXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""

    private fun relsXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""

    private fun documentRelsXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun stylesXml() = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:style w:type="paragraph" w:default="1" w:styleId="Normal">
    <w:name w:val="Normal"/>
    <w:rPr><w:sz w:val="24"/><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading1">
    <w:name w:val="heading 1"/>
    <w:pPr><w:spacing w:before="360" w:after="120"/></w:pPr>
    <w:rPr><w:b/><w:sz w:val="36"/><w:color w:val="6C63FF"/><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading2">
    <w:name w:val="heading 2"/>
    <w:pPr><w:spacing w:before="240" w:after="80"/></w:pPr>
    <w:rPr><w:b/><w:sz w:val="30"/><w:color w:val="6C63FF"/><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Heading3">
    <w:name w:val="heading 3"/>
    <w:pPr><w:spacing w:before="200" w:after="60"/></w:pPr>
    <w:rPr><w:b/><w:sz w:val="26"/><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/></w:rPr>
  </w:style>
  <w:style w:type="paragraph" w:styleId="Subtitle">
    <w:name w:val="Subtitle"/>
    <w:rPr><w:i/><w:sz w:val="22"/><w:color w:val="888888"/><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/></w:rPr>
  </w:style>
</w:styles>"""

    private fun documentXml(title: String, htmlContent: String): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
<w:body>""")

        // Title
        sb.append("""<w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>${escapeXml(title)}</w:t></w:r></w:p>""")
        // Subtitle
        sb.append("""<w:p><w:pPr><w:pStyle w:val="Subtitle"/></w:pPr><w:r><w:t>Apuntes generados por Sinapsis</w:t></w:r></w:p>""")

        // Parse HTML content to OOXML paragraphs
        val lines = htmlContent.split("\n")
        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue

            when {
                trimmed.startsWith("<h1>") -> {
                    val text = trimmed.removePrefix("<h1>").removeSuffix("</h1>")
                    sb.append("""<w:p><w:pPr><w:pStyle w:val="Heading1"/></w:pPr><w:r><w:t>${escapeXml(cleanHtml(text))}</w:t></w:r></w:p>""")
                }
                trimmed.startsWith("<h2>") -> {
                    val text = trimmed.removePrefix("<h2>").removeSuffix("</h2>")
                    sb.append("""<w:p><w:pPr><w:pStyle w:val="Heading2"/></w:pPr><w:r><w:t>${escapeXml(cleanHtml(text))}</w:t></w:r></w:p>""")
                }
                trimmed.startsWith("<h3>") -> {
                    val text = trimmed.removePrefix("<h3>").removeSuffix("</h3>")
                    sb.append("""<w:p><w:pPr><w:pStyle w:val="Heading3"/></w:pPr><w:r><w:t>${escapeXml(cleanHtml(text))}</w:t></w:r></w:p>""")
                }
                trimmed.startsWith("<li>") -> {
                    val text = trimmed.removePrefix("<li>").removeSuffix("</li>")
                    sb.append("""<w:p><w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr>""")
                    appendFormattedRuns(sb, text)
                    sb.append("</w:p>")
                }
                else -> {
                    sb.append("<w:p>")
                    appendFormattedRuns(sb, trimmed)
                    sb.append("</w:p>")
                }
            }
        }

        sb.append("</w:body></w:document>")
        return sb.toString()
    }

    private fun appendFormattedRuns(sb: StringBuilder, text: String) {
        var remaining = text
        while (remaining.isNotEmpty()) {
            val boldStart = remaining.indexOf("<b>")
            val italicStart = remaining.indexOf("<i>")

            if (boldStart == -1 && italicStart == -1) {
                sb.append("""<w:r><w:t xml:space="preserve">${escapeXml(cleanHtml(remaining))}</w:t></w:r>""")
                break
            }

            val nextTag = when {
                boldStart == -1 -> italicStart
                italicStart == -1 -> boldStart
                else -> minOf(boldStart, italicStart)
            }

            if (nextTag > 0) {
                sb.append("""<w:r><w:t xml:space="preserve">${escapeXml(cleanHtml(remaining.substring(0, nextTag)))}</w:t></w:r>""")
            }

            if (nextTag == boldStart) {
                val endTag = remaining.indexOf("</b>", boldStart)
                if (endTag != -1) {
                    val content = remaining.substring(boldStart + 3, endTag)
                    sb.append("""<w:r><w:rPr><w:b/></w:rPr><w:t xml:space="preserve">${escapeXml(cleanHtml(content))}</w:t></w:r>""")
                    remaining = remaining.substring(endTag + 4)
                } else {
                    sb.append("""<w:r><w:t xml:space="preserve">${escapeXml(cleanHtml(remaining.substring(nextTag)))}</w:t></w:r>""")
                    break
                }
            } else {
                val endTag = remaining.indexOf("</i>", italicStart)
                if (endTag != -1) {
                    val content = remaining.substring(italicStart + 3, endTag)
                    sb.append("""<w:r><w:rPr><w:i/></w:rPr><w:t xml:space="preserve">${escapeXml(cleanHtml(content))}</w:t></w:r>""")
                    remaining = remaining.substring(endTag + 4)
                } else {
                    sb.append("""<w:r><w:t xml:space="preserve">${escapeXml(cleanHtml(remaining.substring(nextTag)))}</w:t></w:r>""")
                    break
                }
            }
        }
    }

    private fun escapeXml(text: String): String {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
            .replace("\"", "&quot;").replace("'", "&apos;")
    }

    private fun cleanHtml(text: String): String {
        return text.replace(Regex("<[^>]+>"), "")
    }
}
