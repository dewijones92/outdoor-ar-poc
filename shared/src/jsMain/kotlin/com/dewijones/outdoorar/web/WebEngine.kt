@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.capture.DiagnosticsFrame
import com.dewijones.outdoorar.ar.geo.CompassPairing
import com.dewijones.outdoorar.ar.geo.CompassTrust
import com.dewijones.outdoorar.ar.geo.GeoFix
import com.dewijones.outdoorar.ar.geo.MagneticDeclination
import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.geo.SurveyOutcome
import com.dewijones.outdoorar.ar.geo.SurveyProblem
import com.dewijones.outdoorar.ar.geo.SurveySession
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DeviceOrientationMath
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.LensSetup
import com.dewijones.outdoorar.ar.math.LongSideFov
import com.dewijones.outdoorar.ar.math.Mat4
import com.dewijones.outdoorar.ar.math.OrientationHistory
import com.dewijones.outdoorar.ar.math.PictureLens
import com.dewijones.outdoorar.ar.math.PictureTiming
import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.SensorWorldRotation
import com.dewijones.outdoorar.ar.math.SightedPoint
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportCamera
import com.dewijones.outdoorar.ar.math.ViewportPoint
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneJsonCodec
import com.dewijones.outdoorar.ar.scene.mesh.SceneDrawPlan
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectDrag
import com.dewijones.outdoorar.ar.state.ArEngineAction
import com.dewijones.outdoorar.ar.state.ArEngineReducer
import com.dewijones.outdoorar.ar.state.ArEngineState
import com.dewijones.outdoorar.ar.state.SceneEdit
import com.dewijones.outdoorar.ar.state.SceneMoveDirection
import com.dewijones.outdoorar.ar.state.ScenePlacementLog
import com.dewijones.outdoorar.ar.state.ScenePlacementText
import com.dewijones.outdoorar.ar.state.SceneTool
import com.dewijones.outdoorar.ar.state.SceneViewportInteractions
import kotlin.js.Date

@JsExport
class WebDraw(
    val meshKey: String,
    val mvpMatrix: FloatArray,
    val modelMatrix: FloatArray,
    val highlight: Float,
)

@JsExport
class WebSceneSummary(
    val id: String,
    val name: String,
    val objectCount: Int,
    val isActive: Boolean,
    val summary: String,
)

@JsExport
class WebSceneFile(
    val id: String,
    val json: String,
)

@JsExport
class WebEditorView(
    val sceneName: String?,
    val status: String?,
    val banner: String?,
    val tool: String,
    val selectedObjectName: String?,
    val canSurvey: Boolean,
    val canLocateAgain: Boolean,
)

private const val TOOL_INSPECT = "inspect"
private const val TOOL_PLACE = "place"
private const val TOOL_ALIGN = "align"
private const val PROBLEM_PERMISSION = "PermissionMissing"
private const val PROBLEM_LOCATION_OFF = "LocationOff"
private const val PROBLEM_NO_COMPASS = "NoCompass"
private const val TAP_LENS_POINT = "lens-point"
private const val TAP_LENS_MEASURED = "lens-measured"
private const val NANOS_PER_MILLI = 1_000_000.0
private val UPRIGHT_BETA = PreciseDegrees(90.0)
private val LEVEL = PreciseDegrees(0.0)

private val uprightFacingNorth: DisplayAlignedRotation =
    RotationMath.toDisplayAligned(
        DeviceOrientationMath.fromEuler(alpha = LEVEL, beta = UPRIGHT_BETA, gamma = LEVEL),
        DisplayRotation.ROTATION_0,
    )

private class ActiveSurvey(
    val id: Int,
    val session: SurveySession,
)

private fun decimalYearNow(): Double {
    val now = Date(Date.now())
    val yearStart = Date.UTC(now.getUTCFullYear(), 0)
    val nextYearStart = Date.UTC(now.getUTCFullYear() + 1, 0)
    return now.getUTCFullYear() + (now.getTime() - yearStart) / (nextYearStart - yearStart)
}

@JsExport
@Suppress("TooManyFunctions")
class WebEngine {
    private var state = ArEngineState()
    private var changes = 0
    private val pendingLog = mutableListOf<String>()

    private var trackedOrientation: DisplayAlignedRotation? = null
    private var trackedDisplay = DisplayRotation.ROTATION_0
    private var trackedAtNanos = 0L
    private var yawNudge = Degrees.ZERO

    private val orientations = OrientationHistory()
    private val pictureTiming = PictureTiming()
    private var drawnOrientation: DisplayAlignedRotation? = null

    private var viewport = PixelSize(1, 1)
    private var picture: PixelSize? = null
    private var lens = LongSideFov.PIXEL_7
    private var lensSetup: LensSetup = LensSetup.Off
    private var projection = PictureLens.projection(lens, picture, viewport)

    private var grabbed: SceneObjectDrag? = null
    private var isDraggingObject = false
    private var survey: ActiveSurvey? = null

    fun changeCount(): Int = changes

    fun drainLog(): Array<String> = pendingLog.toTypedArray().also { pendingLog.clear() }

    fun resume() = dispatch(ArEngineAction.LifecycleResumed)

    fun pause() {
        orientations.clear()
        drawnOrientation = null
        lensSetup = LensSetup.Off
        dispatch(ArEngineAction.LifecyclePaused)
    }

    fun hasOrientation(): Boolean = trackedOrientation != null

    fun updateOrientationQuaternion(
        x: Double,
        y: Double,
        z: Double,
        w: Double,
        screenAngle: Int,
        timestampMs: Double,
    ) {
        val quaternion =
            UnitQuaternion.fromComponentsOrNull(x.toFloat(), y.toFloat(), z.toFloat(), w.toFloat()) ?: return
        track(SensorWorldRotation(quaternion), screenAngle, timestampMs)
    }

    fun updateOrientationEuler(
        alpha: Double,
        beta: Double,
        gamma: Double,
        screenAngle: Int,
        timestampMs: Double,
    ) {
        if (!alpha.isFinite() || !beta.isFinite() || !gamma.isFinite()) return
        track(
            DeviceOrientationMath.fromEuler(PreciseDegrees(alpha), PreciseDegrees(beta), PreciseDegrees(gamma)),
            screenAngle,
            timestampMs,
        )
    }

    fun resize(
        width: Int,
        height: Int,
    ) {
        viewport = PixelSize(width.coerceAtLeast(1), height.coerceAtLeast(1))
        fitLens()
    }

    fun pictureStarted(
        width: Int,
        height: Int,
    ) {
        picture = PixelSize.ofOrNull(width, height)
        pictureTiming.pictureStarted()
        fitLens()
    }

    fun pictureShown(
        width: Int,
        height: Int,
        capturedAtMs: Double,
        shownAtMs: Double,
    ) {
        pictureTiming.frameShown(capturedAtMs.takeUnless { it.isNaN() }, shownAtMs)
        val size = PixelSize.ofOrNull(width, height)
        if (size == picture) return
        picture = size
        fitLens()
    }

    fun pictureStopped() {
        picture = null
        pictureTiming.pictureStopped()
        fitLens()
    }

    fun lensDegrees(): Double = lens.angle.value.toDouble()

    fun useLensDegrees(degrees: Double): Boolean {
        lens = LongSideFov.ofOrNull(Degrees(degrees.toFloat())) ?: return false
        fitLens()
        return true
    }

    fun resetLens() {
        lens = LongSideFov.PIXEL_7
        fitLens()
    }

    fun startLensSetup() {
        lensSetup = LensSetup.AwaitingFirstTap()
        release()
        changes++
    }

    fun cancelLensSetup() {
        lensSetup = LensSetup.Off
        changes++
    }

    fun lensPrompt(): String? = lensSetup.prompt

    fun draws(nowMs: Double): Array<WebDraw> {
        drawnOrientation =
            pictureTiming.poseTimeMs(nowMs)?.let { orientations.at(toNanos(it)) } ?: trackedOrientation
        val view = viewMatrix()
        return SceneDrawPlan.draws(state.sceneEditor.toRenderSnapshot())
            .map { draw ->
                WebDraw(
                    meshKey = draw.mesh.name,
                    mvpMatrix = Mat4.multiply(projection, Mat4.multiply(view, draw.modelMatrix)),
                    modelMatrix = draw.modelMatrix,
                    highlight = draw.highlight,
                )
            }.toTypedArray()
    }

    fun tap(
        x: Double,
        y: Double,
        nowMs: Double,
    ): String {
        if (lensSetup.isActive) return sightForLens(x, y)
        val before = state.sceneEditor
        val rays = raysAt(x, y) ?: return SceneEdit.NONE.name.lowercase()
        SceneViewportInteractions.handleViewportTap(before, rays, nowMs.toLong(), ::dispatch)
        return SceneEdit.between(before, state.sceneEditor).name.lowercase()
    }

    fun grab(
        x: Double,
        y: Double,
    ): Boolean {
        if (lensSetup.isActive) return false
        grabbed = raysAt(x, y)?.let { SceneViewportInteractions.grabObject(state.sceneEditor, it) }
        isDraggingObject = false
        return grabbed != null
    }

    fun dragTo(
        x: Double,
        y: Double,
        nowMs: Double,
    ) {
        val drag = grabbed ?: return
        if (!isDraggingObject) {
            isDraggingObject = true
            dispatch(ArEngineAction.SelectObject(drag.objectId))
        }
        val rays = raysAt(x, y) ?: return
        grabbed = SceneViewportInteractions.handleObjectDrag(state.sceneEditor, drag, rays, nowMs.toLong(), ::dispatch)
    }

    fun release() {
        grabbed = null
        isDraggingObject = false
    }

    fun dragSideways(
        devicePixels: Double,
        nowMs: Double,
    ) {
        if (lensSetup.isActive) return
        SceneViewportInteractions.handleHorizontalDrag(
            dragAmountPx = devicePixels.toFloat(),
            degreesPerPixel = SceneViewportInteractions.YAW_NUDGE_DEGREES_PER_PIXEL,
            activeTool = state.sceneEditor.activeTool,
            nowEpochMs = nowMs.toLong(),
            onYawNudge = { delta ->
                yawNudge = (yawNudge + delta).normalizedSigned()
                changes++
            },
            dispatch = ::dispatch,
        )
    }

    fun loadScenes(jsonFiles: Array<String>): Int {
        val scenes =
            jsonFiles
                .mapNotNull { json -> runCatching { SceneJsonCodec.parseJson(json) }.getOrNull() }
                .sortedByDescending { it.updatedAtEpochMs }
        dispatch(ArEngineAction.ScenesLoaded(scenes))
        return scenes.size
    }

    fun scenes(): Array<WebSceneSummary> {
        val activeId = state.sceneEditor.activeScene?.id
        return state.sceneEditor.savedScenes
            .map { scene ->
                WebSceneSummary(
                    id = scene.id.value,
                    name = scene.name,
                    objectCount = scene.objects.size,
                    isActive = scene.id == activeId,
                    summary = ScenePlacementText.sceneSummary(scene, here = null),
                )
            }.toTypedArray()
    }

    fun createScene(
        name: String,
        nowMs: Double,
    ): WebSceneFile {
        val scene = ArScene.create(name = name, nowEpochMs = nowMs.toLong())
        dispatch(ArEngineAction.SceneCreated(scene))
        return scene.toFile()
    }

    fun openScene(id: String): Boolean {
        val scene = savedScene(id) ?: return false
        dispatch(ArEngineAction.OpenScene(scene))
        return true
    }

    fun closeScene() = dispatch(ArEngineAction.CloseScene)

    fun activeSceneFile(): WebSceneFile? = state.sceneEditor.activeScene?.toFile()

    fun renamedSceneFile(
        id: String,
        newName: String,
        nowMs: Double,
    ): WebSceneFile? {
        val source = state.sceneEditor.activeScene?.takeIf { it.id.value == id } ?: savedScene(id) ?: return null
        val renamed = source.renamed(newName, nowMs.toLong())
        dispatch(ArEngineAction.SceneRenamed(renamed))
        return renamed.toFile()
    }

    fun duplicatedSceneFile(
        id: String,
        nowMs: Double,
    ): WebSceneFile? = savedScene(id)?.duplicated(nowMs.toLong())?.toFile()

    fun startPlacing(assetId: String) {
        val asset = AssetId.entries.firstOrNull { it.name == assetId } ?: return
        dispatch(ArEngineAction.SetSceneTool(SceneTool.Place(asset)))
    }

    fun toggleAlign() = SceneViewportInteractions.toggleAlignTool(state.sceneEditor.activeTool, ::dispatch)

    fun moveScene(direction: String) {
        val move = SceneMoveDirection.entries.firstOrNull { it.name == direction } ?: return
        SceneViewportInteractions.moveScene(move, camera(), ::dispatch)
    }

    fun locateAgain() = dispatch(ArEngineAction.LocateScene)

    fun saveSpot() = dispatch(ArEngineAction.SaveSceneSpot)

    fun duplicateSelected(nowMs: Double) =
        dispatch(ArEngineAction.DuplicateSelectedObject(PlacedObjectId.random(), nowMs.toLong()))

    fun deleteSelected(nowMs: Double) = dispatch(ArEngineAction.DeleteSelectedObject(nowMs.toLong()))

    fun clearSelection() = dispatch(ArEngineAction.SelectObject(null))

    fun view(): WebEditorView {
        val editor = state.sceneEditor
        val canSurvey = editor.activeScene != null && editor.survey == null && state.trackingWorld.canBeSurveyed
        return WebEditorView(
            sceneName = editor.activeScene?.name,
            status = ScenePlacementText.statusFor(editor),
            banner = state.bannerMessage,
            tool =
                when (editor.activeTool) {
                    is SceneTool.Inspect -> TOOL_INSPECT
                    is SceneTool.Place -> TOOL_PLACE
                    is SceneTool.AlignOrigin -> TOOL_ALIGN
                },
            selectedObjectName = editor.selectedObject?.assetId?.displayName,
            canSurvey = canSurvey,
            canLocateAgain = canSurvey && editor.activeScene?.anchor != null,
        )
    }

    fun surveyId(): Int {
        val request = state.sceneEditor.survey ?: return 0
        return if (request.world.canBeSurveyed) request.id else 0
    }

    fun surveyCompassEuler(
        surveyId: Int,
        alpha: Double,
        beta: Double,
        gamma: Double,
        screenAngle: Int,
        timestampMs: Double,
        headingAccuracy: Double,
    ): Boolean {
        if (!alpha.isFinite() || !beta.isFinite() || !gamma.isFinite()) return false
        val compass =
            DeviceOrientationMath.fromEuler(PreciseDegrees(alpha), PreciseDegrees(beta), PreciseDegrees(gamma))
        return addCompass(surveyId, compass, screenAngle, timestampMs, headingAccuracy)
    }

    fun surveyCompassHeading(
        surveyId: Int,
        magneticHeading: Double,
        beta: Double,
        gamma: Double,
        screenAngle: Int,
        timestampMs: Double,
        headingAccuracy: Double,
    ): Boolean {
        if (!magneticHeading.isFinite() || !beta.isFinite() || !gamma.isFinite()) return false
        val compass =
            DeviceOrientationMath.fromCompassHeading(
                magneticHeading = PreciseDegrees(magneticHeading),
                beta = PreciseDegrees(beta),
                gamma = PreciseDegrees(gamma),
            )
        return addCompass(surveyId, compass, screenAngle, timestampMs, headingAccuracy)
    }

    fun surveyFix(
        surveyId: Int,
        latitude: Double,
        longitude: Double,
        altitude: Double,
        accuracy: Double,
        measuredAtMs: Double,
        nowMs: Double,
    ): Boolean {
        val session = sessionFor(surveyId) ?: return false
        if (trackedOrientation == null) return session.isComplete
        val place = geoOriginOrNull(latitude, longitude, altitude, accuracy) ?: return session.isComplete
        session.addFix(
            GeoFix(
                position = place,
                cameraPosition = Vec3.ZERO,
                measuredAtMillis = measuredAtMs.toLong(),
                ageMillis = (nowMs - measuredAtMs).toLong().coerceAtLeast(0L),
            ),
        )
        return session.isComplete
    }

    fun finishSurvey(
        surveyId: Int,
        nowMs: Double,
    ) {
        if (!isCurrentSurvey(surveyId, "finish")) return
        val session = sessionFor(surveyId) ?: SurveySession()
        finishWith(
            surveyId,
            session.outcome { origin -> MagneticDeclination.at(origin, decimalYearNow()) },
            nowMs,
        )
    }

    fun failSurvey(
        surveyId: Int,
        problem: String,
        nowMs: Double,
    ) {
        if (!isCurrentSurvey(surveyId, "fail $problem")) return
        val reason =
            when (problem) {
                PROBLEM_PERMISSION -> SurveyProblem.PermissionMissing
                PROBLEM_LOCATION_OFF -> SurveyProblem.LocationOff
                PROBLEM_NO_COMPASS -> SurveyProblem.NoCompass
                else -> SurveyProblem.NotTracking
            }
        finishWith(surveyId, SurveyOutcome.Failed(reason), nowMs)
    }

    internal fun diagnosticsFrame(
        nowMs: Double,
        frameDeltaMs: Double,
    ): DiagnosticsFrame =
        DiagnosticsFrame(
            atMs = nowMs,
            sensorMs = trackedAtNanos / NANOS_PER_MILLI,
            hasMotion = trackedOrientation != null,
            live = trackedOrientation ?: uprightFacingNorth,
            drawn = viewOrientation(),
            displayRotation = trackedDisplay,
            yawNudge = yawNudge,
            frameDeltaMs = frameDeltaMs.toFloat(),
        )

    internal fun pictureSummary(nowMs: Double): String = pictureTiming.summary(nowMs)

    internal fun activeScene(): ArScene? = state.sceneEditor.activeScene

    internal fun groundFacing(): Degrees = camera().groundFacing()

    internal fun skyMvp(modelMatrix: FloatArray): FloatArray =
        Mat4.multiply(projection, Mat4.multiply(viewMatrix(), modelMatrix))

    private fun isCurrentSurvey(
        surveyId: Int,
        what: String,
    ): Boolean {
        val currentId = state.sceneEditor.survey?.id
        if (currentId == surveyId) return true
        pendingLog += "survey $surveyId $what ignored: current request is ${currentId ?: "none"}"
        return false
    }

    private fun finishWith(
        surveyId: Int,
        outcome: SurveyOutcome,
        nowMs: Double,
    ) {
        survey = null
        dispatch(
            ArEngineAction.SurveyFinished(
                surveyId = surveyId,
                outcome = outcome,
                yawNudge = yawNudge,
                updatedAtEpochMs = nowMs.toLong(),
            ),
        )
    }

    private fun addCompass(
        surveyId: Int,
        compass: SensorWorldRotation,
        screenAngle: Int,
        timestampMs: Double,
        headingAccuracy: Double,
    ): Boolean {
        val session = sessionFor(surveyId) ?: return false
        val tracked = trackedOrientation ?: return session.isComplete
        val compassAtNanos = toNanos(timestampMs)
        if (!CompassPairing.isPaired(compassAtNanos, trackedAtNanos)) return session.isComplete
        session.addCompass(
            compass = RotationMath.toDisplayAligned(compass, DisplayRotation.fromDegrees(screenAngle)),
            tracked = tracked,
            trust = CompassTrust.fromHeadingAccuracy(headingAccuracy.takeUnless { it.isNaN() }?.let(::PreciseDegrees)),
            timestampNanos = compassAtNanos,
        )
        return session.isComplete
    }

    private fun sessionFor(surveyId: Int): SurveySession? {
        val request = state.sceneEditor.survey?.takeIf { it.id == surveyId && it.world.canBeSurveyed } ?: return null
        val current = survey
        if (current != null && current.id == request.id) return current.session
        return SurveySession().also { survey = ActiveSurvey(request.id, it) }
    }

    private fun track(
        rotation: SensorWorldRotation,
        screenAngle: Int,
        timestampMs: Double,
    ) {
        trackedDisplay = DisplayRotation.fromDegrees(screenAngle)
        trackedOrientation = RotationMath.toDisplayAligned(rotation, trackedDisplay)
        trackedAtNanos = toNanos(timestampMs)
        trackedOrientation?.let { orientations.add(it, trackedDisplay, trackedAtNanos) }
        state.sceneEditor.survey?.let { request -> sessionFor(request.id)?.poseSeen() }
    }

    private fun fitLens() {
        projection = PictureLens.projection(lens, picture, viewport)
    }

    private fun sightForLens(
        x: Double,
        y: Double,
    ): String {
        val point = ViewportPoint(x.toFloat(), y.toFloat(), viewport.width, viewport.height)
        val next = lensSetup.tapped(SightedPoint(viewOrientation(), point, picture))
        lensSetup = next
        changes++
        pendingLog += "dewidebug lens tap next=${next::class.simpleName} lens_deg=${lensDegrees()}"
        if (next !is LensSetup.Done) return TAP_LENS_POINT
        lens = next.fov
        fitLens()
        pendingLog += "dewidebug lens measured lens_deg=${lensDegrees()} picture=$picture viewport=$viewport"
        return TAP_LENS_MEASURED
    }

    private fun viewOrientation(): DisplayAlignedRotation =
        RotationMath.applyYawNudge(drawnOrientation ?: trackedOrientation ?: uprightFacingNorth, yawNudge)

    private fun viewMatrix(): FloatArray = RotationMath.toOpenGlViewMatrix(viewOrientation())

    private fun camera(): ViewportCamera {
        val view = viewMatrix()
        return ViewportCamera(projection = projection, worldView = view, skyView = view)
    }

    private fun raysAt(
        x: Double,
        y: Double,
    ): ViewportRays? = camera().raysThrough(ViewportPoint(x.toFloat(), y.toFloat(), viewport.width, viewport.height))

    private fun savedScene(id: String): ArScene? = state.sceneEditor.savedScenes.firstOrNull { it.id.value == id }

    private fun dispatch(action: ArEngineAction) {
        val before = state
        state = ArEngineReducer.reduce(before, action)
        if (state.sceneEditor.placement is ScenePlacement.Locating && grabbed != null) release()
        pendingLog += ScenePlacementLog.linesFor(before, action, state)
        changes++
    }

    private fun toNanos(timestampMs: Double): Long = (timestampMs * NANOS_PER_MILLI).toLong()

    private fun ArScene.toFile(): WebSceneFile = WebSceneFile(id = id.value, json = SceneJsonCodec.toJson(this))
}
