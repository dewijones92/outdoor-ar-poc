package com.dewijones.outdoorar.ar.scene.mesh

// The one piece of lighting that every object shader shares. Light only adds up in linear colour, so the colours of the
// mesh are taken out of sRGB first and put back at the end. A thin sheet is seen from both sides, so a face that is
// seen from the back turns its normal round.
object LightShaders {
    const val LIGHTING = """
            uniform vec3 uTowardsLight;
            uniform vec3 uSunColor;
            uniform vec3 uSkyColor;
            uniform vec3 uGroundColor;

            vec3 toLinear(vec3 c) {
                return mix(c / 12.92, pow((c + 0.055) / 1.055, vec3(2.4)), step(0.04045, c));
            }

            vec3 toScreen(vec3 c) {
                return mix(c * 12.92, 1.055 * pow(max(c, vec3(0.0)), vec3(1.0 / 2.4)) - 0.055, step(0.0031308, c));
            }

            vec3 facing(vec3 normal) {
                return normalize(gl_FrontFacing ? normal : -normal);
            }

            vec3 lit(vec3 surface, vec3 normal, float inSun, float highlight) {
                vec3 around = mix(uGroundColor, uSkyColor, 0.5 + 0.5 * normal.y);
                vec3 sun = uSunColor * max(dot(normal, uTowardsLight), 0.0) * inSun;
                vec3 seen = toScreen(toLinear(surface) * (around + sun));
                return clamp(seen + vec3(highlight, highlight * 0.85, 0.0), 0.0, 1.0);
            }
        """

    const val TOWARDS_LIGHT_UNIFORM = "uTowardsLight"
    const val SUN_COLOR_UNIFORM = "uSunColor"
    const val SKY_COLOR_UNIFORM = "uSkyColor"
    const val GROUND_COLOR_UNIFORM = "uGroundColor"
}
