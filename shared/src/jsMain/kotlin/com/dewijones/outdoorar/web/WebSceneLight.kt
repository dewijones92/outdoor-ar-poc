@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.light.LightSource
import com.dewijones.outdoorar.ar.light.LinearColor
import com.dewijones.outdoorar.ar.light.PhoneLight
import com.dewijones.outdoorar.ar.light.PictureLight
import com.dewijones.outdoorar.ar.light.SceneLight
import com.dewijones.outdoorar.ar.light.SceneSun
import com.dewijones.outdoorar.ar.scene.mesh.LightShaders
import com.dewijones.outdoorar.ar.scene.mesh.ShadowFollower
import kotlin.js.Date

private const val COLOURS = 3

@JsExport
class WebLight(
    val towardsLight: FloatArray,
    val sun: FloatArray,
    val sky: FloatArray,
    val ground: FloatArray,
)

@JsExport
class WebLightUniforms {
    val towardsLight: String = LightShaders.TOWARDS_LIGHT_UNIFORM
    val sun: String = LightShaders.SUN_COLOR_UNIFORM
    val sky: String = LightShaders.SKY_COLOR_UNIFORM
    val ground: String = LightShaders.GROUND_COLOR_UNIFORM
}

@JsExport
class WebSceneLight(private val engine: WebEngine) {
    private val sun = SceneSun()
    private val shadowFollower = ShadowFollower()
    private var latest = SceneLight.NEUTRAL

    fun wantsPicture(nowMs: Double): Boolean = engine.light.wantsPicture(nowMs)

    fun picture(
        colours: ByteArray,
        nowMs: Double,
    ) = engine.light.estimated(LightSource.CAMERA, PictureLight.estimate(colours), nowMs)

    fun wantsPhoneLight(nowMs: Double): Boolean = engine.light.wantsPhoneLight(nowMs)

    fun phoneLight(
        around: FloatArray,
        strongest: FloatArray,
        nowMs: Double,
    ) {
        if (around.size < COLOURS || strongest.size < COLOURS) return
        engine.light.estimated(LightSource.PHONE, PhoneLight.estimate(around.toLight(), strongest.toLight()), nowMs)
    }

    fun phoneLightGone() = engine.light.sourceGone()

    fun drainNews(): Array<String> = engine.light.drainNews().toTypedArray()

    fun at(nowMs: Double): WebLight {
        engine.light.timePassed(nowMs)
        latest =
            SceneLight.of(
                towardsSun = sun.towardsSun(engine.activeScene()?.anchor, engine.placement(), Date.now()),
                estimate = engine.light.state.shown,
            )
        return latest.toWebLight()
    }

    fun shadows(): WebShadows? {
        val plan = shadowFollower.planFor(engine.sceneDraws, latest) ?: return null
        return plan.toWebShadows(shadowFollower.version, latest.shadowDarkness, engine::worldMvp)
    }

    private fun FloatArray.toLight(): LinearColor = LinearColor(this[0], this[1], this[2])
}

@JsExport
fun assetPictureLight(): WebLight = SceneLight.PICTURE.toWebLight()

private fun SceneLight.toWebLight(): WebLight =
    WebLight(
        towardsLight = floatArrayOf(towardsLight.x, towardsLight.y, towardsLight.z),
        sun = sun.toFloatArray(),
        sky = sky.toFloatArray(),
        ground = ground.toFloatArray(),
    )
