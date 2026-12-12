package com.inferno.gallery.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.inferno.gallery.R
import com.inferno.gallery.data.ExcludedFolderMatcher
import com.inferno.gallery.ui.GalleryViewModel
import com.inferno.gallery.ui.SettingsGroupCard
import com.inferno.gallery.ui.SettingsRow
import com.inferno.gallery.ui.addExcludedPathRule
import com.inferno.gallery.ui.removeExcludedPathRule
import com.inferno.gallery.ui.settings.AiEngineOverflowModalSheet
import com.inferno.gallery.ui.settings.AiEngineSettingsCard
import com.inferno.gallery.ui.settings.AiEngineSheetSpec
import com.inferno.gallery.ui.settings.AiEngineSheetType
import com.inferno.gallery.ui.settings.AiPrivacyModalSheet
import com.inferno.gallery.ui.settings.CustomizeToolbarsScreen
import com.inferno.gallery.ui.settings.DockSettingsSection
import com.inferno.gallery.ui.settings.GeneralSettingsSection
import com.inferno.gallery.ui.settings.LookAndFeelSettingsSection
import com.inferno.gallery.ui.settings.MediaViewerSettingsSection
import com.inferno.gallery.ui.settings.ModelLinkItem
import com.inferno.gallery.ui.settings.PrivacySecuritySettingsSection
import com.inferno.gallery.ui.settings.SmartSearchOcrSettingsSection
import com.inferno.gallery.ui.settings.TimelineAlbumsSettingsSection
import com.inferno.gallery.ui.theme.ShapeFull
import com.inferno.gallery.ui.toggleExcludedFolder
import com.inferno.gallery.ui.toggleExcludedPathSubfolders
import kotlinx.coroutines.launch

@Composable
internal fun ExcludedFoldersSettingsSection(
    galleryViewModel: GalleryViewModel
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val excludedFolders by galleryViewModel.excludedFolders.collectAsState()
    val excludedPathRules by galleryViewModel.excludedPathRules.collectAsState()
    val folderTreeNodes by galleryViewModel.folderTreeNodes.collectAsState()
    var expandedRoots by remember { mutableStateOf(emptySet<String>()) }

    val systemFolderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            val docId = runCatching {
                android.provider.DocumentsContract.getTreeDocumentId(treeUri)
            }.getOrNull()
            val resolvedPath = ExcludedFolderMatcher.treeDocumentIdToPath(docId)
            if (!resolvedPath.isNullOrBlank()) {
                galleryViewModel.addExcludedPathRule(resolvedPath, includeSubfolders = true)
            } else {
                Toast.makeText(
                    context,
                    resources.getString(R.string.excluded_pick_system_folder_sub),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    SettingsGroupCard(
        title = stringResource(R.string.setting_folder_visibility_title),
        items = listOf(
            {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.setting_excluded_folders_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = { systemFolderPickerLauncher.launch(null) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.excluded_pick_system_folder))
                    }
                }
            }
        )
    )

    val treeKnownPaths = remember(folderTreeNodes) {
        buildSet {
            folderTreeNodes.forEach { root ->
                add(root.path)
                root.children.forEach { add(it.path) }
            }
        }
    }
    val customPathRules = remember(excludedPathRules, treeKnownPaths) {
        excludedPathRules.filter {
            ExcludedFolderMatcher.normalizePath(it.path) !in treeKnownPaths
        }
    }

    if (customPathRules.isNotEmpty()) {
        val customItems = customPathRules.map { rule ->
            val displayPath = ExcludedFolderMatcher.displayLabelForPath(rule.path)
            val item: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$displayPath/",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(
                                    if (rule.includeSubfolders) R.string.excluded_include_subfolders
                                    else R.string.excluded_direct_files_only
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = { galleryViewModel.removeExcludedPathRule(rule.path) }
                        ) {
                            Icon(
                                imageVector = ImageVector.vectorResource(R.drawable.ic_ms_close),
                                contentDescription = stringResource(R.string.action_remove),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.excluded_include_subfolders),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = rule.includeSubfolders,
                            onCheckedChange = { galleryViewModel.toggleExcludedPathSubfolders(rule.path) }
                        )
                    }
                }
            }
            item
        }
        SettingsGroupCard(
            title = stringResource(R.string.excluded_folder_paths_title),
            items = customItems
        )
    }

    if (folderTreeNodes.isEmpty()) {
        SettingsGroupCard(
            items = listOf(
                {
                    SettingsRow(
                        title = stringResource(R.string.setting_no_folders_found),
                        subtitle = stringResource(R.string.setting_no_folders_found_sub)
                    )
                }
            )
        )
    } else {
        val treeItems = folderTreeNodes.map { node ->
            val rootRule = excludedPathRules.firstOrNull {
                ExcludedFolderMatcher.normalizePath(it.path) == node.path
            }
            val isRootExcluded = rootRule != null
            val rootIncludeSub = rootRule?.includeSubfolders ?: true
            val rootLeafName = node.path.substringAfterLast('/')
            val isLegacyRootExcluded = node.children.isEmpty() && excludedFolders.contains(rootLeafName)
            val isExpanded = node.path in expandedRoots

            val item: @Composable () -> Unit = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = node.children.isNotEmpty()) {
                                expandedRoots = if (isExpanded) expandedRoots - node.path else expandedRoots + node.path
                            }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (node.children.isNotEmpty()) {
                            Icon(
                                imageVector = ImageVector.vectorResource(
                                    if (isExpanded) R.drawable.ic_ms_keyboard_arrow_up else R.drawable.ic_ms_keyboard_arrow_down
                                ),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Spacer(modifier = Modifier.width(20.dp))
                        }
                        Icon(
                            imageVector = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                            contentDescription = null,
                            tint = if (isRootExcluded || isLegacyRootExcluded) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = node.displayName,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (node.subfolderCount > 0) {
                                    stringResource(R.string.excluded_folder_tree_sub, node.subfolderCount, node.itemCount)
                                } else {
                                    stringResource(R.string.excluded_folder_items_sub, node.itemCount)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (isRootExcluded && node.children.isNotEmpty()) {
                                Surface(
                                    shape = ShapeFull,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .clip(ShapeFull)
                                        .clickable { galleryViewModel.toggleExcludedPathSubfolders(node.path) }
                                ) {
                                    Text(
                                        text = stringResource(
                                            if (rootIncludeSub) R.string.excluded_include_subfolders
                                            else R.string.excluded_direct_files_only
                                        ),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                        Switch(
                            checked = isRootExcluded || isLegacyRootExcluded,
                            onCheckedChange = { checked ->
                                if (checked) {
                                    galleryViewModel.addExcludedPathRule(node.path, includeSubfolders = true)
                                } else {
                                    if (isRootExcluded) galleryViewModel.removeExcludedPathRule(node.path)
                                    if (isLegacyRootExcluded) galleryViewModel.toggleExcludedFolder(rootLeafName)
                                }
                            }
                        )
                    }

                    if (isExpanded && node.children.isNotEmpty()) {
                        node.children.forEach { child ->
                            val childLeafName = child.path.substringAfterLast('/')
                            val isChildPathExcluded = excludedPathRules.any {
                                ExcludedFolderMatcher.normalizePath(it.path) == child.path
                            }
                            val isLegacyChildExcluded = excludedFolders.contains(childLeafName)
                            val lockedByParent = isRootExcluded && rootIncludeSub
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 46.dp, end = 14.dp, top = 6.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = child.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = stringResource(R.string.excluded_folder_items_sub, child.itemCount),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = lockedByParent || isChildPathExcluded || isLegacyChildExcluded,
                                    enabled = !lockedByParent,
                                    onCheckedChange = { checked ->
                                        if (checked) {
                                            galleryViewModel.addExcludedPathRule(child.path, includeSubfolders = true)
                                        } else {
                                            if (isChildPathExcluded) galleryViewModel.removeExcludedPathRule(child.path)
                                            if (isLegacyChildExcluded) galleryViewModel.toggleExcludedFolder(childLeafName)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
            item
        }

        SettingsGroupCard(
            title = stringResource(R.string.excluded_browse_folders_title),
            items = treeItems
        )
    }

    val treeLeafNames = remember(folderTreeNodes) {
        buildSet {
            folderTreeNodes.forEach { root ->
                add(root.path.substringAfterLast('/'))
                root.children.forEach { add(it.path.substringAfterLast('/')) }
            }
        }
    }
    val remainingLegacyExcluded = remember(excludedFolders, treeLeafNames) {
        excludedFolders.filter { it !in treeLeafNames }.sorted()
    }
    if (remainingLegacyExcluded.isNotEmpty()) {
        val legacyItems = remainingLegacyExcluded.map { folderName ->
            val item: @Composable () -> Unit = {
                SettingsRow(
                    title = folderName,
                    icon = ImageVector.vectorResource(R.drawable.ic_ms_folder),
                    iconTint = MaterialTheme.colorScheme.primary,
                    trailing = {
                        Switch(
                            checked = true,
                            onCheckedChange = { galleryViewModel.toggleExcludedFolder(folderName) }
                        )
                    }
                )
            }
            item
        }
        SettingsGroupCard(
            title = if (remainingLegacyExcluded.size == 1) {
                stringResource(R.string.excluded_folders_count_one)
            } else {
                stringResource(R.string.excluded_folders_count_many, remainingLegacyExcluded.size)
            },
            items = legacyItems
        )
    }
}
