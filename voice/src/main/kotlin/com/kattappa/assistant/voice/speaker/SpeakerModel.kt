package com.kattappa.assistant.voice.speaker

import com.kattappa.assistant.voice.wakeword.ModelSpec

/**
 * The speaker-embedding model behind "Only my voice": 3D-Speaker ERes2Net trained on VoxCeleb (English), 26 MB, from
 * the sherpa-onnx release. Downloaded when the owner turns the option on and never bundled. The model card
 * (ModelScope iic/speech_eres2net_sv_en_voxceleb_16k) and the toolkit state Apache License 2.0; the training data
 * (VoxCeleb) is research-licensed, so the app does not redistribute the weights.
 *
 * Chosen by measurement (docs/decisions.md): of the English models in the release it separated voices best.
 */
object SpeakerModel {
    const val FILE = "3dspeaker_speech_eres2net_sv_en_voxceleb_16k.onnx"

    val spec = ModelSpec(
        url = "https://github.com/k2-fsa/sherpa-onnx/releases/download/speaker-recongition-models/$FILE",
        sizeBytes = 26_485_264L,
        sha256 = "c4947caf150b8502fdd75bbe4089b971ab1ec42e90ee3ba547faca2cde44d9ee",
        keep = setOf(FILE),
        singleFile = FILE,
    )

    /**
     * Cosine similarity needed to accept a voice. Starting values from the measurement (2 s windows, real speakers
     * and synthetic voices: the same voice scored 0.59 to 0.85, other voices 0.15 to 0.28); they are tuned on the
     * owner's phone, where microphone noise lowers both.
     */
    val defaultThresholds: Map<Strictness, Float> = mapOf(
        Strictness.Low to 0.30f,
        Strictness.Medium to 0.40f,
        Strictness.High to 0.50f,
    )
}
