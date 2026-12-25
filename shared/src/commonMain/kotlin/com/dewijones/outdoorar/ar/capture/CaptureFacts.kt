package com.dewijones.outdoorar.ar.capture

class CaptureFacts {
    private val groups = linkedMapOf<String, LinkedHashMap<String, String>>()

    fun put(
        group: String,
        name: String,
        value: String,
    ) {
        groups.getOrPut(group) { linkedMapOf() }[name] = value
    }

    fun toFlatList(): List<String> =
        groups.flatMap { (group, facts) -> facts.flatMap { (name, value) -> listOf(group, name, value) } }

    fun buildInfo(): CaptureBuildInfo {
        val app = groups[APP].orEmpty()
        return CaptureBuildInfo(
            appVersionName = app[VERSION] ?: "unknown",
            appVersionCode = 0,
            gitSha = app[COMMIT] ?: "unknown",
            buildTimeUtc = app[BUILT_AT] ?: "unknown",
        )
    }

    fun browserInfo(cameraVideoName: String?): CaptureBrowserInfo =
        CaptureBrowserInfo(
            factsByGroup = (groups - APP).mapValues { (_, facts) -> facts.toMap() },
            cameraVideoName = cameraVideoName,
        )

    companion object {
        const val APP = "app"
        const val VERSION = "version"
        const val COMMIT = "commit"
        const val BUILT_AT = "builtAt"
        private const val FLAT_WIDTH = 3

        fun fromFlatList(flat: List<String>): CaptureFacts =
            CaptureFacts().apply {
                flat.chunked(FLAT_WIDTH).filter { it.size == FLAT_WIDTH }.forEach { (group, name, value) ->
                    put(group, name, value)
                }
            }
    }
}
