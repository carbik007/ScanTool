package cz.carbol.scantool.ocr

enum class SmartValueType { EMAIL, PHONE, WEB, SERIAL, VIN }

data class SmartValue(val type: SmartValueType, val value: String)

/** Extracts actionable values from OCR text without any network access. */
object SmartParser {
    private val email = Regex("(?i)(?<![\\w.+-])[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}(?![\\w.-])")
    private val web = Regex("(?i)(?<![@\\w])(?:https?://|www\\.)?[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+(?:/[A-Z0-9._~:/?#\\[\\]@!$&'()*+,;=%-]*)?")
    private val phone = Regex("(?<![\\w+])(?:\\+?\\d[\\d ().-]{5,}\\d)(?!\\w)")
    private val vin = Regex("(?i)(?<![A-Z0-9])[A-HJ-NPR-Z0-9]{17}(?![A-Z0-9])")
    private val serial = Regex(
        "(?i)\\b(?:S\\s*/\\s*N|SN|SERIAL(?:\\s*(?:NO|NUMBER|ČÍSLO))?|P\\s*/\\s*N|PN|SKU|MODEL|PRODUCT(?:\\s*(?:NO|NUMBER|CODE))?|KÓD|CODE)\\s*[:#.-]?\\s*([A-Z0-9][A-Z0-9._/-]{2,})",
    )

    fun parse(text: String): List<SmartValue> {
        if (text.isBlank()) return emptyList()
        val found = mutableListOf<Pair<IntRange, SmartValue>>()

        email.findAll(text).forEach { found += it.range to SmartValue(SmartValueType.EMAIL, it.value) }
        vin.findAll(text).forEach { found += it.range to SmartValue(SmartValueType.VIN, it.value.uppercase()) }
        serial.findAll(text).forEach { match ->
            val value = match.groupValues[1].trim().trimEnd('.', ',', ';', ':')
            if (value.length >= 3) found += match.groups[1]!!.range to SmartValue(SmartValueType.SERIAL, value)
        }
        phone.findAll(text).forEach { match ->
            val digits = match.value.count(Char::isDigit)
            if (digits in 7..15) found += match.range to SmartValue(SmartValueType.PHONE, match.value.trim())
        }
        web.findAll(text).forEach { match ->
            val overlapsEmail = found.any { (range, value) ->
                value.type == SmartValueType.EMAIL && rangesOverlap(range, match.range)
            }
            if (!overlapsEmail) found += match.range to SmartValue(SmartValueType.WEB, match.value.trimEnd('.', ',', ';', ':'))
        }

        return found
            .sortedBy { it.first.first }
            .map { it.second }
            .distinctBy { it.type to it.value.lowercase() }
    }

    private fun rangesOverlap(first: IntRange, second: IntRange): Boolean =
        first.first <= second.last && second.first <= first.last
}
