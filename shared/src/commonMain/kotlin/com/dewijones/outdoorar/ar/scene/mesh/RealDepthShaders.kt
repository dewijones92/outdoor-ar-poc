package com.dewijones.outdoorar.ar.scene.mesh

// Draws objects like SceneObjectShaders, but lets nearer real things hide them. The phone measures how far away the
// real things are, as whole numbers in a small texture, from the plane of the camera. That is what clip-space w is for
// a perspective camera, so 1 / gl_FragCoord.w is the distance of the object to compare with. 0 means not measured.
//
// The phone's distances are rough and get rougher further away, so a real thing has to be nearer by more than a margin
// that grows with the distance. Where an object stands on the ground the ground is always about as near as the object,
// so the margin is doubled there, or its feet and its shadow would flicker. The four nearest distances each give their
// own answer and the answers are blended. Blending the distances instead would invent things between near and far.
object RealDepthShaders {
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

    const val FRAGMENT = """#version 300 es
            precision highp float;
            precision highp int;
            precision highp usampler2D;
            uniform float uHighlight;
            uniform usampler2D uRealDepth;
            uniform mat4 uDepthFromView;
            uniform vec4 uViewport;
            uniform float uMetersPerUnit;
            in vec3 vNormal;
            in vec3 vColor;
            in float vHeight;
            out vec4 fragColor;

            float visibleBeside(ivec2 place, float objectMeters) {
                ivec2 last = textureSize(uRealDepth, 0) - 1;
                uint units = texelFetch(uRealDepth, clamp(place, ivec2(0), last), 0).r;
                if (units == 0u) {
                    return 1.0;
                }
                float nearGround = 1.0 - smoothstep(0.1, 0.3, vHeight);
                float margin = (0.15 + 0.07 * objectMeters) * (1.0 + nearGround);
                float behindMeters = objectMeters - float(units) * uMetersPerUnit;
                return 1.0 - smoothstep(margin, 1.5 * margin, behindMeters);
            }

            float visibility() {
                vec2 fromBottomLeft = (gl_FragCoord.xy - uViewport.xy) / uViewport.zw;
                vec4 fromTopLeft = vec4(fromBottomLeft.x, 1.0 - fromBottomLeft.y, 0.0, 1.0);
                vec2 place = (uDepthFromView * fromTopLeft).xy * vec2(textureSize(uRealDepth, 0)) - 0.5;
                vec2 corner = floor(place);
                vec2 share = place - corner;
                ivec2 at = ivec2(corner);
                float objectMeters = 1.0 / gl_FragCoord.w;
                float one = mix(
                    visibleBeside(at, objectMeters),
                    visibleBeside(at + ivec2(1, 0), objectMeters),
                    share.x
                );
                float other = mix(
                    visibleBeside(at + ivec2(0, 1), objectMeters),
                    visibleBeside(at + ivec2(1, 1), objectMeters),
                    share.x
                );
                return mix(one, other, share.y);
            }

            void main() {
                float visible = visibility();
                if (visible < 0.01) {
                    discard;
                }
                vec3 n = normalize(vNormal);
                vec3 sunDir = normalize(vec3(0.45, 0.85, 0.35));
                float diffuse = max(dot(n, sunDir), 0.0);
                float light = 0.42 + 0.58 * diffuse;
                vec3 lit = clamp(vColor * light + vec3(uHighlight, uHighlight * 0.85, 0.0), 0.0, 1.0);
                fragColor = vec4(lit, 1.0) * visible;
            }
        """

    const val REAL_DEPTH_UNIFORM = "uRealDepth"
    const val DEPTH_FROM_VIEW_UNIFORM = "uDepthFromView"
    const val VIEWPORT_UNIFORM = "uViewport"
    const val METERS_PER_UNIT_UNIFORM = "uMetersPerUnit"
}
