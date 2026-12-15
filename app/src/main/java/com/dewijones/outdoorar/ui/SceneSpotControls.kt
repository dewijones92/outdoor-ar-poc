package com.dewijones.outdoorar.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.dewijones.outdoorar.ar.state.ArEngineState
import com.dewijones.outdoorar.ar.state.SceneMoveDirection
import com.dewijones.outdoorar.ar.state.SceneTool

data class SceneSpotActions(
    val onMove: (SceneMoveDirection) -> Unit,
    val onLocateAgain: () -> Unit,
    val onSaveSpot: () -> Unit,
)

@Composable
fun SceneSpotControls(
    state: ArEngineState,
    actions: SceneSpotActions,
) {
    val editor = state.sceneEditor
    val scene = editor.activeScene ?: return
    if (editor.activeTool !is SceneTool.AlignOrigin) return
    val canSurvey = editor.survey == null && state.trackingWorld.canBeSurveyed

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SceneMoveDirection.entries.forEach { direction ->
                SpotButton(label = moveLabel(direction), enabled = true) { actions.onMove(direction) }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SpotButton(
                label = "Locate again",
                enabled = canSurvey && scene.anchor != null,
                onClick = actions.onLocateAgain,
            )
            SpotButton(
                label = "Save this spot",
                enabled = canSurvey,
                onClick = actions.onSaveSpot,
            )
        }
    }
}

private fun moveLabel(direction: SceneMoveDirection): String =
    when (direction) {
        SceneMoveDirection.LEFT -> "Left"
        SceneMoveDirection.RIGHT -> "Right"
        SceneMoveDirection.NEARER -> "Nearer"
        SceneMoveDirection.FURTHER -> "Further"
    }

@Composable
private fun RowScope.SpotButton(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 4.dp),
        modifier = Modifier.weight(1f),
    ) {
        Text(text = label, maxLines = 1)
    }
}
