package com.fieldvision
import org.junit.Assert.assertEquals
import org.junit.Test
class FieldMathTest {
    @Test fun magnitudeUsesAllAxes() { assertEquals(13f, FieldMath.magnitude(3f, 4f, 12f), 0.001f) }
    @Test fun signalIsClamped() {
        assertEquals(-100, FieldMath.clampSignal(-120))
        assertEquals(-42, FieldMath.clampSignal(-42))
        assertEquals(-20, FieldMath.clampSignal(-5))
    }
}
