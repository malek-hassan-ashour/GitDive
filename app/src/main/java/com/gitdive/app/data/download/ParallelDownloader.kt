package com.gitdive.app.data.download

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.ceil
import kotlin.math.min

/** Result of a single/multi-segment download transfer. */
data class TransferResult(
    val bytesDownloaded: Long,
    val totalBytes: Long,
    val finalUrl: String,
    val hops: List<String>,
    val segmentCount: Int,
    val error: String? = null,
    val paused: Boolean = false
)

/** Live transfer telemetry held in memory (no Room schema churn). */
data class DownloadLiveStats(
    val bytesPerSecond: Long = 0L,
    val etaSeconds: Long? = null,
    val segments: Int = 1
)

/**
 * High-speed HTTPS downloader supporting:
 * - HTTP/2 + pooled connections + 128 KB buffers
 * - Up to 4 concurrent byte-range segments for files >= 2 MB when the server supports Range
 * - Hop-by-hop HTTPS allowlist validation on every connection and redirect
 * - Resumable `.part` + `.part.meta` segment checkpoints
 */
object ParallelDownloader {

    const val MAX_SEGMENTS = 4
    const val MIN_PARALLEL_BYTES = 2L * 1024L * 1024L // 2 MB
    const val BUFFER_SIZE = 128 * 1024 // 128 KB

    fun createFastClient(): OkHttpClient {
        val dispatcher = Dispatcher().apply {
            maxRequests = 16
            maxRequestsPerHost = 8
        }
        return OkHttpClient.Builder()
            .dispatcher(dispatcher)
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    internal data class ProbeResult(
        val finalUrl: String,
        val hops: List<String>,
        val totalBytes: Long,
        val supportsRange: Boolean,
        val error: String? = null
    )

    internal fun probe(
        client: OkHttpClient,
        initialUrl: String,
        allowedHosts: Set<String> = DownloadVerifier.ALLOWED_HOSTS
    ): ProbeResult {
        val hops = mutableListOf<String>()
        var currentUrl = initialUrl

        for (hopIndex in 0..DownloadVerifier.MAX_REDIRECTS) {
            if (!DownloadVerifier.isAllowedDownloadUrl(currentUrl, allowedHosts)) {
                return ProbeResult(
                    finalUrl = currentUrl,
                    hops = hops,
                    totalBytes = -1L,
                    supportsRange = false,
                    error = "Blocked disallowed URL or non-HTTPS hop: $currentUrl"
                )
            }
            hops.add(currentUrl)

            val req = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "GitDive-Android/1.0 (+fast verified downloader)")
                .header("Range", "bytes=0-0")
                .get()
                .build()

            client.newCall(req).execute().use { res ->
                val code = res.code
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val location = res.header("Location")
                        ?: return ProbeResult(
                            finalUrl = currentUrl,
                            hops = hops,
                            totalBytes = -1L,
                            supportsRange = false,
                            error = "Redirect HTTP $code missing Location header"
                        )
                    val resolved = currentUrl.toHttpUrlOrNull()?.resolve(location)?.toString()
                        ?: return ProbeResult(
                            finalUrl = location,
                            hops = hops,
                            totalBytes = -1L,
                            supportsRange = false,
                            error = "Invalid redirect URL: $location"
                        )
                    currentUrl = resolved
                    return@use
                }

                if (code == 206) {
                    val contentRange = res.header("Content-Range")
                    val total = contentRange?.substringAfter('/')?.trim()?.toLongOrNull() ?: -1L
                    return ProbeResult(
                        finalUrl = currentUrl,
                        hops = hops,
                        totalBytes = total,
                        supportsRange = total > 0L
                    )
                }

                if (res.isSuccessful) {
                    val acceptRanges = res.header("Accept-Ranges")?.equals("bytes", ignoreCase = true) == true
                    val len = res.body?.contentLength() ?: -1L
                    return ProbeResult(
                        finalUrl = currentUrl,
                        hops = hops,
                        totalBytes = len,
                        supportsRange = acceptRanges && len > 0L
                    )
                }

                return ProbeResult(
                    finalUrl = currentUrl,
                    hops = hops,
                    totalBytes = -1L,
                    supportsRange = false,
                    error = "HTTP $code ${res.message}"
                )
            }
        }

        return ProbeResult(
            finalUrl = currentUrl,
            hops = hops,
            totalBytes = -1L,
            supportsRange = false,
            error = "Too many redirects (>${DownloadVerifier.MAX_REDIRECTS})"
        )
    }

    internal data class Segment(
        val index: Int,
        val start: Long,
        val end: Long,
        @Volatile var downloaded: Long = 0L
    ) {
        val length: Long get() = (end - start + 1L).coerceAtLeast(0L)
        val remaining: Long get() = (length - downloaded).coerceAtLeast(0L)
        val nextOffset: Long get() = start + downloaded
        val done: Boolean get() = downloaded >= length
    }

    internal fun buildSegments(totalBytes: Long, maxSegments: Int = MAX_SEGMENTS): List<Segment> {
        val count = when {
            totalBytes < MIN_PARALLEL_BYTES -> 1
            totalBytes < 8L * 1024L * 1024L -> min(2, maxSegments)
            else -> maxSegments
        }
        val chunk = ceil(totalBytes.toDouble() / count.toDouble()).toLong().coerceAtLeast(1L)
        val list = mutableListOf<Segment>()
        var start = 0L
        var idx = 0
        while (start < totalBytes) {
            val end = min(start + chunk - 1L, totalBytes - 1L)
            list.add(Segment(index = idx++, start = start, end = end))
            start = end + 1L
        }
        return list
    }

    private fun saveMeta(metaFile: File, totalBytes: Long, segments: List<Segment>) {
        val tmp = File(metaFile.parentFile, "${metaFile.name}.tmp")
        val content = buildString {
            append("total=").append(totalBytes).append('\n')
            segments.forEach { s ->
                append(s.index).append(',').append(s.start).append(',').append(s.end).append(',').append(s.downloaded).append('\n')
            }
        }
        runCatching {
            tmp.writeText(content)
            if (metaFile.exists()) metaFile.delete()
            tmp.renameTo(metaFile)
        }
    }

    private fun loadMeta(metaFile: File): Pair<Long, List<Segment>>? {
        if (!metaFile.exists()) return null
        return runCatching {
            val lines = metaFile.readLines().filter { it.isNotBlank() }
            val total = lines.firstOrNull { it.startsWith("total=") }
                ?.substringAfter('=')?.toLongOrNull() ?: return null
            val segs = lines.drop(1).mapNotNull { line ->
                val parts = line.split(',')
                if (parts.size != 4) return@mapNotNull null
                val idx = parts[0].toIntOrNull() ?: return@mapNotNull null
                val start = parts[1].toLongOrNull() ?: return@mapNotNull null
                val end = parts[2].toLongOrNull() ?: return@mapNotNull null
                val dl = parts[3].toLongOrNull() ?: return@mapNotNull null
                if (start < 0 || end < start || dl < 0) return@mapNotNull null
                Segment(idx, start, end, min(dl, end - start + 1L))
            }
            if (segs.isEmpty()) null else total to segs
        }.getOrNull()
    }

    /**
     * Downloads [initialUrl] into [partFile] at max network speed, invoking [onProgress]
     * roughly every 450 ms with (downloadedBytes, totalBytes, bytesPerSecond, etaSeconds, segmentCount).
     */
    suspend fun download(
        client: OkHttpClient,
        initialUrl: String,
        partFile: File,
        metaFile: File,
        fallbackSize: Long,
        allowedHosts: Set<String> = DownloadVerifier.ALLOWED_HOSTS,
        isStopped: () -> Boolean,
        onLog: (String) -> Unit,
        onProgress: suspend (Long, Long, Long, Long?, Int) -> Unit
    ): TransferResult {
        val probe = probe(client, initialUrl, allowedHosts)
        probe.hops.forEachIndexed { idx, hop ->
            onLog("Hop ${idx + 1} OK (HTTPS allowlisted): $hop")
        }
        if (probe.error != null) {
            return TransferResult(
                bytesDownloaded = if (partFile.exists()) partFile.length() else 0L,
                totalBytes = fallbackSize,
                finalUrl = probe.finalUrl,
                hops = probe.hops,
                segmentCount = 1,
                error = probe.error
            )
        }

        val totalBytes = if (probe.totalBytes > 0L) probe.totalBytes else fallbackSize

        // Use multi-segment parallel download when server supports Range and file is >= 2 MB
        if (probe.supportsRange && probe.totalBytes >= MIN_PARALLEL_BYTES) {
            val saved = loadMeta(metaFile)
            val segments = if (saved != null && saved.first == probe.totalBytes && partFile.exists() && partFile.length() == probe.totalBytes) {
                onLog("Resuming ${saved.second.size} parallel segments (${saved.second.sumOf { it.downloaded }} / ${probe.totalBytes} bytes)")
                saved.second
            } else {
                metaFile.delete()
                if (partFile.exists()) partFile.delete()
                RandomAccessFile(partFile, "rw").use { raf ->
                    raf.setLength(probe.totalBytes)
                }
                val fresh = buildSegments(probe.totalBytes, MAX_SEGMENTS)
                onLog("Starting turbo parallel download: ${fresh.size} concurrent HTTPS segments (${BUFFER_SIZE / 1024} KB buffers)")
                saveMeta(metaFile, probe.totalBytes, fresh)
                fresh
            }

            return runParallelSegments(
                client = client,
                validatedUrl = probe.finalUrl,
                hops = probe.hops,
                partFile = partFile,
                metaFile = metaFile,
                totalBytes = probe.totalBytes,
                segments = segments,
                allowedHosts = allowedHosts,
                isStopped = isStopped,
                onLog = onLog,
                onProgress = onProgress
            )
        }

        // Single-stream fast fallback (128 KB buffer, HTTP/2, Range resume if supported)
        metaFile.delete()
        val existingBytes = if (partFile.exists()) partFile.length() else 0L
        onLog("Starting high-speed stream (${BUFFER_SIZE / 1024} KB buffer, HTTP/2)")
        return runSingleStream(
            client = client,
            url = probe.finalUrl,
            hops = probe.hops,
            partFile = partFile,
            existingBytes = existingBytes,
            knownTotal = totalBytes,
            allowedHosts = allowedHosts,
            isStopped = isStopped,
            onLog = onLog,
            onProgress = onProgress
        )
    }

    private suspend fun runParallelSegments(
        client: OkHttpClient,
        validatedUrl: String,
        hops: List<String>,
        partFile: File,
        metaFile: File,
        totalBytes: Long,
        segments: List<Segment>,
        allowedHosts: Set<String>,
        isStopped: () -> Boolean,
        onLog: (String) -> Unit,
        onProgress: suspend (Long, Long, Long, Long?, Int) -> Unit
    ): TransferResult {
        val initialDownloaded = segments.sumOf { it.downloaded }
        val totalDownloaded = AtomicLong(initialDownloaded)
        val lastReportMs = AtomicLong(System.currentTimeMillis())
        val lastReportBytes = AtomicLong(initialDownloaded)
        val speedSmooth = AtomicLong(0L)
        val metaLock = Any()

        suspend fun maybeReport(force: Boolean = false) {
            val now = System.currentTimeMillis()
            val prev = lastReportMs.get()
            if (!force && now - prev < 450L) return
            if (!force && !lastReportMs.compareAndSet(prev, now)) return
            if (force) lastReportMs.set(now)

            val bytes = totalDownloaded.get()
            val elapsedMs = (now - prev).coerceAtLeast(1L)
            val prevBytes = lastReportBytes.getAndSet(bytes)
            val instantBps = ((bytes - prevBytes).coerceAtLeast(0L) * 1000L) / elapsedMs
            val prevSmooth = speedSmooth.get()
            val newSmooth = if (prevSmooth == 0L) instantBps else (prevSmooth * 6 + instantBps * 4) / 10
            speedSmooth.set(newSmooth)

            val remaining = (totalBytes - bytes).coerceAtLeast(0L)
            val eta = if (newSmooth > 1024L && remaining > 0L) remaining / newSmooth else null

            synchronized(metaLock) { saveMeta(metaFile, totalBytes, segments) }
            onProgress(bytes, totalBytes, newSmooth, eta, segments.size)
        }

        return try {
            maybeReport(force = true)
            val errors = coroutineScope {
                segments.filter { !it.done }.map { seg ->
                    async(Dispatchers.IO) {
                        transferSegment(
                            client = client,
                            url = validatedUrl,
                            partFile = partFile,
                            segment = seg,
                            allowedHosts = allowedHosts,
                            isStopped = isStopped,
                            onBytes = { delta ->
                                totalDownloaded.addAndGet(delta)
                                maybeReport(force = false)
                            }
                        )
                    }
                }.awaitAll().filterNotNull()
            }

            synchronized(metaLock) { saveMeta(metaFile, totalBytes, segments) }
            val finalBytes = totalDownloaded.get()

            if (isStopped()) {
                onLog("Paused at $finalBytes / $totalBytes bytes (segments saved)")
                return TransferResult(
                    bytesDownloaded = finalBytes,
                    totalBytes = totalBytes,
                    finalUrl = validatedUrl,
                    hops = hops,
                    segmentCount = segments.size,
                    paused = true
                )
            }

            if (errors.isNotEmpty()) {
                val err = errors.first()
                return TransferResult(
                    bytesDownloaded = finalBytes,
                    totalBytes = totalBytes,
                    finalUrl = validatedUrl,
                    hops = hops,
                    segmentCount = segments.size,
                    error = err
                )
            }

            if (finalBytes < totalBytes) {
                return TransferResult(
                    bytesDownloaded = finalBytes,
                    totalBytes = totalBytes,
                    finalUrl = validatedUrl,
                    hops = hops,
                    segmentCount = segments.size,
                    error = "Incomplete transfer: $finalBytes / $totalBytes bytes"
                )
            }

            metaFile.delete()
            maybeReport(force = true)
            TransferResult(
                bytesDownloaded = finalBytes,
                totalBytes = totalBytes,
                finalUrl = validatedUrl,
                hops = hops,
                segmentCount = segments.size
            )
        } catch (ce: CancellationException) {
            synchronized(metaLock) { saveMeta(metaFile, totalBytes, segments) }
            throw ce
        }
    }

    private suspend fun transferSegment(
        client: OkHttpClient,
        url: String,
        partFile: File,
        segment: Segment,
        allowedHosts: Set<String>,
        isStopped: () -> Boolean,
        onBytes: suspend (Long) -> Unit
    ): String? {
        val rangeEnd = segment.end
        val rangeStart = segment.nextOffset
        if (rangeStart > rangeEnd) return null

        val hopResult = DownloadVerifier.openValidated(
            client = client,
            initialUrl = url,
            rangeStartBytes = rangeStart,
            rangeEndBytes = rangeEnd,
            allowedHosts = allowedHosts
        )
        val res = hopResult.response ?: return hopResult.error ?: "Segment ${segment.index} blocked"

        return res.use { response ->
            if (response.code != 206 && !(segment.start == 0L && response.isSuccessful)) {
                return@use "Segment ${segment.index} HTTP ${response.code}"
            }
            val body = response.body ?: return@use "Segment ${segment.index} empty body"

            RandomAccessFile(partFile, "rw").use { raf ->
                raf.seek(rangeStart)
                body.byteStream().use { input ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    var remaining = rangeEnd - rangeStart + 1L
                    while (remaining > 0L) {
                        if (isStopped()) return@use null
                        val maxRead = min(buffer.size.toLong(), remaining).toInt()
                        val read = input.read(buffer, 0, maxRead)
                        if (read <= 0) break
                        raf.write(buffer, 0, read)
                        segment.downloaded += read
                        remaining -= read
                        onBytes(read.toLong())
                    }
                }
            }
            null
        }
    }

    private suspend fun runSingleStream(
        client: OkHttpClient,
        url: String,
        hops: List<String>,
        partFile: File,
        existingBytes: Long,
        knownTotal: Long,
        allowedHosts: Set<String>,
        isStopped: () -> Boolean,
        onLog: (String) -> Unit,
        onProgress: suspend (Long, Long, Long, Long?, Int) -> Unit
    ): TransferResult {
        var resumeFrom = existingBytes
        val hopResult = DownloadVerifier.openValidated(
            client = client,
            initialUrl = url,
            rangeStartBytes = resumeFrom,
            allowedHosts = allowedHosts
        )
        val response = hopResult.response ?: return TransferResult(
            bytesDownloaded = resumeFrom,
            totalBytes = knownTotal,
            finalUrl = hopResult.finalUrl,
            hops = hops + hopResult.hops,
            segmentCount = 1,
            error = hopResult.error ?: "Download request blocked"
        )

        return response.use { res ->
            val isPartial = res.code == 206 && resumeFrom > 0L
            if (!res.isSuccessful && !isPartial) {
                return@use TransferResult(
                    bytesDownloaded = resumeFrom,
                    totalBytes = knownTotal,
                    finalUrl = hopResult.finalUrl,
                    hops = hops,
                    segmentCount = 1,
                    error = "HTTP ${res.code} ${res.message}"
                )
            }
            if (!isPartial && resumeFrom > 0L) {
                onLog("Server ignored Range header; restarting .part file from 0")
                resumeFrom = 0L
                partFile.delete()
            }
            val body = res.body ?: return@use TransferResult(
                bytesDownloaded = resumeFrom,
                totalBytes = knownTotal,
                finalUrl = hopResult.finalUrl,
                hops = hops,
                segmentCount = 1,
                error = "Empty response body"
            )

            val contentLen = body.contentLength()
            val totalBytes = when {
                isPartial && contentLen > 0 -> resumeFrom + contentLen
                contentLen > 0 -> contentLen
                else -> knownTotal
            }

            var downloaded = resumeFrom
            var lastReportMs = System.currentTimeMillis()
            var lastReportBytes = resumeFrom
            var speedSmooth = 0L

            onProgress(downloaded, totalBytes, 0L, null, 1)

            FileOutputStream(partFile, isPartial).use { fileOut ->
                body.byteStream().use { input ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        if (isStopped()) {
                            onLog("Paused at $downloaded bytes (.part preserved)")
                            return@use TransferResult(
                                bytesDownloaded = downloaded,
                                totalBytes = totalBytes,
                                finalUrl = hopResult.finalUrl,
                                hops = hops,
                                segmentCount = 1,
                                paused = true
                            )
                        }
                        val read = input.read(buffer)
                        if (read <= 0) break
                        fileOut.write(buffer, 0, read)
                        downloaded += read

                        val now = System.currentTimeMillis()
                        val elapsedMs = now - lastReportMs
                        if (elapsedMs >= 450L) {
                            val instantBps = ((downloaded - lastReportBytes).coerceAtLeast(0L) * 1000L) / elapsedMs.coerceAtLeast(1L)
                            speedSmooth = if (speedSmooth == 0L) instantBps else (speedSmooth * 6 + instantBps * 4) / 10
                            lastReportMs = now
                            lastReportBytes = downloaded
                            val rem = (totalBytes - downloaded).coerceAtLeast(0L)
                            val eta = if (speedSmooth > 1024L && rem > 0L) rem / speedSmooth else null
                            onProgress(downloaded, totalBytes, speedSmooth, eta, 1)
                        }
                    }
                }
            }

            onProgress(downloaded, totalBytes.coerceAtLeast(downloaded), speedSmooth, 0L, 1)
            TransferResult(
                bytesDownloaded = downloaded,
                totalBytes = totalBytes.coerceAtLeast(downloaded),
                finalUrl = hopResult.finalUrl,
                hops = hops,
                segmentCount = 1
            )
        }
    }
}
