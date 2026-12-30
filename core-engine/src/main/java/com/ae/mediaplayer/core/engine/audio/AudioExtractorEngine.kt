package com.ae.mediaplayer.core.engine.audio

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.coroutineContext

enum class ExtractFormat(val ext: String, val label: String, val description: String) {
    M4A("m4a", "M4A", "Fast lossless copy (smallest)"),
    WAV("wav", "WAV", "Universal 16-bit PCM (DJ ready)")
}

data class ExtractedAudioTrack(
    val trackIndex: Int,
    val mimeType: String,
    val language: String,
    val sampleRate: Int,
    val channelCount: Int,
    val durationMs: Long
) {
    val codecLabel: String
        get() = mimeType.substringAfter('/').uppercase(Locale.US)
}

data class ExtractResult(
    val uri: Uri,
    val fileName: String,
    val actualFormat: ExtractFormat,
    val sizeBytes: Long,
    val usedFallbackNote: String? = null
)

/**
 * Pure testable helpers for trim range clamping & clean output naming.
 */
object AudioExtractorUtils {
    fun clampTrimRange(startMs: Long, endMs: Long, durationMs: Long): Pair<Long, Long> {
        if (durationMs <= 0L) return 0L to 0L
        val safeStart = startMs.coerceIn(0L, (durationMs - 500L).coerceAtLeast(0L))
        val safeEnd = endMs.coerceIn((safeStart + 500L).coerceAtMost(durationMs), durationMs)
        return safeStart to safeEnd
    }

    fun buildOutputFileName(rawTitle: String, ext: String, stamp: String): String {
        val cleaned = rawTitle
            .replace(Regex("[^a-zA-Z0-9_-]+"), "_")
            .trim('_')
            .take(36)
            .ifBlank { "AE_Audio" }
        return "${cleaned}_$stamp.$ext"
    }

    fun isDirectlyMuxableInMp4(mimeType: String): Boolean {
        val m = mimeType.lowercase(Locale.US)
        return m == MediaFormat.MIMETYPE_AUDIO_AAC ||
            m == "audio/mp4a-latm" ||
            m == "audio/mp4a"
    }
}

/**
 * 100% open-source, zero-dependency Audio Extractor built on Android's native
 * [MediaExtractor], [MediaMuxer], and [MediaCodec] APIs.
 * - **M4A**: blazing-fast lossless stream copy (~1–3s for 100 MB video) for AAC audio tracks.
 * - **WAV**: universal 16-bit PCM decoding (works with AAC, MP3, Opus, Vorbis, FLAC, etc.).
 * - Supports multi-audio track selection and precise **Start → End** clip trimming.
 */
object AudioExtractorEngine {

    suspend fun inspectAudioTracks(context: Context, uri: Uri): List<ExtractedAudioTrack> =
        withContext(Dispatchers.IO) {
            val extractor = MediaExtractor()
            val list = mutableListOf<ExtractedAudioTrack>()
            try {
                extractor.setDataSource(context, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val format = extractor.getTrackFormat(i)
                    val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                    if (!mime.startsWith("audio/")) continue
                    val durUs = if (format.containsKey(MediaFormat.KEY_DURATION)) {
                        format.getLong(MediaFormat.KEY_DURATION)
                    } else 0L
                    val sr = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    } else 44_100
                    val ch = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    } else 2
                    val lang = if (format.containsKey(MediaFormat.KEY_LANGUAGE)) {
                        format.getString(MediaFormat.KEY_LANGUAGE)?.uppercase(Locale.US) ?: ""
                    } else ""
                    list += ExtractedAudioTrack(
                        trackIndex = i,
                        mimeType = mime,
                        language = lang,
                        sampleRate = sr,
                        channelCount = ch,
                        durationMs = (durUs / 1_000L).coerceAtLeast(0L)
                    )
                }
            } finally {
                runCatching { extractor.release() }
            }
            list
        }

    suspend fun extractAudio(
        context: Context,
        sourceUri: Uri,
        sourceTitle: String,
        track: ExtractedAudioTrack,
        requestedFormat: ExtractFormat,
        startMs: Long,
        endMs: Long,
        onProgress: (Float) -> Unit
    ): ExtractResult = withContext(Dispatchers.IO) {
        val (safeStartMs, safeEndMs) = AudioExtractorUtils.clampTrimRange(startMs, endMs, track.durationMs)
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())

        val shouldRemuxM4a = requestedFormat == ExtractFormat.M4A &&
            AudioExtractorUtils.isDirectlyMuxableInMp4(track.mimeType)

        val actualFormat = if (shouldRemuxM4a) ExtractFormat.M4A else ExtractFormat.WAV
        val fallbackNote = if (requestedFormat == ExtractFormat.M4A && !shouldRemuxM4a) {
            "Source codec (${track.codecLabel}) isn't MP4-native; exported universal WAV instead."
        } else null

        val fileName = AudioExtractorUtils.buildOutputFileName(sourceTitle, actualFormat.ext, stamp)
        val tempFile = File(context.cacheDir, "extract_tmp.${actualFormat.ext}")
        if (tempFile.exists()) tempFile.delete()

        if (actualFormat == ExtractFormat.M4A) {
            remuxToM4a(
                context = context,
                sourceUri = sourceUri,
                trackIndex = track.trackIndex,
                startMs = safeStartMs,
                endMs = safeEndMs,
                outFile = tempFile,
                onProgress = onProgress
            )
        } else {
            decodeToWav(
                context = context,
                sourceUri = sourceUri,
                trackIndex = track.trackIndex,
                startMs = safeStartMs,
                endMs = safeEndMs,
                outFile = tempFile,
                onProgress = onProgress
            )
        }

        val mime = if (actualFormat == ExtractFormat.M4A) "audio/mp4" else "audio/wav"
        val savedUri = exportToMediaStore(context, tempFile, fileName, mime)
            ?: throw IllegalStateException("Failed to save extracted file to Music folder.")

        val size = tempFile.length()
        tempFile.delete()
        onProgress(1f)

        ExtractResult(
            uri = savedUri,
            fileName = fileName,
            actualFormat = actualFormat,
            sizeBytes = size,
            usedFallbackNote = fallbackNote
        )
    }

    private suspend fun remuxToM4a(
        context: Context,
        sourceUri: Uri,
        trackIndex: Int,
        startMs: Long,
        endMs: Long,
        outFile: File,
        onProgress: (Float) -> Unit
    ) {
        val extractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            extractor.setDataSource(context, sourceUri, null)
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)

            val startUs = startMs * 1_000L
            val endUs = if (endMs > startMs) endMs * 1_000L else Long.MAX_VALUE
            val totalUs = (endUs - startUs).takeIf { it in 1L..Long.MAX_VALUE / 2 } ?: 1L

            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val dstTrack = muxer.addTrack(format)
            muxer.start()

            val buffer = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()
            var basePtsUs = -1L

            while (true) {
                coroutineContext.ensureActive()
                info.offset = 0
                info.size = extractor.readSampleData(buffer, 0)
                if (info.size < 0) break

                val samplePts = extractor.sampleTime
                if (samplePts > endUs) break
                if (basePtsUs < 0L) basePtsUs = samplePts

                info.presentationTimeUs = (samplePts - basePtsUs).coerceAtLeast(0L)
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(dstTrack, buffer, info)

                val frac = ((samplePts - startUs).toFloat() / totalUs.toFloat()).coerceIn(0f, 0.98f)
                onProgress(frac)
                if (!extractor.advance()) break
            }
        } finally {
            runCatching { muxer?.stop() }
            runCatching { muxer?.release() }
            runCatching { extractor.release() }
        }
    }

    private suspend fun decodeToWav(
        context: Context,
        sourceUri: Uri,
        trackIndex: Int,
        startMs: Long,
        endMs: Long,
        outFile: File,
        onProgress: (Float) -> Unit
    ) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        var raf: RandomAccessFile? = null
        try {
            extractor.setDataSource(context, sourceUri, null)
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalArgumentException("Missing audio MIME type")

            val startUs = startMs * 1_000L
            val endUs = if (endMs > startMs) endMs * 1_000L else Long.MAX_VALUE
            val totalUs = (endUs - startUs).takeIf { it in 1L..Long.MAX_VALUE / 2 } ?: 1L
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            var outSampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            } else 44_100
            var outChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
            } else 2

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            raf = RandomAccessFile(outFile, "rw").apply {
                setLength(0L)
                write(DubstepSynthLibrary.buildWavHeader(0, outSampleRate, outChannels, 16))
            }

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var totalBytes = 0L

            while (!outputDone) {
                coroutineContext.ensureActive()

                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)!!
                        val sampleSize = extractor.readSampleData(inBuf, 0)
                        val sampleTime = extractor.sampleTime
                        if (sampleSize < 0 || sampleTime > endUs) {
                            codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            codec.queueInputBuffer(inIdx, 0, sampleSize, sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            outSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            outChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceIn(1, 2)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0 && info.presentationTimeUs >= startUs) {
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            val chunk = ByteArray(info.size)
                            outBuf.get(chunk)
                            raf.write(chunk)
                            totalBytes += chunk.size
                            val frac = ((info.presentationTimeUs - startUs).toFloat() / totalUs.toFloat()).coerceIn(0f, 0.98f)
                            onProgress(frac)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0 || info.presentationTimeUs > endUs) {
                            outputDone = true
                        }
                    }
                }
            }

            // Patch final WAV header sizes
            raf.seek(0L)
            raf.write(
                DubstepSynthLibrary.buildWavHeader(
                    totalBytes.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
                    outSampleRate,
                    outChannels,
                    16
                )
            )
        } finally {
            runCatching { raf?.close() }
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun exportToMediaStore(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String
    ): Uri? {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, mimeType)
                put(MediaStore.Audio.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MUSIC}/AE Media Player/Extracted")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values) ?: return null
            resolver.openOutputStream(uri)?.use { out ->
                sourceFile.inputStream().use { input -> input.copyTo(out) }
            }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_MUSIC), "Extracted").apply { mkdirs() }
            val dest = File(dir, fileName)
            sourceFile.copyTo(dest, overwrite = true)
            Uri.fromFile(dest)
        }
    }
}
