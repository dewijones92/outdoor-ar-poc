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
            void main() {
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
                vNormal = mat3(uModelMatrix) * aNormal;
                vColor = aColor;
            }
        """

    const val FRAGMENT = """#version 300 es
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

    const val POSITION_ATTRIBUTE = "aPosition"
    const val NORMAL_ATTRIBUTE = "aNormal"
    const val COLOR_ATTRIBUTE = "aColor"
    const val MVP_UNIFORM = "uMvpMatrix"
    const val MODEL_UNIFORM = "uModelMatrix"
    const val HIGHLIGHT_UNIFORM = "uHighlight"
}
