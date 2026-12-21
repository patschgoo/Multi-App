package com.multiapp.data.net

import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.SecureRandom
import java.util.concurrent.Executors

/**
 * "WLAN-Übertragung": open http://<phone>:8080 in any browser on the same Wi-Fi, enter the code
 * shown on the phone, then browse, download and drop files to upload. Only while switched on.
 */
class WebServer(private val root: File, val pin: String, val port: Int = 8080, private val onLocked: () -> Unit = {}) {
    private var server: ServerSocket? = null
    private val pool = Executors.newCachedThreadPool()
    private val tokens = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    /** Wrong codes from all devices; after 10 the transfer takes no code any more until it is switched on again. */
    private val fails = java.util.concurrent.atomic.AtomicInteger(0)
    val locked get() = fails.get() >= MAX_FAILS

    companion object { const val MAX_FAILS = 10 }

    fun start() {
        val s = ServerSocket()
        s.reuseAddress = true
        s.bind(InetSocketAddress(port))
        server = s
        pool.execute {
            while (!s.isClosed) {
                val c = runCatching { s.accept() }.getOrNull() ?: break
                // Only devices in the local network (Wi-Fi, hotspot)
                if (!LocalNet.isLocal(c.inetAddress)) { runCatching { c.close() }; continue }
                pool.execute { runCatching { c.soTimeout = 60_000; ShareService.busy { handle(c) } }; runCatching { c.close() } }
            }
        }
    }

    fun stop() { runCatching { server?.close() }; pool.shutdownNow() }

    private fun readLine(i: InputStream): String? {
        val sb = StringBuilder()
        while (true) {
            val b = i.read()
            if (b < 0) return if (sb.isEmpty()) null else sb.toString()
            if (b == '\n'.code) return sb.toString().trimEnd('\r')
            sb.append(b.toChar())
            if (sb.length > 8192) return null
        }
    }

    private fun handle(sock: Socket) {
        val inp = BufferedInputStream(sock.getInputStream())
        val out = sock.getOutputStream()
        val req = readLine(inp) ?: return
        val (method, target) = req.split(' ').let { (it.getOrNull(0) ?: "") to (it.getOrNull(1) ?: "/") }
        val headers = mutableMapOf<String, String>()
        var count = 0
        while (true) {
            val h = readLine(inp) ?: break
            if (h.isEmpty()) break
            if (++count > 100) return
            headers[h.substringBefore(':').trim().lowercase()] = h.substringAfter(':').trim()
        }
        val path = target.substringBefore('?')
        val q = target.substringAfter('?', "").split('&').filter { it.contains('=') }
            .associate { URLDecoder.decode(it.substringBefore('='), "UTF-8") to URLDecoder.decode(it.substringAfter('='), "UTF-8") }
        val token = headers["cookie"]?.split(';')?.map { it.trim() }?.firstOrNull { it.startsWith("mt=") }?.removePrefix("mt=")
        val ok = token != null && token in tokens

        if (path == "/login" && method == "POST") {
            val len = headers["content-length"]?.toIntOrNull() ?: 0
            val buf = ByteArray(minOf(len, 200)); var got = 0
            while (got < buf.size) { val n = inp.read(buf, got, buf.size - got); if (n < 0) break; got += n }
            val body = String(buf, 0, got)
            val code = body.substringAfter("pin=", "").take(6)
            if (locked) { send(out, 200, "text/html; charset=utf-8", page(login = true, lockedOut = true).toByteArray()); return }
            if (code == pin) {
                val t = ByteArray(18).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
                tokens += t
                send(out, 303, "text/plain", "".toByteArray(), "Location: /\r\nSet-Cookie: mt=$t; HttpOnly; SameSite=Strict; Path=/\r\n")
            } else {
                val now = fails.incrementAndGet()
                if (now == MAX_FAILS) onLocked()
                Thread.sleep(1000)
                send(out, 200, "text/html; charset=utf-8", page(login = true, wrong = true, lockedOut = now >= MAX_FAILS).toByteArray())
            }
            return
        }
        if (!ok) { send(out, 200, "text/html; charset=utf-8", page(login = true).toByteArray()); return }

        fun file(p: String?): File? {
            val f = File(root, p ?: "/").canonicalFile
            return if (f.path == root.canonicalPath || f.path.startsWith(root.canonicalPath + "/")) f else null
        }
        when {
            path == "/" -> send(out, 200, "text/html; charset=utf-8", page(login = false).toByteArray())
            path == "/api/list" -> {
                val d = file(q["p"])?.takeIf { it.isDirectory } ?: return send(out, 404, "text/plain", "nicht gefunden".toByteArray())
                val arr = org.json.JSONArray()
                (d.listFiles()?.filter { !it.name.startsWith(".") }?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList())
                    .forEach { arr.put(org.json.JSONObject().put("n", it.name).put("d", it.isDirectory).put("s", it.length()).put("t", it.lastModified())) }
                send(out, 200, "application/json", arr.toString().toByteArray())
            }
            path == "/dl" -> {
                val f = file(q["p"])?.takeIf { it.isFile } ?: return send(out, 404, "text/plain", "nicht gefunden".toByteArray())
                val name = java.net.URLEncoder.encode(f.name, "UTF-8").replace("+", "%20")
                out.write(("HTTP/1.1 200 OK\r\nContent-Type: application/octet-stream\r\nContent-Length: ${f.length()}\r\n" +
                    "Content-Disposition: attachment; filename*=UTF-8''$name\r\nConnection: close\r\n\r\n").toByteArray())
                f.inputStream().use { it.copyTo(out, 1 shl 16) }
                out.flush()
            }
            path == "/up" && method == "PUT" -> {
                val dir = file(q["p"])?.takeIf { it.isDirectory } ?: return send(out, 404, "text/plain", "nicht gefunden".toByteArray())
                val name = File(q["n"] ?: "upload").name
                var dest = File(dir, name); var i = 2
                while (dest.exists()) { dest = File(dir, name.substringBeforeLast('.') + " ($i)" + name.substringAfterLast('.', "").let { if (it.isEmpty()) "" else ".$it" }); i++ }
                var left = headers["content-length"]?.toLongOrNull() ?: 0
                // hidden „.name.part“ until everything arrived; a cut-off upload is deleted, never kept with the real name
                val part = File(dir, "." + dest.name + ".part")
                try {
                    part.outputStream().use { o ->
                        val buf = ByteArray(1 shl 16)
                        while (left > 0) { val n = inp.read(buf, 0, minOf(buf.size.toLong(), left).toInt()); if (n < 0) break; o.write(buf, 0, n); left -= n }
                    }
                } catch (e: Throwable) { part.delete(); throw e }
                if (left > 0 || !part.renameTo(dest)) {
                    part.delete()
                    return send(out, 400, "text/plain", "${dest.name} nicht vollständig übertragen. Nichts gespeichert.".toByteArray())
                }
                android.media.MediaScannerConnection.scanFile(com.multiapp.data.Store.app, arrayOf(dest.path), null, null)
                send(out, 200, "text/plain", "ok".toByteArray())
            }
            path == "/mkdir" && method == "POST" -> {
                val d = file(q["p"]); val ok2 = d != null && File(d, File(q["n"] ?: "").name).mkdirs()
                send(out, if (ok2) 200 else 400, "text/plain", "".toByteArray())
            }
            else -> send(out, 404, "text/plain", "nicht gefunden".toByteArray())
        }
    }

    private fun send(out: OutputStream, code: Int, type: String, body: ByteArray, extra: String = "") {
        val text = mapOf(200 to "OK", 303 to "See Other", 400 to "Bad Request", 404 to "Not Found")[code] ?: "OK"
        out.write("HTTP/1.1 $code $text\r\nContent-Type: $type\r\nContent-Length: ${body.size}\r\n${extra}Cache-Control: no-store\r\nConnection: close\r\n\r\n".toByteArray())
        out.write(body); out.flush()
    }

    private fun page(login: Boolean, wrong: Boolean = false, lockedOut: Boolean = false): String = """<!DOCTYPE html><html lang="de"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1"><title>Multi-App · WLAN-Übertragung</title>
<style>
:root{color-scheme:light dark;--bg:light-dark(#f4f3fb,#121318);--card:light-dark(#fff,#1b1c22);--ink:light-dark(#1a1b21,#e3e2e9);--mu:light-dark(#5b5d66,#a6a8b4);--pr:light-dark(#3755c3,#b8c4ff)}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--ink);font:16px/1.5 system-ui,sans-serif}
header{padding:20px 24px 8px;max-width:960px;margin:auto}h1{font-size:28px;margin:0}p{color:var(--mu);margin:4px 0}
main{max-width:960px;margin:auto;padding:0 16px 40px}.card{background:var(--card);border-radius:18px;padding:8px 0;margin-top:12px}
.row{display:flex;align-items:center;gap:12px;padding:10px 16px;cursor:pointer;border-radius:10px}.row:hover{background:color-mix(in srgb,var(--pr) 10%,transparent)}
.ic{width:34px;height:34px;border-radius:9px;display:grid;place-items:center;font-size:18px;background:color-mix(in srgb,var(--pr) 18%,transparent)}
.n{flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}.s{color:var(--mu);font-size:13px}
#crumb{display:flex;flex-wrap:wrap;gap:4px;margin-top:12px}#crumb a{color:var(--pr);cursor:pointer;text-decoration:none}
#drop{margin-top:12px;border:2px dashed var(--pr);border-radius:18px;padding:22px;text-align:center;color:var(--mu)}#drop.on{background:color-mix(in srgb,var(--pr) 12%,transparent)}
button,input{font:inherit;border-radius:12px;border:1px solid var(--mu);padding:10px 14px;background:var(--card);color:var(--ink)}button{background:var(--pr);color:light-dark(#fff,#0a2a86);border:0;cursor:pointer;min-height:44px}
form{display:flex;gap:8px;margin-top:16px}input{letter-spacing:.3em;width:10em;text-align:center}.err{color:#d33}
progress{width:100%;height:8px}
</style></head><body><header><h1>Multi-App</h1><p>${if (login) "Gib den Code ein, der auf deinem Handy angezeigt wird." else "Dateien auf deinem Handy. Zum Hochladen Dateien hierher ziehen."}</p></header><main>
${if (login) """<form method="post" action="/login"><input name="pin" inputmode="numeric" autocomplete="one-time-code" maxlength="6" autofocus><button>Verbinden</button></form>${if (lockedOut) "<p class=err>Zu viele falsche Codes. Schalte die WLAN-Übertragung auf dem Handy aus und wieder ein, dann gibt es einen neuen Code.</p>" else if (wrong) "<p class=err>Falscher Code.</p>" else ""}"""
else """<div id="crumb"></div><div id="drop">Dateien hierher ziehen oder <label style="color:var(--pr);cursor:pointer">auswählen<input type="file" multiple hidden id="pick"></label> · <a href="#" id="mk" style="color:var(--pr)">Neuer Ordner</a><div id="prog"></div></div><div class="card" id="list"></div>
<script>{
let cur='/';const L=document.getElementById('list'),C=document.getElementById('crumb'),D=document.getElementById('drop'),P=document.getElementById('prog');
const esc=s=>s.replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const size=b=>b<1024?b+' B':b<1048576?(b/1024).toFixed(0)+' KB':b<1073741824?(b/1048576).toFixed(1)+' MB':(b/1073741824).toFixed(2)+' GB';
const icon=(d,n)=>d?'📁':/\.(jpe?g|png|gif|webp|heic)$/i.test(n)?'🖼️':/\.(mp4|mkv|mov|webm)$/i.test(n)?'🎬':/\.(mp3|m4a|flac|wav|ogg)$/i.test(n)?'🎵':/\.(zip|rar|7z|tar|gz)$/i.test(n)?'🗜️':/\.apk$/i.test(n)?'🤖':'📄';
async function load(p){cur=p;const r=await fetch('/api/list?p='+encodeURIComponent(p));const a=await r.json();
const parts=p.split('/').filter(Boolean);let acc='';C.innerHTML='<a data-p="/">Speicher</a>'+parts.map(x=>{acc+='/'+x;return ' › <a data-p="'+esc(acc)+'">'+esc(x)+'</a>'}).join('');
L.innerHTML=a.length?a.map(f=>'<div class=row data-d="'+f.d+'" data-n="'+esc(f.n)+'"><span class=ic>'+icon(f.d,f.n)+'</span><span class=n>'+esc(f.n)+'</span><span class=s>'+(f.d?'':size(f.s))+'</span></div>').join(''):'<p style="padding:8px 16px">Leerer Ordner</p>';}
C.onclick=e=>{const p=e.target.dataset.p;if(p)load(p)};
L.onclick=e=>{const r=e.target.closest('.row');if(!r)return;const p=(cur.endsWith('/')?cur:cur+'/')+r.dataset.n;if(r.dataset.d==='true')load(p);else location.href='/dl?p='+encodeURIComponent(p)};
async function up(files){for(const f of files){P.innerHTML=esc(f.name)+'<progress></progress>';const bar=P.querySelector('progress');
await new Promise(res=>{const x=new XMLHttpRequest();x.open('PUT','/up?p='+encodeURIComponent(cur)+'&n='+encodeURIComponent(f.name));x.upload.onprogress=e=>{bar.max=e.total;bar.value=e.loaded};x.onloadend=res;x.send(f)})}
P.textContent=files.length+' Datei(en) hochgeladen';load(cur)}
D.ondragover=e=>{e.preventDefault();D.classList.add('on')};D.ondragleave=()=>D.classList.remove('on');D.ondrop=e=>{e.preventDefault();D.classList.remove('on');up([...e.dataTransfer.files])};
document.getElementById('pick').onchange=e=>up([...e.target.files]);
document.getElementById('mk').onclick=async e=>{e.preventDefault();const n=prompt('Name des Ordners');if(n){await fetch('/mkdir?p='+encodeURIComponent(cur)+'&n='+encodeURIComponent(n),{method:'POST'});load(cur)}};
load('/');}</script>"""}
</main></body></html>"""
}
