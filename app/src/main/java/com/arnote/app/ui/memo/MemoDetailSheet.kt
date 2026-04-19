package com.arnote.app.ui.memo

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.arnote.app.data.model.Memo
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * Bottom-sheet preview of an existing AR memo. Opened by tapping an anchored
 * sphere inside the AR view. When [isAuthor] is true the sheet also exposes
 * edit + delete actions.
 *
 * @param memo the memo to display (read continuously from the Firestore flow
 *             so updates arrive live here too).
 * @param isAuthor whether the currently signed-in user authored the memo.
 * @param busy true while the ViewModel is saving/deleting — disables actions.
 * @param onDismiss close the sheet.
 * @param onEdit called with the new (title, content). The sheet auto-exits edit
 *               mode when [memo] next comes back changed via state hoisting.
 * @param onDelete called after the user confirms deletion.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoDetailSheet(
    memo: Memo,
    isAuthor: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onEdit: (title: String, content: String) -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val formatter = remember {
        SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.getDefault())
    }

    // Edit mode is scoped per-memo. Changing memo id resets it. Also resets
    // when busy flips from true→false (i.e. save just completed).
    var editing by rememberSaveable(memo.id) { mutableStateOf(false) }
    var showConfirmDelete by remember(memo.id) { mutableStateOf(false) }
    var editTitle by rememberSaveable(memo.id, editing) { mutableStateOf(memo.title) }
    var editContent by rememberSaveable(memo.id, editing) { mutableStateOf(memo.content) }

    ModalBottomSheet(
        onDismissRequest = { if (!busy) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(PaddingValues(horizontal = 20.dp, vertical = 8.dp))
        ) {
            // Header: title + actions
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (editing) {
                    OutlinedTextField(
                        value = editTitle,
                        onValueChange = { editTitle = it },
                        label = { Text("제목") },
                        singleLine = true,
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Text(
                        text = memo.title.ifBlank { "(제목 없음)" },
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (isAuthor) {
                        IconButton(onClick = { editing = true }, enabled = !busy) {
                            Icon(Icons.Default.Edit, contentDescription = "수정")
                        }
                        IconButton(
                            onClick = { showConfirmDelete = true },
                            enabled = !busy,
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "삭제",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            // Metadata
            MetaRow(
                author = memo.authorName.ifBlank { memo.authorId.take(6).ifBlank { "익명" } },
                createdAt = formatter.format(memo.createdAt.toDate()),
            )
            Spacer(Modifier.height(16.dp))

            // Captured scene image
            if (memo.imageUrl.isNotBlank()) {
                AsyncImage(
                    model = memo.imageUrl,
                    contentDescription = "현장 사진",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 260.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Spacer(Modifier.height(16.dp))
            }

            // Memo body
            SectionLabel("메모")
            Spacer(Modifier.height(4.dp))
            if (editing) {
                OutlinedTextField(
                    value = editContent,
                    onValueChange = { editContent = it },
                    label = { Text("내용") },
                    enabled = !busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp),
                )
            } else {
                Text(
                    memo.content.ifBlank { "(내용 없음)" },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            Spacer(Modifier.height(16.dp))

            // AI description
            if (memo.aiDescription.isNotBlank()) {
                SectionLabel("AI 분석")
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        memo.aiDescription,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
            }

            // Footer
            if (memo.cloudAnchorId.isNotBlank()) {
                Text(
                    "Cloud Anchor: ${memo.cloudAnchorId.take(22)}…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline,
                )
            }

            // Edit-mode action row
            if (editing) {
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            editing = false
                            editTitle = memo.title
                            editContent = memo.content
                        },
                        enabled = !busy,
                    ) { Text("취소") }
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {
                            onEdit(editTitle.trim(), editContent.trim())
                            editing = false
                        },
                        enabled = !busy && editTitle.isNotBlank(),
                    ) {
                        if (busy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text("저장")
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    // Delete confirmation
    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { if (!busy) showConfirmDelete = false },
            title = { Text("메모를 삭제할까요?") },
            text = {
                Text("이 메모와 첨부된 사진이 영구적으로 삭제됩니다. 복구할 수 없습니다.")
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    onClick = {
                        showConfirmDelete = false
                        onDelete()
                    },
                ) { Text("삭제") }
            },
            dismissButton = {
                TextButton(
                    enabled = !busy,
                    onClick = { showConfirmDelete = false },
                ) { Text("취소") }
            },
        )
    }
}

@Composable
private fun MetaRow(author: String, createdAt: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        MetaChip(
            icon = { Icon(Icons.Default.Person, null, Modifier.size(14.dp)) },
            text = author,
        )
        Spacer(Modifier.width(10.dp))
        MetaChip(
            icon = { Icon(Icons.Default.Schedule, null, Modifier.size(14.dp)) },
            text = createdAt,
        )
    }
}

@Composable
private fun MetaChip(icon: @Composable () -> Unit, text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Box(contentAlignment = Alignment.Center) { icon() }
            Spacer(Modifier.width(4.dp))
            Text(
                text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
    )
}
