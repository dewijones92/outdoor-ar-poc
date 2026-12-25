package com.dewijones.outdoorar.ar.state

enum class SceneEdit {
    NONE,
    PLACED,
    SELECTED,
    DELETED,
    ;

    companion object {
        fun between(
            before: SceneEditorState,
            after: SceneEditorState,
        ): SceneEdit {
            val objectsBefore = before.activeScene?.objects.orEmpty().size
            val objectsAfter = after.activeScene?.objects.orEmpty().size
            return when {
                before.activeScene?.id != after.activeScene?.id -> NONE
                objectsAfter > objectsBefore -> PLACED
                objectsAfter < objectsBefore -> DELETED
                after.selectedObjectId != null && after.selectedObjectId != before.selectedObjectId -> SELECTED
                else -> NONE
            }
        }
    }
}
