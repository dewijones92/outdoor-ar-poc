package com.dewijones.outdoorar.ar.sphere

import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.dewijones.outdoorar.ar.math.DisplayAlignedRotation
import com.dewijones.outdoorar.ar.math.Opacity
import com.dewijones.outdoorar.ar.math.RotationMath
import com.dewijones.outdoorar.ar.math.ViewportCamera
import com.dewijones.outdoorar.ar.scene.mesh.SceneObjectRenderer
import com.dewijones.outdoorar.ar.scene.mesh.SceneRenderSnapshot
import com.google.ar.core.Frame
import com.google.ar.core.TrackingState
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

fun interface ArFrameProvider {
    fun updateFrame(
        oesTextureId: Int,
        viewportWidth: Int,
        viewportHeight: Int,
        displayRotation: Int,
    ): Frame?
}

class TransparentSphereRenderer(
    private val orientationProvider: () -> DisplayAlignedRotation,
    private val arFrameProvider: ArFrameProvider? = null,
    private val displayRotationProvider: () -> Int = { 0 },
    private val onDisplayRotationChanged: ((Int) -> Unit)? = null,
    private val sceneSnapshotProvider: () -> SceneRenderSnapshot = { SceneRenderSnapshot() },
) : GLSurfaceView.Renderer {
    private val bitmapLock = Any()
    private var activeBitmap: Bitmap? = null
    private val textureDirty = AtomicBoolean(false)
    private val sphereOpacity = AtomicReference(Opacity.DEFAULT)

    private val projectionMatrix = FloatArray(16)
    private val arProjectionMatrix = FloatArray(16)
    private val arViewMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)

    @Volatile
    private var arBackgroundEnabled: Boolean = false

    @Volatile
    private var viewportWidth: Int = 1

    @Volatile
    private var viewportHeight: Int = 1

    @Volatile
    var viewportCamera: ViewportCamera? = null
        private set

    private var sphereMesh: SphereMesh? = null
    private var programId: Int = 0
    private var textureId: Int = 0
    private var positionHandle: Int = -1
    private var texCoordHandle: Int = -1
    private var mvpMatrixHandle: Int = -1
    private var opacityHandle: Int = -1
    private var textureHandle: Int = -1

    private val arBackgroundRenderer = ArCoreCameraBackgroundRenderer()
    private val sceneObjectRenderer = SceneObjectRenderer()

    fun setOpacity(opacity: Opacity) {
        sphereOpacity.set(opacity)
    }

    fun setArBackgroundEnabled(enabled: Boolean) {
        arBackgroundEnabled = enabled
    }

    fun queueTextureBitmap(bitmap: Bitmap) {
        synchronized(bitmapLock) {
            val previous = activeBitmap
            activeBitmap = bitmap
            textureDirty.set(true)
            if (previous != null && previous !== bitmap && !previous.isRecycled) {
                previous.recycle()
            }
        }
    }

    override fun onSurfaceCreated(
        gl: GL10?,
        config: EGLConfig?,
    ) {
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glCullFace(GLES30.GL_BACK)

        sphereMesh = SphereMesh()
        programId = GlShaderUtils.createProgram(VERTEX_SHADER, FRAGMENT_SHADER)
        positionHandle = GLES30.glGetAttribLocation(programId, "aPosition")
        texCoordHandle = GLES30.glGetAttribLocation(programId, "aTexCoord")
        mvpMatrixHandle = GLES30.glGetUniformLocation(programId, "uMvpMatrix")
        opacityHandle = GLES30.glGetUniformLocation(programId, "uOpacity")
        textureHandle = GLES30.glGetUniformLocation(programId, "uTexture")

        val textures = IntArray(1)
        GLES30.glGenTextures(1, textures, 0)
        textureId = textures[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)

        // Re-upload the retained sphere bitmap whenever Android recreates the EGL context.
        textureDirty.set(true)
        arBackgroundRenderer.createOnGlThread()
        sceneObjectRenderer.createOnGlThread()
    }

    override fun onSurfaceChanged(
        gl: GL10?,
        width: Int,
        height: Int,
    ) {
        viewportWidth = width.coerceAtLeast(1)
        viewportHeight = height.coerceAtLeast(1)
        GLES30.glViewport(0, 0, viewportWidth, viewportHeight)

        val aspect = viewportWidth.toFloat() / viewportHeight.toFloat()
        Matrix.perspectiveM(projectionMatrix, 0, VERTICAL_FOV_DEGREES, aspect, NEAR_CLIP, FAR_CLIP)
        onDisplayRotationChanged?.invoke(displayRotationProvider())
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glClearColor(0f, 0f, 0f, 0f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

        uploadTextureIfNeeded()

        var activeProjection = projectionMatrix
        var hasArCore6DoFView = false
        if (arBackgroundEnabled) {
            val frame =
                arFrameProvider?.updateFrame(
                    oesTextureId = arBackgroundRenderer.textureId,
                    viewportWidth = viewportWidth,
                    viewportHeight = viewportHeight,
                    displayRotation = displayRotationProvider(),
                )
            if (frame != null) {
                arBackgroundRenderer.draw(frame)
                frame.camera.getProjectionMatrix(arProjectionMatrix, 0, NEAR_CLIP, FAR_CLIP)
                activeProjection = arProjectionMatrix
                if (frame.camera.trackingState == TrackingState.TRACKING) {
                    frame.camera.getViewMatrix(arViewMatrix, 0)
                    hasArCore6DoFView = true
                }
            }
        }

        val skyViewMatrix = RotationMath.toOpenGlViewMatrix(orientationProvider())
        val worldViewMatrix = if (hasArCore6DoFView) arViewMatrix else skyViewMatrix
        viewportCamera =
            ViewportCamera(
                projection = activeProjection,
                worldView = worldViewMatrix,
                skyView = skyViewMatrix,
            )
        sceneObjectRenderer.drawScene(
            snapshot = sceneSnapshotProvider(),
            worldViewMatrix = worldViewMatrix,
            skyViewMatrix = skyViewMatrix,
            projectionMatrix = activeProjection,
        )

        val currentOpacity = sphereOpacity.get()
        val mesh = sphereMesh
        if (mesh == null || programId == 0 || textureId == 0 || !currentOpacity.isVisible) {
            return
        }

        Matrix.multiplyMM(mvpMatrix, 0, activeProjection, 0, skyViewMatrix, 0)

        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        GLES30.glEnable(GLES30.GL_BLEND)
        // Separate alpha blend produces exact premultiplied RGB + linear alpha for Android SurfaceFlinger.
        GLES30.glBlendFuncSeparate(
            GLES30.GL_SRC_ALPHA,
            GLES30.GL_ONE_MINUS_SRC_ALPHA,
            GLES30.GL_ONE,
            GLES30.GL_ONE_MINUS_SRC_ALPHA,
        )

        GLES30.glUseProgram(programId)
        GLES30.glUniformMatrix4fv(mvpMatrixHandle, 1, false, mvpMatrix, 0)
        GLES30.glUniform1f(opacityHandle, currentOpacity.value)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
        GLES30.glUniform1i(textureHandle, 0)

        mesh.vertexBuffer.position(0)
        GLES30.glEnableVertexAttribArray(positionHandle)
        GLES30.glVertexAttribPointer(
            positionHandle,
            3,
            GLES30.GL_FLOAT,
            false,
            SphereMesh.STRIDE_BYTES,
            mesh.vertexBuffer,
        )

        mesh.vertexBuffer.position(3)
        GLES30.glEnableVertexAttribArray(texCoordHandle)
        GLES30.glVertexAttribPointer(
            texCoordHandle,
            2,
            GLES30.GL_FLOAT,
            false,
            SphereMesh.STRIDE_BYTES,
            mesh.vertexBuffer,
        )

        mesh.indexBuffer.position(0)
        GLES30.glDrawElements(
            GLES30.GL_TRIANGLES,
            mesh.indexCount,
            GLES30.GL_UNSIGNED_SHORT,
            mesh.indexBuffer,
        )

        GLES30.glDisableVertexAttribArray(positionHandle)
        GLES30.glDisableVertexAttribArray(texCoordHandle)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    fun releaseOnGlThread() {
        synchronized(bitmapLock) {
            val current = activeBitmap
            activeBitmap = null
            textureDirty.set(false)
            if (current != null && !current.isRecycled) {
                current.recycle()
            }
        }
        if (textureId != 0) {
            GLES30.glDeleteTextures(1, intArrayOf(textureId), 0)
            textureId = 0
        }
        if (programId != 0) {
            GLES30.glDeleteProgram(programId)
            programId = 0
        }
        arBackgroundRenderer.release()
        sceneObjectRenderer.release()
    }

    private fun uploadTextureIfNeeded() {
        if (textureId == 0 || !textureDirty.compareAndSet(true, false)) return
        synchronized(bitmapLock) {
            val bitmap = activeBitmap ?: return
            if (bitmap.isRecycled) return
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, textureId)
            GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        }
    }

    companion object {
        // Matches Pixel 7 rear main camera vertical FOV (~66 deg in portrait).
        private const val VERTICAL_FOV_DEGREES = 66f
        private const val NEAR_CLIP = 0.1f
        private const val FAR_CLIP = 150f

        fun configureTranslucentSurface(
            glSurfaceView: GLSurfaceView,
            renderer: TransparentSphereRenderer,
        ) {
            // EGL alpha chooser and translucent pixel format must be configured before setRenderer.
            glSurfaceView.setEGLContextClientVersion(3)
            glSurfaceView.setEGLConfigChooser(8, 8, 8, 8, 16, 0)
            glSurfaceView.holder.setFormat(PixelFormat.TRANSLUCENT)
            glSurfaceView.setZOrderMediaOverlay(true)
            glSurfaceView.preserveEGLContextOnPause = true
            glSurfaceView.setRenderer(renderer)
            glSurfaceView.renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }

        private const val VERTEX_SHADER = """#version 300 es
            uniform mat4 uMvpMatrix;
            in vec3 aPosition;
            in vec2 aTexCoord;
            out vec2 vTexCoord;
            void main() {
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
                vTexCoord = aTexCoord;
            }
        """

        private const val FRAGMENT_SHADER = """#version 300 es
            precision mediump float;
            uniform sampler2D uTexture;
            uniform float uOpacity;
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                vec4 texel = texture(uTexture, vTexCoord);
                float alpha = texel.a * uOpacity;
                if (alpha <= 0.002) {
                    discard;
                }
                fragColor = vec4(texel.rgb, alpha);
            }
        """
    }
}
