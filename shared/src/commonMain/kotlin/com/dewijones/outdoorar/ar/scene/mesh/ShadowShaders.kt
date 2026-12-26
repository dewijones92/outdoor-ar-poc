package com.dewijones.outdoorar.ar.scene.mesh

// The shadow map only holds distances. The graphics chip compares each reading with the distance asked for and blends
// four answers, and nine such readings beside each other make the edge soft. Outside the map nothing throws a shadow.
object ShadowShaders {
    const val MAP_VERTEX = """#version 300 es
            uniform mat4 uMvpMatrix;
            in vec3 aPosition;
            void main() {
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
            }
        """

    const val MAP_FRAGMENT = """#version 300 es
            precision mediump float;
            void main() {
            }
        """

    internal const val NO_SHADOWS = """
            float inSun(vec3 world, vec3 normal) {
                return 1.0;
            }
        """

    // A surface must not lie in its own shadow because the map is a little coarse. So a reading is taken a little way
    // off the surface, by more when the map is coarser. Not every graphics chip caps the distance asked for at the map's
    // furthest one, and without that cap all ground behind the last object would be dark.
    internal const val SHADOWS = """
            precision highp sampler2DShadow;
            uniform sampler2DShadow uShadowMap;
            uniform mat4 uShadowFromWorld;
            uniform float uShadowTexelMeters;
            uniform float uTakesShadow;

            float inSun(vec3 world, vec3 normal) {
                if (uTakesShadow < 0.5) {
                    return 1.0;
                }
                vec3 at = (uShadowFromWorld * vec4(world + normal * 2.0 * uShadowTexelMeters, 1.0)).xyz;
                if (any(lessThan(at.xy, vec2(0.0))) || any(greaterThan(at.xy, vec2(1.0)))) {
                    return 1.0;
                }
                float away = min(at.z, 1.0);
                vec2 apart = 1.5 / vec2(textureSize(uShadowMap, 0));
                float sum = 0.0;
                for (int x = -1; x <= 1; x++) {
                    for (int y = -1; y <= 1; y++) {
                        sum += textureLod(uShadowMap, vec3(at.xy + vec2(x, y) * apart, away), 0.0);
                    }
                }
                return sum / 9.0;
            }
        """

    const val GROUND_VERTEX = """#version 300 es
            uniform mat4 uMvpMatrix;
            uniform mat4 uModelMatrix;
            in vec3 aPosition;
            out vec3 vWorld;
            void main() {
                gl_Position = uMvpMatrix * vec4(aPosition, 1.0);
                vWorld = (uModelMatrix * vec4(aPosition, 1.0)).xyz;
            }
        """

    private const val GROUND_START = """#version 300 es
            precision highp float;
            precision highp int;
            precision highp usampler2D;
            uniform vec4 uContactPlace[${ShadowPlanner.MOST_CONTACTS}];
            uniform vec3 uContactSize[${ShadowPlanner.MOST_CONTACTS}];
            uniform int uContactCount;
            uniform float uShadowDarkness;
            in vec3 vWorld;
            out vec4 fragColor;
            const float vHeight = 0.0;
        """

    // Shadows are not added up: the darkest one counts, so two that overlap are no darker than one.
    private const val GROUND_MAIN = """
            float touching() {
                float most = 0.0;
                for (int i = 0; i < uContactCount; i++) {
                    vec4 place = uContactPlace[i];
                    vec3 size = uContactSize[i];
                    vec2 away = vWorld.xz - place.xy;
                    vec2 own = abs(vec2(dot(away, place.zw), dot(away, vec2(-place.w, place.z))));
                    float beside = length(max(own - size.xy, vec2(0.0)));
                    most = max(most, 1.0 - smoothstep(0.0, size.z, beside));
                }
                return most;
            }

            void main() {
                float sunShadow = (1.0 - inSun(vWorld, vec3(0.0))) * uShadowDarkness;
                float dark = max(sunShadow, touching() * 0.3) * visibility();
                if (dark < 0.01) {
                    discard;
                }
                fragColor = vec4(0.0, 0.0, 0.0, dark);
            }
        """

    const val GROUND_FRAGMENT = GROUND_START + SHADOWS + RealDepthShaders.ALL_VISIBLE + GROUND_MAIN
    const val GROUND_FRAGMENT_BEHIND_REAL_THINGS =
        GROUND_START + SHADOWS + RealDepthShaders.VISIBILITY + GROUND_MAIN

    const val MAP_UNIFORM = "uShadowMap"
    const val FROM_WORLD_UNIFORM = "uShadowFromWorld"
    const val TEXEL_UNIFORM = "uShadowTexelMeters"
    const val TAKES_SHADOW_UNIFORM = "uTakesShadow"
    const val DARKNESS_UNIFORM = "uShadowDarkness"
    const val CONTACT_PLACE_UNIFORM = "uContactPlace"
    const val CONTACT_SIZE_UNIFORM = "uContactSize"
    const val CONTACT_COUNT_UNIFORM = "uContactCount"
}
