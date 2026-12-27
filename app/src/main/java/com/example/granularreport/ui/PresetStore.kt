package com.example.granularreport.ui

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import com.example.granularreport.ui.components.EnvelopePoint
import java.io.File
import java.util.Locale

class PresetStore(context: Context) {
    private val presetDir = File(context.filesDir, "presets").apply { mkdirs() }
    private val lastPresetFile = File(context.filesDir, "granular_preset.json")
    // Hazır preset'lerin yalnızca bir kez tohumlanmasını sağlar; kullanıcı sildiğinde geri gelmez.
    private val factorySeedMarker = File(presetDir, ".factory_seeded")

    /**
     * Hazır (factory) preset'leri normal kullanıcı preset'i olarak preset klasörüne yazar.
     * Yalnızca ilk çağrıda çalışır; sonrasında marker sayesinde atlanır, böylece
     * kullanıcının sildiği hazır preset'ler tekrar oluşturulmaz.
     */
    fun seedFactoryPresetsOnce() {
        if (factorySeedMarker.exists()) return
        FactoryPresets.ALL.forEach { factory ->
            val file = File(presetDir, "${sanitizeName(factory.name)}.json")
            if (!file.exists()) file.writeText(serialize(factory.preset.copy(sourceName = factory.name)))
        }
        factorySeedMarker.writeText("1")
    }

    /** Saves under [name]; if a preset already has it, a number is added instead of replacing that preset. */
    fun save(preset: SynthPreset, name: String? = null): PresetEntry {
        val targetFile = freeFile(sanitizeName(name ?: preset.sourceName))
        targetFile.writeText(serialize(preset))
        lastPresetFile.writeText(serialize(preset))
        return entryOf(targetFile)
    }

    /** Returns the renamed preset, or null if there is no preset called [oldName]. */
    fun rename(oldName: String, newName: String): PresetEntry? {
        val source = File(presetDir, "$oldName.json")
        val wanted = sanitizeName(newName)
        if (!source.exists()) return null
        if (wanted == oldName) return entryOf(source)
        val target = freeFile(wanted, except = source)
        return if (source.renameTo(target)) entryOf(target) else null
    }

    private fun freeFile(name: String, except: File? = null): File {
        val taken = presetDir.listFiles().orEmpty().filter { it != except }.map { it.name.lowercase(Locale.ROOT) }.toSet()
        return generateSequence(1) { it + 1 }
            .map { if (it == 1) "$name.json" else "$name $it.json" }
            .first { it.lowercase(Locale.ROOT) !in taken }
            .let { File(presetDir, it) }
    }

    private fun entryOf(file: File) = PresetEntry(file.nameWithoutExtension, file.name, file.lastModified())

    fun load(): SynthPreset? {
        if (!lastPresetFile.exists()) return null
        return runCatching { deserialize(lastPresetFile.readText()) }.getOrNull()
    }

    fun exists(): Boolean = lastPresetFile.exists()

    fun list(): List<PresetEntry> {
        return presetDir.listFiles()
            ?.filter { it.extension.equals("json", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?.map { file ->
                PresetEntry(
                    name = file.nameWithoutExtension,
                    fileName = file.name,
                    lastModified = file.lastModified()
                )
            }
            ?: emptyList()
    }

    fun loadByName(name: String): SynthPreset? {
        val file = File(presetDir, "$name.json")
        if (!file.exists()) return null
        return runCatching { deserialize(file.readText()) }.getOrNull()
    }

    fun deleteByName(name: String): Boolean {
        val file = File(presetDir, "$name.json")
        return file.exists() && file.delete()
    }

    fun latestPresetName(): String? = list().firstOrNull()?.name

    private fun serialize(preset: SynthPreset): String {
        val root = JSONObject()
        root.put("schemaVersion", 3)
        root.put("sourceName", preset.sourceName)
        root.put("playbackPosition", preset.playbackPosition)
        root.put("startPosition", preset.startPosition)
        root.put("endPosition", preset.endPosition)
        root.put("grainSizeMs", preset.grainSizeMs)
        root.put("density", preset.density)
        root.put("maxGrains", preset.maxGrains)
        root.put("pitch", preset.pitch)
        root.put("spray", preset.spray)
        root.put("random", preset.random)
        root.put("pan", preset.pan)
        root.put("attack", preset.attack)
        root.put("release", preset.release)
        root.put("volume", preset.volume)
        root.put("waveSpacing", preset.waveSpacing)
        root.put("lfoDepth", preset.lfoDepth)
        root.put("lfoSpeed", preset.lfoSpeed)
        root.put("lfoTarget", preset.lfoTarget)
        root.put("waveguideResonance", preset.waveguideResonance)
        root.put("playheadsPerVoice", preset.playheadsPerVoice)
        root.put("isGranularEnabled", preset.isGranularEnabled)
        root.put("randomDistribution", preset.randomDistribution.name)
        root.put("grainWindow", preset.grainWindow.name)
        root.put("reverseProbability", preset.reverseProbability)
        root.put("stereoSpread", preset.stereoSpread)
        root.put("pitchEnvAmount", preset.pitchEnvAmount)
        root.put("pitchEnvDecayMs", preset.pitchEnvDecayMs)
        root.put("bpm", preset.bpm)
        root.put("tempoSyncEnabled", preset.tempoSyncEnabled)
        root.put("tempoSubdivision", preset.tempoSubdivision)
        root.put("tempoHumanize", preset.tempoHumanize)
        root.put("tempoSwing", preset.tempoSwing)
        root.put("durationJitter", preset.durationJitter)
        root.put("isHeld", preset.isHeld)
        root.put("xyPadX", preset.xyPadX)
        root.put("xyPadY", preset.xyPadY)
        root.put("xMapping", preset.xMapping)
        root.put("yMapping", preset.yMapping)
        root.put("voiceMode", preset.voiceMode.name)

        root.put("voiceLanes", JSONArray().apply {
            preset.voiceLanes.forEach { lane ->
                put(JSONObject().apply {
                    put("index", lane.index)
                    put("label", lane.label)
                    put("isEnabled", lane.isEnabled)
                    put("level", lane.level)
                    put("pan", lane.pan)
                    put("pitch", lane.pitch)
                    put("grainSpread", lane.grainSpread)
                    put("sampleIndex", lane.sampleIndex)
                    put("sampleMin", lane.sampleMin)
                    put("sampleMax", lane.sampleMax)
                    put("sampleRandomEnabled", lane.sampleRandomEnabled)
                    put("sampleLocked", lane.sampleLocked)
                })
            }
        })

        val effects = JSONArray()
        preset.fxEffects.forEach { effect ->
            val effectObject = JSONObject()
            effectObject.put("type", effect.type.name)
            effectObject.put("isEnabled", effect.isEnabled)
            effectObject.put("summary", effect.summary)

            val params = JSONObject()
            effect.params.forEach { (key, value) ->
                params.put(key, value)
            }
            effectObject.put("params", params)
            effects.put(effectObject)
        }
        root.put("fxEffects", effects)

        // Custom window points
        val windowPoints = JSONArray()
        preset.customWindowPoints.forEach { pt ->
            windowPoints.put(JSONObject().apply {
                put("x", pt.x.toDouble())
                put("y", pt.y.toDouble())
                put("curve", pt.curveType)
            })
        }
        root.put("customWindowPoints", windowPoints)

        return root.toString(2)
    }

    private fun deserialize(text: String): SynthPreset {
        val root = JSONObject(text)
        val lanesArray = root.optJSONArray("voiceLanes") ?: JSONArray()
        val voiceLanes = if (lanesArray.length() > 0) {
            buildList {
                for (index in 0 until lanesArray.length()) {
                    val laneObject = lanesArray.getJSONObject(index)
                    add(
                        VoiceLane(
                            index = laneObject.optInt("index", index + 1),
                            label = laneObject.optString("label", "VOICE ${index + 1}"),
                            isEnabled = laneObject.optBoolean("isEnabled", true),
                            level = laneObject.optDouble("level", 1.0).toFloat(),
                            pan = laneObject.optDouble("pan", 0.0).toFloat(),
                            pitch = laneObject.optDouble("pitch", 0.0).toFloat(),
                            grainSpread = laneObject.optDouble("grainSpread", 1.0).toFloat(),
                            sampleIndex = laneObject.optInt("sampleIndex", 1),
                            sampleMin = laneObject.optInt("sampleMin", 1),
                            sampleMax = laneObject.optInt("sampleMax", 64),
                            sampleRandomEnabled = laneObject.optBoolean("sampleRandomEnabled", true),
                            sampleLocked = laneObject.optBoolean("sampleLocked", false)
                        )
                    )
                }
            }
        } else {
            defaultVoiceLanes()
        }

        val effectsArray = root.optJSONArray("fxEffects") ?: JSONArray()
        val fxEffects = buildList {
            for (index in 0 until effectsArray.length()) {
                val effectObject = effectsArray.getJSONObject(index)
                val paramsObject = effectObject.optJSONObject("params") ?: JSONObject()
                val params = buildMap<String, Float> {
                    paramsObject.keys().forEach { key ->
                        put(key, paramsObject.optDouble(key).toFloat())
                    }
                }
                val rawTypeName = effectObject.optString("type", "")
                // Eski tip adlarını yeni kataloğa çevir; bilinmeyenleri atla.
                val type = resolveFxTypeOrNull(rawTypeName) ?: continue
                add(
                    FxEffect(
                        type = type,
                        isEnabled = effectObject.optBoolean("isEnabled", false),
                        summary = effectObject.optString("summary", ""),
                        params = migrateFxParams(rawTypeName, type, params)
                    )
                )
            }
        }

        return SynthPreset(
            sourceName = root.optString("sourceName", ""),
            playbackPosition = root.optDouble("playbackPosition", 0.3).toFloat(),
            startPosition = root.optDouble("startPosition", 0.3).toFloat(),
            endPosition = root.optDouble("endPosition", 1.0).toFloat(),
            grainSizeMs = root.optDouble("grainSizeMs", 100.0).toFloat(),
            density = root.optDouble("density", 8.0).toFloat(),
            maxGrains = root.optDouble("maxGrains", 8.0).toFloat(),
            pitch = root.optDouble("pitch", 0.0).toFloat(),
            spray = root.optDouble("spray", 2.0).toFloat(),
            random = root.optDouble("random", 0.0).toFloat(),
            pan = root.optDouble("pan", 0.0).toFloat(),
            attack = root.optDouble("attack", 50.0).toFloat(),
            release = root.optDouble("release", 50.0).toFloat(),
            volume = root.optDouble("volume", 0.8).toFloat(),
            waveSpacing = root.optDouble("waveSpacing", 100.0).toFloat(),
            lfoDepth = root.optDouble("lfoDepth", 0.0).toFloat(),
            lfoSpeed = root.optDouble("lfoSpeed", 0.5).toFloat(),
            lfoTarget = root.optDouble("lfoTarget", 0.0).toFloat(),
            waveguideResonance = root.optDouble("waveguideResonance", 0.0).toFloat(),
            playheadsPerVoice = root.optDouble("playheadsPerVoice", 1.0).toFloat(),
            isGranularEnabled = root.optBoolean("isGranularEnabled", false),
            randomDistribution = runCatching {
                RandomDistribution.valueOf(root.optString("randomDistribution", RandomDistribution.GAUSSIAN.name))
            }.getOrDefault(RandomDistribution.GAUSSIAN),
            grainWindow = runCatching {
                GrainWindow.valueOf(root.optString("grainWindow", GrainWindow.HANN.name))
            }.getOrDefault(GrainWindow.HANN),
            reverseProbability = root.optDouble("reverseProbability", 0.0).toFloat(),
            stereoSpread = root.optDouble("stereoSpread", 0.65).toFloat(),
            pitchEnvAmount = root.optDouble("pitchEnvAmount", 0.0).toFloat(),
            pitchEnvDecayMs = root.optDouble("pitchEnvDecayMs", 50.0).toFloat(),
            bpm = root.optDouble("bpm", 120.0).toFloat(),
            tempoSyncEnabled = root.optBoolean("tempoSyncEnabled", false),
            tempoSubdivision = root.optDouble("tempoSubdivision", 0.0).toFloat(),
            tempoHumanize = root.optDouble("tempoHumanize", 0.0).toFloat(),
            tempoSwing = root.optDouble("tempoSwing", 0.0).toFloat(),
            durationJitter = root.optDouble("durationJitter", 0.15).toFloat(),
            isHeld = root.optBoolean("isHeld", false),
            xyPadX = root.optDouble("xyPadX", 0.5).toFloat(),
            xyPadY = root.optDouble("xyPadY", 0.5).toFloat(),
            xMapping = root.optInt("xMapping", 0),
            yMapping = root.optInt("yMapping", 1),
            voiceMode = runCatching {
                VoiceMode.valueOf(root.optString("voiceMode", VoiceMode.SINGLE.name))
            }.getOrDefault(VoiceMode.SINGLE),
            voiceLanes = voiceLanes,
            fxEffects = fxEffects,
            customWindowPoints = runCatching {
                val pointsArray = root.optJSONArray("customWindowPoints") ?: JSONArray()
                if (pointsArray.length() > 0) {
                    buildList {
                        for (i in 0 until pointsArray.length()) {
                            val pt = pointsArray.getJSONObject(i)
                            add(EnvelopePoint(
                                pt.optDouble("x", 0.0).toFloat(),
                                pt.optDouble("y", 0.0).toFloat(),
                                pt.optInt("curve", 0)
                            ))
                        }
                    }
                } else {
                    listOf(EnvelopePoint(0f, 0f), EnvelopePoint(0.5f, 1f), EnvelopePoint(1f, 0f))
                }
            }.getOrDefault(listOf(EnvelopePoint(0f, 0f), EnvelopePoint(0.5f, 1f), EnvelopePoint(1f, 0f)))
        )
    }

    /** Keeps the name as typed; only characters a file name cannot hold are dropped. */
    private fun sanitizeName(value: String): String =
        value.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.')
            .take(60)
            .trim()
            .ifEmpty { "Preset" }
}
