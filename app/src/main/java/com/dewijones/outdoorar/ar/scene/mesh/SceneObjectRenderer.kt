package com.dewijones.outdoorar.ar.scene.mesh

import android.opengl.GLES30
import android.opengl.Matrix
import com.dewijones.outdoorar.ar.scene.AnchorKind
import com.dewijones.outdoorar.ar.scene.AssetId
import com.dewijones.outdoorar.ar.scene.PlacedObject
import com.dewijones.outdoorar.ar.scene.PlacedObjectId
import com.dewijones.outdoorar.ar.scene.SceneTransform
import com.dewijones.outdoorar.ar.sphere.GlShaderUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.EnumMap

data class SceneRenderSnapshot(
    val objects: List<PlacedObject> = emptyList(),
    val selectedObjectId: PlacedObjectId? = null,
    val transform: SceneTransform = SceneTransform(),
)

class SceneObjectRenderer(
    private val meshProvider: AssetMeshProvider = ProceduralMeshCatalog,
) {
    private data class GlMeshBuffers(
        val positionBuffer: FloatBuffer,
        val normalBuffer: FloatBuffer,
        val colorBuffer: FloatBuffer,
        val vertexCount: Int,
        val boundingRadius: Float,
    )

    private var programId: Int = 0
    private var positionHandle: Int = -1
    private var normalHandle: Int = -1
    private var colorHandle: Int = -1
    private var mvpMatrixHandle: Int = -1
    private var modelMatrixHandle: Int = -1
    private var highlightHandle: Int = -1

    private val meshBufferCache = EnumMap<AssetId, GlMeshBuffers>(AssetId::class.java)
    private var selectionRingBuffers: GlMeshBuffers? = null

    private val modelMatrix = FloatArray(16)
    private val mvMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    fun createOnGlThread() {
        programId = GlShaderUtils.createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        positionHandle = GLES30.glGetAttribLocation(programId, "aPosition")
        normalHandle = GLES30.glGetAttribLocation(programId, "aNormal")
        colorHandle = GLES30.glGetAttribLocation(programId, "aColor")
        mvpMatrixHandle = GLES30.glGetUniformLocation(programId, "uMvpMatrix")
        modelMatrixHandle = GLES30.glGetUniformLocation(programId, "uModelMatrix")
        highlightHandle = GLES30.glGetUniformLocation(programId, "uHighlight")
        selectionRingBuffers = toGlBuffers(ProceduralMeshCatalog.buildSelectionRingMesh())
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

        for (obj in snapshot.objects) {
            val buffers = meshBufferCache.getOrPut(obj.assetId) { toGlBuffers(meshProvider.meshFor(obj.assetId)) }
            val activeView =
                when (obj.anchorKind) {
                    AnchorKind.GROUND_6DOF -> worldViewMatrix
                    AnchorKind.SKY_DOME_3DOF -> skyViewMatrix
                }
            val isSelected = obj.id == snapshot.selectedObjectId

            buildObjectModelMatrix(obj, snapshot.transform)
            Matrix.multiplyMM(mvMatrix, 0, activeView, 0, modelMatrix, 0)
            Matrix.multiplyMM(mvpMatrix, 0, projectionMatrix, 0, mvMatrix, 0)

            drawBuffers(buffers, highlight = if (isSelected) 0.22f else 0f)

            if (isSelected) {
                selectionRingBuffers?.let { ring ->
                    val ringScale = (buffers.boundingRadius * obj.scale.value).coerceIn(0.4f, 4.0f)
                    buildRingModelMatrix(obj, snapshot.transform, ringScale)
                    Matrix.multiplyMM(mvMatrix, 0, activeView, 0, modelMatrix, 0)
                    Matrix.multiplyMM(mvpMatrix, 0, projectionMatrix, 0, mvMatrix, 0)
                    drawBuffers(ring, highlight = 0.35f)
                }
            }
        }

        GLES30.glDisableVertexAttribArray(positionHandle)
        GLES30.glDisableVertexAttribArray(normalHandle)
        GLES30.glDisableVertexAttribArray(colorHandle)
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

    private fun buildObjectModelMatrix(
        obj: PlacedObject,
        transform: SceneTransform,
    ) {
        standAtWorldPosition(obj, transform)
        Matrix.rotateM(modelMatrix, 0, -obj.yaw.value, 0f, 1f, 0f)
        val s = obj.scale.value
        Matrix.scaleM(modelMatrix, 0, s, s, s)
    }

    private fun buildRingModelMatrix(
        obj: PlacedObject,
        transform: SceneTransform,
        ringScale: Float,
    ) {
        standAtWorldPosition(obj, transform)
        Matrix.scaleM(modelMatrix, 0, ringScale, 1f, ringScale)
    }

    private fun standAtWorldPosition(
        obj: PlacedObject,
        transform: SceneTransform,
    ) {
        val world = transform.toWorld(obj.position, obj.anchorKind)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, world.x, world.y, world.z)
        Matrix.rotateM(modelMatrix, 0, -transform.headingFor(obj.anchorKind).value, 0f, 1f, 0f)
    }

    private fun drawBuffers(
        buffers: GlMeshBuffers,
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

        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, buffers.vertexCount)
    }

    private fun toGlBuffers(mesh: MeshData): GlMeshBuffers =
        GlMeshBuffers(
            positionBuffer = toFloatBuffer(mesh.positions),
            normalBuffer = toFloatBuffer(mesh.normals),
            colorBuffer = toFloatBuffer(mesh.colors),
            vertexCount = mesh.vertexCount,
            boundingRadius = mesh.boundingRadius,
        )

    private fun toFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()
            .put(data)
            .apply { position(0) }

    companion object {
        private const val VERTEX_SHADER = """#version 300 es
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;
            in vec3 aPosition;
            in vec3 aNormal;
            in vec3 aColor;
            out vec3 vNormal;
            out vec3 vColor;
            void main() {
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
                vNormal = mat3(uModelMatrix) * aNormal;
                vColor = aColor;
            }
        """

        private const val FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            uniform float uHighlight;
            in vec3 vNormal;
            in vec3 vColor;
            out vec4 fragColor;
            void main() {
                vec3 n = normalize(vNormal);
                vec3 sunDir = normalize(vec3(0.45, 0.85, 0.35));
                float diffuse = max(dot(n, sunDir), 0.0);
                float light = 0.42 + 0.58 * diffuse;
                vec3 lit = clamp(vColor * light + vec3(uHighlight, uHighlight * 0.85, 0.0), 0.0, 1.0);
                fragColor = vec4(lit, 1.0);
            }
        """
    }
}
