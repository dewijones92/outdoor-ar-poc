package com.dewijones.outdoorar.ar.math

import java.io.InputStream
import java.util.zip.GZIPInputStream

fun SensorTraceCodec.parseStream(
    inputStream: InputStream,
    gzipped: Boolean = false,
): SensorTraceDocument {
    val effective = if (gzipped) GZIPInputStream(inputStream) else inputStream
    val jsonText = effective.bufferedReader(Charsets.UTF_8).use { it.readText() }
    return parseJson(jsonText)
}
