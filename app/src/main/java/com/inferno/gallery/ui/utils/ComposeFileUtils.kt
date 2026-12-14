package com.inferno.gallery.ui.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Resolves [path] to an existing [File] on [Dispatchers.IO] so composition never performs disk I/O.
 */
@Composable
fun rememberExistingFile(path: String?): File? {
    val file by produceState<File?>(initialValue = null, key1 = path) {
        value = if (path.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                File(path).takeIf { it.exists() }
            }
        }
    }
    return file
}
