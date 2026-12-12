package com.inferno.gallery.data.ai

import android.os.Build

internal object AiDeviceSupport {
    private val SUPPORTED_64_BIT_ABIS = setOf("arm64-v8a", "x86_64")

    fun isSupported64BitAbi(primaryOnly: Boolean = false): Boolean = if (primaryOnly) {
        Build.SUPPORTED_ABIS.firstOrNull() in SUPPORTED_64_BIT_ABIS
    } else {
        Build.SUPPORTED_ABIS.any { it in SUPPORTED_64_BIT_ABIS }
    }
}
