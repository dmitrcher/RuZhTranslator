package com.example.ruzhtranslator.engine.translation.backend

import android.os.Build

enum class RuntimeBackend(val displayName: String, val isHardwareAccelerated: Boolean) {
    QNN_HTP("Qualcomm NPU (HTP)", true),
    QNN_GPU("Qualcomm GPU", true),
    NNAPI("Android NNAPI", true),
    XNNPACK("CPU (XNNPACK Optimized)", false),
    CPU("CPU Fallback", false)
}

data class DeviceHardwareProfile(
    val manufacturer: String = Build.MANUFACTURER,
    val model: String = Build.MODEL,
    val sdkInt: Int = Build.VERSION.SDK_INT,
    val isQualcommSoC: Boolean = Build.HARDWARE.contains("qcom", ignoreCase = true) || Build.BOARD.contains("qcom", ignoreCase = true)
)

class RuntimeBackendSelector(
    private val hardwareProfile: DeviceHardwareProfile = DeviceHardwareProfile()
) {
    private var cachedBackend: RuntimeBackend? = null

    fun selectOptimalBackend(forceCpu: Boolean = false): RuntimeBackend {
        if (forceCpu) return RuntimeBackend.CPU
        cachedBackend?.let { return it }

        val backend = when {
            hardwareProfile.isQualcommSoC && hardwareProfile.sdkInt >= 31 -> RuntimeBackend.QNN_HTP
            hardwareProfile.sdkInt >= 29 -> RuntimeBackend.NNAPI
            else -> RuntimeBackend.XNNPACK
        }

        cachedBackend = backend
        return backend
    }

    fun reportFallbackToCpu() {
        cachedBackend = RuntimeBackend.CPU
    }

    fun getSelectedBackend(): RuntimeBackend {
        return cachedBackend ?: selectOptimalBackend()
    }
}
