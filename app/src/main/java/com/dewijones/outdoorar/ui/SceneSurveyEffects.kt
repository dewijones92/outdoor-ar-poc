package com.dewijones.outdoorar.ui

import android.Manifest
import android.content.Context
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.dewijones.outdoorar.ar.arcore.ArCoreHybridController
import com.dewijones.outdoorar.ar.geo.SurveyRequest
import com.dewijones.outdoorar.ar.geo.TrackingWorld
import com.dewijones.outdoorar.ar.scene.DeviceLocationProvider
import com.dewijones.outdoorar.ar.sensor.GameRotationTracker
import com.dewijones.outdoorar.ar.sensor.SceneSurveyor
import com.dewijones.outdoorar.ar.state.ArEngineAction
import com.dewijones.outdoorar.ar.state.ArEngineState
import com.dewijones.outdoorar.ar.state.ScenePlacementLog

@Composable
fun rememberSceneSurveyor(
    context: Context,
    locationProvider: DeviceLocationProvider,
    rotationTracker: GameRotationTracker,
    arCoreController: ArCoreHybridController,
): SceneSurveyor =
    remember(context, locationProvider, rotationTracker, arCoreController) {
        SceneSurveyor(
            context = context,
            locationProvider = locationProvider,
            displayRotation = rotationTracker::currentDisplayRotation,
            livePose = { world ->
                when (world) {
                    TrackingWorld.GYRO -> rotationTracker.currentPoseOrNull()
                    TrackingWorld.ARCORE -> arCoreController.telemetry.value.livePose
                    TrackingWorld.NONE,
                    TrackingWorld.REPLAY,
                    -> null
                }
            },
        )
    }

@Composable
fun RunSceneSurveyEffect(
    request: SurveyRequest?,
    surveyor: SceneSurveyor,
    rotationTracker: GameRotationTracker,
    dispatch: (ArEngineAction) -> Unit,
) {
    DisposableEffect(request, surveyor, rotationTracker, dispatch) {
        if (request != null && request.world.canBeSurveyed) {
            surveyor.start(request.world) { outcome ->
                dispatch(
                    ArEngineAction.SurveyFinished(
                        surveyId = request.id,
                        outcome = outcome,
                        yawNudge = rotationTracker.currentYawNudge(),
                        updatedAtEpochMs = System.currentTimeMillis(),
                    ),
                )
            }
        }
        onDispose { surveyor.stop() }
    }
}

@Composable
fun rememberPreciseLocationGate(locationProvider: DeviceLocationProvider): (() -> Unit) -> Unit {
    var waiting by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) {
            waiting?.invoke()
            waiting = null
        }
    return { action ->
        if (locationProvider.hasPreciseLocationPermission()) {
            action()
        } else {
            waiting = action
            launcher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }
}

fun logPlacementDecisions(
    before: ArEngineState,
    action: ArEngineAction,
    after: ArEngineState,
) {
    ScenePlacementLog.linesFor(before, action, after).forEach { line -> Log.i(ScenePlacementLog.TAG, line) }
}
