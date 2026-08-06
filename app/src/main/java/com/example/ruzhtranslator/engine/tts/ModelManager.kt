package com.example.ruzhtranslator.engine.tts

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class PreparedModel(
    val root: File,
    val model: File,
)

class ModelManager(
    private val context: Context,
    private val log: DiagnosticLog,
) {
    private val prepared = ConcurrentHashMap<String, PreparedModel>()

    suspend fun prepare(spec: ModelSpec): PreparedModel = withContext(Dispatchers.IO) {
        prepared[spec.label]?.let { return@withContext it }

        synchronized(this@ModelManager) {
            prepared[spec.label]?.let { return@synchronized it }

            val destination = File(context.filesDir, "models/v1/${spec.label.lowercase()}")
            val model = File(destination, spec.modelFile)
            val marker = File(destination, ".asset-version")
            val reusable = marker.takeIf { it.isFile }?.readText() == spec.modelSha256 &&
                model.isFile && model.length() == spec.modelBytes &&
                spec.requiredFiles.all { File(destination, it).isFile }

            if (!reusable) {
                log.log("[${spec.label}] Copying isolated model resources from assets")
                copyAssetTree(spec.assetRoot, destination)
                marker.writeText(spec.modelSha256)
            } else {
                log.log("[${spec.label}] Reusing copied model resources")
            }

            require(model.isFile) { "Model file does not exist: ${model.absolutePath}" }
            require(model.length() == spec.modelBytes) {
                "Unexpected model size: ${model.length()}, expected ${spec.modelBytes}"
            }
            spec.requiredFiles.forEach {
                require(File(destination, it).isFile) { "Required resource is missing: $it" }
            }

            val digest = sha256(model)
            require(digest == spec.modelSha256) {
                "SHA-256 mismatch for ${model.absolutePath}: $digest"
            }

            val fileCount = destination.walkTopDown().count { it.isFile }
            log.log("[${spec.label}] model absolute path: ${model.absolutePath}")
            log.log("[${spec.label}] model bytes: ${model.length()}")
            log.log("[${spec.label}] model SHA-256: $digest")
            log.log("[${spec.label}] resource root: ${destination.absolutePath}; files=$fileCount")

            PreparedModel(destination, model).also { prepared[spec.label] = it }
        }
    }

    private fun copyAssetTree(assetPath: String, destination: File) {
        val children = context.assets.list(assetPath).orEmpty()
        if (children.isNotEmpty()) {
            check(destination.exists() || destination.mkdirs()) {
                "Cannot create directory: ${destination.absolutePath}"
            }
            children.forEach { child ->
                copyAssetTree("$assetPath/$child", File(destination, child))
            }
            return
        }

        destination.parentFile?.mkdirs()
        val partial = File(destination.parentFile, destination.name + ".partial")
        if (partial.exists()) check(partial.delete()) { "Cannot delete ${partial.absolutePath}" }
        context.assets.open(assetPath).use { input ->
            partial.outputStream().buffered(1024 * 1024).use { output ->
                input.copyTo(output, 1024 * 1024)
            }
        }
        if (destination.exists()) check(destination.delete()) { "Cannot replace ${destination.absolutePath}" }
        check(partial.renameTo(destination)) { "Cannot move ${partial.absolutePath}" }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered(1024 * 1024).use { input ->
            val buffer = ByteArray(1024 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
