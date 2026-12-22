package com.kanime.app.data.manga

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import coil3.size.Size
import coil3.transform.Transformation
import java.io.File
import java.io.IOException
import java.nio.FloatBuffer
import java.security.MessageDigest
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Both are exports of qweasdd/manga-colorization-v2; check its terms before distributing. */
internal enum class ColorModel(
    val label: String, val detail: String, val sizeLabel: String, val file: String,
    val url: String, val sha256: String, val bytes: Long, val signedOutput: Boolean
) {
    FAST("Fast", "Smaller and quicker. Best for most phones.", "33 MB", "manga-colorizer-int8.onnx",
        "https://huggingface.co/lookx2/manga-colorization/resolve/" +
            "9b421e3e89598aa3563be53f94cfd58b65b49702/manga-colorizer-int8.onnx",
        "cbf5f19c289107f37de2add52b03c6ed713800a33ac2baf80ad3188c22c152f3", 32_536_990L, true),
    QUALITY("Quality", "Higher precision. Slower and uses more memory.", "62 MB", "manga-colorize-fp16.onnx",
        "https://huggingface.co/Faridzar/manga-colorization-v2-onnx/resolve/" +
            "ee20ba24160458e1d684f5944590d13f989dc3af/manga-colorize-fp16.onnx",
        "39660d0047ea6f1a0ddee6aa89054997f95ea566f4d56ff762f66dbcf1a1a7ef", 61_700_000L, false);

    companion object {
        fun from(value: String?) = entries.firstOrNull { it.name == value } ?: FAST
    }
}

internal object MangaColorizer {
    private const val LONG_SIDE = 384

    // One inference at a time: peak memory is several hundred MB.
    private val lock = Mutex()
    private var session: OrtSession? = null
    private var loadedModel: ColorModel? = null

    private fun path(context: Context, model: ColorModel) = File(context.filesDir, "models/${model.file}")

    // Files only get their final name after the checksum passes.
    fun isReady(context: Context, model: ColorModel) = path(context, model).length() > 0

    suspend fun delete(context: Context, model: ColorModel) = lock.withLock {
        if (loadedModel == model) close()
        path(context, model).delete()
    }

    suspend fun download(context: Context, model: ColorModel, progress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val target = path(context, model)
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            OkHttpClient().newCall(Request.Builder().url(model.url).build()).execute().use { response ->
                if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
                response.body!!.byteStream().use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var total = 0L
                        var shown = -1
                        while (true) {
                            ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            digest.update(buffer, 0, count)
                            total += count
                            val percent = (total * 100 / model.bytes).toInt().coerceAtMost(100)
                            if (percent != shown) {
                                shown = percent
                                progress(percent)
                            }
                        }
                    }
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (hash != model.sha256) throw IOException("Model file failed verification.")
            if (!part.renameTo(target)) throw IOException("Could not save the model.")
        } finally {
            part.delete()
        }
    }

    private fun guard(context: Context) = context.getSharedPreferences("colorizer", Context.MODE_PRIVATE)

    /** True once if the app died while the Quality model was running. */
    fun consumeCrash(context: Context): Boolean {
        val crashed = guard(context).getBoolean("running", false)
        if (crashed) guard(context).edit().putBoolean("running", false).commit()
        return crashed
    }

    suspend fun release() = lock.withLock { close() }

    private fun close() {
        session?.close()
        session = null
        loadedModel = null
    }

    /** Returns the input unchanged if it is already colored or colorizing fails. */
    suspend fun colorize(context: Context, input: Bitmap, model: ColorModel): Bitmap = lock.withLock {
        withContext(Dispatchers.Default) {
            // commit(), not apply(): the flag must be on disk before a possible crash.
            if (model == ColorModel.QUALITY) guard(context).edit().putBoolean("running", true).commit()
            try {
                val source = if (input.config == Bitmap.Config.ARGB_8888) input
                    else input.copy(Bitmap.Config.ARGB_8888, false)
                if (isColored(source)) return@withContext input
                if (loadedModel != model) close()
                val active = session ?: open(context, model).also { session = it; loadedModel = model }
                val width = source.width
                val height = source.height
                // Tall webtoon strips are processed in tiles so they keep enough detail.
                val tile = if (height > width * 2.2f) (width * 1.5f).toInt() else height
                val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                var top = 0
                while (top < height) {
                    ensureActive()
                    val part = min(tile, height - top)
                    val pixels = IntArray(width * part)
                    source.getPixels(pixels, 0, width, 0, top, width, part)
                    paint(active, model, pixels, width, part)
                    output.setPixels(pixels, 0, width, 0, top, width, part)
                    top += part
                }
                output
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("KAnimeColorizer", "Colorize failed", e)
                input
            } catch (e: OutOfMemoryError) {
                Log.w("KAnimeColorizer", "Not enough memory to colorize", e)
                input
            } finally {
                if (model == ColorModel.QUALITY) guard(context).edit().putBoolean("running", false).commit()
            }
        }
    }

    private fun open(context: Context, model: ColorModel): OrtSession {
        val options = OrtSession.SessionOptions()
        return options.use {
            it.setIntraOpNumThreads(min(4, Runtime.getRuntime().availableProcessors()))
            it.setInterOpNumThreads(1)
            it.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT)
            it.setCPUArenaAllocator(false)
            it.addConfigEntry("session.intra_op.allow_spinning", "0")

            // ONNX Runtime 1.29.0 mishandles fp16 grouped convolutions when pre-packing
            // weights on arm64 (microsoft/onnxruntime#33156).
            if (model == ColorModel.QUALITY) it.addConfigEntry("session.disable_prepacking", "1")
            OrtEnvironment.getEnvironment().createSession(path(context, model).path, it)
        }
    }

    private fun isColored(bitmap: Bitmap): Boolean {
        val hsv = FloatArray(3)
        var colored = 0
        for (y in 0 until 40) for (x in 0 until 40) {
            Color.colorToHSV(bitmap.getPixel(x * bitmap.width / 40, y * bitmap.height / 40), hsv)
            if (hsv[1] > 0.25f && hsv[2] > 0.2f) colored++
        }
        return colored > 80 // more than 5% of samples
    }

    private fun gray(pixel: Int) =
        if (Color.alpha(pixel) == 0) 1f
        else (0.299f * Color.red(pixel) + 0.587f * Color.green(pixel) + 0.114f * Color.blue(pixel)) / 255f

    /** Colorizes [pixels] in place, keeping the original line art. */
    private fun paint(session: OrtSession, model: ColorModel, pixels: IntArray, width: Int, height: Int) {
        val scale = LONG_SIDE.toFloat() / max(width, height)
        val w = max(1, (width * scale).roundToInt())
        val h = max(1, (height * scale).roundToInt())
        val paddedW = (w + 31) / 32 * 32
        val paddedH = (h + 31) / 32 * 32

        // Area-average downscale.
        val low = FloatArray(w * h)
        for (y in 0 until h) {
            val y0 = y * height / h
            val y1 = max(y0 + 1, (y + 1) * height / h)
            for (x in 0 until w) {
                val x0 = x * width / w
                val x1 = max(x0 + 1, (x + 1) * width / w)
                var sum = 0f
                for (sy in y0 until y1) for (sx in x0 until x1) sum += gray(pixels[sy * width + sx])
                low[y * w + x] = sum / ((y1 - y0) * (x1 - x0))
            }
        }

        // Channel 0 is the page; the four hint channels stay zero.
        val tensor = FloatArray(5 * paddedW * paddedH)
        tensor.fill(1f, 0, paddedW * paddedH)
        for (y in 0 until h) low.copyInto(tensor, y * paddedW, y * w, (y + 1) * w)

        val rgb = FloatArray(3 * paddedW * paddedH)
        val shape = longArrayOf(1, 5, paddedH.toLong(), paddedW.toLong())
        OnnxTensor.createTensor(OrtEnvironment.getEnvironment(), FloatBuffer.wrap(tensor), shape).use { value ->
            session.run(mapOf(session.inputNames.first() to value)).use { result ->
                (result[0] as OnnxTensor).floatBuffer.get(rgb)
            }
        }

        // The INT8 export returns -1..1, the fp16 export 0..1.
        if (model.signedOutput) for (i in rgb.indices) rgb[i] = rgb[i] * 0.5f + 0.5f

        val plane = paddedW * paddedH
        for (y in 0 until height) {
            val fy = ((y + 0.5f) * h / height - 0.5f).coerceIn(0f, h - 1f)
            val y0 = fy.toInt()
            val y1 = min(y0 + 1, h - 1)
            val dy = fy - y0
            for (x in 0 until width) {
                val index = y * width + x
                val ink = gray(pixels[index])
                if (ink < 0.07f) continue
                val fx = ((x + 0.5f) * w / width - 0.5f).coerceIn(0f, w - 1f)
                val x0 = fx.toInt()
                val x1 = min(x0 + 1, w - 1)
                val dx = fx - x0
                fun sample(data: FloatArray, offset: Int, stride: Int): Float {
                    val a = data[offset + y0 * stride + x0]
                    val b = data[offset + y0 * stride + x1]
                    val c = data[offset + y1 * stride + x0]
                    val d = data[offset + y1 * stride + x1]
                    val upper = a + (b - a) * dx
                    return upper + (c + (d - c) * dx - upper) * dy
                }
                val ratio = ((ink + 0.02f) / (sample(low, 0, w) + 0.02f)).coerceIn(0f, 2f)
                fun channel(c: Int) =
                    (sample(rgb, c * plane, paddedW) * ratio * 255f).roundToInt().coerceIn(0, 255)
                pixels[index] = Color.rgb(channel(0), channel(1), channel(2))
            }
        }
    }
}

internal class ColorizeTransformation(context: Context, private val model: ColorModel) : Transformation() {
    private val app = context.applicationContext
    override val cacheKey = "kanime-colorize-v2-${model.name}"
    override suspend fun transform(input: Bitmap, size: Size) = MangaColorizer.colorize(app, input, model)
}
