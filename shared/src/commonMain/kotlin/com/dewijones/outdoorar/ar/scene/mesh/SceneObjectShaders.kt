package com.dewijones.outdoorar.ar.scene.mesh

object SceneObjectShaders {
    const val VERTEX = """#version 300 es
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;
            in vec3 aPosition;
            in vec3 aNormal;
            in vec3 aColor;
            out vec3 vNormal;
            out vec3 vColor;
            out float vHeight;
            void main() {
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
                vNormal = mat3(uModelMatrix) * aNormal;
                vColor = aColor;
                vHeight = aPosition.y * length(uModelMatrix[1].xyz);
            }
        """

    internal const val FRAGMENT_START = """#version 300 es
            precision highp float;
            precision highp int;
            precision highp usampler2D;
            uniform float uHighlight;
            in vec3 vNormal;
            in vec3 vColor;
            in float vHeight;
            out vec4 fragColor;
        """

    const val FRAGMENT =
        FRAGMENT_START + LightShaders.LIGHTING + """
            void main() {
                fragColor = vec4(lit(vColor, facing(vNormal), 1.0, uHighlight), 1.0);
            }
        """

    const val POSITION_ATTRIBUTE = "aPosition"
    const val NORMAL_ATTRIBUTE = "aNormal"
    const val COLOR_ATTRIBUTE = "aColor"
    const val MVP_UNIFORM = "uMvpMatrix"
    const val MODEL_UNIFORM = "uModelMatrix"
    const val HIGHLIGHT_UNIFORM = "uHighlight"
}
