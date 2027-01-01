package com.example.slides

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/**
 * Renders PDF documents (either downloaded from OneDrive PowerPoint via `?format=pdf`
 * or picked locally via Android SAF) into crisp slide PNG images stored strictly inside
 * `cacheDir/slides/{deckKey}/slide_{index}.png`.
 */
object SlidePdfRenderer {

    private const val MAX_SLIDES = 120
    private const val MAX_LONG_EDGE_PX = 1600
    private val DECK_KEY_REGEX = Regex("^[a-zA-Z0-9_-]{1,64}$")
    private val SLIDE_FILE_REGEX = Regex("^slide_\\d{1,4}\\.png$")

    fun slidesBaseDir(context: Context): File =
        File(context.applicationContext.cacheDir, "slides").apply { mkdirs() }

    fun deckDir(context: Context, deckKey: String): File {
        require(DECK_KEY_REGEX.matches(deckKey)) { "Invalid deck cache key." }
        val base = slidesBaseDir(context).canonicalFile
        val target = File(base, deckKey).canonicalFile
        require(target.path.startsWith(base.path + File.separator)) { "Blocked invalid deck directory." }
        target.mkdirs()
        return target
    }

    fun resolveSafeSlideFile(context: Context, deckKey: String, fileName: String): File? {
        if (!DECK_KEY_REGEX.matches(deckKey) || !SLIDE_FILE_REGEX.matches(fileName)) return null
        val base = slidesBaseDir(context).canonicalFile
        val target = File(File(base, deckKey), fileName).canonicalFile
        if (!target.path.startsWith(base.path + File.separator)) return null
        return target.takeIf { it.isFile }
    }

    fun clearDeckCache(context: Context, deckKey: String) {
        if (!DECK_KEY_REGEX.matches(deckKey)) return
        runCatching {
            val base = slidesBaseDir(context).canonicalFile
            val target = File(base, deckKey).canonicalFile
            if (target.path.startsWith(base.path + File.separator) && target.exists()) {
                target.deleteRecursively()
            }
        }
    }

    suspend fun renderPdfFile(
        context: Context,
        pdfFile: File,
        deckKey: String,
        deckTitle: String,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
    ): Result<List<PresentationSlide>> = withContext(Dispatchers.IO) {
        runCatching {
            val pfd = ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd.use { descriptor ->
                renderDescriptor(context, descriptor, deckKey, deckTitle, onProgress)
            }
        }
    }

    suspend fun renderPdfUri(
        context: Context,
        uri: Uri,
        deckKey: String,
        deckTitle: String,
        onProgress: (current: Int, total: Int) -> Unit = { _, _ -> },
    ): Result<List<PresentationSlide>> = withContext(Dispatchers.IO) {
        runCatching {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: error("Could not open selected PDF document.")
            pfd.use { descriptor ->
                renderDescriptor(context, descriptor, deckKey, deckTitle, onProgress)
            }
        }
    }

    private fun renderDescriptor(
        context: Context,
        descriptor: ParcelFileDescriptor,
        deckKey: String,
        deckTitle: String,
        onProgress: (current: Int, total: Int) -> Unit,
    ): List<PresentationSlide> {
        val outDir = deckDir(context, deckKey)
        outDir.listFiles()?.forEach { it.delete() }

        val slides = mutableListOf<PresentationSlide>()
        PdfRenderer(descriptor).use { renderer ->
            val total = renderer.pageCount.coerceAtMost(MAX_SLIDES)
            require(total > 0) { "This presentation has no renderable pages." }

            for (i in 0 until total) {
                onProgress(i + 1, total)
                renderer.openPage(i).use { page ->
                    val pageW = page.width.coerceAtLeast(1)
                    val pageH = page.height.coerceAtLeast(1)
                    val scale = (MAX_LONG_EDGE_PX.toFloat() / maxOf(pageW, pageH).toFloat())
                        .coerceIn(0.5f, 3.0f)
                    val bmpW = (pageW * scale).toInt().coerceIn(320, MAX_LONG_EDGE_PX)
                    val bmpH = (pageH * scale).toInt().coerceIn(180, MAX_LONG_EDGE_PX)

                    val bitmap = Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888)
                    try {
                        val canvas = Canvas(bitmap)
                        canvas.drawColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                        val fileName = "slide_$i.png"
                        val outFile = File(outDir, fileName)
                        FileOutputStream(outFile).use { fos ->
                            bitmap.compress(Bitmap.CompressFormat.PNG, 92, fos)
                        }
                        slides.add(
                            PresentationSlide(
                                index = i,
                                title = "$deckTitle · Slide ${i + 1}",
                                imageFileName = fileName,
                                absoluteImagePath = outFile.absolutePath,
                            ),
                        )
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
        }
        return slides
    }
}
