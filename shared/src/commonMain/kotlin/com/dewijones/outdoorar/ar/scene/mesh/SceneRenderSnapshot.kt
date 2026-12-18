package com.dewijones.outdoorar.ar.scene.mesh

import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneTransform

data class SceneRenderSnapshot(
    val objects: List<PlacedObject> = emptyList(),
    val selectedObjectId: PlacedObjectId? = null,
    val transform: SceneTransform = SceneTransform(),
)
