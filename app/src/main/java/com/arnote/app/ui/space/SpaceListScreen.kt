package com.arnote.app.ui.space

import android.Manifest
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.arnote.app.data.model.Space
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun SpaceListScreen(
    onEnterSpace: (Space) -> Unit,
    viewModel: SpaceListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsState()
    val permission = rememberPermissionState(Manifest.permission.ACCESS_FINE_LOCATION)

    LaunchedEffect(permission.status) {
        if (permission.status.isGranted) viewModel.refresh()
        else permission.launchPermissionRequest()
    }

    var showCreateDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("공간 선택") })
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("새 공간") },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            when {
                !permission.status.isGranted -> Placeholder("위치 권한을 허용해주세요") {
                    Button(onClick = { permission.launchPermissionRequest() }) {
                        Text("권한 요청")
                    }
                }
                state.loading -> Placeholder("주변 공간 검색 중...") { CircularProgressIndicator() }
                state.errorMessage != null -> Placeholder(state.errorMessage!!) {}
                state.spaces.isEmpty() -> Placeholder("근처에 공간이 없습니다.\n새 공간을 만들어 시작하세요.") {}
                else -> LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(state.spaces, key = { it.id }) { space ->
                        SpaceCard(
                            space = space,
                            distanceMeters = state.myLocation?.let {
                                space.distanceMetersFrom(it.lat, it.lng)
                            },
                            onClick = { onEnterSpace(space) },
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateSpaceDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                showCreateDialog = false
                viewModel.createSpace(name, onEnterSpace)
            },
        )
    }
}

@Composable
private fun SpaceCard(space: Space, distanceMeters: Double?, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Place, null)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(space.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = distanceMeters?.let { "약 ${it.toInt()}m" } ?: "위치 계산 중",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text("입장 →")
        }
    }
}

@Composable
private fun Placeholder(message: String, action: @Composable () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Default.LocationOn, null)
        Spacer(Modifier.height(12.dp))
        Text(message)
        Spacer(Modifier.height(12.dp))
        action()
    }
}

@Composable
private fun CreateSpaceDialog(onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("새 공간 만들기") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("공간 이름") },
                singleLine = true,
            )
        },
        confirmButton = {
            TextButton(
                onClick = { if (name.isNotBlank()) onConfirm(name.trim()) },
                enabled = name.isNotBlank(),
            ) { Text("생성") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        },
    )
}
