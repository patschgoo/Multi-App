package com.multiapp.data

import android.content.Context
import android.graphics.Bitmap

/**
 * What is in a picture: MobileNetV2 (ImageNet, int8, opencv_zoo) for things and animals, and YuNet for people (ImageNet
 * has no „person“ class): one face or two give „Person“, from 3 „Gruppe“, from 8 „Menschenmenge“. One per reading run of [PhotoIndex], one thread.
 */
internal class ImageLabeler private constructor(val net: org.opencv.dnn.Net, val faces: org.opencv.objdetect.FaceDetectorYN?) {
    companion object {
        fun open(ctx: Context): ImageLabeler? {
            if (!com.multiapp.data.scan.Pipeline.ensureCv()) return null
            val model = Models.file(ctx, Models.MOBILENET) ?: return null
            val net = org.opencv.dnn.Dnn.readNetFromONNX(model.absolutePath)
            if (net.empty()) return null
            val faces = runCatching {
                Models.file(ctx, Models.YUNET)?.let { org.opencv.objdetect.FaceDetectorYN.create(it.absolutePath, "", org.opencv.core.Size(320.0, 320.0), 0.85f, 0.3f, 5000) }
            }.getOrNull()
            return ImageLabeler(net, faces)
        }
        private val MEAN = org.opencv.core.Scalar(0.485, 0.456, 0.406)
        private val STD = org.opencv.core.Scalar(0.229, 0.224, 0.225)
    }

    fun labels(b: Bitmap): List<Pair<String, Float>> {
        val rgb = Models.mat(b, rgb = true) ?: return emptyList()
        val people = runCatching { people(rgb) }.getOrDefault(emptyList())
        val things = try { classify(rgb) } finally { rgb.release() }
        return (people + things).take(ImageLabels.MAX)
    }

    /** opencv_zoo's MobileNet preprocessing: RGB, 256×256, middle 224×224, /255, minus mean, divided by std, NCHW. */
    private fun classify(rgb: org.opencv.core.Mat): List<Pair<String, Float>> {
        val small = org.opencv.core.Mat(); val f = org.opencv.core.Mat()
        var blob: org.opencv.core.Mat? = null; var out: org.opencv.core.Mat? = null; var flat: org.opencv.core.Mat? = null
        try {
            org.opencv.imgproc.Imgproc.resize(rgb, small, org.opencv.core.Size(256.0, 256.0), 0.0, 0.0, org.opencv.imgproc.Imgproc.INTER_AREA)
            val crop = small.submat(16, 240, 16, 240)
            crop.convertTo(f, org.opencv.core.CvType.CV_32FC3, 1.0 / 255.0)
            crop.release()
            org.opencv.core.Core.subtract(f, MEAN, f)
            org.opencv.core.Core.divide(f, STD, f)
            blob = org.opencv.dnn.Dnn.blobFromImage(f)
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
    private fun people(rgb: org.opencv.core.Mat): List<Pair<String, Float>> {
        val det = faces ?: return emptyList()
        val scale = minOf(1.0, 640.0 / maxOf(rgb.cols(), rgb.rows()))
        val bgr = org.opencv.core.Mat(); val found = org.opencv.core.Mat()
        try {
            val size = org.opencv.core.Size(maxOf(1.0, Math.round(rgb.cols() * scale).toDouble()), maxOf(1.0, Math.round(rgb.rows() * scale).toDouble()))
            org.opencv.imgproc.Imgproc.resize(rgb, bgr, size, 0.0, 0.0, org.opencv.imgproc.Imgproc.INTER_AREA)
            org.opencv.imgproc.Imgproc.cvtColor(bgr, bgr, org.opencv.imgproc.Imgproc.COLOR_RGB2BGR)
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
