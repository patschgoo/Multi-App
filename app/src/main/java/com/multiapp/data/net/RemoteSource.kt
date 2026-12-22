package com.multiapp.data.net

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream

/** Lets the player read films and music straight from a server (long-run 13A); everything else goes the usual way. */
@OptIn(UnstableApi::class)
class RemoteSource : BaseDataSource(true) {
    private var uri: Uri? = null
    private var inp: InputStream? = null
    private var left = C.LENGTH_UNSET.toLong()
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)
        val path = dataSpec.uri.path ?: throw IOException("Kein Pfad")
        val size = RemoteFiles.size(path)
        if (size >= 0 && dataSpec.position > size) throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        left = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            size >= 0 -> size - dataSpec.position
            else -> C.LENGTH_UNSET.toLong()
        }
        inp = if (left == 0L) java.io.ByteArrayInputStream(ByteArray(0)) else BufferedInputStream(RemoteFiles.open(path, dataSpec.position), 1 shl 18)
        opened = true
        transferStarted(dataSpec)
        return left
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (left == 0L) return C.RESULT_END_OF_INPUT
        val n = inp!!.read(buffer, offset, if (left > 0) minOf(length.toLong(), left).toInt() else length)
        if (n < 0) { if (left > 0) throw IOException("Die Verbindung ist abgerissen"); return C.RESULT_END_OF_INPUT }
        if (left > 0) left -= n
        bytesTransferred(n)
        return n
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        val i = inp
        inp = null
        try { i?.close() } finally { if (opened) { opened = false; transferEnded() } }
    }

    /** http(s) for podcasts (long-run 19B), the own servers for the rest. */
    private class Pick : DataSource {
        private val web = androidx.media3.datasource.DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent("Multi-App (Android)").createDataSource()
        private val own = RemoteSource()
        private var now: DataSource = own
        override fun addTransferListener(l: androidx.media3.datasource.TransferListener) { web.addTransferListener(l); own.addTransferListener(l) }
        override fun open(dataSpec: DataSpec): Long { now = if (dataSpec.uri.scheme == "http" || dataSpec.uri.scheme == "https") web else own; return now.open(dataSpec) }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int = now.read(buffer, offset, length)
        override fun getUri(): Uri? = now.uri
        override fun getResponseHeaders(): Map<String, List<String>> = now.responseHeaders
        override fun close() = now.close()
    }

    companion object {
        /** Files and content as always, „multiapp-server:“ through a connection to the server. */
        fun factory(ctx: Context): DataSource.Factory = DefaultDataSource.Factory(ctx, DataSource.Factory { Pick() })
    }
}

