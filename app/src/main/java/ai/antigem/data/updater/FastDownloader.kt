package ai.antigem.data.updater

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * High-speed parallel HTTP Range downloader for Redo AI updates and sandbox bootstrap.
 * Splits large downloads across up to [parallelConnections] concurrent byte-range streams
 * with per-chunk retries, live MB/s speed and ETA, and optional SHA-256 verification.
 * Falls back cleanly to a single buffered 256 KB stream if the server does not advertise ranges.
 */
object FastDownloader {

    data class Progress(
        val bytesDownloaded: Long,
        val totalBytes: Long,
        val fraction: Float,
        val bytesPerSec: Long,
        val etaSeconds: Long,
        val parallelStreams: Int
    ) {
        val speedText: String get() = "${formatBytes(bytesPerSec)}/s"
        val downloadedText: String get() = formatBytes(bytesDownloaded)
        val totalText: String get() = if (totalBytes > 0) formatBytes(totalBytes) else "…"
        val etaText: String
            get() = when {
                etaSeconds <= 0L -> ""
                etaSeconds < 60L -> "${etaSeconds}s left"
                else -> "${etaSeconds / 60}m ${etaSeconds % 60}s left"
            }
    }

    private const val MIN_PARALLEL_BYTES = 2L * 1024 * 1024 // 2 MB
    private const val DEFAULT_STREAMS = 8
    private const val BUFFER_BYTES = 256 * 1024 // 256 KB I/O buffer
    private const val MAX_CHUNK_RETRIES = 3

    val client: OkHttpClient by lazy {
        val dispatcher = Dispatcher().apply {
            maxRequests = 32
            maxRequestsPerHost = 16
        }
        OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(16, 2, TimeUnit.MINUTES))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    suspend fun download(
        url: String,
        destination: File,
        userAgent: String = "RedoAI-FastDownloader/1.1",
        parallelConnections: Int = DEFAULT_STREAMS,
        expectedSize: Long = -1L,
        expectedSha256: String? = null,
        onProgress: (Progress) -> Unit
    ): Long = withContext(Dispatchers.IO) {
        destination.parentFile?.mkdirs()
        val probe = probeUrl(url, userAgent)
        val total = when {
            probe.contentLength > 0L -> probe.contentLength
            expectedSize > 0L -> expectedSize
            else -> -1L
        }
        val finalUrl = probe.finalUrl
        val streams = if (probe.supportsRanges && total >= MIN_PARALLEL_BYTES) {
            parallelConnections.coerceIn(2, 8)
        } else 1

        val startMs = System.currentTimeMillis()
        val downloaded = AtomicLong(0L)
        val lastEmitMs = AtomicLong(0L)

        fun emit(force: Boolean = false) {
            val now = System.currentTimeMillis()
            val prev = lastEmitMs.get()
            if (!force && now - prev < 100L) return
            if (!force && !lastEmitMs.compareAndSet(prev, now)) return
            val bytes = downloaded.get()
            val elapsedSec = ((now - startMs).coerceAtLeast(1L)) / 1000.0
            val speed = (bytes / elapsedSec).toLong()
            val frac = if (total > 0) (bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
            val eta = if (total > 0 && speed > 0) ((total - bytes).coerceAtLeast(0L) / speed) else -1L
            onProgress(Progress(bytes, total, frac, speed, eta, streams))
        }

        val tempTarget = File(destination.parentFile, "${destination.name}.dl")
        if (tempTarget.exists()) tempTarget.delete()

        if (streams > 1) {
            val chunkSize = total / streams
            RandomAccessFile(tempTarget, "rw").use { raf ->
                raf.setLength(total)
            }
            try {
                coroutineScope {
                    (0 until streams).map { idx ->
                        val start = idx * chunkSize
                        val end = if (idx == streams - 1) total - 1 else (start + chunkSize - 1)
                        async(Dispatchers.IO) {
                            downloadChunkWithRetry(finalUrl, userAgent, tempTarget, start, end, downloaded) {
                                emit(false)
                            }
                        }
                    }.awaitAll()
                }
            } catch (e: Exception) {
                tempTarget.delete()
                // Fallback cleanly to single-stream download if range server misbehaves mid-transfer
                downloadSingleStream(url, userAgent, tempTarget, downloaded) { emit(false) }
            }
        } else {
            downloadSingleStream(url, userAgent, tempTarget, downloaded) { emit(false) }
        }

        val actualSize = tempTarget.length()
        if (expectedSize > 0 && actualSize != expectedSize) {
            tempTarget.delete()
            throw java.io.IOException("Downloaded size mismatch ($actualSize vs $expectedSize bytes)")
        }
        if (!expectedSha256.isNullOrBlank()) {
            val got = sha256Hex(tempTarget)
            if (!got.equals(expectedSha256, ignoreCase = true)) {
                tempTarget.delete()
                throw java.io.IOException("Integrity check failed (SHA-256 mismatch)")
            }
        }

        if (destination.exists()) destination.delete()
        if (!tempTarget.renameTo(destination)) {
            tempTarget.copyTo(destination, overwrite = true)
            tempTarget.delete()
        }
        emit(force = true)
        actualSize
    }

    private data class ProbeResult(val finalUrl: String, val contentLength: Long, val supportsRanges: Boolean)

    private fun probeUrl(url: String, userAgent: String): ProbeResult {
        return try {
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", userAgent)
                .header("Accept-Encoding", "identity")
                .build()
            client.newCall(req).execute().use { resp ->
                val len = resp.header("Content-Length")?.toLongOrNull() ?: -1L
                val acceptRanges = resp.header("Accept-Ranges")?.contains("bytes", ignoreCase = true) == true
                ProbeResult(resp.request.url.toString(), len, acceptRanges)
            }
        } catch (_: Exception) {
            ProbeResult(url, -1L, false)
        }
    }

    private fun downloadChunkWithRetry(
        url: String,
        userAgent: String,
        target: File,
        start: Long,
        end: Long,
        downloaded: AtomicLong,
        onTick: () -> Unit
    ) {
        var lastErr: Exception? = null
        for (attempt in 1..MAX_CHUNK_RETRIES) {
            var writtenThisAttempt = 0L
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", userAgent)
                    .header("Accept-Encoding", "identity")
                    .header("Range", "bytes=$start-$end")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code != 206) {
                        throw java.io.IOException("Server returned HTTP ${resp.code} instead of 206 for byte range")
                    }
                    val body = resp.body ?: throw java.io.IOException("Empty range body")
                    RandomAccessFile(target, "rw").use { raf ->
                        raf.seek(start)
                        body.byteStream().use { input ->
                            val buf = ByteArray(BUFFER_BYTES)
                            while (true) {
                                val read = input.read(buf)
                                if (read == -1) break
                                raf.write(buf, 0, read)
                                writtenThisAttempt += read
                                downloaded.addAndGet(read.toLong())
                                onTick()
                            }
                        }
                    }
                }
                val expectedChunk = end - start + 1
                if (writtenThisAttempt < expectedChunk) {
                    downloaded.addAndGet(-writtenThisAttempt)
                    throw java.io.IOException("Short range read ($writtenThisAttempt/$expectedChunk)")
                }
                return
            } catch (e: Exception) {
                downloaded.addAndGet(-writtenThisAttempt)
                lastErr = e
                if (attempt < MAX_CHUNK_RETRIES) Thread.sleep(250L * attempt)
            }
        }
        throw lastErr ?: java.io.IOException("Chunk download failed")
    }

    private fun downloadSingleStream(
        url: String,
        userAgent: String,
        target: File,
        downloaded: AtomicLong,
        onTick: () -> Unit
    ) {
        downloaded.set(0L)
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
            .header("Accept-Encoding", "identity")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw java.io.IOException("Download failed: HTTP ${resp.code}")
            val body = resp.body ?: throw java.io.IOException("Empty download body")
            target.outputStream().buffered(BUFFER_BYTES).use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(BUFFER_BYTES)
                    while (true) {
                        val read = input.read(buf)
                        if (read == -1) break
                        out.write(buf, 0, read)
                        downloaded.addAndGet(read.toLong())
                        onTick()
                    }
                    out.flush()
                }
            }
        }
    }

    private fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(BUFFER_BYTES).use { input ->
            val buf = ByteArray(BUFFER_BYTES)
            while (true) {
                val read = input.read(buf)
                if (read == -1) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024L -> "$bytes B"
        bytes < 1024L * 1024L -> "${bytes / 1024L} KB"
        else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
