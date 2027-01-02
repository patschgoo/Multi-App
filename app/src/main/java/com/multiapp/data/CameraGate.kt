package com.multiapp.data

import android.content.Context
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat

/**
 * Opens and lets go of the camera without ever waiting for it: [ProcessCameraProvider] needs a moment after the first
 * use, and asking it for the result before that stops the whole app (the hang of the QR scanner closed right away).
 * One gate per camera view: [open] when the view is made, [close] when it goes.
 */
class CameraGate {
    private var closed = false

    /** Calls [use] on the main thread once the camera is ready; never after [close]. [fail] = there is no usable camera. */
    fun open(ctx: Context, fail: () -> Unit = {}, use: (ProcessCameraProvider) -> Unit) {
        val f = ProcessCameraProvider.getInstance(ctx)
        f.addListener({
            if (!closed) runCatching { use(f.get()) }.onFailure { fail() }
        }, ContextCompat.getMainExecutor(ctx))
    }

    /** Lets the camera go. Not ready yet = nothing was bound, and [open] won't bind any more. */
    fun close(ctx: Context) {
        if (closed) return
        closed = true
        val f = ProcessCameraProvider.getInstance(ctx)
        if (f.isDone) runCatching { f.get().unbindAll() }
    }
}
