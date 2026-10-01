package com.example.granularreport.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.granularreport.R
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Handles preset export/import for community sharing.
 * Presets are exported as .granulab JSON files.
 */
object PresetSharing {

    private const val FILE_EXTENSION = "granulab"

    // Bilinmeyen uzantılar için octet-stream kullanılır; json gönderilirse
    // alıcı uygulamalar uzantı-MIME uyuşmazlığı nedeniyle dosyayı .bin'e çevirir.
    private const val MIME_TYPE = "application/octet-stream"

    /**
     * Export a preset as a shareable .granulab file.
     * Returns the share Intent or null if failed.
     */
    fun exportPreset(context: Context, preset: SynthPreset, name: String): Intent? {
        return try {
            val json = presetToJson(preset, name)
            val dir = File(context.cacheDir, "shared_presets")
            dir.mkdirs()
            val file = File(dir, "${name.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")}.$FILE_EXTENSION")
            file.writeText(json.toString(2))

            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            Intent(Intent.ACTION_SEND).apply {
                type = MIME_TYPE
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "Granulab Preset: $name")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Import a preset from a content URI (.granulab file).
     * Returns the parsed SynthPreset or null if invalid.
     */
    fun importPreset(context: Context, uri: Uri): Pair<String, SynthPreset>? {
        return try {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                ?: return null
            val json = JSONObject(text)
            // Rastgele bir json/bin dosyasını preset sanmamak için format imzası zorunlu
            if (json.optString("format") != "granulab_preset_v1") return null
            val name = json.optString("name", "Imported Preset")
            val preset = jsonToPreset(json)
            Pair(name, preset)
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Import FX effects from a device file URI.
     * Accepts both a dedicated effect file ("granulab_fx_v1") and a full
     * preset file ("granulab_preset_v1", its FX chain is extracted).
     * Returns the parsed effects or null if the file is not compatible.
     */
    fun importFxEffects(context: Context, uri: Uri): List<FxEffect>? {
        return try {
            val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                ?: return null
            val json = JSONObject(text)
            when (json.optString("format")) {
                // Tek efekt kökte ya da "effects" dizisinde olabilir
                "granulab_fx_v1" -> parseFxArray(json.optJSONArray("effects") ?: JSONArray().put(json))
                "granulab_preset_v1" -> json.optJSONArray("fxEffects")?.let { parseFxArray(it) } ?: emptyList()
                else -> null
            }
        } catch (e: Exception) {
            null
        }
    }

    /** JSON dizisinden efekt listesi üretir; bilinmeyen tipleri atlar. */
    private fun parseFxArray(arr: JSONArray): List<FxEffect> {
        val fxEffects = mutableListOf<FxEffect>()
        for (i in 0 until arr.length()) {
            val fxObj = arr.optJSONObject(i) ?: continue
            val rawTypeName = fxObj.optString("type", "")
            val type = resolveFxTypeOrNull(rawTypeName) ?: continue
            val params = mutableMapOf<String, Float>()
            fxObj.optJSONObject("params")?.let { p ->
                p.keys().forEach { key -> params[key] = p.getDouble(key).toFloat() }
            }
            fxEffects.add(FxEffect(
                type = type,
                isEnabled = fxObj.optBoolean("isEnabled", true),
                summary = type.description,
                params = migrateFxParams(rawTypeName, type, params)
            ))
        }
        return fxEffects
    }

    private fun presetToJson(preset: SynthPreset, name: String): JSONObject {
        return JSONObject().apply {
            put("format", "granulab_preset_v1")
            put("name", name)
            put("grainSizeMs", preset.grainSizeMs.toDouble())
            put("density", preset.density.toDouble())
            put("maxGrains", preset.maxGrains.toDouble())
            put("pitch", preset.pitch.toDouble())
            put("spray", preset.spray.toDouble())
            put("random", preset.random.toDouble())
            put("pan", preset.pan.toDouble())
            put("attack", preset.attack.toDouble())
            put("release", preset.release.toDouble())
            put("volume", preset.volume.toDouble())
            put("waveSpacing", preset.waveSpacing.toDouble())
            put("lfoDepth", preset.lfoDepth.toDouble())
            put("lfoSpeed", preset.lfoSpeed.toDouble())
            put("lfoTarget", preset.lfoTarget.toDouble())
            put("waveguideResonance", preset.waveguideResonance.toDouble())
            put("playheadsPerVoice", preset.playheadsPerVoice.toDouble())
            put("isGranularEnabled", preset.isGranularEnabled)
            put("randomDistribution", preset.randomDistribution.name)
            put("grainWindow", preset.grainWindow.name)
            put("reverseProbability", preset.reverseProbability.toDouble())
            put("stereoSpread", preset.stereoSpread.toDouble())
            put("pitchEnvAmount", preset.pitchEnvAmount.toDouble())
            put("pitchEnvDecayMs", preset.pitchEnvDecayMs.toDouble())
            put("bpm", preset.bpm.toDouble())
            put("tempoSyncEnabled", preset.tempoSyncEnabled)
            put("tempoSubdivision", preset.tempoSubdivision.toDouble())
            put("tempoHumanize", preset.tempoHumanize.toDouble())
            put("tempoSwing", preset.tempoSwing.toDouble())
            put("durationJitter", preset.durationJitter.toDouble())
            put("isHeld", preset.isHeld)
            // FX
            val fxArray = JSONArray()
            preset.fxEffects.forEach { fx ->
                val fxObj = JSONObject().apply {
                    put("type", fx.type.name)
                    put("isEnabled", fx.isEnabled)
                    val paramsObj = JSONObject()
                    fx.params.forEach { (k, v) -> paramsObj.put(k, v.toDouble()) }
                    put("params", paramsObj)
                }
                fxArray.put(fxObj)
            }
            put("fxEffects", fxArray)
            // Custom window points
            val pointsArray = JSONArray()
            preset.customWindowPoints.forEach { pt ->
                pointsArray.put(JSONObject().apply {
                    put("x", pt.x.toDouble())
                    put("y", pt.y.toDouble())
                    put("curveType", pt.curveType)
                })
            }
            put("customWindowPoints", pointsArray)
        }
    }

    private fun jsonToPreset(json: JSONObject): SynthPreset {
        val fxEffects = mutableListOf<FxEffect>()
        json.optJSONArray("fxEffects")?.let { arr ->
            for (i in 0 until arr.length()) {
                val fxObj = arr.getJSONObject(i)
                val rawTypeName = fxObj.optString("type", "")
                // Eski tip adlarını yeni kataloğa çevir; bilinmeyenleri atla.
                val type = resolveFxTypeOrNull(rawTypeName) ?: continue
                val params = mutableMapOf<String, Float>()
                fxObj.optJSONObject("params")?.let { p ->
                    p.keys().forEach { key -> params[key] = p.getDouble(key).toFloat() }
                }
                fxEffects.add(FxEffect(
                    type = type,
                    isEnabled = fxObj.optBoolean("isEnabled", false),
                    params = migrateFxParams(rawTypeName, type, params)
                ))
            }
        }

        val customPoints = mutableListOf<com.example.granularreport.ui.components.EnvelopePoint>()
        json.optJSONArray("customWindowPoints")?.let { arr ->
            for (i in 0 until arr.length()) {
                val ptObj = arr.getJSONObject(i)
                customPoints.add(com.example.granularreport.ui.components.EnvelopePoint(
                    x = ptObj.getDouble("x").toFloat(),
                    y = ptObj.getDouble("y").toFloat(),
                    curveType = ptObj.optInt("curveType", 0)
                ))
            }
        }
        if (customPoints.isEmpty()) {
            customPoints.addAll(listOf(
                com.example.granularreport.ui.components.EnvelopePoint(0f, 0f),
                com.example.granularreport.ui.components.EnvelopePoint(0.5f, 1f),
                com.example.granularreport.ui.components.EnvelopePoint(1f, 0f)
            ))
        }

        return SynthPreset(
            sourceName = "",
            playbackPosition = 0f,
            startPosition = json.optDouble("startPosition", 0.0).toFloat(),
            endPosition = json.optDouble("endPosition", 1.0).toFloat(),
            grainSizeMs = json.optDouble("grainSizeMs", 200.0).toFloat(),
            density = json.optDouble("density", 10.0).toFloat(),
            maxGrains = json.optDouble("maxGrains", 8.0).toFloat(),
            pitch = json.optDouble("pitch", 0.0).toFloat(),
            spray = json.optDouble("spray", 0.0).toFloat(),
            random = json.optDouble("random", 10.0).toFloat(),
            pan = json.optDouble("pan", 0.0).toFloat(),
            attack = json.optDouble("attack", 100.0).toFloat(),
            release = json.optDouble("release", 100.0).toFloat(),
            volume = json.optDouble("volume", 0.8).toFloat(),
            waveSpacing = json.optDouble("waveSpacing", 100.0).toFloat(),
            lfoDepth = json.optDouble("lfoDepth", 0.0).toFloat(),
            lfoSpeed = json.optDouble("lfoSpeed", 0.5).toFloat(),
            lfoTarget = json.optDouble("lfoTarget", 0.0).toFloat(),
            waveguideResonance = json.optDouble("waveguideResonance", 0.0).toFloat(),
            playheadsPerVoice = json.optDouble("playheadsPerVoice", 1.0).toFloat(),
            isGranularEnabled = json.optBoolean("isGranularEnabled", true),
            randomDistribution = runCatching {
                RandomDistribution.valueOf(json.optString("randomDistribution", "GAUSSIAN"))
            }.getOrDefault(RandomDistribution.GAUSSIAN),
            grainWindow = runCatching {
                GrainWindow.valueOf(json.optString("grainWindow", "HANN"))
            }.getOrDefault(GrainWindow.HANN),
            reverseProbability = json.optDouble("reverseProbability", 0.0).toFloat(),
            stereoSpread = json.optDouble("stereoSpread", 0.65).toFloat(),
            pitchEnvAmount = json.optDouble("pitchEnvAmount", 0.0).toFloat(),
            pitchEnvDecayMs = json.optDouble("pitchEnvDecayMs", 50.0).toFloat(),
            bpm = json.optDouble("bpm", 120.0).toFloat(),
            tempoSyncEnabled = json.optBoolean("tempoSyncEnabled", false),
            tempoSubdivision = json.optDouble("tempoSubdivision", 0.0).toFloat(),
            tempoHumanize = json.optDouble("tempoHumanize", 0.0).toFloat(),
            tempoSwing = json.optDouble("tempoSwing", 0.0).toFloat(),
            durationJitter = json.optDouble("durationJitter", 0.15).toFloat(),
            customWindowPoints = customPoints,
            isHeld = json.optBoolean("isHeld", false),
            xyPadX = 0.5f,
            xyPadY = 0.5f,
            xMapping = 0,
            yMapping = 1,
            voiceMode = VoiceMode.SINGLE,
            voiceLanes = emptyList(),
            fxEffects = fxEffects
        )
    }
}
