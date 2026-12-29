@file:OptIn(ExperimentalJsExport::class)

package com.dewijones.outdoorar.web

import com.dewijones.outdoorar.ar.capture.DiagnosticsFrame
import com.dewijones.outdoorar.ar.capture.WalkTracking
import com.dewijones.outdoorar.ar.geo.CompassPairing
import com.dewijones.outdoorar.ar.geo.CompassTrust
import com.dewijones.outdoorar.ar.geo.GeoFix
import com.dewijones.outdoorar.ar.geo.MagneticDeclination
import com.dewijones.outdoorar.ar.geo.ScenePlacement
import com.dewijones.outdoorar.ar.geo.SurveyOutcome
import com.dewijones.outdoorar.ar.geo.SurveyProblem
import com.dewijones.outdoorar.ar.geo.SurveySession
import com.dewijones.outdoorar.ar.light.LightFollower
import com.dewijones.outdoorar.ar.match.CameraMatcher
import com.dewijones.outdoorar.ar.math.Degrees
import com.dewijones.outdoorar.ar.math.DeviceOrientationMath
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.DisplayRotation
import com.dewijones.outdoorar.ar.math.LensSetup
import com.dewijones.outdoorar.ar.math.LongSideFov
import com.dewijones.outdoorar.ar.math.OrientationHistory
import com.dewijones.outdoorar.ar.math.PictureLens
import com.dewijones.outdoorar.ar.math.PictureMoment
import com.dewijones.outdoorar.ar.math.PictureTiming
import com.dewijones.outdoorar.ar.math.PixelSize
import com.dewijones.outdoorar.ar.math.PreciseDegrees
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.SensorWorldRotation
import com.dewijones.outdoorar.ar.math.SightedPoint
import com.dewijones.outdoorar.ar.math.TrackedPose
import com.dewijones.outdoorar.ar.math.UnitQuaternion
import com.dewijones.outdoorar.ar.math.Vec3
import com.dewijones.outdoorar.ar.math.ViewportCamera
import com.dewijones.outdoorar.ar.math.ViewportPoint
import com.dewijones.outdoorar.ar.math.ViewportRays
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.ArScene
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneJsonCodec
import com.dewijones.outdoorar.ar.scene.mesh.GroundReference
import com.dewijones.outdoorar.ar.scene.mesh.OffScreenIndicators
import com.dewijones.outdoorar.ar.scene.mesh.SceneDraw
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
import com.dewijones.outdoorar.ar.walk.DeviceCamera
import com.dewijones.outdoorar.ar.walk.WalkAction
import com.dewijones.outdoorar.ar.walk.WalkAlignment
import com.dewijones.outdoorar.ar.walk.WalkAround
import com.dewijones.outdoorar.ar.walk.WalkFrame
import com.dewijones.outdoorar.ar.walk.WalkPhase
import com.dewijones.outdoorar.ar.walk.WalkText
import kotlin.js.Date

@JsExport
class WebDraw(
    val meshKey: String,
    val mvpMatrix: FloatArray,
    val modelMatrix: FloatArray,
    val highlight: Float,
    val takesShadow: Boolean,
)

@JsExport
class WebOffScreenIndicator(
    val label: String,
    val screenX: Double,
    val screenY: Double,
    val angleDegrees: Double,
    val isSelected: Boolean,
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
private const val TAP_NO_GROUND = "no-ground"
private const val NANOS_PER_MILLI = 1_000_000.0
private const val GYRO_IS_SILENT_AFTER_MS = 500.0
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
    internal val cameraMatch = CameraMatcher()
    private val pictureTiming = PictureTiming(cameraMatch::delayMs)
    private var drawnOrientation: DisplayAlignedRotation? = null

    internal var viewport = PixelSize(1, 1)
        private set
    private var picture: PixelSize? = null
    private var lensSetup: LensSetup = LensSetup.Off
    private var projection = PictureLens.projection(cameraMatch.state.fov, picture, viewport)

    private var isTouched = false
    private var grabbed: SceneObjectDrag? = null
    private var isDraggingObject = false
    private var survey: ActiveSurvey? = null

    internal var sceneDraws: List<SceneDraw> = emptyList()
        private set

    internal var showsSelection = true

    internal val walk = WalkAround()
    internal val light = LightFollower()

    fun changeCount(): Int = changes

    fun drainLog(): Array<String> = pendingLog.toTypedArray().also { pendingLog.clear() }

    fun resume() = dispatch(ArEngineAction.LifecycleResumed)

    fun pause() {
        changeWalk { walk.putAway() }
        orientations.clear()
        cameraMatch.directionLost()
        isTouched = false
        drawnOrientation = null
        lensSetup = LensSetup.Off
        dispatch(ArEngineAction.LifecyclePaused)
    }

    fun hasOrientation(): Boolean = trackedOrientation != null || walk.view != null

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
        cameraMatch.pictureStarted()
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
        cameraMatch.pictureStopped()
        light.sourceGone()
        fitLens()
    }

    fun lensDegrees(): Double = cameraMatch.state.fov.angle.value.toDouble()

    fun useLensDegrees(degrees: Double): Boolean {
        val fov = LongSideFov.ofOrNull(Degrees(degrees.toFloat())) ?: return false
        cameraMatch.matchedByHand(fov)
        fitLens()
        return true
    }

    fun resetLens() {
        cameraMatch.putBack()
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
        settleCameraMatch(nowMs)
        drawnOrientation =
            pictureTiming.poseTimeMs(nowMs)?.let { orientations.at(toNanos(it)) } ?: trackedOrientation
        val camera = camera()
        val snapshot = state.sceneEditor.toRenderSnapshot()
        sceneDraws = SceneDrawPlan.draws(if (showsSelection) snapshot else snapshot.copy(selectedObjectId = null))
        return sceneDraws
            .map { draw ->
                WebDraw(
                    meshKey = draw.mesh.name,
                    mvpMatrix =
                        when (draw.anchorKind) {
                            AnchorKind.GROUND_6DOF -> camera.worldMvp(draw.modelMatrix)
                            AnchorKind.SKY_DOME_3DOF -> camera.skyMvp(draw.modelMatrix)
                        },
                    modelMatrix = draw.modelMatrix,
                    highlight = draw.highlight,
                    takesShadow = draw.takesShadow,
                )
            }.toTypedArray()
    }

    fun offScreenIndicators(): Array<WebOffScreenIndicator> {
        if (!hasOrientation() || lensSetup.isActive) return emptyArray()
        val snapshot = state.sceneEditor.toRenderSnapshot()
        if (snapshot.objects.isEmpty()) return emptyArray()
        return OffScreenIndicators
            .compute(snapshot, camera())
            .map { indicator ->
                WebOffScreenIndicator(
                    label = indicator.label,
                    screenX = indicator.screenX.toDouble(),
                    screenY = indicator.screenY.toDouble(),
                    angleDegrees = indicator.angleDegrees.toDouble(),
                    isSelected = indicator.isSelected,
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
        val tool = before.activeTool
        if (!mayTouchGround() && tool is SceneTool.Place && tool.assetId.defaultAnchorKind == AnchorKind.GROUND_6DOF) {
            changeWalk { walk.dispatch(WalkAction.PlacedTooEarly) }
            return TAP_NO_GROUND
        }
        val rays = raysAt(x, y) ?: return SceneEdit.NONE.name.lowercase()
        SceneViewportInteractions.handleViewportTap(before, rays, nowMs.toLong(), ::dispatch, ground())
        return SceneEdit.between(before, state.sceneEditor).name.lowercase()
    }

    fun grab(
        x: Double,
        y: Double,
    ): Boolean {
        isTouched = true
        if (lensSetup.isActive || !mayTouchGround()) return false
        grabbed = raysAt(x, y)?.let { SceneViewportInteractions.grabObject(state.sceneEditor, it) }
        isDraggingObject = false
        return grabbed != null
    }

    fun dragTo(
        x: Double,
        y: Double,
        nowMs: Double,
    ) {
        val drag = grabbed?.takeIf { mayTouchGround() } ?: return
        if (!isDraggingObject) {
            isDraggingObject = true
            dispatch(ArEngineAction.SelectObject(drag.objectId))
        }
        val rays = raysAt(x, y) ?: return
        grabbed =
            SceneViewportInteractions.handleObjectDrag(
                state.sceneEditor,
                drag,
                rays,
                nowMs.toLong(),
                ::dispatch,
                ground(),
            )
    }

    fun release() {
        isTouched = false
        letGo()
    }

    private fun letGo() {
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
                if (walk.view == null) {
                    yawNudge = (yawNudge + delta).normalizedSigned()
                    changes++
                }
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
        val pose = surveyPose() ?: return session.isComplete
        val place = geoOriginOrNull(latitude, longitude, altitude, accuracy) ?: return session.isComplete
        session.addFix(
            GeoFix(
                position = place,
                cameraPosition = pose.position,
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
            drawn = walk.view?.pose?.orientation ?: viewOrientation(),
            displayRotation = trackedDisplay,
            yawNudge = yawNudge,
            frameDeltaMs = frameDeltaMs.toFloat(),
            walk = walk.view?.let { if (it.isTracked) WalkTracking.FOUND else WalkTracking.LOST },
        )

    internal fun pictureSummary(nowMs: Double): String = "${pictureTiming.summary(nowMs)} ${cameraMatch.summary()}"

    internal fun pictureMoment(): PictureMoment? = pictureTiming.moment

    internal fun activeScene(): ArScene? = state.sceneEditor.activeScene

    internal fun placement(): ScenePlacement = state.sceneEditor.placement

    internal fun groundFacing(): Degrees = camera().groundFacing()

    internal fun worldMvp(modelMatrix: FloatArray): FloatArray = camera().worldMvp(modelMatrix)

    internal fun skyMvp(modelMatrix: FloatArray): FloatArray = camera().skyMvp(modelMatrix)

    internal fun walkFrame(
        camera: DeviceCamera?,
        nowMs: Double,
    ) = changeWalk {
        val sinceGyroMs = nowMs - trackedAtNanos / NANOS_PER_MILLI
        walk.frame(
            WalkFrame(
                camera = camera,
                lookAround = nudged(trackedOrientation),
                gyro = trackedOrientation?.takeIf { sinceGyroMs <= GYRO_IS_SILENT_AFTER_MS },
                atMs = nowMs,
            ),
        )
        if (walk.view?.isTracked == true) noteSurveyPose()
    }

    internal fun changeWalk(change: () -> Unit) {
        val messageBefore = WalkText.messageFor(walk.phase, walk.source)
        val viewBefore = walk.view
        val turnBefore = walk.lookAroundTurn
        change()
        if (viewBefore == null && walk.view != null) {
            lensSetup = LensSetup.Off
            release()
            dispatch(ArEngineAction.WalkAroundStarted)
        }
        if (viewBefore != null && walk.view == null) {
            yawNudge = turnBefore ?: yawNudge
            drawnOrientation = null
            release()
            dispatch(ArEngineAction.WalkAroundEnded(stoodAt = viewBefore.pose.position))
        }
        if (messageBefore != WalkText.messageFor(walk.phase, walk.source)) changes++
    }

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
                yawNudge = if (walk.view == null) yawNudge else Degrees.ZERO,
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
        val pose = surveyPose() ?: return session.isComplete
        val compassAtNanos = toNanos(timestampMs)
        val poseAtNanos = pose.sensorTimestampNanos ?: return session.isComplete
        if (!CompassPairing.isPaired(compassAtNanos, poseAtNanos)) return session.isComplete
        session.addCompass(
            compass = RotationMath.toDisplayAligned(compass, DisplayRotation.fromDegrees(screenAngle)),
            tracked = pose.orientation,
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
        trackedOrientation?.let {
            orientations.add(it, trackedDisplay, trackedAtNanos)
            cameraMatch.turned(it, trackedDisplay, trackedAtNanos)
        }
        if (walk.view == null) noteSurveyPose()
    }

    private fun noteSurveyPose() {
        state.sceneEditor.survey?.let { request -> sessionFor(request.id)?.poseSeen() }
    }

    private fun surveyPose(): TrackedPose? {
        val walking = walk.view ?: return trackedOrientation?.let { TrackedPose(it, Vec3.ZERO, trackedAtNanos) }
        return walking.pose.takeIf { walking.isTracked }
    }

    private fun fitLens() {
        projection = PictureLens.projection(cameraMatch.state.fov, picture, viewport)
    }

    private fun settleCameraMatch(nowMs: Double) {
        val before = cameraMatch.state.fov
        val isBusy = isTouched || lensSetup.isActive || state.sceneEditor.survey != null || walk.view != null
        cameraMatch.timePassed(nowMs, mayMove = !isBusy)
        if (cameraMatch.state.fov != before) fitLens()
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
        cameraMatch.matchedByHand(next.fov)
        fitLens()
        pendingLog += "dewidebug lens measured lens_deg=${lensDegrees()} picture=$picture viewport=$viewport"
        return TAP_LENS_MEASURED
    }

    private fun viewOrientation(): DisplayAlignedRotation = nudged(drawnOrientation ?: trackedOrientation)

    private fun nudged(orientation: DisplayAlignedRotation?): DisplayAlignedRotation =
        RotationMath.applyYawNudge(orientation ?: uprightFacingNorth, yawNudge)

    private fun camera(): ViewportCamera = walk.view?.camera ?: lookAroundCamera()

    private fun lookAroundCamera(): ViewportCamera {
        val view = RotationMath.toOpenGlViewMatrix(viewOrientation())
        return ViewportCamera(projection = projection, worldView = view, skyView = view)
    }

    private fun ground(): GroundReference = if (walk.view == null) GroundReference.BelowCamera else WalkAlignment.GROUND

    private fun mayTouchGround(): Boolean = walk.view == null || walk.phase is WalkPhase.Walking

    private fun raysAt(
        x: Double,
        y: Double,
    ): ViewportRays? = camera().raysThrough(ViewportPoint(x.toFloat(), y.toFloat(), viewport.width, viewport.height))

    private fun savedScene(id: String): ArScene? = state.sceneEditor.savedScenes.firstOrNull { it.id.value == id }

    private fun dispatch(action: ArEngineAction) {
        val before = state
        state = ArEngineReducer.reduce(before, action)
        if (state.sceneEditor.placement is ScenePlacement.Locating && grabbed != null) letGo()
        pendingLog += ScenePlacementLog.linesFor(before, action, state)
        changes++
    }

    internal fun toNanos(timestampMs: Double): Long = (timestampMs * NANOS_PER_MILLI).toLong()

    private fun ArScene.toFile(): WebSceneFile = WebSceneFile(id = id.value, json = SceneJsonCodec.toJson(this))
}
