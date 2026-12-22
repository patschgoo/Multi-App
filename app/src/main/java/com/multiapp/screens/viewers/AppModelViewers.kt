package com.multiapp.screens.viewers

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.multiapp.data.ApkInfo
import com.multiapp.data.FileOps
import com.multiapp.data.Installers
import com.multiapp.data.formats.Mesh
import com.multiapp.data.formats.Models
import com.multiapp.ui.fmtSize
import com.multiapp.ui.toast
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.security.MessageDigest
import java.util.zip.ZipFile
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

// ------------------------------------------------------------------------------------------------ app installers

class AppDetails(
    val info: ApkInfo?, val icon: Bitmap?, val minSdk: Int?, val targetSdk: Int?, val permissions: List<String>,
    val certSha256: String?, val sameSigner: Boolean?, val splits: List<String>, val installedVersion: String?,
)

private fun androidName(sdk: Int?): String {
    if (sdk == null) return "?"
    return when (sdk) {
        29 -> "Android 10"
        30 -> "Android 11"
        31 -> "Android 12"
        32 -> "Android 12L"
        33 -> "Android 13"
        34 -> "Android 14"
        35 -> "Android 15"
        36 -> "Android 16"
        else -> "API $sdk"
    }
}

@Suppress("DEPRECATION")
private fun details(ctx: Context, f: File): AppDetails {
    val pm = ctx.packageManager
    var apk = f
    var tmp: File? = null
    val splits = ArrayList<String>()
    if (!f.extension.equals("apk", true)) ZipFile(f).use { z ->
        z.entries().asSequence().filter { it.name.endsWith(".apk") }.forEach { splits += File(it.name).name }
        val e = z.getEntry("base.apk") ?: z.entries().asSequence().firstOrNull { it.name.endsWith(".apk") && !it.name.contains("split", true) && !it.name.contains("config.", true) }
        if (e != null) {
            tmp = File(ctx.cacheDir, "appinfo-${System.nanoTime()}.apk")
            z.getInputStream(e).use { i -> tmp!!.outputStream().use { i.copyTo(it) } }
            apk = tmp!!
        }
    }
    try {
        val flags = PackageManager.GET_PERMISSIONS or (if (android.os.Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES)
        val pi: PackageInfo? = pm.getPackageArchiveInfo(apk.path, flags)
        pi?.applicationInfo?.let { it.sourceDir = apk.path; it.publicSourceDir = apk.path }
        val icon = runCatching {
            val d = pi!!.applicationInfo!!.loadIcon(pm)
            Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, 144, 144); d.draw(android.graphics.Canvas(b)) }
        }.getOrNull()
        fun sigs(p: PackageInfo?): List<ByteArray> = if (android.os.Build.VERSION.SDK_INT >= 28) p?.signingInfo?.let { s -> (if (s.hasMultipleSigners()) s.apkContentsSigners else s.signingCertificateHistory)?.map { it.toByteArray() } } ?: emptyList()
            else p?.signatures?.map { it.toByteArray() } ?: emptyList()
        val mine = sigs(pi)
        val sha = mine.firstOrNull()?.let { MessageDigest.getInstance("SHA-256").digest(it).joinToString(":") { b -> "%02X".format(b) } }
        val installed = pi?.packageName?.let { runCatching { pm.getPackageInfo(it, if (android.os.Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES) }.getOrNull() }
        val same = if (installed == null || mine.isEmpty()) null else sigs(installed).any { a -> mine.any { it.contentEquals(a) } }
        val perms = pi?.requestedPermissions?.map { p ->
            runCatching { pm.getPermissionInfo(p, 0).loadLabel(pm).toString().replaceFirstChar { it.uppercase() } + "  (${p.substringAfterLast('.')})" }.getOrDefault(p.substringAfterLast('.'))
        }?.sorted() ?: emptyList()
        return AppDetails(Installers.info(ctx, f), icon, pi?.applicationInfo?.minSdkVersion, pi?.applicationInfo?.targetSdkVersion, perms, sha, same, splits, installed?.versionName)
    } finally { tmp?.delete() }
}

/** An app installer file (APK, XAPK, APKM, APKS): what it is, what it may do, and install or look inside. */
@Composable
fun AppFileViewer(file: File, o: Open, onClose: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val res = loadResult(file) { details(ctx, file) }
    val d = res?.getOrNull()
    var allPerms by remember { mutableStateOf(false) }
    ViewerScaffold(d?.info?.label ?: file.name, "App-Installationsdatei · ${fmtSize(file.length())}", { onClose(false) }) { m ->
        when {
            res == null -> Loading(m)
            d == null -> OpenError(file, errText(res.exceptionOrNull()!!), o, m)
            else -> Column(m.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    d.icon?.let { Image(it.asImageBitmap(), null, Modifier.size(56.dp)) }
                    Column(Modifier.padding(start = 14.dp)) {
                        Text(d.info?.label ?: file.nameWithoutExtension, style = MaterialTheme.typography.titleLarge)
                        Text("Version ${d.info?.version ?: "?"} (${d.info?.code ?: "?"})", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                d.info?.let { i ->
                    Text(i.status.text + (d.installedVersion?.let { if (i.status != ApkInfo.Status.NOT_INSTALLED) " · installiert: $it" else "" } ?: ""),
                        fontWeight = FontWeight.Medium, color = if (i.status == ApkInfo.Status.NEWER) com.multiapp.ui.Status.GUT.fg() else MaterialTheme.colorScheme.primary)
                }
                if (d.sameSigner == false) Text("Achtung: Anders signiert als die installierte App. Ein Update ist so nicht möglich, nur Deinstallieren und neu installieren.",
                    color = MaterialTheme.colorScheme.error)
                com.multiapp.ui.WrapRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { Installers.install(ctx, file)?.let { toast(ctx, it) } }) { Text("Installieren") }
                    o.browse?.let { b -> OutlinedButton(onClick = { b(file) }) { Text("Inhalt ansehen") } }
                }
                HorizontalDivider()
                Text("Paket: ${d.info?.pkg ?: "?"}")
                Text("Läuft ab ${androidName(d.minSdk)} · gebaut für ${androidName(d.targetSdk)}")
                if (d.splits.isNotEmpty()) Text("${d.splits.size} Teil-APKs: " + d.splits.take(8).joinToString(", ") + if (d.splits.size > 8) " …" else "",
                    style = MaterialTheme.typography.bodySmall)
                d.certSha256?.let { Text("Signatur (SHA-256): $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                HorizontalDivider()
                Text("Berechtigungen (${d.permissions.size})", style = MaterialTheme.typography.titleSmall)
                (if (allPerms) d.permissions else d.permissions.take(12)).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                if (d.permissions.size > 12 && !allPerms) TextButton(onClick = { allPerms = true }) { Text("Alle ${d.permissions.size} zeigen") }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ 3D models

/** STL, OBJ and GLB models: drag to turn, pinch to zoom. Shaded in one colour (no textures). */
@Composable
fun ModelViewer(file: File, onClose: () -> Unit) {
    val res = loadResult(file) { Models.open(file) }
    val mesh = res?.getOrNull()
    val dark = com.multiapp.ui.isAppDark()
    val accent = MaterialTheme.colorScheme.primary
    ViewerScaffold(file.nameWithoutExtension, mesh?.let { "%,d Dreiecke".format(java.util.Locale.GERMAN, it.count) + " · zum Drehen ziehen" }, onClose) { m ->
        when {
            res == null -> Loading(m)
            mesh == null -> OpenError(file, errText(res.exceptionOrNull()!!), null, m)
            else -> {
                val renderer = remember(mesh) { MeshRenderer(mesh, dark, floatArrayOf(accent.red, accent.green, accent.blue)) }
                var view by remember { mutableStateOf<GLSurfaceView?>(null) }
                DisposableEffect(Unit) { onDispose { view?.onPause() } }
                Box(m) {
                    AndroidView(factory = { c ->
                        object : GLSurfaceView(c) {
                            private var lx = 0f; private var ly = 0f; private var dist0 = 0f
                            init { setEGLContextClientVersion(2); setEGLConfigChooser(8, 8, 8, 8, 16, 0); setRenderer(renderer); renderMode = RENDERMODE_WHEN_DIRTY }
                            @android.annotation.SuppressLint("ClickableViewAccessibility")
                            override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
                                when (e.actionMasked) {
                                    android.view.MotionEvent.ACTION_DOWN -> { lx = e.x; ly = e.y }
                                    android.view.MotionEvent.ACTION_POINTER_DOWN -> if (e.pointerCount == 2) dist0 = Math.hypot((e.getX(0) - e.getX(1)).toDouble(), (e.getY(0) - e.getY(1)).toDouble()).toFloat()
                                    android.view.MotionEvent.ACTION_MOVE -> {
                                        if (e.pointerCount >= 2) {
                                            val d = Math.hypot((e.getX(0) - e.getX(1)).toDouble(), (e.getY(0) - e.getY(1)).toDouble()).toFloat()
                                            if (dist0 > 0) renderer.zoom = (renderer.zoom * d / dist0).coerceIn(.3f, 8f)
                                            dist0 = d
                                        } else {
                                            renderer.yaw += (e.x - lx) * .4f; renderer.pitch = (renderer.pitch + (e.y - ly) * .4f).coerceIn(-89f, 89f)
                                            lx = e.x; ly = e.y
                                        }
                                        requestRender()
                                    }
                                }
                                return true
                            }
                        }.also { view = it }
                    }, modifier = Modifier.fillMaxSize())
                    val (x, y, z) = renderer.dims
                    Text("Größe: %.1f × %.1f × %.1f (Einheiten der Datei, oft mm)".format(java.util.Locale.GERMAN, x, y, z),
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.BottomStart).padding(12.dp))
                }
            }
        }
    }
}

private class MeshRenderer(mesh: Mesh, private val dark: Boolean, private val color: FloatArray) : GLSurfaceView.Renderer {
    @Volatile var yaw = 30f
    @Volatile var pitch = 20f
    @Volatile var zoom = 1f
    val dims: Triple<Float, Float, Float>
    private val count = mesh.count * 3
    private val pos: FloatBuffer
    private val nrm: FloatBuffer
    private var prog = 0
    private val proj = FloatArray(16); private val viewM = FloatArray(16); private val model = FloatArray(16); private val mvp = FloatArray(16); private val tmp = FloatArray(16)

    init {
        val t = mesh.tris
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        for (i in t.indices step 3) {
            minX = minOf(minX, t[i]); maxX = maxOf(maxX, t[i]); minY = minOf(minY, t[i + 1]); maxY = maxOf(maxY, t[i + 1]); minZ = minOf(minZ, t[i + 2]); maxZ = maxOf(maxZ, t[i + 2])
        }
        dims = Triple(maxX - minX, maxY - minY, maxZ - minZ)
        val cx = (minX + maxX) / 2; val cy = (minY + maxY) / 2; val cz = (minZ + maxZ) / 2
        val s = 2f / maxOf(maxX - minX, maxY - minY, maxZ - minZ, 1e-6f)
        val p = FloatArray(t.size); val n = FloatArray(t.size)
        for (k in 0 until mesh.count) {
            val b = k * 9
            for (v in 0 until 3) { p[b + v * 3] = (t[b + v * 3] - cx) * s; p[b + v * 3 + 1] = (t[b + v * 3 + 1] - cy) * s; p[b + v * 3 + 2] = (t[b + v * 3 + 2] - cz) * s }
            // face normal
            val ux = p[b + 3] - p[b]; val uy = p[b + 4] - p[b + 1]; val uz = p[b + 5] - p[b + 2]
            val vx = p[b + 6] - p[b]; val vy = p[b + 7] - p[b + 1]; val vz = p[b + 8] - p[b + 2]
            var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
            val l = Math.sqrt((nx * nx + ny * ny + nz * nz).toDouble()).toFloat().coerceAtLeast(1e-12f)
            nx /= l; ny /= l; nz /= l
            for (v in 0 until 3) { n[b + v * 3] = nx; n[b + v * 3 + 1] = ny; n[b + v * 3 + 2] = nz }
        }
        fun buf(a: FloatArray) = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }
        pos = buf(p); nrm = buf(n)
    }

    private fun shader(type: Int, src: String) = GLES20.glCreateShader(type).also { GLES20.glShaderSource(it, src); GLES20.glCompileShader(it) }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        if (dark) GLES20.glClearColor(.08f, .08f, .1f, 1f) else GLES20.glClearColor(.96f, .96f, .98f, 1f)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        val vs = """
            uniform mat4 uMvp; uniform mat4 uModel; attribute vec3 aPos; attribute vec3 aNrm; varying float vL;
            void main(){ vec3 n = normalize((uModel * vec4(aNrm,0.0)).xyz); vL = 0.35 + 0.65 * abs(dot(n, normalize(vec3(0.4,0.6,1.0)))); gl_Position = uMvp * vec4(aPos,1.0); }
        """.trimIndent()
        val fs = """
            precision mediump float; uniform vec3 uCol; varying float vL; void main(){ gl_FragColor = vec4(uCol * vL, 1.0); }
        """.trimIndent()
        prog = GLES20.glCreateProgram().also { GLES20.glAttachShader(it, shader(GLES20.GL_VERTEX_SHADER, vs)); GLES20.glAttachShader(it, shader(GLES20.GL_FRAGMENT_SHADER, fs)); GLES20.glLinkProgram(it) }
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
        GLES20.glViewport(0, 0, w, h)
        Matrix.perspectiveM(proj, 0, 40f, w.toFloat() / h.coerceAtLeast(1), .1f, 100f)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        Matrix.setLookAtM(viewM, 0, 0f, 0f, 4f / zoom, 0f, 0f, 0f, 0f, 1f, 0f)
        Matrix.setIdentityM(model, 0)
        Matrix.rotateM(model, 0, pitch, 1f, 0f, 0f)
        Matrix.rotateM(model, 0, yaw, 0f, 1f, 0f)
        Matrix.multiplyMM(tmp, 0, viewM, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, proj, 0, tmp, 0)
        GLES20.glUseProgram(prog)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(prog, "uMvp"), 1, false, mvp, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(prog, "uModel"), 1, false, model, 0)
        GLES20.glUniform3fv(GLES20.glGetUniformLocation(prog, "uCol"), 1, color, 0)
        val a = GLES20.glGetAttribLocation(prog, "aPos"); val b = GLES20.glGetAttribLocation(prog, "aNrm")
        GLES20.glEnableVertexAttribArray(a); GLES20.glVertexAttribPointer(a, 3, GLES20.GL_FLOAT, false, 0, pos)
        GLES20.glEnableVertexAttribArray(b); GLES20.glVertexAttribPointer(b, 3, GLES20.GL_FLOAT, false, 0, nrm)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, count)
    }
}
