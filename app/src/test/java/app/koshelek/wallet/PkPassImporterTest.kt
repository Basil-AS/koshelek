package app.koshelek.wallet

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class PkPassImporterTest {
    @Test
    fun parsesBarcodesArrayWithBrandColorAndNote() {
        val json = """
            {
              "organizationName": "Магнит",
              "description": "Карта лояльности",
              "serialNumber": "SN-77",
              "backgroundColor": "rgb(223, 0, 36)",
              "barcodes": [
                {
                  "format": "PKBarcodeFormatQR",
                  "message": "000123456-MAGNIT",
                  "altText": "0001 2345"
                }
              ]
            }
        """.trimIndent()

        val imported = parsePkPassStream(zipOf("pass.json" to json)).draft
        assertEquals("Магнит", imported.name)
        assertEquals(CardFormat.QR_CODE, imported.format)
        assertEquals("000123456-MAGNIT", imported.value)
        assertEquals(RetailerBrand.MAGNIT.id, imported.retailerId)
        assertEquals(0xFFDF0024, imported.colorArgb)
        assertEquals("0001 2345 · SN-77", imported.note)
    }

    @Test
    fun parsesLegacyBarcodeObjectForAztecPdf417AndCode128() {
        val cases = listOf(
            "PKBarcodeFormatAztec" to CardFormat.AZTEC,
            "PKBarcodeFormatPDF417" to CardFormat.PDF_417,
            "PKBarcodeFormatCode128" to CardFormat.CODE_128,
        )
        cases.forEach { (pkFmt, expected) ->
            val json = """
                {
                  "logoText": "My Store",
                  "barcode": { "format": "$pkFmt", "message": "PASS-123" }
                }
            """.trimIndent()
            val draft = parsePkPassStream(zipOf("pass.json" to json)).draft
            assertEquals(expected, draft.format)
            assertEquals("PASS-123", draft.value)
            assertEquals("My Store", draft.name)
            assertNull(draft.retailerId)
        }
    }

    @Test
    fun rejectsArchiveWithoutPassJsonOrUnsupportedBarcode() {
        assertFailsWith<IllegalArgumentException> {
            parsePkPassStream(zipOf("other.txt" to "hello"))
        }
        assertFailsWith<IllegalArgumentException> {
            parsePkPassStream(zipOf("pass.json" to """{"organizationName":"X","barcodes":[]}"""))
        }
    }

    @Test
    fun parsesCssRgbSafely() {
        assertEquals(0xFF17634F, parseCssRgbColor("rgb(23, 99, 79)"))
        assertNull(parseCssRgbColor("rgb(300, 0, 0)"))
        assertNull(parseCssRgbColor("#17634F"))
    }

    private fun zipOf(vararg entries: Pair<String, String>): ByteArrayInputStream {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return ByteArrayInputStream(out.toByteArray())
    }
}
