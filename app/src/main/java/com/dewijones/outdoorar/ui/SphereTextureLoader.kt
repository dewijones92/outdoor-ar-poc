package com.dewijones.outdoorar.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.dewijones.outdoorar.ar.sphere.BuiltInSpherePicture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class LoadedSphereTexture(
    val bitmap: Bitmap,
    val displayName: String,
)

object SphereTextureLoader {
    private const val MAX_TEXTURE_DIMENSION = 4096

    suspend fun loadBundledSample(context: Context): Result<LoadedSphereTexture> =
        withContext(Dispatchers.IO) {
            runCatching {
                val sample = BuiltInSpherePicture.GARDEN_SAMPLE
                val options =
                    BitmapFactory.Options().apply {
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                        inPremultiplied = false
                    }
                val bitmap =
                    context.assets.open(sample.fileName).use { stream ->
                        BitmapFactory.decodeStream(stream, null, options)
                    } ?: error("Failed to decode bundled sample texture ${sample.fileName}")

                LoadedSphereTexture(
                    bitmap = ensureArgb8888(bitmap),
                    displayName = sample.displayName,
                )
            }
        }

    suspend fun loadFromDocumentUri(
        context: Context,
        uri: Uri,
    ): Result<LoadedSphereTexture> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                } ?: error("Unable to open selected PNG")

                require(bounds.outWidth > 0 && bounds.outHeight > 0) {
                    "Selected file is not a valid image"
                }

                val decodeOptions =
                    BitmapFactory.Options().apply {
                        inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight)
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                        inPremultiplied = false
                    }

                val decoded =
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, decodeOptions)
                    } ?: error("Failed to decode selected PNG")

                LoadedSphereTexture(
                    bitmap = ensureArgb8888(decoded),
                    displayName = resolveDisplayName(context, uri),
                )
            }
        }

    private fun calculateInSampleSize(
        width: Int,
        height: Int,
    ): Int {
        var sampleSize = 1
        while (width / sampleSize > MAX_TEXTURE_DIMENSION || height / sampleSize > MAX_TEXTURE_DIMENSION) {
            sampleSize *= 2
        }
        return sampleSize
    }

    private fun ensureArgb8888(source: Bitmap): Bitmap {
        if (source.config == Bitmap.Config.ARGB_8888) return source
        val converted = source.copy(Bitmap.Config.ARGB_8888, false)
        source.recycle()
        return converted
    }

    private fun resolveDisplayName(
        context: Context,
        uri: Uri,
    ): String {
        val queried =
            context.contentResolver
                .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
                }
        return queried?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "Custom 360 PNG"
    }
}
