package com.multiapp.data

import android.content.Context
import android.os.Bundle
import android.support.v4.media.MediaBrowserCompat
import android.support.v4.media.MediaDescriptionCompat
import androidx.media.MediaBrowserServiceCompat
import java.io.File

/**
 * Android Auto (features 5A): the car browses Playlists, Alben and Interpreten of Multi-App's music and plays them
 * through the normal player (same queue, notification and widget). Works offline; only the car's own system and
 * Multi-App itself see the library.
 */
object MusicAuto {
    const val ROOT = "root"
    private const val PL = "pl"
    private const val AL = "al"
    private const val AR = "ar"
    private const val SHUFFLE = "shuffle"

    private fun music(): List<AudioLib.Track> = AudioLib.visible().filter { AudioLib.kind(it) == AudioLib.Kind.MUSIC }

    private fun browsable(id: String, title: String, sub: String? = null) = MediaBrowserCompat.MediaItem(
        MediaDescriptionCompat.Builder().setMediaId(id).setTitle(title).setSubtitle(sub).build(), MediaBrowserCompat.MediaItem.FLAG_BROWSABLE)

    private fun playable(id: String, title: String, sub: String?) = MediaBrowserCompat.MediaItem(
        MediaDescriptionCompat.Builder().setMediaId(id).setTitle(title).setSubtitle(sub).build(), MediaBrowserCompat.MediaItem.FLAG_PLAYABLE)

    /** The tracks behind „pl:Name“, „al:key“ or „all“, in playing order. */
    private fun source(src: String): List<File> = when {
        src.startsWith("$PL:") -> {
            val name = src.removePrefix("$PL:")
            AudioLib.user.playlists.firstOrNull { it.name == name }?.paths?.map { File(it) }?.filter { it.isFile }.orEmpty()
        }
        src.startsWith("$AL:") -> {
            val key = src.removePrefix("$AL:")
            AudioLib.albums(music()).firstOrNull { it.key == key }?.tracks?.map { it.file }.orEmpty()
        }
        else -> music().map { it.file }
    }

    fun children(ctx: Context, parent: String): List<MediaBrowserCompat.MediaItem> {
        AudioLib.load(ctx)
        if (AudioLib.tracks.isEmpty()) runCatching { AudioLib.scan(ctx) }
        val all = music()
        return when {
            parent == ROOT -> listOf(
                playable(SHUFFLE, "Alle Titel zufällig", "${all.size} Titel"),
                browsable(PL, "Playlists"), browsable(AL, "Alben"), browsable(AR, "Interpreten"))
            parent == PL -> AudioLib.user.playlists.map { browsable("$PL:${it.name}", it.name, "${it.paths.size} Titel") }
            parent == AL -> AudioLib.albums(all).sortedBy { it.title.lowercase() }.map { browsable("$AL:${it.key}", it.title, it.artist) }
            parent == AR -> all.map { it.artist.ifBlank { "Unbekannt" } }.distinct().sortedBy { it.lowercase() }.map { browsable("$AR:$it", it) }
            parent.startsWith("$AR:") -> {
                val who = parent.removePrefix("$AR:")
                AudioLib.albums(all.filter { it.artist.ifBlank { "Unbekannt" } == who }).map { browsable("$AL:${it.key}", it.title, it.artist) }
            }
            parent.startsWith("$PL:") || parent.startsWith("$AL:") ->
                source(parent).mapIndexed { i, f -> playable("t:$parent:$i", Music.titleOf(f), Music.artistOf(f)) }
            else -> emptyList()
        }
    }

    /** „t:<source>:<index>“ plays that source from that title; „shuffle“ plays all music shuffled. */
    fun play(ctx: Context, mediaId: String) {
        AudioLib.load(ctx)
        if (mediaId == SHUFFLE) {
            val all = source("all")
            if (all.isNotEmpty()) Music.playQueue(ctx, all, (all.indices).random(), shuffled = true)
            return
        }
        if (!mediaId.startsWith("t:")) {
            // a playlist or album as a whole
            val files = source(mediaId)
            if (files.isNotEmpty()) Music.playQueue(ctx, files, 0)
            return
        }
        val rest = mediaId.removePrefix("t:")
        val cut = rest.lastIndexOf(':')
        if (cut <= 0) return
        val files = source(rest.substring(0, cut))
        val i = rest.substring(cut + 1).toIntOrNull() ?: 0
        if (files.isNotEmpty()) Music.playQueue(ctx, files, i.coerceIn(0, files.lastIndex))
    }
}

/** The car's way in (MediaBrowserService). Only Android Auto / Automotive and the phone's system may browse. */
class MusicBrowserService : MediaBrowserServiceCompat() {
    private val io = java.util.concurrent.Executors.newSingleThreadExecutor()
    private val trusted = setOf("com.google.android.projection.gearhead", "com.google.android.carassistant",
        "com.android.systemui", "com.google.android.autosimulator")

    override fun onCreate() {
        super.onCreate()
        Music.keepSession = true
        sessionToken = Music.sessionFor(this).sessionToken
    }

    override fun onDestroy() {
        Music.keepSession = false
        io.shutdown()
        super.onDestroy()
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?): BrowserRoot =
        if (clientPackageName in trusted || clientPackageName == packageName || clientUid == android.os.Process.SYSTEM_UID)
            BrowserRoot(MusicAuto.ROOT, null)
        else BrowserRoot("none", null)

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaBrowserCompat.MediaItem>>) {
        if (parentId == "none") { result.sendResult(mutableListOf()); return }
        result.detach()
        io.execute {
            val items = runCatching { MusicAuto.children(applicationContext, parentId) }.getOrDefault(emptyList())
            result.sendResult(items.toMutableList())
        }
    }
}
