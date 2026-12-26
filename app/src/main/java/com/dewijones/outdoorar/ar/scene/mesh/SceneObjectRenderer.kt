package com.dewijones.outdoorar.ar.scene.mesh

import android.opengl.GLES30
import android.opengl.Matrix
import com.dewijones.outdoorar.ar.light.LinearColor
import com.dewijones.outdoorar.ar.light.SceneLight
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.sphere.GlShaderUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.EnumMap

class SceneObjectRenderer(
    private val meshProvider: AssetMeshProvider = ProceduralMeshCatalog,
) {
    private data class GlMeshBuffers(
        val positionBuffer: FloatBuffer,
        val normalBuffer: FloatBuffer,
        val colorBuffer: FloatBuffer,
        val surfaceBuffer: FloatBuffer,
        val vertexCount: Int,
    )

    private var programId: Int = 0
    private var positionHandle: Int = -1
    private var normalHandle: Int = -1
    private var colorHandle: Int = -1
    private var surfaceHandle: Int = -1
    private var mvpMatrixHandle: Int = -1
    private var modelMatrixHandle: Int = -1
    private var highlightHandle: Int = -1

    private val meshBufferCache = EnumMap<AssetId, GlMeshBuffers>(AssetId::class.java)
    private var selectionRingBuffers: GlMeshBuffers? = null

    private val mvMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    fun createOnGlThread() {
        programId = GlShaderUtils.createProgram(SceneObjectShaders.VERTEX, SceneObjectShaders.FRAGMENT)
        positionHandle = GLES30.glGetAttribLocation(programId, SceneObjectShaders.POSITION_ATTRIBUTE)
        normalHandle = GLES30.glGetAttribLocation(programId, SceneObjectShaders.NORMAL_ATTRIBUTE)
        colorHandle = GLES30.glGetAttribLocation(programId, SceneObjectShaders.COLOR_ATTRIBUTE)
        surfaceHandle = GLES30.glGetAttribLocation(programId, SceneObjectShaders.SURFACE_ATTRIBUTE)
        mvpMatrixHandle = GLES30.glGetUniformLocation(programId, SceneObjectShaders.MVP_UNIFORM)
        modelMatrixHandle = GLES30.glGetUniformLocation(programId, SceneObjectShaders.MODEL_UNIFORM)
        highlightHandle = GLES30.glGetUniformLocation(programId, SceneObjectShaders.HIGHLIGHT_UNIFORM)
        selectionRingBuffers = toGlBuffers(ProceduralMeshCatalog.buildSelectionRingMesh())
        useLight(SceneLight.NEUTRAL)
    }

    fun drawScene(
        snapshot: SceneRenderSnapshot,
        worldViewMatrix: FloatArray,
        skyViewMatrix: FloatArray,
        projectionMatrix: FloatArray,
    ) {
        if (programId == 0 || snapshot.objects.isEmpty()) return

        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glUseProgram(programId)

        for (draw in SceneDrawPlan.draws(snapshot, meshProvider)) {
            val buffers =
                when (val mesh = draw.mesh) {
                    is SceneMeshKey.Asset ->
                        meshBufferCache.getOrPut(mesh.assetId) { toGlBuffers(meshProvider.meshFor(mesh.assetId)) }
                    is SceneMeshKey.SelectionRing -> selectionRingBuffers
                } ?: continue
            val activeView =
                when (draw.anchorKind) {
                    AnchorKind.GROUND_6DOF -> worldViewMatrix
                    AnchorKind.SKY_DOME_3DOF -> skyViewMatrix
                }
            Matrix.multiplyMM(mvMatrix, 0, activeView, 0, draw.modelMatrix, 0)
            Matrix.multiplyMM(mvpMatrix, 0, projectionMatrix, 0, mvMatrix, 0)
            drawBuffers(buffers, draw.modelMatrix, draw.highlight)
        }

        GLES30.glDisableVertexAttribArray(positionHandle)
        GLES30.glDisableVertexAttribArray(normalHandle)
        GLES30.glDisableVertexAttribArray(colorHandle)
        GLES30.glDisableVertexAttribArray(surfaceHandle)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
    }

    fun release() {
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
        meshBufferCache.clear()
        selectionRingBuffers = null
    }

    private fun useLight(light: SceneLight) {
        GLES30.glUseProgram(programId)
        val towardsLight = light.towardsLight
        GLES30.glUniform3f(
            GLES30.glGetUniformLocation(programId, LightShaders.TOWARDS_LIGHT_UNIFORM),
            towardsLight.x,
            towardsLight.y,
            towardsLight.z,
        )
        useColor(LightShaders.SUN_COLOR_UNIFORM, light.sun)
        useColor(LightShaders.SKY_COLOR_UNIFORM, light.sky)
        useColor(LightShaders.GROUND_COLOR_UNIFORM, light.ground)
    }

    private fun useColor(
        uniform: String,
        color: LinearColor,
    ) = GLES30.glUniform3f(GLES30.glGetUniformLocation(programId, uniform), color.r, color.g, color.b)

    private fun drawBuffers(
        buffers: GlMeshBuffers,
        modelMatrix: FloatArray,
        highlight: Float,
    ) {
        GLES30.glUniformMatrix4fv(mvpMatrixHandle, 1, false, mvpMatrix, 0)
        GLES30.glUniformMatrix4fv(modelMatrixHandle, 1, false, modelMatrix, 0)
        GLES30.glUniform1f(highlightHandle, highlight)

        buffers.positionBuffer.position(0)
        GLES30.glEnableVertexAttribArray(positionHandle)
        GLES30.glVertexAttribPointer(positionHandle, 3, GLES30.GL_FLOAT, false, 0, buffers.positionBuffer)

        buffers.normalBuffer.position(0)
        GLES30.glEnableVertexAttribArray(normalHandle)
        GLES30.glVertexAttribPointer(normalHandle, 3, GLES30.GL_FLOAT, false, 0, buffers.normalBuffer)

        buffers.colorBuffer.position(0)
        GLES30.glEnableVertexAttribArray(colorHandle)
        GLES30.glVertexAttribPointer(colorHandle, 3, GLES30.GL_FLOAT, false, 0, buffers.colorBuffer)

        buffers.surfaceBuffer.position(0)
        GLES30.glEnableVertexAttribArray(surfaceHandle)
        GLES30.glVertexAttribPointer(surfaceHandle, 4, GLES30.GL_FLOAT, false, 0, buffers.surfaceBuffer)

        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, buffers.vertexCount)
    }

    private fun toGlBuffers(mesh: MeshData): GlMeshBuffers =
        GlMeshBuffers(
            positionBuffer = toFloatBuffer(mesh.positions),
            normalBuffer = toFloatBuffer(mesh.normals),
            colorBuffer = toFloatBuffer(mesh.colors),
            surfaceBuffer = toFloatBuffer(mesh.surfaces),
            vertexCount = mesh.vertexCount,
        )

    private fun toFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
            .apply { position(0) }
}
