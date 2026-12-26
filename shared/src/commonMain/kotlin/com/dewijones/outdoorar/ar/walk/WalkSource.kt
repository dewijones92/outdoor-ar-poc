package com.dewijones.outdoorar.ar.walk

sealed interface WalkSource {
    val id: String
    val coversThePhone: Boolean
    val restartsItself: Boolean

    data object WebXr : WalkSource {
        override val id = "webxr"
        override val coversThePhone = true
        override val restartsItself = false
    }

    data object EighthWall : WalkSource {
        override val id = "8th-wall"
        override val coversThePhone = false
        override val restartsItself = true
    }
}
