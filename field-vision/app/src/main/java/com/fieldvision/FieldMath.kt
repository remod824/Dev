package com.fieldvision
import kotlin.math.sqrt
object FieldMath {
    fun magnitude(x: Float, y: Float, z: Float): Float = sqrt(x*x + y*y + z*z)
    fun clampSignal(dbm: Int): Int = dbm.coerceIn(-100, -20)
}
