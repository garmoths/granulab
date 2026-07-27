package com.example.granularreport.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.AudioFormat
import android.net.Uri
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * MediaExtractor ve MediaCodec kullanarak MP3, FLAC, WAV, M4A gibi 
 * cihazın desteklediği tüm medya formatlarını ham (raw) PCM verisine çözer.
 */
object AudioDecoder {

    private const val TAG = "AudioDecoder"
    private const val TIMEOUT_US = 10000L
    private const val MAX_DECODED_PCM_BYTES = 128 * 1024 * 1024

    /**
     * Medya dosyasını çözer ve Float32 dizisi + örnekleme hızını döndürür.
     * @return Pair<FloatArray, Int> (ses verisi, sample rate) veya null
     */
    suspend fun decodeAudioToFloatArray(context: Context, uri: Uri): Pair<FloatArray, Int>? {
        return withContext(Dispatchers.IO) {
            val extractor = MediaExtractor()
            try {
                // Asset veya Content URI okuması
                val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                if (pfd != null) {
                    extractor.setDataSource(pfd.fileDescriptor)
                    pfd.close()
                } else {
                    extractor.setDataSource(context, uri, null)
                }
            } catch (e: Exception) {
                Log.e(TAG, "MediaExtractor dataSource ayarlanamadı: ${e.message}")
                return@withContext null
            }
            decodeExtractor(extractor)
        }
    }

    /**
     * APK içindeki bir asset ses dosyasını (FLAC/WAV/MP3) çözer.
     * Fabrika sample paketi için kullanılır.
     */
    suspend fun decodeAssetToFloatArray(context: Context, assetPath: String): Pair<FloatArray, Int>? {
        return withContext(Dispatchers.IO) {
            val extractor = MediaExtractor()
            try {
                context.assets.openFd(assetPath).use { afd ->
                    extractor.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Asset açılamadı ($assetPath): ${e.message}")
                extractor.release()
                return@withContext null
            }
            decodeExtractor(extractor)
        }
    }

    /** Ortak decode döngüsü: seçili extractor'daki ilk ses track'ini PCM Float32'ye çevirir. */
    private fun decodeExtractor(extractor: MediaExtractor): Pair<FloatArray, Int>? {
            var audioFormat: MediaFormat? = null
            var trackIndex = -1

            // Sesi barındıran ilk Track'i bul
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME)
                if (mime?.startsWith("audio/") == true) {
                    audioFormat = format
                    trackIndex = i
                    break
                }
            }

            if (audioFormat == null || trackIndex == -1) {
                Log.e(TAG, "Ses track'i bulunamadı.")
                extractor.release()
                return null
            }

            extractor.selectTrack(trackIndex)

            val sampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channelCount = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return null

            Log.d(TAG, "Çözülüyor: MIME: $mime, SR: $sampleRate, Channels: $channelCount")

            val codec: MediaCodec
            try {
                codec = MediaCodec.createDecoderByType(mime)
                // 16-bit PCM çıktısı isteyelim
                codec.configure(audioFormat, null, null, 0)
                codec.start()
            } catch (e: Exception) {
                Log.e(TAG, "Codec başlatılamadı: ${e.message}")
                extractor.release()
                return null
            }

            val pcmOutputStream = ByteArrayOutputStream()
            val bufferInfo = MediaCodec.BufferInfo()
            var isEOS = false
            var eosWaitCount = 0
            var outputEncoding = AudioFormat.ENCODING_PCM_16BIT
            var outputChannels = channelCount
            var exceededMemoryLimit = false

            try {
                while (true) {
                    if (!isEOS) {
                        val inputBufferIndex = codec.dequeueInputBuffer(TIMEOUT_US)
                        if (inputBufferIndex >= 0) {
                            val inputBuffer = codec.getInputBuffer(inputBufferIndex)
                            val sampleSize = if (inputBuffer != null) extractor.readSampleData(inputBuffer, 0) else -1
                            
                            if (sampleSize < 0) {
                                // Dosya sonu
                                codec.queueInputBuffer(inputBufferIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                isEOS = true
                            } else {
                                val presentationTimeUs = extractor.sampleTime
                                codec.queueInputBuffer(inputBufferIndex, 0, sampleSize, presentationTimeUs, 0)
                                extractor.advance()
                            }
                        }
                    }

                    val outputBufferIndex = codec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
                    when (outputBufferIndex) {
                        MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            val outputFormat = codec.outputFormat
                            outputEncoding = outputFormat.getIntegerOrDefault(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                            outputChannels = outputFormat.getIntegerOrDefault(MediaFormat.KEY_CHANNEL_COUNT, channelCount)
                            Log.d(TAG, "Çıkış formatı değişti: $outputFormat")
                        }
                        MediaCodec.INFO_TRY_AGAIN_LATER -> {
                            if (isEOS && ++eosWaitCount >= 100) {
                                Log.w(TAG, "Decoder EOS zaman aşımı")
                                break
                            }
                        }
                        else -> {
                            if (outputBufferIndex >= 0) {
                                eosWaitCount = 0
                                val outputBuffer = codec.getOutputBuffer(outputBufferIndex)
                                if (outputBuffer != null && bufferInfo.size > 0) {
                                    outputBuffer.position(bufferInfo.offset)
                                    outputBuffer.limit(bufferInfo.offset + bufferInfo.size)
                                    
                                    val chunk = ByteArray(bufferInfo.size)
                                    outputBuffer.get(chunk)
                                    if (pcmOutputStream.size() + chunk.size > MAX_DECODED_PCM_BYTES) {
                                        exceededMemoryLimit = true
                                    } else {
                                        pcmOutputStream.write(chunk)
                                    }
                                }
                                codec.releaseOutputBuffer(outputBufferIndex, false)

                                if (exceededMemoryLimit) {
                                    Log.e(TAG, "Decoded audio exceeds the 128 MB safety limit")
                                    break
                                }

                                if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                    break // Tüm veri işlendi
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Decode döngüsü hatası: ${e.message}")
            } finally {
                codec.stop()
                codec.release()
                extractor.release()
            }

            val pcmBytes = pcmOutputStream.toByteArray()
            if (exceededMemoryLimit || pcmBytes.isEmpty()) {
                Log.e(TAG, "PCM verisi alınamadı.")
                return null
            }

            Log.d(TAG, "Dekodlama bitti. Boyut: ${pcmBytes.size} bayt.")

            // Byte dizisini 16-bit PCM olarak oku ve Float32'ye normalize et
            // MediaCodec çıkışı Little Endian 16-bit PCM'dir.
            // Eğer dosya stereo ise, mono'ya dönüştür (sol ve sağ kanalı toplayıp ikiye böl)
            val floatArray = convertPcmToMonoFloatArray(pcmBytes, outputChannels, outputEncoding)

            return Pair(floatArray, sampleRate)
    }

    private fun convertPcmToMonoFloatArray(pcmBytes: ByteArray, channelCount: Int, encoding: Int): FloatArray {
        val bytesPerSample = when (encoding) {
            AudioFormat.ENCODING_PCM_8BIT -> 1
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> 3
            AudioFormat.ENCODING_PCM_FLOAT, AudioFormat.ENCODING_PCM_32BIT -> 4
            else -> 2
        }
        val channels = channelCount.coerceAtLeast(1)
        val frameCount = pcmBytes.size / (bytesPerSample * channels)
        val buffer = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        return FloatArray(frameCount) {
            var sum = 0f
            repeat(channels) {
                sum += when (encoding) {
                    AudioFormat.ENCODING_PCM_8BIT -> ((buffer.get().toInt() and 0xff) - 128) / 128f
                    AudioFormat.ENCODING_PCM_FLOAT -> buffer.float.coerceIn(-1f, 1f)
                    AudioFormat.ENCODING_PCM_24BIT_PACKED -> {
                        val raw = (buffer.get().toInt() and 0xff) or
                            ((buffer.get().toInt() and 0xff) shl 8) or
                            ((buffer.get().toInt() and 0xff) shl 16)
                        val signed = if ((raw and 0x800000) != 0) raw or -0x1000000 else raw
                        signed / 8388608f
                    }
                    AudioFormat.ENCODING_PCM_32BIT -> buffer.int / 2147483648f
                    else -> buffer.short / 32768f
                }
            }
            (sum / channels).coerceIn(-1f, 1f)
        }
    }

    private fun MediaFormat.getIntegerOrDefault(key: String, default: Int): Int =
        if (containsKey(key)) getInteger(key) else default
}
