package com.moryjin.moriyumi.core.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Shared soundscape catalogue for both Android and Windows Desktop.
 * Synthesized 100% offline with zero network permissions and zero asset bloat.
 */
enum class AmbientSoundKind {
    OFF,
    SOFT_RAIN,
    OCEAN_WAVES,
    NIGHT_WIND,
    THUNDERSTORM,
    FIREPLACE,
    FOREST_NIGHT,
    COZY_CAFE,
    MEDITATION_DRONE,
    BROWN_NOISE,
    // VÆLITH 1.2 «NEON» nostalgic & focus soundscapes
    VINTAGE_AC,
    CEILING_FAN,
    NIGHT_TRAIN,
    QUIET_TYPEWRITER,
}

/**
 * Studio-grade procedural acoustic DSP synthesizer (44.1 kHz Stereo / Mono).
 *
 * Replaces raw 1-pole white noise & 1-sample impulse clicks with:
 * - Independent stereo Paul Kellet 7-stage Pink Noise generators (-3 dB/oct natural warmth)
 * - Cascaded 2-pole State-Variable Lowpass & Bandpass Filters (zero harsh aliasing/hiss)
 * - Smooth damped acoustic event voices (water-droplet pitch-bend plinks, rolling thunder
 *   rumbles, cozy hearth wood crackles, soft night crickets, porcelain cup chimes)
 * - Pure harmonic celestial meditation pad
 * - 220 ms smooth fade-in ramp + soft `tanh` warmth saturation (zero pops or clipping)
 */
class VaelithAmbientSynthesizer(
    private val sampleRate: Int = DEFAULT_SAMPLE_RATE,
    seed: Long = 0x5641454C495448L,
) {
    private var rng = Random(seed)

    // Independent Left/Right Paul Kellet Pink Noise state
    private val pinkL = PinkNoiseGen()
    private val pinkR = PinkNoiseGen()

    // Cascaded lowpass & resonant bandpass filters (L & R)
    private val lpL1 = OnePoleLp()
    private val lpR1 = OnePoleLp()
    private val lpL2 = OnePoleLp()
    private val lpR2 = OnePoleLp()
    private val subL = OnePoleLp()
    private val subR = OnePoleLp()

    private val svfL1 = StateVariableFilter()
    private val svfR1 = StateVariableFilter()
    private val svfL2 = StateVariableFilter()
    private val svfR2 = StateVariableFilter()
    private val svfMid = StateVariableFilter()

    // Pool of smooth acoustic event voices (droplets, wood snaps, cup chimes)
    private val drops = Array(8) { AcousticDropletVoice() }
    private var nextDropIdx = 0

    // Distant rolling thunder state
    private var thunderEnv = 0.0
    private var thunderTarget = 0.0
    private var thunderCooldownSec = 3.2
    private var thunderPan = 0.0
    private val thunderLp = OnePoleLp()
    private val thunderLp2 = OnePoleLp()

    // Continuous clock & fade-in envelope
    private var timeSec = 0.0
    private var fadeSamples = 0
    private val fadeDurationSamples = (sampleRate * 0.22).toInt().coerceAtLeast(1)
    private var currentKind = AmbientSoundKind.OFF

    fun reset(kind: AmbientSoundKind, seed: Long? = null) {
        if (seed != null) rng = Random(seed)
        currentKind = kind
        fadeSamples = 0
        pinkL.reset()
        pinkR.reset()
        lpL1.reset(); lpR1.reset()
        lpL2.reset(); lpR2.reset()
        subL.reset(); subR.reset()
        svfL1.reset(); svfR1.reset()
        svfL2.reset(); svfR2.reset()
        svfMid.reset()
        drops.forEach { it.reset() }
        thunderEnv = 0.0
        thunderTarget = 0.0
        thunderCooldownSec = 2.8
        thunderLp.reset()
        thunderLp2.reset()
    }

    /**
     * Fills an interleaved 16-bit Stereo PCM buffer `[L0, R0, L1, R1, ...]` (`out.size == frameCount * 2`).
     */
    fun fillStereoPcm16(
        kind: AmbientSoundKind,
        out: ShortArray,
        frameCount: Int,
        volume: Float = 0.85f,
    ) {
        if (kind != currentKind) {
            reset(kind)
        }
        val gain = volume.coerceIn(0f, 1f).toDouble()
        val totalSamples = (frameCount * 2).coerceAtMost(out.size)
        if (kind == AmbientSoundKind.OFF || gain <= 0.0001 || totalSamples <= 0) {
            for (i in 0 until totalSamples) out[i] = 0
            return
        }

        val dt = 1.0 / sampleRate.toDouble()
        val frames = totalSamples / 2

        for (i in 0 until frames) {
            val t = timeSec
            val fade = if (fadeSamples < fadeDurationSamples) {
                val u = fadeSamples.toDouble() / fadeDurationSamples.toDouble()
                fadeSamples++
                u * u * (3.0 - 2.0 * u) // smoothstep fade-in
            } else {
                1.0
            }

            var outL = 0.0
            var outR = 0.0

            when (kind) {
                AmbientSoundKind.SOFT_RAIN -> {
                    val pL = pinkL.next(rng)
                    val pR = pinkR.next(rng)
                    // Gentle rain shower breathing (12s cycle)
                    val swell = 0.84 + 0.16 * sin(TWO_PI * 0.083 * t)
                    // 2-pole warm rain curtain (~1350 Hz, zero harsh white hiss)
                    val curtainL = lpL2.process(lpL1.process(pL, 0.20), 0.24)
                    val curtainR = lpR2.process(lpR1.process(pR, 0.20), 0.24)
                    // Subtle warm low-end roof patter (~220 Hz)
                    val roofL = subL.process(pL, 0.035) * 0.35
                    val roofR = subR.process(pR, 0.035) * 0.35

                    // Spawn realistic damped water-droplet plinks (~11 droplets/sec)
                    if (rng.nextDouble() < 11.0 * dt) {
                        val baseFreq = 950.0 + rng.nextDouble() * 1450.0
                        spawnDroplet(
                            freqHz = baseFreq,
                            pitchGlide = 1.28, // water bubbles chirp slightly upward
                            decaySec = 0.016 + rng.nextDouble() * 0.022,
                            amp = 0.07 + rng.nextDouble() * 0.11,
                            pan = rng.nextDouble(-0.85, 0.85),
                        )
                    }
                    val (dL, dR) = mixDroplets(dt)
                    outL = (curtainL * 0.72 + roofL) * swell + dL
                    outR = (curtainR * 0.72 + roofR) * swell + dR
                }

                AmbientSoundKind.OCEAN_WAVES -> {
                    val pL = pinkL.next(rng)
                    val pR = pinkR.next(rng)
                    // Organic dual-wave surf cycle (~8.8s main swell + ~13.7s secondary modulation)
                    val w1 = 0.5 + 0.5 * sin(TWO_PI * 0.113 * t - 0.6)
                    val w2 = 0.5 + 0.5 * sin(TWO_PI * 0.073 * t + 1.1)
                    val waveCrest = (w1 * 0.72 + w2 * 0.28)
                    val surfShape = waveCrest * waveCrest // crisp crest, gentle quiet trough

                    // Deep constant ocean bed (< 180 Hz)
                    val deepL = subL.process(pL, 0.026) * 0.85
                    val deepR = subR.process(pR, 0.026) * 0.85

                    // Dynamic surf lowpass sweeps from 210 Hz (receding) to 1350 Hz (breaking foam)
                    val cutoff = 0.032 + surfShape * 0.175
                    val surfL = lpL2.process(lpL1.process(pL, cutoff), cutoff * 1.15) * (0.28 + 0.78 * surfShape)
                    val surfR = lpR2.process(lpR1.process(pR, cutoff), cutoff * 1.15) * (0.28 + 0.78 * surfShape)

                    // Subtle stereo wave roll from left shore to right shore
                    val panShift = 0.12 * sin(TWO_PI * 0.113 * t)
                    outL = (deepL + surfL) * (1.0 - panShift)
                    outR = (deepR + surfR) * (1.0 + panShift)
                }

                AmbientSoundKind.NIGHT_WIND -> {
                    val pL = pinkL.next(rng)
                    val pR = pinkR.next(rng)
                    // Dual-gust slow breathing envelope (~11s & ~17s)
                    val gust1 = 0.5 + 0.5 * sin(TWO_PI * 0.091 * t)
                    val gust2 = 0.5 + 0.5 * sin(TWO_PI * 0.058 * t + 1.9)
                    val gust = 0.35 + 0.65 * (gust1 * 0.65 + gust2 * 0.35)

                    // Two sweeping warm bandpass formants (silky air through trees, zero hiss)
                    val f1 = (240.0 + gust1 * 260.0) / sampleRate
                    val f2 = (460.0 + gust2 * 380.0) / sampleRate
                    val wL = svfL1.bandpass(pL, f1, 2.8) * 0.62 + svfL2.bandpass(pL, f2, 3.6) * 0.28
                    val wR = svfR1.bandpass(pR, f1 * 1.04, 2.8) * 0.62 + svfR2.bandpass(pR, f2 * 0.96, 3.6) * 0.28

                    // Gentle deep sub-air body (< 160 Hz)
                    val airL = subL.process(pL, 0.022) * 0.42
                    val airR = subR.process(pR, 0.022) * 0.42

                    val sway = 0.18 * sin(TWO_PI * 0.07 * t)
                    outL = (wL + airL) * gust * (1.0 - sway)
                    outR = (wR + airR) * gust * (1.0 + sway)
                }

                AmbientSoundKind.THUNDERSTORM -> {
                    val pL = pinkL.next(rng)
                    val pR = pinkR.next(rng)
                    // Rich steady rainfall
                    val swell = 0.86 + 0.14 * sin(TWO_PI * 0.11 * t)
                    val rainL = lpL2.process(lpL1.process(pL, 0.23), 0.27) * 0.68
                    val rainR = lpR2.process(lpR1.process(pR, 0.23), 0.27) * 0.68

                    if (rng.nextDouble() < 15.0 * dt) {
                        spawnDroplet(
                            freqHz = 850.0 + rng.nextDouble() * 1400.0,
                            pitchGlide = 1.22,
                            decaySec = 0.015 + rng.nextDouble() * 0.020,
                            amp = 0.06 + rng.nextDouble() * 0.09,
                            pan = rng.nextDouble(-0.9, 0.9),
                        )
                    }
                    val (dL, dR) = mixDroplets(dt)

                    // Distant rolling thunder every 7–13 seconds
                    thunderCooldownSec -= dt
                    if (thunderCooldownSec <= 0.0) {
                        thunderTarget = 0.85 + rng.nextDouble() * 0.35
                        thunderPan = rng.nextDouble(-0.55, 0.55)
                        thunderCooldownSec = 7.5 + rng.nextDouble() * 5.5
                    }
                    if (thunderTarget > 0.001) {
                        thunderEnv += (thunderTarget - thunderEnv) * (dt * 2.4)
                        if (thunderEnv >= thunderTarget * 0.88) thunderTarget = 0.0
                    } else {
                        thunderEnv *= exp(-dt * 0.68)
                    }
                    val tNoise = thunderLp2.process(thunderLp.process(pL + pR, 0.018), 0.024)
                    val rumbleMod = 0.72 + 0.28 * sin(TWO_PI * 2.9 * t)
                    val thunder = tNoise * thunderEnv * rumbleMod * 1.9
                    val tL = thunder * (0.5 - thunderPan * 0.45)
                    val tR = thunder * (0.5 + thunderPan * 0.45)

                    outL = rainL * swell + dL + tL
                    outR = rainR * swell + dR + tR
                }

                AmbientSoundKind.FIREPLACE -> {
                    // VÆLITH 1.2 NEON Upgraded Fireplace: deep glowing hearth rumble + gentle chimney warmth + organic pine-log crackles
                    val pL = pinkL.next(rng)
                    val pR = pinkR.next(rng)
                    val flameBreath = 0.72 + 0.18 * sin(TWO_PI * 0.62 * t) + 0.10 * sin(TWO_PI * 1.41 * t + 0.9)
                    // Deep silky wood-ember bed (< 155 Hz, zero harsh mid buzz)
                    val emberL = subL.process(lpL2.process(lpL1.process(pL, 0.036), 0.032), 0.028) * 1.55 * flameBreath
                    val emberR = subR.process(lpR2.process(lpR1.process(pR, 0.036), 0.032), 0.028) * 1.55 * flameBreath

                    // Warm gentle flame convection swirl
                    val swirl = 0.65 + 0.35 * sin(TWO_PI * 0.27 * t)
                    val draftL = svfL1.bandpass(pL, 260.0 / sampleRate, 1.5) * 0.14 * swirl
                    val draftR = svfR1.bandpass(pR, 285.0 / sampleRate, 1.5) * 0.14 * (1.3 - swirl * 0.3)

                    // Natural dual-character wood crackles (soft warm embers + occasional dry pine snap)
                    if (rng.nextDouble() < 4.2 * dt) {
                        spawnDroplet(
                            freqHz = 520.0 + rng.nextDouble() * 680.0,
                            pitchGlide = 0.62,
                            decaySec = 0.008 + rng.nextDouble() * 0.014,
                            amp = 0.07 + rng.nextDouble() * 0.11,
                            pan = rng.nextDouble(-0.55, 0.55),
                        )
                    }
                    if (rng.nextDouble() < 1.35 * dt) {
                        spawnDroplet(
                            freqHz = 1150.0 + rng.nextDouble() * 950.0,
                            pitchGlide = 0.52,
                            decaySec = 0.0045 + rng.nextDouble() * 0.006,
                            amp = 0.09 + rng.nextDouble() * 0.12,
                            pan = rng.nextDouble(-0.70, 0.70),
                        )
                    }
                    val (cL, cR) = mixDroplets(dt)
                    outL = emberL + draftL + cL
                    outR = emberR + draftR + cR
                }

                AmbientSoundKind.FOREST_NIGHT -> {
                    val pL = pinkL.next(rng)
                    val pR = pinkR.next(rng)
                    // Very gentle nocturnal leaf breeze
                    val breeze = 0.55 + 0.45 * sin(TWO_PI * 0.068 * t)
                    val leafL = svfL1.bandpass(pL, 360.0 / sampleRate, 2.2) * 0.34 * breeze + subL.process(pL, 0.020) * 0.28
                    val leafR = svfR1.bandpass(pR, 385.0 / sampleRate, 2.2) * 0.34 * breeze + subR.process(pR, 0.020) * 0.28

                    // Two soft stereo night-cricket choirs with smooth raised-cosine phrase envelopes
                    val c1Phase = (t * 0.52) % 1.0
                    val c1Phrase = if (c1Phase < 0.46) sin(PI * (c1Phase / 0.46)) else 0.0
                    val c1Trill = 0.5 + 0.5 * sin(TWO_PI * 22.0 * t)
                    val cricket1 = c1Phrase * c1Phrase * c1Trill * 0.055 *
                        (0.75 * sin(TWO_PI * 3920.0 * t) + 0.25 * sin(TWO_PI * 4120.0 * t))

                    val c2Phase = ((t + 0.85) * 0.41) % 1.0
                    val c2Phrase = if (c2Phase < 0.38) sin(PI * (c2Phase / 0.38)) else 0.0
                    val c2Trill = 0.5 + 0.5 * sin(TWO_PI * 19.0 * t)
                    val cricket2 = c2Phrase * c2Phrase * c2Trill * 0.045 *
                        (0.75 * sin(TWO_PI * 4280.0 * t) + 0.25 * sin(TWO_PI * 4480.0 * t))

                    outL = leafL + cricket1 * 0.82 + cricket2 * 0.28
                    outR = leafR + cricket1 * 0.28 + cricket2 * 0.82
                }

                AmbientSoundKind.COZY_CAFE -> {
                    val pL = pinkL.next(rng)
                    val pR = pinkR.next(rng)
                    // Warm muffled room murmur (vocal formant regions, gently breathing)
                    val m1 = 0.65 + 0.35 * sin(TWO_PI * 0.23 * t) * sin(TWO_PI * 0.13 * t + 0.7)
                    val m2 = 0.65 + 0.35 * sin(TWO_PI * 0.19 * t + 1.4) * sin(TWO_PI * 0.29 * t)
                    val roomL = subL.process(pL, 0.038) * 0.52 +
                        svfL1.bandpass(pL, 420.0 / sampleRate, 2.0) * 0.40 * m1 +
                        svfL2.bandpass(pL, 920.0 / sampleRate, 2.4) * 0.20 * m2
                    val roomR = subR.process(pR, 0.038) * 0.52 +
                        svfR1.bandpass(pR, 460.0 / sampleRate, 2.0) * 0.40 * m2 +
                        svfR2.bandpass(pR, 880.0 / sampleRate, 2.4) * 0.20 * m1

                    // Occasional soft porcelain cup clink (~every 5.5 seconds)
                    if (rng.nextDouble() < 0.18 * dt) {
                        spawnDroplet(
                            freqHz = 2150.0 + rng.nextDouble() * 450.0,
                            pitchGlide = 1.0,
                            decaySec = 0.055 + rng.nextDouble() * 0.035,
                            amp = 0.065,
                            pan = rng.nextDouble(-0.75, 0.75),
                        )
                    }
                    val (kL, kR) = mixDroplets(dt)
                    outL = roomL + kL
                    outR = roomR + kR
                }

                AmbientSoundKind.MEDITATION_DRONE -> {
                    // Lush celestial D-major / A-sus2 warm study pad (pure harmonic serenity, zero noise!)
                    val breath = 0.78 + 0.22 * sin(TWO_PI * 0.075 * t)
                    val shimmer = 0.5 + 0.5 * sin(TWO_PI * 0.13 * t + 0.8)
                    val d2L = sin(TWO_PI * 73.42 * t) * 0.24
                    val d2R = sin(TWO_PI * 73.50 * t) * 0.24
                    val d3L = sin(TWO_PI * 146.83 * t) * 0.22
                    val d3R = sin(TWO_PI * 147.02 * t) * 0.22
                    val a3L = sin(TWO_PI * 220.00 * t) * 0.18
                    val a3R = sin(TWO_PI * 219.72 * t) * 0.18
                    val e4L = sin(TWO_PI * 329.63 * t) * (0.09 + 0.06 * shimmer)
                    val e4R = sin(TWO_PI * 330.08 * t) * (0.09 + 0.06 * (1.0 - shimmer))
                    val fs4 = sin(TWO_PI * 369.99 * t) * (0.05 + 0.05 * (0.5 + 0.5 * sin(TWO_PI * 0.09 * t)))
                    val a4 = sin(TWO_PI * 440.00 * t) * (0.04 * breath)

                    outL = (d2L + d3L + a3L + e4L + fs4 * 0.85 + a4) * breath
                    outR = (d2R + d3R + a3R + e4R + fs4 * 1.05 + a4) * breath
                }

                AmbientSoundKind.BROWN_NOISE -> {
                    // Velvety double-lowpassed deep warm brown noise (< 290 Hz, airplane-cabin calm)
                    val pL = pinkL.next(rng)
                    val pR = pinkR.next(rng)
                    val bL = lpL2.process(lpL1.process(pL, 0.042), 0.052) * 1.45
                    val bR = lpR2.process(lpR1.process(pR, 0.042), 0.052) * 1.45
                    outL = bL
                    outR = bR
                }

                AmbientSoundKind.VINTAGE_AC -> {
                    // Nostalgic Old Window AC Hum: warm 50/100Hz compressor purr + steady cool airflow duct
                    val pL = pinkL.next(rng)
                    val pR = pinkR.next(rng)
                    val cycleMod = 0.92 + 0.08 * sin(TWO_PI * 0.18 * t)
                    val compressorL = (
                        sin(TWO_PI * 50.0 * t) * 0.14 +
                            sin(TWO_PI * 100.0 * t + 0.35) * 0.085 +
                            sin(TWO_PI * 150.0 * t + 0.7) * 0.030
                        ) * cycleMod
                    val compressorR = (
                        sin(TWO_PI * 50.15 * t + 0.2) * 0.14 +
                            sin(TWO_PI * 100.3 * t + 0.6) * 0.085 +
                            sin(TWO_PI * 149.8 * t + 1.0) * 0.030
                        ) * cycleMod
                    // Smooth lowpassed air vent rush (~420 Hz warm body) + gentle louver flutter
                    val flutter = 0.95 + 0.05 * sin(TWO_PI * 6.4 * t)
                    val ductL = lpL2.process(lpL1.process(pL, 0.088), 0.11) * 0.92 * flutter
                    val ductR = lpR2.process(lpR1.process(pR, 0.088), 0.11) * 0.92 * flutter
                    val subBoxL = subL.process(pL, 0.024) * 0.55
                    val subBoxR = subR.process(pR, 0.024) * 0.55
                    outL = compressorL + ductL + subBoxL
                    outR = compressorR + ductR + subBoxR
                }

                AmbientSoundKind.CEILING_FAN -> {
                    // Cozy rhythmic ceiling fan blade sweep (~2.15 Hz soft whoosh) + gentle motor warmth
                    val pL = pinkL.next(rng)
                    val pR = pinkR.next(rng)
                    val blade = 0.5 + 0.5 * sin(TWO_PI * 2.15 * t)
                    val bladeShape = 0.55 + 0.45 * (blade * blade)
                    val stereoSweep = 0.14 * sin(TWO_PI * 2.15 * t - 0.5)
                    val airL = lpL2.process(lpL1.process(pL, 0.065 + blade * 0.045), 0.085) * 1.15 * bladeShape * (1.0 - stereoSweep)
                    val airR = lpR2.process(lpR1.process(pR, 0.065 + blade * 0.045), 0.085) * 1.15 * bladeShape * (1.0 + stereoSweep)
                    val motor = sin(TWO_PI * 60.0 * t) * 0.045 + sin(TWO_PI * 120.0 * t) * 0.018
                    outL = airL + motor
                    outR = airR + motor
                }

                AmbientSoundKind.NIGHT_TRAIN -> {
                    // Midnight Sleeper Train: deep cabin rumble + rhythmic double-beat rail joints ("ta-dum ... ta-dum")
                    val pL = pinkL.next(rng)
                    val pR = pinkR.next(rng)
                    val cabinL = subL.process(lpL1.process(pL, 0.055), 0.032) * 1.35
                    val cabinR = subR.process(lpR1.process(pR, 0.055), 0.032) * 1.35
                    // Periodic double-click track seam every ~1.85 seconds
                    val bar = (t % 1.85)
                    val hit1 = exp(-((bar - 0.18) * (bar - 0.18)) / 0.0014)
                    val hit2 = exp(-((bar - 0.40) * (bar - 0.40)) / 0.0016) * 0.85
                    val clackEnv = hit1 + hit2
                    val railL = svfL1.bandpass(pL, 220.0 / sampleRate, 2.2) * (0.28 + clackEnv * 1.45)
                    val railR = svfR1.bandpass(pR, 235.0 / sampleRate, 2.2) * (0.28 + clackEnv * 1.45)
                    val windSwell = 0.72 + 0.28 * sin(TWO_PI * 0.14 * t)
                    val glassL = lpL2.process(pL, 0.12) * 0.18 * windSwell
                    val glassR = lpR2.process(pR, 0.12) * 0.18 * windSwell
                    outL = cabinL + railL + glassL
                    outR = cabinR + railR + glassR
                }

                AmbientSoundKind.QUIET_TYPEWRITER -> {
                    // Cozy Studio Room Tone + gentle rhythmic vintage typewriter key taps + rare soft return bell
                    val pL = pinkL.next(rng)
                    val pR = pinkR.next(rng)
                    val roomL = lpL2.process(lpL1.process(pL, 0.045), 0.055) * 0.36
                    val roomR = lpR2.process(lpR1.process(pR, 0.045), 0.055) * 0.36
                    // Natural typing bursts (~4.2 keys/sec modulated by phrase cadence)
                    val typingBurst = if (sin(TWO_PI * 0.24 * t) > -0.35) 1.0 else 0.15
                    if (rng.nextDouble() < 4.4 * typingBurst * dt) {
                        spawnDroplet(
                            freqHz = 1280.0 + rng.nextDouble() * 820.0,
                            pitchGlide = 0.68,
                            decaySec = 0.0055 + rng.nextDouble() * 0.0045,
                            amp = 0.11 + rng.nextDouble() * 0.09,
                            pan = rng.nextDouble(-0.35, 0.35),
                        )
                    }
                    // Rare soft brass carriage return bell (~every 11s)
                    if (rng.nextDouble() < 0.09 * dt) {
                        spawnDroplet(
                            freqHz = 2640.0,
                            pitchGlide = 1.0,
                            decaySec = 0.22,
                            amp = 0.075,
                            pan = 0.25,
                        )
                    }
                    val (kL, kR) = mixDroplets(dt)
                    outL = roomL + kL
                    outR = roomR + kR
                }

                AmbientSoundKind.OFF -> {
                    outL = 0.0
                    outR = 0.0
                }
            }

            // Soft analog warmth saturation (`tanh`) prevents harsh digital clipping
            val finalL = tanh(outL * 1.15) * gain * fade * MASTER_HEADROOM
            val finalR = tanh(outR * 1.15) * gain * fade * MASTER_HEADROOM
            out[i * 2] = (finalL * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            out[i * 2 + 1] = (finalR * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()

            timeSec += dt
            if (timeSec >= 7200.0) timeSec -= 7200.0
        }
    }

    /**
     * Generates a 16-bit mono PCM block (downmixed from stereo) for callers & tests expecting mono PCM.
     */
    fun generateMonoPcm16(
        kind: AmbientSoundKind,
        frameCount: Int,
        volume: Float = 0.85f,
    ): ShortArray {
        val n = frameCount.coerceAtLeast(0)
        if (n == 0 || kind == AmbientSoundKind.OFF || volume <= 0.0001f) {
            return ShortArray(n)
        }
        val stereo = ShortArray(n * 2)
        fillStereoPcm16(kind, stereo, n, volume)
        return ShortArray(n) { i ->
            ((stereo[i * 2].toInt() + stereo[i * 2 + 1].toInt()) / 2).toShort()
        }
    }

    private fun spawnDroplet(
        freqHz: Double,
        pitchGlide: Double,
        decaySec: Double,
        amp: Double,
        pan: Double,
    ) {
        val v = drops[nextDropIdx]
        nextDropIdx = (nextDropIdx + 1) % drops.size
        v.trigger(freqHz, pitchGlide, decaySec, amp, pan)
    }

    private fun mixDroplets(dt: Double): Pair<Double, Double> {
        var l = 0.0
        var r = 0.0
        for (d in drops) {
            if (!d.active) continue
            val s = d.next(dt)
            l += s * d.gainL
            r += s * d.gainR
        }
        return l to r
    }

    private class PinkNoiseGen {
        private var b0 = 0.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var b3 = 0.0
        private var b4 = 0.0
        private var b5 = 0.0
        private var b6 = 0.0

        fun reset() {
            b0 = 0.0; b1 = 0.0; b2 = 0.0; b3 = 0.0; b4 = 0.0; b5 = 0.0; b6 = 0.0
        }

        fun next(rng: Random): Double {
            val white = rng.nextDouble(-1.0, 1.0)
            b0 = 0.99886 * b0 + white * 0.0555179
            b1 = 0.99332 * b1 + white * 0.0750759
            b2 = 0.96900 * b2 + white * 0.1538520
            b3 = 0.86650 * b3 + white * 0.3104856
            b4 = 0.55000 * b4 + white * 0.5329522
            b5 = -0.7616 * b5 - white * 0.0168980
            val pink = (b0 + b1 + b2 + b3 + b4 + b5 + b6 + white * 0.5362) * 0.11
            b6 = white * 0.115926
            return pink
        }
    }

    private class OnePoleLp {
        private var z = 0.0
        fun reset() { z = 0.0 }
        fun process(x: Double, alpha: Double): Double {
            val a = alpha.coerceIn(0.001, 0.95)
            z += a * (x - z)
            return z
        }
    }

    private class StateVariableFilter {
        private var low = 0.0
        private var band = 0.0
        fun reset() { low = 0.0; band = 0.0 }
        fun bandpass(input: Double, normalizedFreq: Double, q: Double): Double {
            val f = (2.0 * sin(PI * normalizedFreq.coerceIn(0.0005, 0.22))).coerceIn(0.001, 0.85)
            val damp = (1.0 / q.coerceIn(0.6, 8.0))
            val high = input - low - damp * band
            band += f * high
            low += f * band
            if (!band.isFinite() || abs(band) > 10.0) reset()
            return band
        }
    }

    private class AcousticDropletVoice {
        var active = false
        var gainL = 0.5
        var gainR = 0.5
        private var freq = 1000.0
        private var glide = 1.0
        private var decay = 0.02
        private var amp = 0.1
        private var age = 0.0
        private var phase = 0.0

        fun reset() { active = false; age = 0.0; phase = 0.0 }

        fun trigger(freqHz: Double, pitchGlide: Double, decaySec: Double, amp: Double, pan: Double) {
            this.freq = freqHz
            this.glide = pitchGlide
            this.decay = decaySec.coerceAtLeast(0.004)
            this.amp = amp
            this.age = 0.0
            this.phase = 0.0
            val p = pan.coerceIn(-1.0, 1.0)
            this.gainL = 0.5 * (1.0 - p * 0.65)
            this.gainR = 0.5 * (1.0 + p * 0.65)
            this.active = true
        }

        fun next(dt: Double): Double {
            age += dt
            val env = (age / 0.002).coerceAtMost(1.0) * exp(-age / decay)
            if (env < 0.0015 && age > 0.003) {
                active = false
                return 0.0
            }
            val curFreq = freq * (1.0 + (glide - 1.0) * (age / (decay * 2.5)).coerceAtMost(1.0))
            phase += TWO_PI * curFreq * dt
            return sin(phase) * env * amp
        }
    }

    companion object {
        const val DEFAULT_SAMPLE_RATE = 44_100
        private const val TWO_PI = 2.0 * PI
        private const val MASTER_HEADROOM = 0.68
    }
}

/**
 * VÆLITH 1.2 «NEON» Multi-Track Offline Soundscape Mixer (up to 3 simultaneous channels).
 * Shared between Android (`AudioTrack` / ForegroundService) and Windows Desktop (`SourceDataLine`).
 */
data class SoundscapeLayer(
    val kind: AmbientSoundKind,
    val volume: Float = 0.7f,
)

class VaelithSoundscapeMixer(
    private val sampleRate: Int = VaelithAmbientSynthesizer.DEFAULT_SAMPLE_RATE,
) {
    private val synths = Array(MAX_LAYERS) { idx ->
        VaelithAmbientSynthesizer(
            sampleRate = sampleRate,
            seed = 0x5641454C495448L + idx * 7919L,
        )
    }
    private val activeKinds = Array(MAX_LAYERS) { AmbientSoundKind.OFF }
    private var scratch = ShortArray(0)

    fun fillMixedStereoPcm16(
        layers: List<SoundscapeLayer>,
        out: ShortArray,
        frameCount: Int,
        masterVolume: Float = 0.85f,
        fadeMultiplier: Float = 1.0f,
    ) {
        val totalSamples = (frameCount * 2).coerceAtMost(out.size)
        if (totalSamples <= 0) return

        val effectiveLayers = layers
            .filter { it.kind != AmbientSoundKind.OFF && it.volume > 0.001f }
            .take(MAX_LAYERS)

        val masterGain = (masterVolume.coerceIn(0f, 1f) * fadeMultiplier.coerceIn(0f, 1f)).toDouble()
        if (effectiveLayers.isEmpty() || masterGain <= 0.0001) {
            for (i in 0 until totalSamples) out[i] = 0
            return
        }

        if (scratch.size < totalSamples) {
            scratch = ShortArray(totalSamples)
        }
        val accum = DoubleArray(totalSamples)

        // Normalize multi-track gain gently so 3 layered tracks stay warm without clipping
        val layerScale = when (effectiveLayers.size) {
            1 -> 1.0
            2 -> 0.78
            else -> 0.66
        }

        for (slot in effectiveLayers.indices) {
            val layer = effectiveLayers[slot]
            if (activeKinds[slot] != layer.kind) {
                activeKinds[slot] = layer.kind
                synths[slot].reset(layer.kind)
            }
            synths[slot].fillStereoPcm16(
                kind = layer.kind,
                out = scratch,
                frameCount = frameCount,
                volume = layer.volume.coerceIn(0f, 1f),
            )
            for (i in 0 until totalSamples) {
                accum[i] += (scratch[i].toDouble() / Short.MAX_VALUE.toDouble()) * layerScale
            }
        }
        for (slot in effectiveLayers.size until MAX_LAYERS) {
            activeKinds[slot] = AmbientSoundKind.OFF
        }

        for (i in 0 until totalSamples) {
            val soft = tanh(accum[i] * 1.10) * masterGain
            out[i] = (soft * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    companion object {
        const val MAX_LAYERS = 3
    }
}
