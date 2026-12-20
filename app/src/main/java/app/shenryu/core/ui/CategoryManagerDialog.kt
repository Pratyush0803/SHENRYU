package app.shenryu.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.core.storage.CustomCategory
import app.shenryu.core.storage.LocalLibraryState
import app.shenryu.core.storage.LocalLibraryStore
import app.shenryu.ui.theme.shenryuColors
import kotlinx.coroutines.launch

@Composable
fun CategoryManagerDialog(
    localLibraryStore: LocalLibraryStore,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val libraryState by localLibraryStore.stateFlow.collectAsStateWithLifecycle(initialValue = LocalLibraryState())
    val tabs = remember(libraryState) { LocalLibraryStore.resolveTabs(libraryState) }

    var newCategoryName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<CustomCategory?>(null) }

    val movableTabs = remember(tabs) { tabs.filter { it.key != LocalLibraryState.KEY_ALL } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Library Categories", style = MaterialTheme.typography.titleLarge)
                IconButton(
                    onClick = { scope.launch { localLibraryStore.resetCategoryOrder() } },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = "Reset order",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Create custom categories and move them up or down to align your Library bar order. \"All\" always stays last.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = newCategoryName,
                        onValueChange = { newCategoryName = it },
                        placeholder = { Text("New category name...") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    Button(
                        onClick = {
                            val name = newCategoryName.trim()
                            if (name.isNotBlank()) {
                                scope.launch {
                                    localLibraryStore.createCategory(name)
                                    newCategoryName = ""
                                }
                            }
                        },
                        enabled = newCategoryName.isNotBlank(),
                        shape = CircleShape,
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Add", modifier = Modifier.size(18.dp))
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 310.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    itemsIndexed(tabs, key = { _, tab -> tab.key }) { _, tab ->
                        val isAll = tab.key == LocalLibraryState.KEY_ALL
                        val movableIdx = movableTabs.indexOfFirst { it.key == tab.key }
                        val canMoveUp = !isAll && movableIdx > 0
                        val canMoveDown = !isAll && movableIdx in 0 until movableTabs.lastIndex

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                1.dp,
                                if (tab.isCustom) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outlineVariant,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when (tab.key) {
                                                LocalLibraryState.KEY_CURRENT -> MaterialTheme.shenryuColors.statusWatching
                                                LocalLibraryState.KEY_COMPLETED -> MaterialTheme.shenryuColors.statusCompleted
                                                LocalLibraryState.KEY_PAUSED -> MaterialTheme.shenryuColors.statusPaused
                                                LocalLibraryState.KEY_PLANNING -> MaterialTheme.shenryuColors.statusPlanning
                                                LocalLibraryState.KEY_ALL -> MaterialTheme.colorScheme.outline
                                                else -> MaterialTheme.shenryuColors.dragonGold
                                            },
                                        ),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = tab.label,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = when {
                                            isAll -> "Pinned Last"
                                            tab.isCustom -> "Custom Category"
                                            movableIdx == 0 -> "Primary"
                                            else -> "Default Category"
                                        },
                                        style = MaterialTheme.shenryuColors.monoStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                if (tab.isCustom && tab.categoryId != null) {
                                    IconButton(
                                        onClick = { renameTarget = CustomCategory(tab.categoryId, tab.label) },
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Rename", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = { scope.launch { localLibraryStore.deleteCategory(tab.categoryId) } },
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Delete",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }

                                if (!isAll) {
                                    IconButton(
                                        onClick = { scope.launch { localLibraryStore.moveCategory(tab.key, -1) } },
                                        enabled = canMoveUp,
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = { scope.launch { localLibraryStore.moveCategory(tab.key, 1) } },
                                        enabled = canMoveDown,
                                        modifier = Modifier.size(30.dp),
                                    ) {
                                        Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(16.dp))
                                    }
                                } else {
                                    Spacer(Modifier.width(60.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss, shape = CircleShape) {
                Text("Done")
            }
        },
    )

    renameTarget?.let { target ->
        var editedName by remember(target) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename Category") },
            text = {
                OutlinedTextField(
                    value = editedName,
                    onValueChange = { editedName = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = editedName.isNotBlank(),
                    onClick = {
                        scope.launch {
                            localLibraryStore.renameCategory(target.id, editedName)
                            renameTarget = null
                        }
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text("Cancel") }
            },
        )
    }
}
