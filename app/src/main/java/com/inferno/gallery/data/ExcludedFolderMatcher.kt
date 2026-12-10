package com.inferno.gallery.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Represents a directory-level exclusion rule.
 * When [includeSubfolders] is true, all nested subdirectories are excluded too.
 */
data class ExcludedPathRule(
    val path: String,
    val includeSubfolders: Boolean = true
)

data class FolderTreeNode(
    val path: String,
    val displayName: String,
    val itemCount: Int,
    val subfolderCount: Int,
    val children: List<FolderTreeNode> = emptyList()
)

object ExcludedFolderMatcher {
    private const val PRIMARY_STORAGE_PREFIX = "/storage/emulated/0"

    fun normalizePath(rawPath: String): String {
        return rawPath.trim().replace('\\', '/').trimEnd('/')
    }

    fun parentDirectoryOf(filePath: String?): String {
        if (filePath.isNullOrBlank()) return ""
        val norm = normalizePath(filePath)
        val idx = norm.lastIndexOf('/')
        return if (idx > 0) norm.substring(0, idx) else ""
    }

    fun displayLabelForPath(rawPath: String): String {
        val norm = normalizePath(rawPath)
        return when {
            norm == PRIMARY_STORAGE_PREFIX -> "Internal Storage"
            norm.startsWith("$PRIMARY_STORAGE_PREFIX/") -> norm.removePrefix("$PRIMARY_STORAGE_PREFIX/")
            else -> norm
        }
    }

    fun matchesFilePath(filePath: String?, rules: Collection<ExcludedPathRule>): Boolean {
        if (filePath.isNullOrBlank() || rules.isEmpty()) return false
        val parentDir = parentDirectoryOf(filePath)
        if (parentDir.isEmpty()) return false
        return matchesDirectory(parentDir, rules)
    }

    fun matchesDirectory(directoryPath: String?, rules: Collection<ExcludedPathRule>): Boolean {
        if (directoryPath.isNullOrBlank() || rules.isEmpty()) return false
        val normDir = normalizePath(directoryPath)
        if (normDir.isEmpty()) return false
        for (rule in rules) {
            val normRule = normalizePath(rule.path)
            if (normRule.isEmpty()) continue
            if (rule.includeSubfolders) {
                if (normDir == normRule || normDir.startsWith("$normRule/")) return true
            } else {
                if (normDir == normRule) return true
            }
        }
        return false
    }

    private fun escapeLike(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
    }

    fun appendExcludedPathSql(
        clauses: MutableList<String>,
        args: MutableList<Any>,
        columnName: String,
        rules: Collection<ExcludedPathRule>
    ) {
        if (rules.isEmpty()) return
        for (rule in rules) {
            val normRule = normalizePath(rule.path)
            if (normRule.isEmpty()) continue
            val escapedPrefix = escapeLike(normRule)
            if (rule.includeSubfolders) {
                clauses.add("$columnName NOT LIKE ? ESCAPE '\\'")
                args.add("$escapedPrefix/%")
            } else {
                clauses.add("NOT ($columnName LIKE ? ESCAPE '\\' AND $columnName NOT LIKE ? ESCAPE '\\')")
                args.add("$escapedPrefix/%")
                args.add("$escapedPrefix/%/%")
            }
        }
    }

    fun serializeRules(rules: Collection<ExcludedPathRule>): String {
        val arr = JSONArray()
        rules.mapNotNull { rule ->
            val norm = normalizePath(rule.path)
            if (norm.isEmpty()) null else ExcludedPathRule(norm, rule.includeSubfolders)
        }
            .distinctBy { it.path }
            .forEach { rule ->
                arr.put(
                    JSONObject().apply {
                        put("path", rule.path)
                        put("sub", rule.includeSubfolders)
                    }
                )
            }
        return arr.toString()
    }

    fun deserializeRules(raw: String?): List<ExcludedPathRule> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            val result = ArrayList<ExcludedPathRule>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val path = normalizePath(obj.optString("path", ""))
                if (path.isEmpty()) continue
                val includeSub = obj.optBoolean("sub", true)
                result.add(ExcludedPathRule(path, includeSub))
            }
            result.distinctBy { it.path }
        } catch (_: Exception) {
            emptyList()
        }
    }

    /**
     * Converts an Android SAF OpenDocumentTree URI (e.g. primary:Music/Rock) into
     * a local filesystem path under /storage/emulated/0 when possible.
     */
    fun treeDocumentIdToPath(docId: String?): String? {
        if (docId.isNullOrBlank()) return null
        val colonIdx = docId.indexOf(':')
        if (colonIdx < 0) return null
        val volume = docId.substring(0, colonIdx)
        val rel = docId.substring(colonIdx + 1).trim('/').replace('\\', '/')
        val root = if (volume.equals("primary", ignoreCase = true)) {
            PRIMARY_STORAGE_PREFIX
        } else {
            "/storage/$volume"
        }
        return if (rel.isEmpty()) root else "$root/$rel"
    }

    /**
     * Groups bucket directories by their top-level folder under primary storage
     * (e.g. Music, DCIM, Pictures, Android/media) for clean 1-tap or expandable selection.
     */
    fun buildFolderTree(dirItemCounts: Map<String, Int>): List<FolderTreeNode> {
        if (dirItemCounts.isEmpty()) return emptyList()

        data class BucketEntry(val fullPath: String, val relPath: String, val count: Int)

        val entries = dirItemCounts.entries.mapNotNull { (rawDir, count) ->
            val norm = normalizePath(rawDir)
            if (norm.isEmpty() || count <= 0) return@mapNotNull null
            val rel = if (norm.startsWith("$PRIMARY_STORAGE_PREFIX/")) {
                norm.removePrefix("$PRIMARY_STORAGE_PREFIX/")
            } else {
                norm.trimStart('/')
            }
            if (rel.isEmpty()) return@mapNotNull null
            BucketEntry(norm, rel, count)
        }

        val grouped = linkedMapOf<String, MutableList<BucketEntry>>()
        for (entry in entries) {
            val segments = entry.relPath.split('/')
            val groupKey = if (segments.size >= 2 && segments[0] == "Android") {
                "Android/${segments[1]}"
            } else {
                segments[0]
            }
            grouped.getOrPut(groupKey) { mutableListOf() }.add(entry)
        }

        return grouped.entries.map { (groupRel, childrenEntries) ->
            val rootPath = if (childrenEntries.first().fullPath.startsWith("$PRIMARY_STORAGE_PREFIX/")) {
                "$PRIMARY_STORAGE_PREFIX/$groupRel"
            } else {
                "/${groupRel}"
            }
            val totalCount = childrenEntries.sumOf { it.count }
            val subChildren = childrenEntries
                .filter { normalizePath(it.fullPath) != rootPath }
                .sortedBy { it.relPath.lowercase() }
                .map { child ->
                    FolderTreeNode(
                        path = child.fullPath,
                        displayName = child.relPath.removePrefix("$groupRel/"),
                        itemCount = child.count,
                        subfolderCount = 0
                    )
                }
            FolderTreeNode(
                path = rootPath,
                displayName = groupRel,
                itemCount = totalCount,
                subfolderCount = subChildren.size,
                children = subChildren
            )
        }.sortedByDescending { it.subfolderCount * 10000 + it.itemCount }
    }
}
