package com.example.midi

import android.content.Context
import android.content.pm.PackageManager
import android.media.midi.MidiDevice
import android.media.midi.MidiDeviceInfo
import android.media.midi.MidiInputPort
import android.media.midi.MidiManager
import android.media.midi.MidiOutputPort
import android.media.midi.MidiReceiver
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class MidiDeviceSummary(
    val id: Int,
    val name: String,
    val manufacturer: String,
    val inputPorts: Int,
    val outputPorts: Int,
    val isHerculesInpulse: Boolean,
)

data class MidiConnectionState(
    val midiSupported: Boolean = true,
    val devices: List<MidiDeviceSummary> = emptyList(),
    val connectedDevice: MidiDeviceSummary? = null,
    val isConnecting: Boolean = false,
    val statusMessage: String = "Plug in Hercules Inpulse 200 Mk2 via USB-C OTG",
    val lastEventAtMs: Long = 0L,
)

/**
 * Native Android MidiManager driver for Hercules DJControl Inpulse 200 Mk2
 * and any class-compliant USB MIDI DJ controller.
 * Supports bidirectional LED feedback (Play, Cue, Sync, Pads) and live MIDI Learn.
 */
class InpulseMidiManager(
    context: Context,
    private val onMidiMessage: (type: MidiMessageType, channel: Int, data1: Int, data2: Int) -> Unit,
) {
    private val midiManager: MidiManager? =
        if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_MIDI)) {
            context.getSystemService(Context.MIDI_SERVICE) as? MidiManager
        } else null

    private val mainHandler = Handler(Looper.getMainLooper())
    private var openDevice: MidiDevice? = null
    private var outputPort: MidiOutputPort? = null // sends FROM hardware TO app
    private var inputPort: MidiInputPort? = null   // sends LED feedback FROM app TO hardware

    private val _state = MutableStateFlow(
        MidiConnectionState(
            midiSupported = midiManager != null,
            statusMessage = if (midiManager != null) {
                "Ready · Connect controller via USB-C OTG"
            } else {
                "USB MIDI API unavailable on this device"
            },
        ),
    )
    val state: StateFlow<MidiConnectionState> = _state.asStateFlow()

    private val receiver = object : MidiReceiver() {
        override fun onSend(msg: ByteArray, offset: Int, count: Int, timestamp: Long) {
            var i = offset
            val end = offset + count
            while (i < end) {
                val status = msg[i].toInt() and 0xFF
                if (status >= 0xF0) {
                    i++
                    continue
                }
                if (i + 2 >= end) break
                val cmd = status and 0xF0
                val channel = status and 0x0F
                val d1 = msg[i + 1].toInt() and 0x7F
                val d2 = msg[i + 2].toInt() and 0x7F
                when (cmd) {
                    0x90 -> {
                        if (d2 > 0) {
                            onMidiMessage(MidiMessageType.NOTE_ON, channel, d1, d2)
                        } else {
                            // Note On vel 0 = Note Off; forward vel 0 so momentary Cue can release
                            onMidiMessage(MidiMessageType.NOTE_ON, channel, d1, 0)
                        }
                    }
                    0x80 -> onMidiMessage(MidiMessageType.NOTE_ON, channel, d1, 0)
                    0xB0 -> onMidiMessage(MidiMessageType.CONTROL_CHANGE, channel, d1, d2)
                }
                i += 3
            }
        }
    }

    private val deviceCallback = object : MidiManager.DeviceCallback() {
        override fun onDeviceAdded(device: MidiDeviceInfo) {
            scanAndAutoConnect()
        }

        override fun onDeviceRemoved(device: MidiDeviceInfo) {
            if (_state.value.connectedDevice?.id == device.id) {
                disconnect()
            }
            refreshDeviceList()
        }
    }

    fun start() {
        val mgr = midiManager ?: return
        mgr.registerDeviceCallback(deviceCallback, mainHandler)
        scanAndAutoConnect()
    }

    fun stop() {
        try {
            midiManager?.unregisterDeviceCallback(deviceCallback)
        } catch (_: Exception) {}
        disconnect()
    }

    fun refreshDeviceList(): List<MidiDeviceInfo> {
        val mgr = midiManager ?: return emptyList()
        val infos = mgr.devices.toList()
        val summaries = infos.map { it.toSummary() }
        _state.value = _state.value.copy(devices = summaries)
        return infos
    }

    fun scanAndAutoConnect() {
        val infos = refreshDeviceList()
        if (openDevice != null) return
        // Prefer Hercules / Inpulse / DJControl first, then any device with output ports
        val preferred = infos.firstOrNull { info ->
            val s = info.toSummary()
            s.isHerculesInpulse && s.outputPorts > 0
        } ?: infos.firstOrNull { it.outputPortCount > 0 }

        if (preferred != null) {
            connectDevice(preferred.id)
        } else {
            _state.value = _state.value.copy(
                connectedDevice = null,
                statusMessage = "No USB MIDI controller detected · Connect via USB-C OTG",
            )
        }
    }

    fun connectDevice(deviceId: Int) {
        val mgr = midiManager ?: return
        val target = mgr.devices.firstOrNull { it.id == deviceId } ?: return
        disconnect()
        val summary = target.toSummary()
        _state.value = _state.value.copy(
            isConnecting = true,
            statusMessage = "Opening ${summary.name}…",
        )
        mgr.openDevice(
            target,
            { device ->
                if (device == null) {
                    _state.value = _state.value.copy(
                        isConnecting = false,
                        statusMessage = "Could not open ${summary.name}",
                    )
                    return@openDevice
                }
                openDevice = device
                try {
                    if (target.outputPortCount > 0) {
                        outputPort = device.openOutputPort(0)?.also { it.connect(receiver) }
                    }
                    if (target.inputPortCount > 0) {
                        inputPort = device.openInputPort(0)
                    }
                    _state.value = _state.value.copy(
                        connectedDevice = summary,
                        isConnecting = false,
                        statusMessage = "Connected: ${summary.name}",
                    )
                } catch (e: Exception) {
                    _state.value = _state.value.copy(
                        isConnecting = false,
                        statusMessage = "MIDI port error: ${e.message}",
                    )
                }
            },
            mainHandler,
        )
    }

    fun disconnect() {
        try { outputPort?.disconnect(receiver) } catch (_: Exception) {}
        try { outputPort?.close() } catch (_: Exception) {}
        try { inputPort?.close() } catch (_: Exception) {}
        try { openDevice?.close() } catch (_: Exception) {}
        outputPort = null
        inputPort = null
        openDevice = null
        _state.value = _state.value.copy(
            connectedDevice = null,
            isConnecting = false,
            statusMessage = "Controller disconnected · Touch console ready",
        )
    }

    /**
     * Send LED feedback back to Hercules Inpulse 200 Mk2 illuminated buttons.
     */
    fun sendLedFeedback(binding: MidiBinding, lit: Boolean) {
        val port = inputPort ?: return
        if (binding.type != MidiMessageType.NOTE_ON) return
        val status = (0x90 or (binding.channel and 0x0F)).toByte()
        val data1 = (binding.data1 and 0x7F).toByte()
        val data2 = (if (lit) 0x7F else 0x00).toByte()
        try {
            port.send(byteArrayOf(status, data1, data2), 0, 3)
        } catch (_: Exception) {
            // Ignore transient disconnect
        }
    }

    private fun MidiDeviceInfo.toSummary(): MidiDeviceSummary {
        val props = properties
        val rawName = props.getString(MidiDeviceInfo.PROPERTY_NAME)
            ?: props.getString(MidiDeviceInfo.PROPERTY_PRODUCT)
            ?: "USB MIDI Device"
        val mfg = props.getString(MidiDeviceInfo.PROPERTY_MANUFACTURER) ?: "Generic"
        val hay = "$rawName $mfg".lowercase()
        val isHercules = hay.contains("hercules") ||
            hay.contains("inpulse") ||
            hay.contains("djcontrol") ||
            hay.contains("guillemot")
        return MidiDeviceSummary(
            id = id,
            name = rawName,
            manufacturer = mfg,
            inputPorts = inputPortCount,
            outputPorts = outputPortCount,
            isHerculesInpulse = isHercules,
        )
    }
}
