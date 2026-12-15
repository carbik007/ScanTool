package cz.carbol.scantool

import cz.carbol.scantool.ocr.SmartParser
import cz.carbol.scantool.ocr.SmartValueType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartParserTest {
    @Test fun parsesRequestedValueTypes() {
        val values = SmartParser.parse(
            "Contact: info@example.com, +420 777 123 456, www.example.cz, " +
                "SN: AB-12345 and VIN TMBJJ7NE9J0123456",
        )
        assertTrue(values.any { it.type == SmartValueType.EMAIL && it.value == "info@example.com" })
        assertTrue(values.any { it.type == SmartValueType.PHONE && it.value == "+420 777 123 456" })
        assertTrue(values.any { it.type == SmartValueType.WEB && it.value == "www.example.cz" })
        assertTrue(values.any { it.type == SmartValueType.SERIAL && it.value == "AB-12345" })
        assertTrue(values.any { it.type == SmartValueType.VIN && it.value == "TMBJJ7NE9J0123456" })
    }

    @Test fun doesNotReturnEmailDomainAsWeb() {
        val values = SmartParser.parse("info@example.com")
        assertEquals(1, values.size)
        assertEquals(SmartValueType.EMAIL, values.single().type)
        assertFalse(values.any { it.type == SmartValueType.WEB })
    }
}
