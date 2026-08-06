package com.example.ruzhtranslator.feature.modelmanager

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.ruzhtranslator.core.database.AppDatabase
import com.example.ruzhtranslator.core.database.InstalledModelEntity
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class DownloadModelWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val modelId = inputData.getString(KEY_MODEL_ID) ?: return Result.failure()
        val downloadUrl = inputData.getString(KEY_DOWNLOAD_URL) ?: ""
        val expectedSha256 = inputData.getString(KEY_SHA256) ?: ""
        val version = inputData.getString(KEY_VERSION) ?: "1.0.0"

        val database = AppDatabase.getInstance(applicationContext)
        val dao = database.installedModelDao()

        val modelsDir = File(applicationContext.filesDir, "models/$modelId/$version")
        if (!modelsDir.exists()) modelsDir.mkdirs()

        val targetFile = File(modelsDir, "model.bin")
        val partFile = File(modelsDir, "model.bin.part")

        dao.insertOrUpdate(
            InstalledModelEntity(
                modelId = modelId,
                version = version,
                path = targetFile.absolutePath,
                installedAt = 0,
                verifiedAt = 0,
                sha256 = expectedSha256,
                totalSize = 0,
                state = "DOWNLOADING 0%"
            )
        )

        if (downloadUrl.isBlank() || downloadUrl.startsWith("local://")) {
            val errorMsg = "Model URL is missing or unsupported: $downloadUrl"
            dao.insertOrUpdate(
                InstalledModelEntity(
                    modelId = modelId,
                    version = version,
                    path = targetFile.absolutePath,
                    installedAt = 0,
                    verifiedAt = 0,
                    sha256 = expectedSha256,
                    totalSize = 0,
                    state = "FAILED: $errorMsg"
                )
            )
            return Result.failure(workDataOf("error" to errorMsg))
        }

        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        val request = Request.Builder()
            .url(downloadUrl)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
            .build()

        return try {
            val response = client.newCall(request).execute()
            if (!response.isSuccessful) {
                partFile.delete()
                val errorMsg = "HTTP error ${response.code} downloading model"
                dao.insertOrUpdate(
                    InstalledModelEntity(
                        modelId = modelId,
                        version = version,
                        path = targetFile.absolutePath,
                        installedAt = 0,
                        verifiedAt = 0,
                        sha256 = expectedSha256,
                        totalSize = 0,
                        state = "FAILED: $errorMsg"
                    )
                )
                return Result.failure(workDataOf("error" to errorMsg))
            }

            val body = response.body
            if (body == null) {
                partFile.delete()
                val errorMsg = "Response body is empty"
                dao.insertOrUpdate(
                    InstalledModelEntity(
                        modelId = modelId,
                        version = version,
                        path = targetFile.absolutePath,
                        installedAt = 0,
                        verifiedAt = 0,
                        sha256 = expectedSha256,
                        totalSize = 0,
                        state = "FAILED: $errorMsg"
                    )
                )
                return Result.failure(workDataOf("error" to errorMsg))
            }

            val totalBytes = body.contentLength()

            body.byteStream().use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16384)
                    var bytesRead: Int
                    var downloadedBytes: Long = 0
                    var lastUpdatedPercent = -1

                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        downloadedBytes += bytesRead
                        if (totalBytes > 0) {
                            val progress = (downloadedBytes.toFloat() / totalBytes.toFloat()) * 100f
                            val percentInt = progress.toInt()
                            if (percentInt != lastUpdatedPercent && percentInt % 5 == 0) {
                                lastUpdatedPercent = percentInt
                                setProgress(workDataOf("progress" to progress))
                                dao.insertOrUpdate(
                                    InstalledModelEntity(
                                        modelId = modelId,
                                        version = version,
                                        path = targetFile.absolutePath,
                                        installedAt = 0,
                                        verifiedAt = 0,
                                        sha256 = expectedSha256,
                                        totalSize = downloadedBytes,
                                        state = "DOWNLOADING $percentInt%"
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (partFile.exists()) {
                if (targetFile.exists()) targetFile.delete()
                partFile.renameTo(targetFile)
            }

            var isVerified = true
            if (expectedSha256.isNotBlank() && expectedSha256 != DUMMY_SHA256) {
                val actualSha256 = computeSha256(targetFile)
                if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
                    isVerified = false
                    targetFile.delete()
                }
            }

            if (isVerified && targetFile.exists() && targetFile.length() > 0) {
                val now = System.currentTimeMillis()
                dao.insertOrUpdate(
                    InstalledModelEntity(
                        modelId = modelId,
                        version = version,
                        path = targetFile.absolutePath,
                        installedAt = now,
                        verifiedAt = now,
                        sha256 = expectedSha256,
                        totalSize = targetFile.length(),
                        state = "INSTALLED"
                    )
                )
                Result.success()
            } else {
                targetFile.delete()
                val errorMsg = if (!isVerified) "SHA-256 mismatch for model $modelId" else "Downloaded file is invalid or missing"
                dao.insertOrUpdate(
                    InstalledModelEntity(
                        modelId = modelId,
                        version = version,
                        path = targetFile.absolutePath,
                        installedAt = 0,
                        verifiedAt = 0,
                        sha256 = expectedSha256,
                        totalSize = 0,
                        state = "FAILED: $errorMsg"
                    )
                )
                Result.failure(workDataOf("error" to errorMsg))
            }
        } catch (e: Exception) {
            partFile.delete()
            val errorMsg = e.message ?: "Failed to download model"
            dao.insertOrUpdate(
                InstalledModelEntity(
                    modelId = modelId,
                    version = version,
                    path = targetFile.absolutePath,
                    installedAt = 0,
                    verifiedAt = 0,
                    sha256 = expectedSha256,
                    totalSize = 0,
                    state = "FAILED: $errorMsg"
                )
            )
            Result.failure(workDataOf("error" to errorMsg))
        }
    }

    private fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            var read: Int
            while (input.read(buffer).also { read = it } != -1) {
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val KEY_MODEL_ID = "KEY_MODEL_ID"
        const val KEY_DOWNLOAD_URL = "KEY_DOWNLOAD_URL"
        const val KEY_SHA256 = "KEY_SHA256"
        const val KEY_VERSION = "KEY_VERSION"
        const val DUMMY_SHA256 = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
    }
}
