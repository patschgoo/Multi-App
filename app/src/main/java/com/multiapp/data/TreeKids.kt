package com.multiapp.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import java.io.InputStream

/** Folders picked with the system picker, read with one question per folder instead of one per file. */
object TreeKids {
    class Kid(val uri: Uri, val name: String, val dir: Boolean, val size: Long?, val time: Long)

    /** Everything directly in the folder [dir] (a document uri inside a picked tree). */
    fun list(ctx: Context, dir: Uri): Map<String, Kid> {
        val id = DocumentsContract.getDocumentId(dir)
        val out = LinkedHashMap<String, Kid>()
        ctx.contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(dir, id),
            arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED),
            null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                out[name] = Kid(DocumentsContract.buildDocumentUriUsingTree(dir, c.getString(0)), name, c.getString(2) == Document.MIME_TYPE_DIR,
                    if (c.isNull(3)) null else c.getLong(3), if (c.isNull(4)) 0L else c.getLong(4))
            }
        } ?: throw IllegalStateException("Ziel-Ordner nicht erreichbar")
        return out
    }

    fun create(ctx: Context, dir: Uri, name: String, mime: String = "application/octet-stream"): Uri =
        DocumentsContract.createDocument(ctx.contentResolver, dir, mime, name) ?: throw IllegalStateException("$name konnte nicht angelegt werden")

    fun mkdir(ctx: Context, dir: Uri, name: String): Uri = create(ctx, dir, name, Document.MIME_TYPE_DIR)

    /** Copies [input] into [file]; returns the bytes written. */
    fun write(ctx: Context, file: Uri, input: InputStream): Long =
        (Backup.openTruncating(ctx, file) ?: throw IllegalStateException("Ziel nicht schreibbar")).use { o -> input.copyTo(o, 1 shl 16) }

    /**
     * Did [bytes] really arrive in [file]? A size the provider tells must fit; 0 or no size is looked at by reading
     * the first byte, because cloud apps often tell the size only later.
     */
    fun arrived(ctx: Context, file: Uri, told: Long?, bytes: Long): Boolean {
        if (told != null && told > 0) return told == bytes
        if (bytes == 0L) return true
        return runCatching { ctx.contentResolver.openInputStream(file)?.use { it.read() >= 0 } == true }.getOrDefault(false)
    }
}
