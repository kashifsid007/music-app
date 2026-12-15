package com.raag.music

import android.app.Application
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import java.io.IOException
import java.util.concurrent.TimeUnit

class RaagApp : Application() {
    override fun onCreate() {
        super.onCreate()
        NewPipe.init(NativeDownloader())
        CloudLibrary.initialize(this)
    }
}

class NativeDownloader : Downloader() {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .build()

    override fun execute(request: Request): Response {
        val method = request.httpMethod()
        val builder = okhttp3.Request.Builder().url(request.url())
        request.headers().forEach { (key, values) -> values.forEach { builder.addHeader(key, it) } }
        if (!request.headers().keys.any { it.equals("User-Agent", true) }) builder.header("User-Agent", "Raag/0.5 Android")
        val bytes = request.dataToSend()
        val body = if (method == "GET" || method == "HEAD") null else (bytes ?: byteArrayOf()).toRequestBody()
        client.newCall(builder.method(method, body).build()).execute().use { response ->
            if (response.code == 429 || response.code == 403) throw IOException("The source declined this request. Try again later or choose another recording.")
            val text = response.body?.string().orEmpty()
            if (text.length > 12_000_000) throw IOException("Source response is too large.")
            return Response(response.code, response.message, response.headers.toMultimap(), text, response.request.url.toString())
        }
    }
}

class NativeCatalog {
    private val service get() = ServiceList.YouTube

    @Synchronized
    fun search(query: String): List<Track> {
        require(query.isNotBlank() && query.length <= 200) { "Enter a song or artist, up to 200 characters." }
        val handler = service.searchQHFactory.fromQuery(query.trim(), listOf("videos"), "")
        return SearchInfo.getInfo(service, handler).relatedItems.filterIsInstance<StreamInfoItem>()
            .filter { it.duration in 1..7200 }
            .take(30)
            .map { Track(it.url, it.name, it.uploaderName.orEmpty(), "Online", false, artwork = it.thumbnails.lastOrNull()?.url.orEmpty()) }
    }

    @Synchronized
    fun resolve(track: Track): ResolvedAudio {
        if (track.local) return ResolvedAudio(track.url, null)
        val info = StreamInfo.getInfo(service, track.url)
        val audio = info.audioStreams.filter { it.isUrl && it.content.startsWith("https://") }
            .maxByOrNull { it.averageBitrate }
            ?: throw IOException("No playable audio is available for this recording.")
        return ResolvedAudio(audio.content, audio.format?.mimeType)
    }
}

data class ResolvedAudio(val url: String, val mime: String?)
data class Track(val url: String, val title: String, val artist: String = "", val collection: String = "", val liked: Boolean = false,
    val artwork: String = "", val lastPlayedAt: Long = 0, val playCount: Long = 0, val updatedAt: Long = 0) {
    val local: Boolean get() = url.startsWith("content://")
}
