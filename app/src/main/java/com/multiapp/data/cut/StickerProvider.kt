package com.multiapp.data.cut

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.ParcelFileDescriptor
import java.io.File
import java.io.FileNotFoundException

/**
 * Hands the sticker packs to WhatsApp (pick 13A), the way WhatsApp describes it for sticker apps
 * (github.com/WhatsApp/stickers). Readable only with WhatsApp's own permission, and it gives out nothing but the packs'
 * names and finished stickers.
 */
class StickerProvider : ContentProvider() {
    companion object {
        fun authority(ctx: Context) = ctx.packageName + ".stickers"
        fun metadata(ctx: Context, pack: String): Uri = Uri.parse("content://${authority(ctx)}/metadata/$pack")
        private const val TRAY = "tray.png"
    }

    override fun onCreate() = true

    /** Packs WhatsApp may see: with enough stickers, all their files there. */
    private fun packs(ctx: Context) = Stickers.read(ctx).map { p -> p.copy(stickers = p.stickers.filter { Stickers.file(ctx, it).isFile }.take(Stickers.MOST)) }
        .filter { it.stickers.size >= Stickers.LEAST }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? {
        val ctx = context ?: return null
        val s = uri.pathSegments
        return when {
            s.size in 1..2 && s[0] == "metadata" -> MatrixCursor(arrayOf("sticker_pack_identifier", "sticker_pack_name", "sticker_pack_publisher", "sticker_pack_icon",
                "android_play_store_link", "ios_app_download_link", "sticker_pack_publisher_email", "sticker_pack_publisher_website",
                "sticker_pack_privacy_policy_website", "sticker_pack_license_agreement_website", "image_data_version", "whatsapp_will_not_cache_stickers", "animated_sticker_pack")).also { c ->
                packs(ctx).filter { s.size == 1 || it.id == s[1] }.forEach { p ->
                    c.addRow(arrayOf<Any?>(p.id, p.name.take(120), "Multi-App", TRAY, "", "", "", "", "", "", p.ver.toString(), 0, if (p.moving) 1 else 0))
                }
            }
            s.size == 2 && s[0] == "stickers" -> MatrixCursor(arrayOf("sticker_file_name", "sticker_emoji", "sticker_accessibility_text")).also { c ->
                packs(ctx).firstOrNull { it.id == s[1] }?.stickers?.forEach { x -> c.addRow(arrayOf<Any?>("${x.id}.webp", Stickers.emojis(x).joinToString(","), null)) }
            }
            else -> null
        }?.also { it.setNotificationUri(ctx.contentResolver, uri) }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        val ctx = context ?: return null
        val s = uri.pathSegments
        if (mode != "r" || s.size != 3 || s[0] != "stickers_asset") throw FileNotFoundException(uri.toString())
        val p = packs(ctx).firstOrNull { it.id == s[1] } ?: throw FileNotFoundException(uri.toString())
        // only names from the pack itself, so no other file can be asked for
        val f = if (s[2] == TRAY) tray(ctx, p) else p.stickers.firstOrNull { "${it.id}.webp" == s[2] }?.let { Stickers.file(ctx, it) }
        if (f == null || !f.isFile) throw FileNotFoundException(uri.toString())
        return AssetFileDescriptor(ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY), 0, f.length())
    }

    private fun tray(ctx: Context, p: StickerPack): File? {
        val f = File(File(ctx.cacheDir, "sticker-tray").apply { mkdirs() }, "${p.id}-${p.ver}.png")
        if (!f.isFile) {
            val b = BitmapFactory.decodeFile(Stickers.file(ctx, p.stickers.first()).path) ?: return null
            f.parentFile?.listFiles()?.filter { it.name.startsWith(p.id + "-") }?.forEach { it.delete() }
            f.writeBytes(StickerArt.tray(b))
        }
        return f
    }

    override fun getType(uri: Uri): String? {
        val a = authority(context ?: return null); val s = uri.pathSegments
        return when {
            s.size == 1 && s[0] == "metadata" -> "vnd.android.cursor.dir/vnd.$a.metadata"
            s.size == 2 && s[0] == "metadata" -> "vnd.android.cursor.item/vnd.$a.metadata"
            s.size == 2 && s[0] == "stickers" -> "vnd.android.cursor.dir/vnd.$a.stickers"
            s.size == 3 && s[0] == "stickers_asset" -> if (s[2] == TRAY) "image/png" else "image/webp"
            else -> null
        }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?) = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?) = 0
}
