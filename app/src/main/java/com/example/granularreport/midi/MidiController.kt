package com.example.granularreport.midi

import android.content.Context
import android.media.midi.MidiDevice
import android.media.midi.MidiManager
import android.media.midi.MidiReceiver
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MidiMapping(
    val paramId: Int,
    val paramName: String,
    val minValue: Float,
    val maxValue: Float,
    val ccNumber: Int
)

data class MidiDeviceInfo(
    val id: Int,
    val name: String,
    val isConnected: Boolean
)

class MidiController(private val context: Context) {

    companion object {
        private const val TAG = "MidiController"
        private const val PREFS_NAME = "midi_mappings"
        private const val STATUS_NOTE_ON = 0x90
        private const val STATUS_NOTE_OFF = 0x80
        private const val STATUS_CC = 0xB0
        private const val MIDDLE_C = 48 // C3
    }

    private var midiManager: MidiManager? = null
    private var openDevice: MidiDevice? = null

    private val _mappings = MutableStateFlow<List<MidiMapping>>(emptyList())
    val mappings: StateFlow<List<MidiMapping>> = _mappings.asStateFlow()

    private val _availableDevices = MutableStateFlow<List<MidiDeviceInfo>>(emptyList())
    val availableDevices: StateFlow<List<MidiDeviceInfo>> = _availableDevices.asStateFlow()

    private val _connectedDeviceName = MutableStateFlow<String?>(null)
    val connectedDeviceName: StateFlow<String?> = _connectedDeviceName.asStateFlow()

    private val _isLearnMode = MutableStateFlow(false)
    val isLearnMode: StateFlow<Boolean> = _isLearnMode.asStateFlow()

    private var learnTargetParamId: Int = -1
    private var learnTargetParamName: String = ""
    private var learnTargetMin: Float = 0f
    private var learnTargetMax: Float = 1f

    // Callbacks
    var onNoteOn: ((note: Int, velocity: Int) -> Unit)? = null
    var onNoteOff: ((note: Int) -> Unit)? = null
    var onCcReceived: ((cc: Int, value: Int) -> Unit)? = null
    var onParamUpdate: ((paramId: Int, normalizedValue: Float) -> Unit)? = null

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: android.media.midi.MidiDeviceInfo) {
            refreshDeviceList()
        }

        override fun onDeviceRemoved(device: android.media.midi.MidiDeviceInfo) {
            if (openDevice?.info?.id == device.id) {
                openDevice = null
                _connectedDeviceName.value = null
            }
            refreshDeviceList()
        }

        override fun onDeviceStatusChanged(status: android.media.midi.MidiDeviceStatus) {
            refreshDeviceList()
        }
    }

    private val midiReceiver = object : MidiReceiver() {
        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            if (count < 2) return
            val status = msg[offset].toInt() and 0xF0
            val data1 = msg[offset + 1].toInt() and 0x7F
            val data2 = if (count >= 3) msg[offset + 2].toInt() and 0x7F else 0

            when (status) {
                STATUS_NOTE_ON -> {
                    if (data2 > 0) {
                        onNoteOn?.invoke(data1, data2)
                    } else {
                        onNoteOff?.invoke(data1)
                    }
                }
                STATUS_NOTE_OFF -> {
                    onNoteOff?.invoke(data1)
                }
                STATUS_CC -> {
                    handleCc(data1, data2)
                }
            }
        }
    }

    fun initialize() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        try {
            midiManager = context.getSystemService(Context.MIDI_SERVICE) as? MidiManager
            midiManager?.registerDeviceCallback(deviceCallback, android.os.Handler(android.os.Looper.getMainLooper()))
            refreshDeviceList()
            loadMappings()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize MIDI: ${e.message}")
        }
    }

    private fun refreshDeviceList() {
        val manager = midiManager ?: return
        val devices = manager.devices.map { info ->
            val name = info.properties.getString(android.media.midi.MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI Device ${info.id}"
            MidiDeviceInfo(id = info.id, name = name, isConnected = openDevice?.info?.id == info.id)
        }
        _availableDevices.value = devices
    }

    fun connectDevice(deviceId: Int) {
        val manager = midiManager ?: return
        disconnect()

        val deviceInfo = manager.devices.find { it.id == deviceId } ?: return
        manager.openDevice(deviceInfo, { device ->
            if (device != null) {
                openDevice = device
                val name = deviceInfo.properties.getString(android.media.midi.MidiDeviceInfo.PROPERTY_NAME) ?: "MIDI Device"
                _connectedDeviceName.value = name
                // Connect output port (device output = our input)
                val ports = deviceInfo.ports
                for (i in ports.indices) {
                    val portInfo = ports[i]
                    if (portInfo.type == android.media.midi.MidiDeviceInfo.PortInfo.TYPE_OUTPUT) {
                        device.openOutputPort(i)?.let { port ->
                            port.connect(midiReceiver)
                            Log.d(TAG, "Connected MIDI output port $i")
                        }
                    }
                }
                refreshDeviceList()
            }
        }, android.os.Handler(android.os.Looper.getMainLooper()))
    }

    fun disconnect() {
        openDevice?.let { device ->
            try {
                device.close()
            } catch (_: Exception) {}
        }
        openDevice = null
        _connectedDeviceName.value = null
        refreshDeviceList()
    }

    fun startLearn(paramId: Int, paramName: String, minValue: Float, maxValue: Float) {
        learnTargetParamId = paramId
        learnTargetParamName = paramName
        learnTargetMin = minValue
        learnTargetMax = maxValue
        _isLearnMode.value = true
    }

    fun cancelLearn() {
        learnTargetParamId = -1
        _isLearnMode.value = false
    }

    private fun handleCc(cc: Int, value: Int) {
        onCcReceived?.invoke(cc, value)

        if (_isLearnMode.value && learnTargetParamId >= 0) {
            // Map this CC to the target parameter
            val existing = _mappings.value.toMutableList()
            // Remove any existing mapping for this CC or this param
            existing.removeAll { it.ccNumber == cc || it.paramId == learnTargetParamId }
            existing.add(MidiMapping(
                paramId = learnTargetParamId,
                paramName = learnTargetParamName,
                minValue = learnTargetMin,
                maxValue = learnTargetMax,
                ccNumber = cc
            ))
            _mappings.value = existing
            saveMappings()
            cancelLearn()
            return
        }

        // Apply existing mapping
        val mapping = _mappings.value.find { it.ccNumber == cc } ?: return
        val normalized = value / 127f
        val scaledValue = mapping.minValue + normalized * (mapping.maxValue - mapping.minValue)
        onParamUpdate?.invoke(mapping.paramId, scaledValue)
    }

    fun removeMapping(ccNumber: Int) {
        val updated = _mappings.value.filter { it.ccNumber != ccNumber }
        _mappings.value = updated
        saveMappings()
    }

    fun clearAllMappings() {
        _mappings.value = emptyList()
        saveMappings()
    }

    private fun saveMappings() {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        editor.putInt("count", _mappings.value.size)
        _mappings.value.forEachIndexed { index, mapping ->
            editor.putInt("cc_$index", mapping.ccNumber)
            editor.putInt("paramId_$index", mapping.paramId)
            editor.putString("paramName_$index", mapping.paramName)
            editor.putFloat("min_$index", mapping.minValue)
            editor.putFloat("max_$index", mapping.maxValue)
        }
        editor.apply()
    }

    private fun loadMappings() {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val count = prefs.getInt("count", 0)
        val loaded = mutableListOf<MidiMapping>()
        for (i in 0 until count) {
            loaded.add(MidiMapping(
                ccNumber = prefs.getInt("cc_$i", 0),
                paramId = prefs.getInt("paramId_$i", 0),
                paramName = prefs.getString("paramName_$i", "") ?: "",
                minValue = prefs.getFloat("min_$i", 0f),
                maxValue = prefs.getFloat("max_$i", 1f)
            ))
        }
        _mappings.value = loaded
    }

    fun cleanup() {
        disconnect()
        midiManager?.unregisterDeviceCallback(deviceCallback)
    }
}
