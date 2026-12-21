package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc
import java.io.File

/**
 * The small neural-network models in assets/models (run by OpenCV dnn, on the phone, offline):
 * face_detection_yunet_2023mar.onnx (faces, „Gleiche Person“) and image_classification_mobilenetv2_2022apr_int8.onnx
 * (what is in a photo, Galerie search). OpenCV reads a model from a file, so each is copied to files/models once.
 */
object Models {
    const val YUNET = "face_detection_yunet_2023mar.onnx"
    const val MOBILENET = "image_classification_mobilenetv2_2022apr_int8.onnx"

    /** The model as a file (copied from the APK when missing or of another size), or null. Background thread. */
    @Synchronized
    fun file(ctx: Context, name: String): File? = runCatching {
        val dir = File(ctx.filesDir, "models").apply { mkdirs() }
        val f = File(dir, name)
        val size = runCatching { ctx.assets.openFd("models/$name").use { it.length } }.getOrDefault(-1L)
        // after an app update the model may be new (assets are compressed, so the size is not always known)
        val updated = runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L)
        if (!f.exists() || f.length() == 0L || (size > 0 && f.length() != size) || f.lastModified() < updated) {
            val tmp = File(dir, "$name.tmp")
            ctx.assets.open("models/$name").use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
        f.takeIf { it.length() > 0 }
    }.getOrNull()

    /** A bitmap as a 3-channel Mat, BGR (OpenCV's usual order) or RGB. Starts OpenCV when needed; null when it can't. */
    fun mat(b: Bitmap, rgb: Boolean = false): Mat? {
        if (!com.multiapp.data.scan.Pipeline.ensureCv()) return null
        val src = if (b.config == Bitmap.Config.ARGB_8888 || b.config == Bitmap.Config.RGB_565) b else b.copy(Bitmap.Config.ARGB_8888, false) ?: return null
        val rgba = Mat()
        try {
            Utils.bitmapToMat(src, rgba)
            val out = Mat()
            Imgproc.cvtColor(rgba, out, if (rgb) Imgproc.COLOR_RGBA2RGB else Imgproc.COLOR_RGBA2BGR)
            return out
        } finally {
            rgba.release()
            if (src !== b) src.recycle()
        }
    }
}
