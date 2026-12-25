package com.dewijones.outdoorar.ar.sphere

object SphereShaders {
    const val VERTEX = """#version 300 es
            uniform mat4 uMvpMatrix;
            in vec3 aPosition;
            in vec2 aTexCoord;
            out vec2 vTexCoord;
            void main() {
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
                vTexCoord = aTexCoord;
            }
        """

    const val FRAGMENT = """#version 300 es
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

    // The texture holds premultiplied colour, so filtering never mixes in the colour of see-through texels, and
    // scaling all four channels is the whole of opacity. A 4096 px wide texture needs highp coordinates.
    const val PREMULTIPLIED_FRAGMENT = """#version 300 es
            precision highp float;
            uniform sampler2D uTexture;
            uniform float uOpacity;
            in vec2 vTexCoord;
            out vec4 fragColor;
            void main() {
                fragColor = texture(uTexture, vTexCoord) * uOpacity;
            }
        """

    const val POSITION_ATTRIBUTE = "aPosition"
    const val TEX_COORD_ATTRIBUTE = "aTexCoord"
    const val MVP_UNIFORM = "uMvpMatrix"
    const val OPACITY_UNIFORM = "uOpacity"
    const val TEXTURE_UNIFORM = "uTexture"
}
