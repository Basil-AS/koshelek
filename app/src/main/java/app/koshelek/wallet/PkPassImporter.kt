package app.koshelek.wallet

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipInputStream

internal data class ImportedPkPass(
    val draft: ManualCardDraft,
)

private const val MAX_PKPASS_BYTES = 10 * 1024 * 1024
private const val MAX_PASS_JSON_BYTES = 512 * 1024

internal suspend fun readPkPassFromUri(context: Context, uri: Uri): ImportedPkPass = withContext(Dispatchers.IO) {
    val stream = context.contentResolver.openInputStream(uri)
        ?: throw IllegalArgumentException("Не удалось открыть файл .pkpass")
    stream.use(::parsePkPassStream)
}

internal fun parsePkPassStream(input: InputStream): ImportedPkPass {
    val passJsonBytes = readPassJsonFromZip(input)
        ?: throw IllegalArgumentException("В файле .pkpass не найден pass.json")
    val jsonText = passJsonBytes.toString(Charsets.UTF_8)
    val root = SimpleJsonParser(jsonText).parseObject()
        ?: throw IllegalArgumentException("Некорректная структура pass.json")

    val barcodeObject = extractFirstBarcode(root)
        ?: throw IllegalArgumentException("В файле .pkpass нет поддерживаемого штрихкода")
    val rawFormat = barcodeObject["format"] as? String
        ?: throw IllegalArgumentException("В штрихкоде .pkpass отсутствует формат")
    val format = mapPkPassFormat(rawFormat)
        ?: throw IllegalArgumentException("Формат штрихкода $rawFormat не поддерживается")
    val message = (barcodeObject["message"] as? String)?.takeIf(String::isNotEmpty)
        ?: throw IllegalArgumentException("В штрихкоде .pkpass отсутствует значение")

    val orgName = (root["organizationName"] as? String)?.trim().orEmpty()
    val description = (root["description"] as? String)?.trim().orEmpty()
    val logoText = (root["logoText"] as? String)?.trim().orEmpty()
    val brand = sequenceOf(orgName, logoText, description)
        .mapNotNull(RetailerBrand::matchByQuery)
        .firstOrNull()
    val name = sequenceOf(orgName, logoText, description, brand?.label.orEmpty(), "Карта")
        .firstOrNull(String::isNotBlank)
        .orEmpty()
        .take(ManualCardRepository.MAX_NAME_LENGTH)

    val altText = (barcodeObject["altText"] as? String)?.trim().orEmpty()
    val serial = (root["serialNumber"] as? String)?.trim().orEmpty()
    val note = buildString {
        if (altText.isNotEmpty() && altText != message) append(altText)
        if (serial.isNotEmpty() && serial != message && serial != altText) {
            if (isNotEmpty()) append(" · ")
            append(serial)
        }
    }.take(500)

    val colorArgb = (root["backgroundColor"] as? String)?.let(::parseCssRgbColor)

    return ImportedPkPass(
        draft = ManualCardDraft(
            name = name,
            format = format,
            value = message,
            retailerId = brand?.id,
            note = note,
            colorArgb = colorArgb,
        ),
    )
}

private fun readPassJsonFromZip(input: InputStream): ByteArray? {
    val limited = LimitedInputStream(input, MAX_PKPASS_BYTES)
    ZipInputStream(limited).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            if (!entry.isDirectory && entry.name.equals("pass.json", ignoreCase = true)) {
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4_096)
                var total = 0
                while (true) {
                    val count = zip.read(buf)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_PASS_JSON_BYTES) { "Файл pass.json слишком большой" }
                    out.write(buf, 0, count)
                }
                return out.toByteArray()
            }
            zip.closeEntry()
        }
    }
    return null
}

@Suppress("UNCHECKED_CAST")
private fun extractFirstBarcode(root: Map<String, Any?>): Map<String, Any?>? {
    val barcodes = root["barcodes"] as? List<*>
    barcodes?.forEach { entry ->
        val obj = entry as? Map<String, Any?> ?: return@forEach
        val fmt = obj["format"] as? String
        if (fmt != null && mapPkPassFormat(fmt) != null && !(obj["message"] as? String).isNullOrEmpty()) {
            return obj
        }
    }
    return root["barcode"] as? Map<String, Any?>
}

private fun mapPkPassFormat(pkFormat: String): CardFormat? = when (pkFormat) {
    "PKBarcodeFormatQR" -> CardFormat.QR_CODE
    "PKBarcodeFormatPDF417" -> CardFormat.PDF_417
    "PKBarcodeFormatAztec" -> CardFormat.AZTEC
    "PKBarcodeFormatCode128" -> CardFormat.CODE_128
    else -> null
}

internal fun parseCssRgbColor(raw: String): Long? {
    val match = Regex("^rgb\\(\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})\\s*\\)$", RegexOption.IGNORE_CASE)
        .matchEntire(raw.trim()) ?: return null
    val (r, g, b) = match.destructured
    val red = r.toIntOrNull()?.takeIf { it in 0..255 } ?: return null
    val green = g.toIntOrNull()?.takeIf { it in 0..255 } ?: return null
    val blue = b.toIntOrNull()?.takeIf { it in 0..255 } ?: return null
    return (0xFFL shl 24) or (red.toLong() shl 16) or (green.toLong() shl 8) or blue.toLong()
}

private class LimitedInputStream(
    private val delegate: InputStream,
    private val maxBytes: Int,
) : InputStream() {
    private var readBytes = 0

    override fun read(): Int {
        val next = delegate.read()
        if (next != -1) {
            readBytes++
            require(readBytes <= maxBytes) { "Файл .pkpass слишком большой" }
        }
        return next
    }

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        val count = delegate.read(b, off, len)
        if (count > 0) {
            readBytes += count
            require(readBytes <= maxBytes) { "Файл .pkpass слишком большой" }
        }
        return count
    }
}

/** Minimal dependency-free RFC 8259 JSON parser so unit tests run on pure JVM without org.json stubs. */
private class SimpleJsonParser(private val text: String) {
    private var pos = 0

    fun parseObject(): Map<String, Any?>? {
        skipWs()
        if (pos >= text.length || text[pos] != '{') return null
        return parseObj()
    }

    private fun parseValue(): Any? {
        skipWs()
        if (pos >= text.length) throw IllegalArgumentException("Unexpected end of JSON")
        return when (text[pos]) {
            '{' -> parseObj()
            '[' -> parseArr()
            '"' -> parseStr()
            't' -> expectLiteral("true", true)
            'f' -> expectLiteral("false", false)
            'n' -> expectLiteral("null", null)
            else -> parseNum()
        }
    }

    private fun parseObj(): Map<String, Any?> {
        pos++ // '{'
        val map = linkedMapOf<String, Any?>()
        skipWs()
        if (pos < text.length && text[pos] == '}') {
            pos++
            return map
        }
        while (true) {
            skipWs()
            if (pos >= text.length || text[pos] != '"') throw IllegalArgumentException("Expected JSON object key")
            val key = parseStr()
            skipWs()
            if (pos >= text.length || text[pos] != ':') throw IllegalArgumentException("Expected ':' in JSON object")
            pos++
            map[key] = parseValue()
            skipWs()
            if (pos >= text.length) throw IllegalArgumentException("Unterminated JSON object")
            when (text[pos++]) {
                ',' -> continue
                '}' -> return map
                else -> throw IllegalArgumentException("Expected ',' or '}' in JSON object")
            }
        }
    }

    private fun parseArr(): List<Any?> {
        pos++ // '['
        val list = mutableListOf<Any?>()
        skipWs()
        if (pos < text.length && text[pos] == ']') {
            pos++
            return list
        }
        while (true) {
            list.add(parseValue())
            skipWs()
            if (pos >= text.length) throw IllegalArgumentException("Unterminated JSON array")
            when (text[pos++]) {
                ',' -> continue
                ']' -> return list
                else -> throw IllegalArgumentException("Expected ',' or ']' in JSON array")
            }
        }
    }

    private fun parseStr(): String {
        pos++ // '"'
        val sb = StringBuilder()
        while (pos < text.length) {
            val ch = text[pos++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (pos >= text.length) throw IllegalArgumentException("Unterminated escape in JSON string")
                    when (val esc = text[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            require(pos + 4 <= text.length) { "Invalid unicode escape in JSON" }
                            val code = text.substring(pos, pos + 4).toInt(16)
                            sb.append(code.toChar())
                            pos += 4
                        }
                        else -> throw IllegalArgumentException("Unknown escape in JSON: \\$esc")
                    }
                }
                else -> sb.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated JSON string")
    }

    private fun expectLiteral(literal: String, value: Any?): Any? {
        require(text.startsWith(literal, pos)) { "Invalid JSON literal" }
        pos += literal.length
        return value
    }

    private fun parseNum(): Number {
        val start = pos
        if (pos < text.length && text[pos] == '-') pos++
        while (pos < text.length && text[pos] in '0'..'9') pos++
        var isFloat = false
        if (pos < text.length && text[pos] == '.') {
            isFloat = true
            pos++
            while (pos < text.length && text[pos] in '0'..'9') pos++
        }
        if (pos < text.length && (text[pos] == 'e' || text[pos] == 'E')) {
            isFloat = true
            pos++
            if (pos < text.length && (text[pos] == '+' || text[pos] == '-')) pos++
            while (pos < text.length && text[pos] in '0'..'9') pos++
        }
        val slice = text.substring(start, pos)
        require(slice.isNotEmpty() && slice != "-") { "Invalid JSON number" }
        return if (isFloat) slice.toDouble() else slice.toLong()
    }

    private fun skipWs() {
        while (pos < text.length && text[pos] in " \t\r\n") pos++
    }
}
