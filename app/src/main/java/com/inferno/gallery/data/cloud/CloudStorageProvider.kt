package com.inferno.gallery.data.cloud

import java.io.File

/**
 * Pluggable cloud sync backend descriptor.
 *
 * Adding a new provider (e.g., generic WebDAV, Nextcloud, S3, Immich) only requires:
 * 1. Adding an entry to [CloudProviderType] describing its capabilities & UI labels.
 * 2. Implementing [CloudStorageProvider] (and wiring it in [CloudSyncManager.buildClient]).
 */
enum class CloudProviderType(
    val storageKey: String,
    val displayName: String,
    val protocolLabel: String,
    val supportsServerPreviews: Boolean,
    val serverPreviewToggleTitle: String,
    val serverPreviewToggleSubtitle: String,
    val serverUrlPlaceholder: String,
    val supportsSelfSignedCerts: Boolean
) {
    COPYPARTY(
        storageKey = "copyparty",
        displayName = "Copyparty",
        protocolLabel = "HTTPS / WebDAV",
        supportsServerPreviews = true,
        serverPreviewToggleTitle = "Use server-generated previews",
        serverPreviewToggleSubtitle = "Fetch uncropped WebP/JPEG thumbnails from Copyparty (?th=fw); falls back to on-device WebP",
        serverUrlPlaceholder = "https://files.example.com",
        supportsSelfSignedCerts = true
    );

    val fullLabel: String
        get() = "$displayName ($protocolLabel)"

    companion object {
        fun fromStorageKey(raw: String?): CloudProviderType {
            return entries.firstOrNull { it.storageKey.equals(raw, ignoreCase = true) } ?: COPYPARTY
        }
    }
}

/**
 * Provider-agnostic cloud storage contract for Photon Gallery's offline-first sync engine.
 *
 * SAFETY INVARIANT: Intentionally omits any destructive `delete()` method. Remote trash
 * operations must use non-destructive [moveFile] into a `.Trash` directory.
 */
interface CloudStorageProvider {
    val providerType: CloudProviderType

    fun resolveUrl(remotePath: String): String
    fun authHeaders(): Map<String, String>

    suspend fun testConnection(remoteBaseDir: String): ConnectionTestResult
    suspend fun listDirectory(remoteDir: String): List<WebDavResource>
    suspend fun headFile(remotePath: String): RemoteHeadInfo
    suspend fun moveFile(sourceRemotePath: String, destRemotePath: String): Boolean

    /**
     * Optional provider-native thumbnail fetch (e.g., Copyparty `?th=fw`).
     * Providers without server-side thumbnails return `null` so the engine falls back
     * seamlessly to on-device WebP preview generation.
     */
    suspend fun downloadServerPreview(
        remotePath: String,
        destFile: File,
        originalSizeBytes: Long = 0L,
        maxPreviewBytes: Long = 1_500_000L
    ): File? = null
}
