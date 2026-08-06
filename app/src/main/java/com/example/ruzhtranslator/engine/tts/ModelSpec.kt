package com.example.ruzhtranslator.engine.tts

data class TensorSpec(
    val name: String,
    val type: String,
    val shape: String,
)

data class ModelSpec(
    val label: String,
    val assetRoot: String,
    val modelFile: String,
    val modelBytes: Long,
    val modelSha256: String,
    val sampleRate: Int,
    val inputs: List<TensorSpec>,
    val outputs: List<TensorSpec>,
    val metadata: List<String>,
    val requiredFiles: List<String>,
) {
    fun logSignature(log: DiagnosticLog) {
        log.log("[$label] Actual ONNX signature (ORT 1.23.2 host inspection):")
        inputs.forEach { log.log("[$label] INPUT  ${it.name}: ${it.type} ${it.shape}") }
        outputs.forEach { log.log("[$label] OUTPUT ${it.name}: ${it.type} ${it.shape}") }
        metadata.forEach { log.log("[$label] metadata: $it") }
    }
}

object ModelSpecs {
    val piper = ModelSpec(
        label = "Piper",
        assetRoot = "models/piper",
        modelFile = "ru_RU-denis-medium.onnx",
        modelBytes = 63_149_192,
        modelSha256 = "75c9f1117d5e4a620a20cb665408adc0828699f4a7a2eb44a233f8c34096be04",
        sampleRate = 22_050,
        inputs = listOf(
            TensorSpec("input", "tensor(int64)", "[batch_size, phonemes]"),
            TensorSpec("input_lengths", "tensor(int64)", "[batch_size]"),
            TensorSpec("scales", "tensor(float)", "[3]"),
        ),
        outputs = listOf(
            TensorSpec("output", "tensor(float)", "[?, 1, 1, ?]"),
        ),
        metadata = listOf(
            "model_type=vits; comment=piper; language=Russian; voice=ru",
            "has_espeak=1; n_speakers=1; sample_rate=22050",
            "speaker ID input: absent (single-speaker graph)",
            "tone ID input: absent; language ID input: absent",
            "scales=[noise_scale=0.667, length_scale=1.0, noise_scale_w=0.8]",
        ),
        requiredFiles = listOf(
            "ru_RU-denis-medium.onnx",
            "ru_RU-denis-medium.onnx.json",
            "tokens.txt",
            "MODEL_CARD",
            "espeak-ng-data/phontab",
            "espeak-ng-data/phondata",
            "espeak-ng-data/phonindex",
            "espeak-ng-data/ru_dict",
            "espeak-ng-data/lang/zle/ru",
        ),
    )

    val melo = ModelSpec(
        label = "Melo",
        assetRoot = "models/melo",
        modelFile = "model.onnx",
        modelBytes = 170_429_550,
        modelSha256 = "bf30582eb1b012250a35b1a4a80e7dfbcf8485e7bb9de0d95efbbeef0e4ad86d",
        sampleRate = 44_100,
        inputs = listOf(
            TensorSpec("x", "tensor(int64)", "[N, L]"),
            TensorSpec("x_lengths", "tensor(int64)", "[N]"),
            TensorSpec("tones", "tensor(int64)", "[N, L]"),
            TensorSpec("sid", "tensor(int64)", "[1]"),
            TensorSpec("noise_scale", "tensor(float)", "[1]"),
            TensorSpec("length_scale", "tensor(float)", "[1]"),
            TensorSpec("noise_scale_w", "tensor(float)", "[1]"),
        ),
        outputs = listOf(
            TensorSpec("y", "tensor(float)", "[N, 1, T]"),
        ),
        metadata = listOf(
            "model_type=melo-vits; comment=melo; language=Chinese + English",
            "jieba=1; add_blank=1; version=2; sample_rate=44100",
            "effective speaker ID=1 (metadata speaker_id=1, graph input sid)",
            "language ID metadata=3; exported graph has no language-ID input",
            "tone IDs are a distinct required int64[N,L] graph input",
            "scales: noise_scale=0.667, length_scale=1.0, noise_scale_w=0.8",
        ),
        requiredFiles = listOf(
            "model.onnx",
            "tokens.txt",
            "lexicon.txt",
            "date.fst",
            "number.fst",
            "phone.fst",
            "new_heteronym.fst",
            "dict/jieba.dict.utf8",
            "dict/hmm_model.utf8",
            "dict/idf.utf8",
        ),
    )
}
