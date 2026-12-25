package com.dewijones.outdoorar.ar.text

object JsonText {
    private const val FIRST_PRINTABLE = ' '
    private const val HEX_RADIX = 16
    private const val HEX_DIGITS = 4

    fun escape(raw: String): String =
        buildString(raw.length + 8) {
            raw.forEach { char ->
                when {
                    char == '\\' -> append("\\\\")
                    char == '"' -> append("\\\"")
                    char == '\n' -> append("\\n")
                    char == '\r' -> Unit
                    char < FIRST_PRINTABLE ->
                        append("\\u").append(char.code.toString(HEX_RADIX).padStart(HEX_DIGITS, '0'))
                    else -> append(char)
                }
            }
        }

    fun quoted(raw: String): String = "\"${escape(raw)}\""
}
