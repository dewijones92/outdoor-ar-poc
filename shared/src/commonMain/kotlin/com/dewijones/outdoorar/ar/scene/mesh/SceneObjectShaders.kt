package com.dewijones.outdoorar.ar.scene.mesh

object SceneObjectShaders {
    const val VERTEX = """#version 300 es
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;
            in vec3 aPosition;
            in vec3 aNormal;
            in vec3 aColor;
            in vec4 aSurface;
            out vec3 vNormal;
            out vec3 vColor;
            out vec4 vSurface;
            out vec3 vWorld;
            out float vHeight;
            void main() {
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
                vNormal = mat3(uModelMatrix) * aNormal;
                vColor = aColor;
                vSurface = aSurface;
                vWorld = (uModelMatrix * vec4(aPosition, 1.0)).xyz;
                vHeight = aPosition.y * length(uModelMatrix[1].xyz);
            }
        """

    private const val FRAGMENT_START = """#version 300 es
            precision highp float;
            precision highp int;
            precision highp usampler2D;
            uniform float uHighlight;
            in vec3 vNormal;
            in vec3 vColor;
            in vec3 vWorld;
            in float vHeight;
            out vec4 fragColor;
        """

    private const val FRAGMENT_MAIN = """
            void main() {
                vec3 surface = clamp(vColor * grain(), 0.0, 1.0);
                float visible = visibility();
                if (visible < 0.01) {
                    discard;
                }
                vec3 normal = facing(vNormal);
                vec3 seen = glows() ? surface : lit(surface, normal, inSun(vWorld, normal), uHighlight);
                fragColor = vec4(seen, 1.0) * visible;
            }
        """

    const val FRAGMENT =
        FRAGMENT_START + LightShaders.LIGHTING + SurfaceShaders.GRAIN + ShadowShaders.NO_SHADOWS +
            RealDepthShaders.ALL_VISIBLE + FRAGMENT_MAIN

    const val FRAGMENT_WITH_SHADOWS =
        FRAGMENT_START + LightShaders.LIGHTING + SurfaceShaders.GRAIN + ShadowShaders.SHADOWS +
            RealDepthShaders.ALL_VISIBLE + FRAGMENT_MAIN

    const val FRAGMENT_BEHIND_REAL_THINGS =
        FRAGMENT_START + LightShaders.LIGHTING + SurfaceShaders.GRAIN + ShadowShaders.SHADOWS +
            RealDepthShaders.VISIBILITY + FRAGMENT_MAIN

    const val POSITION_ATTRIBUTE = "aPosition"
    const val NORMAL_ATTRIBUTE = "aNormal"
    const val COLOR_ATTRIBUTE = "aColor"
    const val SURFACE_ATTRIBUTE = "aSurface"
    const val MVP_UNIFORM = "uMvpMatrix"
    const val MODEL_UNIFORM = "uModelMatrix"
    const val HIGHLIGHT_UNIFORM = "uHighlight"
}
