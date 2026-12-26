@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.scene.mesh.RealDepthShaders
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectShaders
import com.dewijones.outdoorar.ar.scene.mesh.ShadowShaders
import com.dewijones.outdoorar.ar.walk.RealThings
import com.dewijones.outdoorar.ar.walk.RealThingsAction
import com.dewijones.outdoorar.ar.walk.RealThingsReducer
import com.dewijones.outdoorar.ar.walk.RealThingsText

@JsExport
class WebRealDepthShaders {
    val fragment: String = SceneObjectShaders.FRAGMENT_BEHIND_REAL_THINGS
    val groundFragment: String = ShadowShaders.GROUND_FRAGMENT_BEHIND_REAL_THINGS
    val realDepthUniform: String = RealDepthShaders.REAL_DEPTH_UNIFORM
    val depthFromViewUniform: String = RealDepthShaders.DEPTH_FROM_VIEW_UNIFORM
    val viewportUniform: String = RealDepthShaders.VIEWPORT_UNIFORM
    val metersPerUnitUniform: String = RealDepthShaders.METERS_PER_UNIT_UNIFORM
}

@JsExport
class WebRealThings {
    private var state: RealThings = RealThings.NotMeasured()

    fun walkStarted() = dispatch(RealThingsAction.WALK_STARTED)

    fun depthSeen() = dispatch(RealThingsAction.DEPTH_SEEN)

    fun switched() = dispatch(RealThingsAction.SWITCHED)

    fun areMeasured(): Boolean = state is RealThings.Measured

    fun hideObjects(): Boolean = state.hideObjects

    fun shouldBeMeasured(): Boolean = state.shouldBeMeasured

    fun switchLabel(): String = RealThingsText.switchLabel(state)

    private fun dispatch(action: RealThingsAction) {
        state = RealThingsReducer.reduce(state, action)
    }
}
