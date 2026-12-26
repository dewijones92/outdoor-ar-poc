@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.scene.mesh.ShadowPlan
import com.dewijones.outdoorar.ar.scene.mesh.ShadowShaders
import com.dewijones.outdoorar.ar.scene.mesh.ShadowedGround

@JsExport
class WebShadowCaster(
    val meshKey: String,
    val clipFromMesh: FloatArray,
)

@JsExport
class WebShadowGround(
    val mvpMatrix: FloatArray,
    val modelMatrix: FloatArray,
    val contactPlaces: FloatArray,
    val contactSizes: FloatArray,
    val contactCount: Int,
)

@JsExport
class WebShadows(
    val version: Int,
    val mapSize: Int,
    val metersPerTexel: Float,
    val textureFromWorld: FloatArray,
    val darkness: Float,
    val casters: Array<WebShadowCaster>,
    val grounds: Array<WebShadowGround>,
)

@JsExport
class WebShadowShaders {
    val mapVertex: String = ShadowShaders.MAP_VERTEX
    val mapFragment: String = ShadowShaders.MAP_FRAGMENT
    val groundVertex: String = ShadowShaders.GROUND_VERTEX
    val groundFragment: String = ShadowShaders.GROUND_FRAGMENT
    val map: String = ShadowShaders.MAP_UNIFORM
    val fromWorld: String = ShadowShaders.FROM_WORLD_UNIFORM
    val texelMeters: String = ShadowShaders.TEXEL_UNIFORM
    val takesShadow: String = ShadowShaders.TAKES_SHADOW_UNIFORM
    val darkness: String = ShadowShaders.DARKNESS_UNIFORM
    val contactPlaces: String = ShadowShaders.CONTACT_PLACE_UNIFORM
    val contactSizes: String = ShadowShaders.CONTACT_SIZE_UNIFORM
    val contactCount: String = ShadowShaders.CONTACT_COUNT_UNIFORM
}

internal fun ShadowPlan.toWebShadows(
    version: Int,
    darkness: Float,
    worldMvp: (FloatArray) -> FloatArray,
): WebShadows =
    WebShadows(
        version = version,
        mapSize = mapSize,
        metersPerTexel = metersPerTexel,
        textureFromWorld = textureFromWorld,
        darkness = darkness,
        casters = casters.map { WebShadowCaster(it.mesh.name, it.clipFromMesh) }.toTypedArray(),
        grounds = grounds.map { it.toWebGround(worldMvp) }.toTypedArray(),
    )

private fun ShadowedGround.toWebGround(worldMvp: (FloatArray) -> FloatArray): WebShadowGround =
    WebShadowGround(
        mvpMatrix = worldMvp(modelMatrix),
        modelMatrix = modelMatrix,
        contactPlaces =
            contacts.flatMap { listOf(it.centerX, it.centerZ, it.cosine, it.sine) }.toFloatArray(),
        contactSizes = contacts.flatMap { listOf(it.halfX, it.halfZ, it.softness) }.toFloatArray(),
        contactCount = contacts.size,
    )
