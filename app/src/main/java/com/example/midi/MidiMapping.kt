package com.example.midi

enum class MidiMessageType(val label: String, val statusNibble: Int) {
    NOTE_ON("NOTE", 0x90),
    CONTROL_CHANGE("CC", 0xB0),
}

enum class MidiControlMode {
    BUTTON,
    ABSOLUTE_CC,
    RELATIVE_JOG,
}

enum class DjAction(
    val displayName: String,
    val group: String,
    val mode: MidiControlMode,
) {
    // Deck A Transport & Controls
    DECK_A_PLAY("Deck A Play / Pause", "Deck A", MidiControlMode.BUTTON),
    DECK_A_CUE("Deck A Cue", "Deck A", MidiControlMode.BUTTON),
    DECK_A_SYNC("Deck A Sync", "Deck A", MidiControlMode.BUTTON),
    DECK_A_VINYL("Deck A Vinyl Toggle", "Deck A", MidiControlMode.BUTTON),
    DECK_A_JOG("Deck A Jog Wheel", "Deck A", MidiControlMode.RELATIVE_JOG),
    DECK_A_PITCH("Deck A Tempo Fader", "Deck A", MidiControlMode.ABSOLUTE_CC),
    DECK_A_VOLUME("Deck A Volume Fader", "Deck A", MidiControlMode.ABSOLUTE_CC),
    DECK_A_GAIN("Deck A Gain / Trim", "Deck A", MidiControlMode.ABSOLUTE_CC),
    DECK_A_EQ_HIGH("Deck A EQ High", "Deck A", MidiControlMode.ABSOLUTE_CC),
    DECK_A_EQ_MID("Deck A EQ Mid", "Deck A", MidiControlMode.ABSOLUTE_CC),
    DECK_A_EQ_LOW("Deck A EQ Low", "Deck A", MidiControlMode.ABSOLUTE_CC),
    DECK_A_FILTER("Deck A Filter", "Deck A", MidiControlMode.ABSOLUTE_CC),
    DECK_A_PFL("Deck A Headphone Cue", "Deck A", MidiControlMode.BUTTON),
    DECK_A_HOT_CUE_1("Deck A Pad 1", "Deck A", MidiControlMode.BUTTON),
    DECK_A_HOT_CUE_2("Deck A Pad 2", "Deck A", MidiControlMode.BUTTON),
    DECK_A_HOT_CUE_3("Deck A Pad 3", "Deck A", MidiControlMode.BUTTON),
    DECK_A_HOT_CUE_4("Deck A Pad 4", "Deck A", MidiControlMode.BUTTON),
    DECK_A_LOOP_TOGGLE("Deck A Loop 4-Beat", "Deck A", MidiControlMode.BUTTON),

    // Deck B Transport & Controls
    DECK_B_PLAY("Deck B Play / Pause", "Deck B", MidiControlMode.BUTTON),
    DECK_B_CUE("Deck B Cue", "Deck B", MidiControlMode.BUTTON),
    DECK_B_SYNC("Deck B Sync", "Deck B", MidiControlMode.BUTTON),
    DECK_B_VINYL("Deck B Vinyl Toggle", "Deck B", MidiControlMode.BUTTON),
    DECK_B_JOG("Deck B Jog Wheel", "Deck B", MidiControlMode.RELATIVE_JOG),
    DECK_B_PITCH("Deck B Tempo Fader", "Deck B", MidiControlMode.ABSOLUTE_CC),
    DECK_B_VOLUME("Deck B Volume Fader", "Deck B", MidiControlMode.ABSOLUTE_CC),
    DECK_B_GAIN("Deck B Gain / Trim", "Deck B", MidiControlMode.ABSOLUTE_CC),
    DECK_B_EQ_HIGH("Deck B EQ High", "Deck B", MidiControlMode.ABSOLUTE_CC),
    DECK_B_EQ_MID("Deck B EQ Mid", "Deck B", MidiControlMode.ABSOLUTE_CC),
    DECK_B_EQ_LOW("Deck B EQ Low", "Deck B", MidiControlMode.ABSOLUTE_CC),
    DECK_B_FILTER("Deck B Filter", "Deck B", MidiControlMode.ABSOLUTE_CC),
    DECK_B_PFL("Deck B Headphone Cue", "Deck B", MidiControlMode.BUTTON),
    DECK_B_HOT_CUE_1("Deck B Pad 1", "Deck B", MidiControlMode.BUTTON),
    DECK_B_HOT_CUE_2("Deck B Pad 2", "Deck B", MidiControlMode.BUTTON),
    DECK_B_HOT_CUE_3("Deck B Pad 3", "Deck B", MidiControlMode.BUTTON),
    DECK_B_HOT_CUE_4("Deck B Pad 4", "Deck B", MidiControlMode.BUTTON),
    DECK_B_LOOP_TOGGLE("Deck B Loop 4-Beat", "Deck B", MidiControlMode.BUTTON),

    // Mixer & Global
    CROSSFADER("Crossfader", "Mixer", MidiControlMode.ABSOLUTE_CC),
    MASTER_VOLUME("Master Gain", "Mixer", MidiControlMode.ABSOLUTE_CC),
    BROWSE_KNOB("Browser Scroll", "Library", MidiControlMode.RELATIVE_JOG),
    LOAD_DECK_A("Load Selected → A", "Library", MidiControlMode.BUTTON),
    LOAD_DECK_B("Load Selected → B", "Library", MidiControlMode.BUTTON),
}

data class MidiBinding(
    val action: DjAction,
    val type: MidiMessageType,
    val channel: Int, // 0..15 (MIDI Ch 1..16)
    val data1: Int,   // Note or CC number (0..127)
) {
    val key: String get() = "${type.name}_${channel}_$data1"
    val displayAddress: String
        get() = "CH${channel + 1} ${type.label} 0x${data1.toString(16).uppercase().padStart(2, '0')}"
}

data class MidiLogEvent(
    val timestampMs: Long,
    val statusHex: String,
    val channel: Int,
    val type: MidiMessageType,
    val data1: Int,
    val data2: Int,
    val matchedAction: String?,
)

/**
 * Factory preset modeled after the Hercules DJControl Inpulse 200 Mk2 USB MIDI map.
 * Any control can be instantly rebound via live MIDI Learn and persisted in Room.
 */
object HerculesInpulse200Mk2Preset {

    val defaultBindings: List<MidiBinding> = listOf(
        // Deck A — MIDI Channel 2 (index 1) + Pads on Channel 7 (index 6)
        MidiBinding(DjAction.DECK_A_VINYL, MidiMessageType.NOTE_ON, 1, 0x03),
        MidiBinding(DjAction.DECK_A_SYNC, MidiMessageType.NOTE_ON, 1, 0x05),
        MidiBinding(DjAction.DECK_A_CUE, MidiMessageType.NOTE_ON, 1, 0x06),
        MidiBinding(DjAction.DECK_A_PLAY, MidiMessageType.NOTE_ON, 1, 0x07),
        MidiBinding(DjAction.DECK_A_PFL, MidiMessageType.NOTE_ON, 1, 0x0C),
        MidiBinding(DjAction.DECK_A_VOLUME, MidiMessageType.CONTROL_CHANGE, 1, 0x00),
        MidiBinding(DjAction.DECK_A_FILTER, MidiMessageType.CONTROL_CHANGE, 1, 0x01),
        MidiBinding(DjAction.DECK_A_EQ_LOW, MidiMessageType.CONTROL_CHANGE, 1, 0x02),
        MidiBinding(DjAction.DECK_A_EQ_MID, MidiMessageType.CONTROL_CHANGE, 1, 0x03),
        MidiBinding(DjAction.DECK_A_EQ_HIGH, MidiMessageType.CONTROL_CHANGE, 1, 0x04),
        MidiBinding(DjAction.DECK_A_GAIN, MidiMessageType.CONTROL_CHANGE, 1, 0x05),
        MidiBinding(DjAction.DECK_A_PITCH, MidiMessageType.CONTROL_CHANGE, 1, 0x08),
        MidiBinding(DjAction.DECK_A_JOG, MidiMessageType.CONTROL_CHANGE, 1, 0x0A),
        MidiBinding(DjAction.DECK_A_HOT_CUE_1, MidiMessageType.NOTE_ON, 6, 0x00),
        MidiBinding(DjAction.DECK_A_HOT_CUE_2, MidiMessageType.NOTE_ON, 6, 0x01),
        MidiBinding(DjAction.DECK_A_HOT_CUE_3, MidiMessageType.NOTE_ON, 6, 0x02),
        MidiBinding(DjAction.DECK_A_HOT_CUE_4, MidiMessageType.NOTE_ON, 6, 0x03),
        MidiBinding(DjAction.DECK_A_LOOP_TOGGLE, MidiMessageType.NOTE_ON, 6, 0x10),

        // Deck B — MIDI Channel 3 (index 2) + Pads on Channel 8 (index 7)
        MidiBinding(DjAction.DECK_B_VINYL, MidiMessageType.NOTE_ON, 2, 0x03),
        MidiBinding(DjAction.DECK_B_SYNC, MidiMessageType.NOTE_ON, 2, 0x05),
        MidiBinding(DjAction.DECK_B_CUE, MidiMessageType.NOTE_ON, 2, 0x06),
        MidiBinding(DjAction.DECK_B_PLAY, MidiMessageType.NOTE_ON, 2, 0x07),
        MidiBinding(DjAction.DECK_B_PFL, MidiMessageType.NOTE_ON, 2, 0x0C),
        MidiBinding(DjAction.DECK_B_VOLUME, MidiMessageType.CONTROL_CHANGE, 2, 0x00),
        MidiBinding(DjAction.DECK_B_FILTER, MidiMessageType.CONTROL_CHANGE, 2, 0x01),
        MidiBinding(DjAction.DECK_B_EQ_LOW, MidiMessageType.CONTROL_CHANGE, 2, 0x02),
        MidiBinding(DjAction.DECK_B_EQ_MID, MidiMessageType.CONTROL_CHANGE, 2, 0x03),
        MidiBinding(DjAction.DECK_B_EQ_HIGH, MidiMessageType.CONTROL_CHANGE, 2, 0x04),
        MidiBinding(DjAction.DECK_B_GAIN, MidiMessageType.CONTROL_CHANGE, 2, 0x05),
        MidiBinding(DjAction.DECK_B_PITCH, MidiMessageType.CONTROL_CHANGE, 2, 0x08),
        MidiBinding(DjAction.DECK_B_JOG, MidiMessageType.CONTROL_CHANGE, 2, 0x0A),
        MidiBinding(DjAction.DECK_B_HOT_CUE_1, MidiMessageType.NOTE_ON, 7, 0x00),
        MidiBinding(DjAction.DECK_B_HOT_CUE_2, MidiMessageType.NOTE_ON, 7, 0x01),
        MidiBinding(DjAction.DECK_B_HOT_CUE_3, MidiMessageType.NOTE_ON, 7, 0x02),
        MidiBinding(DjAction.DECK_B_HOT_CUE_4, MidiMessageType.NOTE_ON, 7, 0x03),
        MidiBinding(DjAction.DECK_B_LOOP_TOGGLE, MidiMessageType.NOTE_ON, 7, 0x10),

        // Global Mixer & Browse — MIDI Channel 1 (index 0)
        MidiBinding(DjAction.CROSSFADER, MidiMessageType.CONTROL_CHANGE, 0, 0x00),
        MidiBinding(DjAction.MASTER_VOLUME, MidiMessageType.CONTROL_CHANGE, 0, 0x03),
        MidiBinding(DjAction.BROWSE_KNOB, MidiMessageType.CONTROL_CHANGE, 0, 0x01),
        MidiBinding(DjAction.LOAD_DECK_A, MidiMessageType.NOTE_ON, 1, 0x0D),
        MidiBinding(DjAction.LOAD_DECK_B, MidiMessageType.NOTE_ON, 2, 0x0D),
    )
}
