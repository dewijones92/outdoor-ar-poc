package com.dewijones.outdoorar.ar.scene.mesh

enum class Material(val code: Int) {
    PLAIN(SurfaceShaders.PLAIN),
    WOOD(SurfaceShaders.WOOD),
    ROCK(SurfaceShaders.ROCK),
    MASONRY(SurfaceShaders.MASONRY),
    TILE(SurfaceShaders.TILE),
    THATCH(SurfaceShaders.THATCH),
    LEATHER(SurfaceShaders.LEATHER),
    CLOTH(SurfaceShaders.CLOTH),
    METAL(SurfaceShaders.METAL),
    TURF(SurfaceShaders.TURF),
    GLOW(SurfaceShaders.GLOW),
}

// The grain is worked out from a place on the surface in metres, so there is no picture to download. x runs across a
// face and y up it. For wood y runs along the grain and z is the other way across. Whatever repeats faster than about
// two points of the screen would flicker when the phone moves, so every pattern fades out before it gets that small.
object SurfaceShaders {
    internal const val PLAIN = 0
    internal const val WOOD = 1
    internal const val ROCK = 2
    internal const val MASONRY = 3
    internal const val TILE = 4
    internal const val THATCH = 5
    internal const val LEATHER = 6
    internal const val CLOTH = 7
    internal const val METAL = 8
    internal const val TURF = 9
    internal const val GLOW = 10

    const val GRAIN = """
            in vec4 vSurface;

            float scatter(vec2 cell) {
                vec3 p = fract(vec3(cell.xyx) * 0.1031);
                p += dot(p, p.yzx + 33.33);
                return fract((p.x + p.y) * p.z);
            }

            float blotches(vec2 at) {
                vec2 cell = floor(at);
                vec2 share = fract(at);
                share = share * share * (3.0 - 2.0 * share);
                float low = mix(scatter(cell), scatter(cell + vec2(1.0, 0.0)), share.x);
                float high = mix(scatter(cell + vec2(0.0, 1.0)), scatter(cell + vec2(1.0, 1.0)), share.x);
                return mix(low, high, share.y) - 0.5;
            }

            float clear(float sizeMeters, float pointMeters) {
                return 1.0 - smoothstep(0.2 * sizeMeters, 0.5 * sizeMeters, pointMeters);
            }

            float beside(float place, float width) {
                float share = fract(place);
                return 1.0 - smoothstep(0.0, width, min(share, 1.0 - share));
            }

            float wood(vec3 at, float point) {
                float across = at.x + 0.7 * at.z;
                float fine = blotches(vec2(across * 55.0, at.y * 3.0)) * clear(0.018, point);
                float broad = blotches(vec2(across * 9.0, at.y * 0.9)) * clear(0.11, point);
                return 1.0 + 0.34 * fine + 0.30 * broad;
            }

            float rock(vec2 at, float point) {
                float fine = blotches(at * 38.0) * clear(0.026, point);
                float broad = blotches(at * 6.0) * clear(0.16, point);
                return 1.0 + 0.24 * fine + 0.26 * broad;
            }

            float masonry(vec2 at, float point) {
                float row = floor(at.y / 0.2);
                vec2 block = vec2(at.x / 0.42 + 0.5 * mod(row, 2.0), at.y / 0.2);
                float joint = max(beside(block.x, 0.035), beside(block.y, 0.07)) * clear(0.03, point);
                float tone = (scatter(floor(block)) - 0.5) * clear(0.2, point);
                return (rock(at, point) + 0.22 * tone) * (1.0 - 0.38 * joint);
            }

            float tile(vec2 at, float point) {
                vec2 one = vec2(at.x / 0.2, at.y / 0.26);
                float hump = abs(sin(3.14159 * one.x)) * clear(0.2, point);
                float overlap = (1.0 - smoothstep(0.0, 0.25, fract(one.y))) * clear(0.26, point);
                float tone = (scatter(floor(one)) - 0.5) * clear(0.2, point);
                return 0.94 + 0.18 * (hump - 0.64 * clear(0.2, point)) - 0.3 * overlap + 0.16 * tone;
            }

            float thatch(vec2 at, float point) {
                float straw = blotches(vec2(at.x * 70.0, at.y * 5.0)) * clear(0.015, point);
                float bundle = blotches(vec2(at.x * 9.0, at.y * 2.0)) * clear(0.11, point);
                float layer = (1.0 - smoothstep(0.0, 0.2, fract(at.y / 0.4))) * clear(0.4, point);
                return 1.0 + 0.5 * straw + 0.3 * bundle - 0.22 * layer;
            }

            float leather(vec2 at, float point) {
                float broad = blotches(at * 3.5) * clear(0.28, point);
                float fine = blotches(at * 60.0) * clear(0.017, point);
                float seam = max(beside(at.x / 0.55, 0.02), beside(at.y / 0.7, 0.016)) * clear(0.02, point);
                return (1.0 + 0.22 * broad + 0.12 * fine) * (1.0 - 0.3 * seam);
            }

            float grain() {
                vec3 change = fwidth(vSurface.xyz);
                float point = max(max(change.x, change.y), change.z);
                vec2 at = vSurface.xy;
                switch (int(vSurface.w + 0.5)) {
                    case $WOOD:
                        return wood(vSurface.xyz, point);
                    case $ROCK:
                        return rock(at, point);
                    case $MASONRY:
                        return masonry(at, point);
                    case $TILE:
                        return tile(at, point);
                    case $THATCH:
                        return thatch(at, point);
                    case $LEATHER:
                        return leather(at, point);
                    case $CLOTH:
                        return 1.0 + 0.13 * sin(at.x * 26.0) * clear(0.24, point);
                    case $METAL:
                        return 1.0 + 0.2 * blotches(vec2(at.x * 4.0, at.y * 60.0)) * clear(0.017, point);
                    case $TURF:
                        return 1.0 + 0.5 * blotches(at * 34.0) * clear(0.03, point) +
                            0.34 * blotches(at * 2.6) * clear(0.38, point);
                    default:
                        break;
                }
                return 1.0;
            }

            bool glows() {
                return int(vSurface.w + 0.5) == $GLOW;
            }
        """
}
