package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.util.concurrent.TimeUnit
import org.opencv.core.Core as CvCore
import org.opencv.core.CvType
import org.opencv.core.Mat as CvMat
import org.opencv.core.Scalar as CvScalar
import org.opencv.core.Size as CvSize
import org.opencv.dnn.Dnn as CvDnn
import org.opencv.dnn.Net as CvNet
import org.opencv.imgproc.Imgproc as CvImgproc
import org.opencv.objdetect.FaceDetectorYN as CvFaceDetectorYN

/**
 * What is in a picture: MobileNetV2 (ImageNet, int8, opencv_zoo) for things and animals, and YuNet for people (ImageNet
 * has no „person“ class): one face or two give „Person“, from 3 „Gruppe“, from 8 „Menschenmenge“. ML Kit's labeling model (in the
 * APK too, offline) looks as well: it knows scenes the first one has no class for (sky, forest, cake), its words count when
 * it is quite sure ([MlLabels], quality 3A). One per reading run of [PhotoIndex], one
 * background thread; [close] it afterwards.
 */
internal class ImageLabeler private constructor(val net: CvNet, val faces: CvFaceDetectorYN?) : AutoCloseable {
    private val second = runCatching { ImageLabeling.getClient(ImageLabelerOptions.Builder().setConfidenceThreshold(MlLabels.MIN).build()) }.getOrNull()
    override fun close() { runCatching { second?.close() } }

    companion object {
        fun open(ctx: Context): ImageLabeler? {
            if (!com.multiapp.data.scan.Pipeline.ensureCv()) return null
            val model = Models.file(ctx, Models.MOBILENET) ?: return null
            val net = CvDnn.readNetFromONNX(model.absolutePath)
            if (net.empty()) return null
            val faces = runCatching {
                Models.file(ctx, Models.YUNET)?.let { CvFaceDetectorYN.create(it.absolutePath, "", CvSize(320.0, 320.0), 0.85f, 0.3f, 5000) }
            }.getOrNull()
            return ImageLabeler(net, faces)
        }
        private val MEAN = CvScalar(0.485, 0.456, 0.406)
        private val STD = CvScalar(0.229, 0.224, 0.225)
    }

    fun labels(b: Bitmap): List<Pair<String, Float>> {
        val rgb = Models.mat(b, rgb = true) ?: return emptyList()
        val people = runCatching { people(rgb) }.getOrDefault(emptyList())
        val things = try { classify(rgb) } finally { rgb.release() }
        return MlLabels.join((people + things).take(ImageLabels.MAX), runCatching { more(b) }.getOrDefault(emptyList()))
    }

    /** What ML Kit sees, in German. Waits, so never on the main thread. */
    private fun more(b: Bitmap): List<Pair<String, Float>> {
        val l = second ?: return emptyList()
        return MlLabels.words(Tasks.await(l.process(InputImage.fromBitmap(b, 0)), 20, TimeUnit.SECONDS).map { it.text to it.confidence })
    }

    /** opencv_zoo's MobileNet preprocessing: RGB, 256×256, middle 224×224, /255, minus mean, divided by std, NCHW. */
    private fun classify(rgb: CvMat): List<Pair<String, Float>> {
        val small = CvMat(); val f = CvMat()
        var blob: CvMat? = null; var out: CvMat? = null; var flat: CvMat? = null
        try {
            CvImgproc.resize(rgb, small, CvSize(256.0, 256.0), 0.0, 0.0, CvImgproc.INTER_AREA)
            val crop = small.submat(16, 240, 16, 240)
            crop.convertTo(f, CvType.CV_32FC3, 1.0 / 255.0)
            crop.release()
            CvCore.subtract(f, MEAN, f)
            CvCore.divide(f, STD, f)
            blob = CvDnn.blobFromImage(f)
            net.setInput(blob)
            out = net.forward()
            flat = out.reshape(1, 1)
            val logits = FloatArray(flat.cols())
            flat.get(0, 0, logits)
            return ImageLabels.labels(ImageLabels.softmax(logits))
        } finally {
            small.release(); f.release(); blob?.release(); flat?.release(); out?.release()
        }
    }

    /** People words from the faces YuNet finds (on a picture of at most 640 px; BGR as it expects). */
    private fun people(rgb: CvMat): List<Pair<String, Float>> {
        val det = faces ?: return emptyList()
        val scale = minOf(1.0, 640.0 / maxOf(rgb.cols(), rgb.rows()))
        val bgr = CvMat(); val found = CvMat()
        try {
            val size = CvSize(maxOf(1.0, Math.round(rgb.cols() * scale).toDouble()), maxOf(1.0, Math.round(rgb.rows() * scale).toDouble()))
            CvImgproc.resize(rgb, bgr, size, 0.0, 0.0, CvImgproc.INTER_AREA)
            CvImgproc.cvtColor(bgr, bgr, CvImgproc.COLOR_RGB2BGR)
            det.setInputSize(size)
            det.detect(bgr, found)
            val n = found.rows()
            if (n == 0) return emptyList()
            val row = FloatArray(15)
            var best = 0f
            for (r in 0 until n) { found.get(r, 0, row); best = maxOf(best, row[14]) }
            return buildList {
                add("Person" to best)
                if (n >= 3) add("Gruppe" to best)
                if (n >= 8) add("Menschenmenge" to best)
            }
        } finally { bgr.release(); found.release() }
    }
}
