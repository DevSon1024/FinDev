package com.exiahuang.filehub

import org.json.JSONObject
import java.io.File
import android.util.Base64

object PreviewHelper {
    private fun java.io.InputStream.readNBytesCompat(len: Int): ByteArray {
        return try {
            readNBytes(len)
        } catch (e: Throwable) {
            val bytes = ByteArray(len)
            var read = 0
            while (read < len) {
                val n = read(bytes, read, len - read)
                if (n < 0) break
                read += n
            }
            if (read == len) bytes else bytes.copyOf(read)
        }
    }

    private val TEXT_EXTS = setOf(
        "txt","md","json","js","ts","py","java","kt","xml","html","css","yaml","yml",
        "sh","bat","ini","cfg","log","csv","tsv","sql","rs","go","rb","php","swift"
    )
    private val BINARY_EXTS = setOf("pdf","png","jpg","jpeg","gif","webp","bmp","xlsx","xls")
    private val STREAM_EXTS = setOf("mp4","mp3","wav","ogg","webm","mkv","avi","mov","flac","aac","m4a","mid","midi")
    // Office Open XML formats readable as ZIP
    private val OOXML_EXTS = setOf("pptx","docx","doc","ppt")
    private const val MAX_TEXT = 256 * 1024L
    private const val MAX_BINARY = 20 * 1024 * 1024L  // 20 MB for images/pdf only
    private const val MAX_XLSX = 5 * 1024 * 1024L     // 5 MB for xlsx (XLSX.read is memory-intensive)

    fun getPreview(path: String, xlsxMaxMb: Int = 5): JSONObject {
        val file = File(path)
        if (!file.exists() || !file.canRead()) {
            return JSONObject().put("success", false).put("error", "File not found or not readable")
        }
        val ext = file.extension.lowercase()
        return try {
            when {
                TEXT_EXTS.contains(ext) || (file.length() < MAX_TEXT && isProbablyText(file)) -> {
                    val bytes = file.inputStream().use { it.readNBytesCompat(MAX_TEXT.toInt().coerceAtMost(file.length().toInt())) }
                    val charset = detectCharset(bytes)
                    val text = String(bytes, charset)
                    val truncated = file.length() > MAX_TEXT
                    JSONObject().put("success", true).put("data", text)
                        .put("ext", ".$ext").put("contentEncoding", "utf8")
                        .put("charset", charset.name())
                        .put("truncated", truncated)
                }
                BINARY_EXTS.contains(ext) -> {
                    val maxSize = if (ext == "xlsx" || ext == "xls") xlsxMaxMb * 1024 * 1024L else MAX_BINARY
                    if (file.length() > maxSize) {
                        JSONObject().put("success", false)
                            .put("error", "File too large (${file.length() / 1024 / 1024} MB, max ${maxSize / 1024 / 1024} MB)")
                    } else {
                        val bytes = file.readBytes()
                        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                        JSONObject().put("success", true).put("data", b64)
                            .put("ext", ".$ext").put("contentEncoding", "base64")
                    }
                }
                STREAM_EXTS.contains(ext) -> {
                    // Video/audio: too large to base64 in memory, use streaming endpoint instead
                    JSONObject().put("success", true).put("data", "")
                        .put("ext", ".$ext").put("contentEncoding", "stream")
                        .put("streamUrl", "/api/file-stream?path=${java.net.URLEncoder.encode(path, "UTF-8")}")
                }
                OOXML_EXTS.contains(ext) -> extractOoxmlText(file, ext)
                else -> JSONObject().put("success", false).put("error", "Preview not supported for this file type").put("ext", ".$ext")
            }
        } catch (e: Throwable) {
            val msg = e.message ?: "Unknown error (${e.javaClass.simpleName})"
            android.util.Log.e("PreviewHelper", "Error getting preview for $path: $msg", e)
            JSONObject().put("success", false).put("error", msg)
        }
    }

    private fun extractOoxmlText(file: File, ext: String): JSONObject {
        val isPpt = ext == "pptx" || ext == "ppt"
        val sb = StringBuilder()
        try {
            java.util.zip.ZipFile(file).use { zip ->
                val entries = zip.entries().toList()
                    .filter { e ->
                        if (isPpt) e.name.matches(Regex("ppt/slides/slide[0-9]+\\.xml"))
                        else e.name == "word/document.xml"
                    }
                    .sortedBy { it.name }
                for ((slideIdx, entry) in entries.withIndex()) {
                    if (isPpt && slideIdx > 0) sb.append("\u0000SLIDE\u0000")
                    else if (isPpt) sb.append("\u0000SLIDE\u0000")
                    // Stream-parse XML to extract text runs — avoids loading full XML into memory
                    val parser = android.util.Xml.newPullParser()
                    parser.setInput(zip.getInputStream(entry).bufferedReader())
                    var inTextRun = false
                    var eventType = parser.eventType
                    while (eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                        when (eventType) {
                            org.xmlpull.v1.XmlPullParser.START_TAG -> {
                                val tag = parser.name
                                val prefix = parser.prefix
                                inTextRun = tag == "t" && (prefix == "w" || prefix == "a")
                                // w:br = line break, w:p start = new paragraph
                                if (tag == "br" && prefix == "w") sb.append('\n')
                            }
                            org.xmlpull.v1.XmlPullParser.TEXT -> {
                                if (inTextRun) {
                                    val t = parser.text
                                    if (t != null) sb.append(t)
                                }
                            }
                            org.xmlpull.v1.XmlPullParser.END_TAG -> {
                                val tag = parser.name
                                val prefix = parser.prefix
                                if (inTextRun) inTextRun = false
                                // End of paragraph = newline
                                if (tag == "p" && (prefix == "w" || prefix == "a")) sb.append('\n')
                            }
                        }
                        eventType = parser.next()
                    }
                    if (slideIdx < entries.size - 1) sb.append("\n")
                }
            }
        } catch (_: Exception) {
            return JSONObject().put("success", false).put("error", "Failed to parse Office file")
        }
        return JSONObject().put("success", true).put("data", sb.toString())
            .put("ext", ".$ext").put("contentEncoding", "utf8")
    }

    private fun isProbablyText(file: File): Boolean {
        val sample = file.inputStream().use { it.readNBytesCompat(512) }
        return sample.none { it == 0.toByte() }
    }

    private fun detectCharset(bytes: ByteArray): java.nio.charset.Charset {
        // 1. BOM detection
        if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte())
            return Charsets.UTF_8
        if (bytes.size >= 2) {
            if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) return Charsets.UTF_16LE
            if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) return Charsets.UTF_16BE
        }

        // 2. Try strict UTF-8
        val sample = bytes.take(8192).toByteArray()
        if (isValidUtf8(sample)) return Charsets.UTF_8

        // 3. juniversalchardet — supports GBK, Shift-JIS, EUC-JP, CP1252, etc.
        try {
            val detector = org.mozilla.universalchardet.UniversalDetector(null)
            detector.handleData(sample, 0, sample.size)
            detector.dataEnd()
            val detected = detector.detectedCharset
            detector.reset()
            if (detected != null) return java.nio.charset.Charset.forName(detected)
        } catch (_: Exception) {}

        // 4. Fallback
        return Charsets.UTF_8
    }

    private fun isValidUtf8(bytes: ByteArray): Boolean {
        var i = 0
        while (i < bytes.size) {
            val b = bytes[i].toInt() and 0xFF
            val extra = when {
                b and 0x80 == 0 -> 0
                b and 0xE0 == 0xC0 -> 1
                b and 0xF0 == 0xE0 -> 2
                b and 0xF8 == 0xF0 -> 3
                else -> return false
            }
            if (i + extra >= bytes.size && extra > 0) return false
            repeat(extra) { j ->
                if (bytes[i + 1 + j].toInt() and 0xC0 != 0x80) return false
            }
            i += extra + 1
        }
        return true
    }
}
