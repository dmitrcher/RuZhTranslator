package com.example.ruzhtranslator.engine.translation.onnx

import java.io.File

data class ModelBundleValidationResult(
    val isValid: Boolean,
    val encoderFile: File? = null,
    val decoderFile: File? = null,
    val tokenizerFile: File? = null,
    val configFile: File? = null,
    val errorMessage: String? = null
)

class NllbModelBundle(
    val rootDirectory: File
) {
    fun validate(): ModelBundleValidationResult {
        if (!rootDirectory.exists() || !rootDirectory.isDirectory) {
            return ModelBundleValidationResult(
                isValid = false,
                errorMessage = "Каталог модели не существует: ${rootDirectory.absolutePath}"
            )
        }

        val encoder = findFile(listOf("encoder_model.onnx", "encoder.onnx", "model.onnx"))
        val decoder = findFile(listOf("decoder_model.onnx", "decoder.onnx", "model.onnx"))
        val tokenizer = findFile(listOf("tokenizer.json", "sentencepiece.bpe.model", "vocab.json", "tokens.txt"))
        val config = findFile(listOf("config.json", "tokenizer_config.json"))

        if (encoder == null || !encoder.exists() || encoder.length() == 0L) {
            return ModelBundleValidationResult(
                isValid = false,
                errorMessage = "Файл Encoder ONNX (encoder_model.onnx / model.onnx) отсутствует или пуст в ${rootDirectory.name}"
            )
        }

        if (decoder == null || !decoder.exists() || decoder.length() == 0L) {
            return ModelBundleValidationResult(
                isValid = false,
                errorMessage = "Файл Decoder ONNX (decoder_model.onnx / model.onnx) отсутствует или пуст в ${rootDirectory.name}"
            )
        }

        if (tokenizer == null || !tokenizer.exists() || tokenizer.length() == 0L) {
            return ModelBundleValidationResult(
                isValid = false,
                errorMessage = "Файл токенизатора (tokenizer.json / sentencepiece.bpe.model / vocab.json) отсутствует или пуст в ${rootDirectory.name}"
            )
        }

        return ModelBundleValidationResult(
            isValid = true,
            encoderFile = encoder,
            decoderFile = decoder,
            tokenizerFile = tokenizer,
            configFile = config
        )
    }

    private fun findFile(candidates: List<String>): File? {
        for (name in candidates) {
            val f = File(rootDirectory, name)
            if (f.exists() && f.length() > 0L) return f
        }
        return null
    }
}
