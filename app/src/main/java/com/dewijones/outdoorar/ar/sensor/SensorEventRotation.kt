package com.dewijones.outdoorar.ar.sensor

import android.hardware.SensorEvent
import com.dewijones.outdoorar.ar.math.SensorWorldRotation
import com.dewijones.outdoorar.ar.math.UnitQuaternion

internal fun SensorEvent.toSensorWorldRotationOrNull(): SensorWorldRotation? {
    if (values.size < 3) return null
    return SensorWorldRotation(
        UnitQuaternion.fromRotationVector(
            rx = values[0],
            ry = values[1],
            rz = values[2],
            rw = if (values.size >= 4) values[3] else null,
        ),
    )
}
