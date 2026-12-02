package app.koshelek.retail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class X5DeviceIdEncoderTest {
    @Test
    fun encodesStableDeviceIdAsRandomizedLowercaseHex() {
        val deviceId = "123e4567-e89b-12d3-a456-426614174000"

        val first = X5DeviceIdEncoder.encode(deviceId)
        val second = X5DeviceIdEncoder.encode(deviceId)

        assertEquals(128, first.length)
        assertEquals(true, first.matches(Regex("[0-9a-f]{128}")))
        assertNotEquals(first, second)
    }

    @Test
    fun rejectsBlankDeviceId() {
        assertThrows(IllegalArgumentException::class.java) {
            X5DeviceIdEncoder.encode(" ")
        }
    }
}
