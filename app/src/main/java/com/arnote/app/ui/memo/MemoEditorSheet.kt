package com.arnote.app.ui.memo

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoEditorSheet(
    inFlight: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (title: String, content: String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var content by rememberSaveable { mutableStateOf("") }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { if (!inFlight) onDismiss() },
        sheetState = sheetState,
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("AR 메모 작성", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("제목") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = !inFlight,
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = content,
                onValueChange = { content = it },
                label = { Text("내용") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                enabled = !inFlight,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onDismiss, enabled = !inFlight) { Text("취소") }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = { onSubmit(title.trim(), content.trim()) },
                    enabled = !inFlight && title.isNotBlank(),
                ) {
                    if (inFlight) CircularProgressIndicator(modifier = Modifier.size(20.dp))
                    else Text("저장")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
