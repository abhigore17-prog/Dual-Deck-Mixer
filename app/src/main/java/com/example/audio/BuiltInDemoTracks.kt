package com.example.audio

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Generates genuinely musical, club-ready stereo loop tracks right in memory so
 * DJs can test dual-deck mixing, EQ kills, sweep filters, loops, hot cues, and
 * Hercules Inpulse 200 Mk2 MIDI controls immediately out of the box before loading
 * their own MP3/WAV crate.
 */
object BuiltInDemoTracks {

    const val SAMPLE_RATE = 44100

    val catalog: List<DjTrack> = listOf(
        DjTrack(
            id = "builtin_midnight_pulse",
            title = "Midnight Pulse (Dub Mix)",
            artist = "Console Session 01",
            bpm = 124f,
            musicalKey = "8A",
            durationMs = 30967L, // 16 bars (64 beats) at 124 BPM
            isBuiltIn = true,
            genre = "Deep House",
            builtInPresetIndex = 0,
        ),
        DjTrack(
            id = "builtin_neon_circuit",
            title = "Neon Circuit (Club Tool)",
            artist = "Console Session 02",
            bpm = 128f,
            musicalKey = "9A",
            durationMs = 30000L, // 16 bars (64 beats) at 128 BPM
            isBuiltIn = true,
            genre = "Tech House",
            builtInPresetIndex = 1,
        ),
        DjTrack(
            id = "builtin_velvet_garage",
            title = "Velvet Swing (2-Step)",
            artist = "Console Session 03",
            bpm = 126f,
            musicalKey = "5A",
            durationMs = 30476L, // 16 bars at 126 BPM
            isBuiltIn = true,
            genre = "UK Garage",
            builtInPresetIndex = 2,
        ),
        DjTrack(
            id = "builtin_acid_horizon",
            title = "Acid Horizon (Warehouse)",
            artist = "Console Session 04",
            bpm = 132f,
            musicalKey = "7A",
            durationMs = 29090L, // 16 bars at 132 BPM
            isBuiltIn = true,
            genre = "Techno",
            builtInPresetIndex = 3,
        ),
    )

    fun render(track: DjTrack): LoadedTrackAudio {
        val beats = 64 // 16 crisp bars
        val secPerBeat = 60.0 / track.bpm.toDouble()
        val totalFrames = (beats * secPerBeat * SAMPLE_RATE).toInt()
        val pcm = ShortArray(totalFrames * 2)
        val rng = Random(42 + track.builtInPresetIndex * 1337)

        when (track.builtInPresetIndex) {
            0 -> renderDeepHouse(pcm, totalFrames, secPerBeat, rng)
            1 -> renderTechHouse(pcm, totalFrames, secPerBeat, rng)
            2 -> renderGarage(pcm, totalFrames, secPerBeat, rng)
            else -> renderTechno(pcm, totalFrames, secPerBeat, rng)
        }

        val waveform = WaveformAnalyzer.analyze(pcm, totalFrames, bins = 640)
        return LoadedTrackAudio(track, SAMPLE_RATE, pcm, totalFrames, waveform)
    }

    private fun renderDeepHouse(pcm: ShortArray, frames: Int, secPerBeat: Double, rng: Random) {
        val chordFreqs = arrayOf(
            doubleArrayOf(220.0, 261.63, 329.63, 392.0),  // Am7
            doubleArrayOf(174.61, 220.0, 261.63, 329.63), // Fmaj7
            doubleArrayOf(196.0, 246.94, 293.66, 392.0),  // G6
            doubleArrayOf(164.81, 196.0, 246.94, 293.66), // Em7
        )
        val bassRoots = doubleArrayOf(55.0, 43.65, 49.0, 41.20)
        var noiseLp = 0.0

        for (i in 0 until frames) {
            val t = i.toDouble() / SAMPLE_RATE
            val beatPos = t / secPerBeat
            val beatFrac = beatPos - beatPos.toInt()
            val barIdx = (beatPos / 4.0).toInt()
            val phraseBar = barIdx % 4
            val halfBeatFrac = (beatPos * 2.0) % 1.0
            val sixteenth = (beatPos * 4.0).toInt() % 16

            // Warm punchy 4-on-the-floor kick
            val kickEnv = exp(-beatFrac * 9.5)
            val kickPitch = 48.0 + 115.0 * exp(-beatFrac * 24.0)
            val kick = sin(2.0 * PI * (kickPitch * beatFrac * secPerBeat)) * kickEnv * 0.72

            // Sidechain ducking for chords & bass
            val duck = (1.0 - exp(-beatFrac * 6.5)).coerceIn(0.18, 1.0)

            // Syncopated deep bassline
            val bassFreq = bassRoots[phraseBar]
            val bassPattern = when (sixteenth) {
                2, 3, 6, 10, 14 -> 0.42
                else -> 0.14
            }
            val bass = (sin(2.0 * PI * bassFreq * t) + 0.35 * sin(4.0 * PI * bassFreq * t)) *
                bassPattern * duck

            // Lush off-beat stab chords
            val chord = chordFreqs[phraseBar]
            val stabEnv = if (sixteenth % 8 == 3 || sixteenth % 8 == 6) {
                exp(-((beatPos * 4.0) % 1.0) * 5.0) * 0.24
            } else {
                0.08
            }
            var padL = 0.0
            var padR = 0.0
            for (c in chord.indices) {
                val detune = (c - 1.5) * 0.45
                val s = sin(2.0 * PI * (chord[c] + detune) * t)
                if (c % 2 == 0) { padL += s; padR += s * 0.7 } else { padL += s * 0.7; padR += s }
            }
            padL *= stabEnv * duck * 0.45
            padR *= stabEnv * duck * 0.45

            // Open hi-hat on off-beats
            val white = rng.nextDouble() * 2.0 - 1.0
            noiseLp += 0.25 * (white - noiseLp)
            val hat = (white - noiseLp) * if (halfBeatFrac > 0.5) {
                exp(-(halfBeatFrac - 0.5) * 26.0) * 0.22
            } else {
                exp(-halfBeatFrac * 40.0) * 0.06
            }

            // Soft clap on beats 2 and 4
            val clap = if ((beatPos.toInt() % 2) == 1 && barIdx >= 2) {
                white * exp(-beatFrac * 22.0) * 0.26
            } else 0.0

            val l = tanh((kick + bass + padL + hat * 0.85 + clap) * 1.1) * 0.88
            val r = tanh((kick + bass + padR + hat * 1.0 + clap) * 1.1) * 0.88
            pcm[i * 2] = (l * 32767).toInt().coerceIn(-32768, 32767).toShort()
            pcm[i * 2 + 1] = (r * 32767).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun renderTechHouse(pcm: ShortArray, frames: Int, secPerBeat: Double, rng: Random) {
        val bassNotes = doubleArrayOf(58.27, 58.27, 69.30, 58.27, 51.91, 58.27, 77.78, 69.30)
        var prevN = 0.0

        for (i in 0 until frames) {
            val t = i.toDouble() / SAMPLE_RATE
            val beatPos = t / secPerBeat
            val beatFrac = beatPos - beatPos.toInt()
            val barIdx = (beatPos / 4.0).toInt()
            val step = (beatPos * 4.0).toInt() % 16
            val stepFrac = (beatPos * 4.0) % 1.0

            // Tight punchy tech kick
            val kick = sin(2.0 * PI * (52.0 + 145.0 * exp(-beatFrac * 28.0)) * beatFrac * secPerBeat) *
                exp(-beatFrac * 11.0) * 0.78

            // Rolling sub + resonant pluck bass
            val bf = bassNotes[step % bassNotes.size]
            val bassHit = if (step % 4 == 0) 0.1 else 0.45
            val subEnv = exp(-stepFrac * 5.2) * bassHit
            val bass = (sin(2.0 * PI * bf * t) + 0.5 * sin(2.0 * PI * bf * 2.0 * t) * exp(-stepFrac * 8.0)) * subEnv

            // Metallic percussive synth hook
            val hookOn = step == 2 || step == 5 || step == 10 || step == 13
            val hookFreq = if (barIdx % 4 == 3) 466.16 else 349.23
            val hook = if (hookOn) {
                (sin(2.0 * PI * hookFreq * t) + 0.5 * sin(2.0 * PI * hookFreq * 1.5 * t)) *
                    exp(-stepFrac * 11.0) * 0.25
            } else 0.0

            // Crisp rolling hats
            val n = rng.nextDouble() * 2.0 - 1.0
            val hp = n - prevN
            prevN = n
            val hatAmp = when (step % 4) {
                2 -> 0.24
                1, 3 -> 0.09
                else -> 0.03
            }
            val hat = hp * exp(-stepFrac * 24.0) * hatAmp

            // Clap with stereo shimmer on 2 & 4
            val clap = if (beatPos.toInt() % 2 == 1) {
                n * exp(-beatFrac * 20.0) * 0.30
            } else 0.0

            val pan = if (step % 2 == 0) 0.85 else 1.0
            val l = tanh((kick + bass + hook * pan + hat * 0.9 + clap) * 1.15) * 0.88
            val r = tanh((kick + bass + hook * (1.85 - pan) + hat + clap * 0.92) * 1.15) * 0.88
            pcm[i * 2] = (l * 32767).toInt().coerceIn(-32768, 32767).toShort()
            pcm[i * 2 + 1] = (r * 32767).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun renderGarage(pcm: ShortArray, frames: Int, secPerBeat: Double, rng: Random) {
        val chords = arrayOf(
            doubleArrayOf(261.63, 311.13, 392.0, 466.16), // Cm7
            doubleArrayOf(233.08, 293.66, 349.23, 466.16), // Bb6
        )
        var lp = 0.0

        for (i in 0 until frames) {
            val t = i.toDouble() / SAMPLE_RATE
            val beatPos = t / secPerBeat
            val beatFrac = beatPos - beatPos.toInt()
            val bar = (beatPos / 4.0).toInt()
            val step = (beatPos * 4.0).toInt() % 16
            val stepFrac = (beatPos * 4.0) % 1.0

            // 2-step kick pattern (0 and 10)
            val kickHit = step == 0 || step == 10
            val kick = if (kickHit) {
                sin(2.0 * PI * (50.0 + 130.0 * exp(-stepFrac * 20.0)) * stepFrac * secPerBeat * 0.25) *
                    exp(-stepFrac * 3.8) * 0.72
            } else 0.0

            // Warm sub bass
            val subFreq = if (bar % 2 == 0) 65.41 else 58.27
            val sub = sin(2.0 * PI * subFreq * t) * (if (step % 3 == 0) 0.36 else 0.16)

            // Skanky organ chord stabs
            val c = chords[(bar / 2) % 2]
            val orgEnv = if (step == 2 || step == 7 || step == 11 || step == 14) {
                exp(-stepFrac * 9.0) * 0.25
            } else 0.0
            val organ = (sin(2.0 * PI * c[0] * t) + sin(2.0 * PI * c[1] * t) + sin(2.0 * PI * c[2] * t)) * orgEnv * 0.4

            // Shuffled crisp hats & rimshot
            val w = rng.nextDouble() * 2.0 - 1.0
            lp += 0.2 * (w - lp)
            val hat = (w - lp) * if (step % 2 == 1) exp(-stepFrac * 28.0) * 0.22 else exp(-stepFrac * 45.0) * 0.07
            val snare = if (step == 4 || step == 12) {
                (w * 0.7 + sin(2.0 * PI * 210.0 * t) * 0.35) * exp(-stepFrac * 10.0) * 0.42
            } else 0.0

            val l = tanh((kick + sub + organ * 1.05 + hat * 0.8 + snare) * 1.1) * 0.88
            val r = tanh((kick + sub + organ * 0.85 + hat + snare * 0.95) * 1.1) * 0.88
            pcm[i * 2] = (l * 32767).toInt().coerceIn(-32768, 32767).toShort()
            pcm[i * 2 + 1] = (r * 32767).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    private fun renderTechno(pcm: ShortArray, frames: Int, secPerBeat: Double, rng: Random) {
        val acidSeq = doubleArrayOf(55.0, 55.0, 110.0, 55.0, 65.41, 55.0, 82.41, 73.42)
        var prevN = 0.0

        for (i in 0 until frames) {
            val t = i.toDouble() / SAMPLE_RATE
            val beatPos = t / secPerBeat
            val beatFrac = beatPos - beatPos.toInt()
            val step = (beatPos * 4.0).toInt() % 16
            val stepFrac = (beatPos * 4.0) % 1.0

            // Heavy warehouse kick + rumble
            val kick = sin(2.0 * PI * (45.0 + 160.0 * exp(-beatFrac * 22.0)) * beatFrac * secPerBeat) *
                exp(-beatFrac * 7.8) * 0.82
            val rumble = sin(2.0 * PI * 48.0 * t) * (1.0 - exp(-beatFrac * 5.0)) * exp(-beatFrac * 2.2) * 0.34

            // Squelchy 303-ish harmonic line
            val af = acidSeq[step % acidSeq.size]
            val saw = ((t * af * 2.0) % 1.0) * 2.0 - 1.0
            val acidRes = (saw * 0.55 + sin(2.0 * PI * af * 4.0 * t) * 0.45) *
                exp(-stepFrac * 8.5) * 0.24

            // Relentless 16th hi-hats
            val n = rng.nextDouble() * 2.0 - 1.0
            val hp = n - prevN
            prevN = n
            val ride = hp * exp(-stepFrac * 18.0) * (if (step % 4 == 2) 0.26 else 0.11)

            val l = tanh((kick + rumble + acidRes * 0.9 + ride) * 1.18) * 0.88
            val r = tanh((kick + rumble + acidRes * 1.1 + ride * 0.88) * 1.18) * 0.88
            pcm[i * 2] = (l * 32767).toInt().coerceIn(-32768, 32767).toShort()
            pcm[i * 2 + 1] = (r * 32767).toInt().coerceIn(-32768, 32767).toShort()
        }
    }

    /**
     * Synthesizes 4 punchy one-shot DJ sampler FX pads.
     */
    fun renderSamplerPad(padIndex: Int): ShortArray {
        val len = when (padIndex) {
            0 -> (SAMPLE_RATE * 0.75).toInt() // Club horn stab
            1 -> (SAMPLE_RATE * 1.4).toInt()  // Noise riser
            2 -> (SAMPLE_RATE * 0.9).toInt()  // Sub drop
            else -> (SAMPLE_RATE * 0.35).toInt() // Snare clap hit
        }
        val out = ShortArray(len * 2)
        val rng = Random(99 + padIndex)
        for (i in 0 until len) {
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / len
            val s = when (padIndex) {
                0 -> {
                    val env = exp(-t * 4.0) * (1.0 - exp(-t * 80.0))
                    (sin(2.0 * PI * 370.0 * t) + sin(2.0 * PI * 440.0 * t) + sin(2.0 * PI * 554.37 * t)) * 0.28 * env
                }
                1 -> {
                    val env = p * p * (1.0 - p * 0.15)
                    val sweep = sin(2.0 * PI * (180.0 + p * p * 1600.0) * t)
                    (rng.nextDouble() * 1.4 - 0.7 + sweep * 0.4) * env * 0.55
                }
                2 -> {
                    val freq = 135.0 * exp(-t * 3.8) + 34.0
                    sin(2.0 * PI * freq * t) * exp(-t * 3.2) * 0.85
                }
                else -> {
                    val env = exp(-t * 16.0)
                    (rng.nextDouble() * 1.6 - 0.8 + sin(2.0 * PI * 220.0 * t) * 0.4) * env * 0.65
                }
            }
            val sample = (tanh(s * 1.2) * 32767).toInt().coerceIn(-32768, 32767).toShort()
            out[i * 2] = sample
            out[i * 2 + 1] = sample
        }
        return out
    }
}
