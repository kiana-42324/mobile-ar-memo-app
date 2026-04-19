package com.arnote.app.ui.ar

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.arnote.app.ar.CloudAnchorManager
import com.arnote.app.data.model.Memo
import com.arnote.app.data.remote.GeminiVisionClient
import com.arnote.app.data.repository.MemoRepository
import com.google.ar.core.Anchor
import com.google.ar.core.Pose
import com.google.ar.core.Session
import com.google.firebase.auth.FirebaseAuth
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ArMemoState(
    val spaceId: String = "",
    val hostingInFlight: Boolean = false,
    val infoMessage: String? = null,
)

@HiltViewModel
class ArMemoViewModel @Inject constructor(
    private val cloudAnchor: CloudAnchorManager,
    private val memoRepository: MemoRepository,
    private val gemini: GeminiVisionClient,
    private val auth: FirebaseAuth,
) : ViewModel() {

    private val _state = MutableStateFlow(ArMemoState())
    val state: StateFlow<ArMemoState> = _state.asStateFlow()

    private val spaceIdFlow = MutableStateFlow("")

    /** UID of the currently signed-in (anonymous) user. Empty if auth not ready yet. */
    val currentUserId: String get() = auth.currentUser?.uid.orEmpty()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val memos: StateFlow<List<Memo>> = spaceIdFlow
        .flatMapLatest { id ->
            if (id.isEmpty()) flowOf(emptyList()) else memoRepository.observeMemos(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun bindSpace(spaceId: String) {
        spaceIdFlow.value = spaceId
        _state.update { it.copy(spaceId = spaceId) }
    }

    /** Expose resolve so the AR view can reify cloud anchors in its own lifecycle. */
    suspend fun resolveAnchor(session: Session, cloudAnchorId: String): Anchor? =
        cloudAnchor.resolveAnchor(session, cloudAnchorId)

    fun createMemo(
        session: Session,
        pose: Pose,
        title: String,
        content: String,
        imageJpeg: ByteArray,
        onDone: (Boolean) -> Unit,
    ) {
        val spaceId = _state.value.spaceId
        if (spaceId.isEmpty()) { onDone(false); return }
        viewModelScope.launch {
            _state.update { it.copy(hostingInFlight = true, infoMessage = "공간 고정 중...") }

            val anchorId = cloudAnchor.hostAnchor(session, pose)
            if (anchorId.isEmpty()) {
                _state.update { it.copy(hostingInFlight = false, infoMessage = "Cloud Anchor 실패") }
                onDone(false); return@launch
            }

            _state.update { it.copy(infoMessage = "이미지 업로드 중...") }
            val imageUrl = memoRepository.uploadSnapshot(spaceId, anchorId, imageJpeg)

            _state.update { it.copy(infoMessage = "AI 분석 중...") }
            Log.d("ArMemoViewModel", "calling Gemini with jpeg=${imageJpeg.size} bytes")
            val description = runCatching {
                gemini.describeScene(imageJpeg, title, content)
            }.onFailure {
                Log.e("ArMemoViewModel", "Gemini call threw", it)
            }.getOrDefault("")
            Log.d("ArMemoViewModel", "Gemini returned: ${description.take(80)}")

            _state.update { it.copy(infoMessage = "저장 중...") }
            memoRepository.createMemo(
                spaceId = spaceId,
                title = title,
                content = content,
                cloudAnchorId = anchorId,
                imageUrl = imageUrl,
                aiDescription = description,
            )

            _state.update { it.copy(hostingInFlight = false, infoMessage = "완료") }
            onDone(true)
        }
    }

    /** Update title/content of an existing memo (only the author should call this). */
    fun updateMemo(memo: Memo, title: String, content: String, onDone: (Boolean) -> Unit = {}) {
        val spaceId = _state.value.spaceId
        if (spaceId.isEmpty() || memo.id.isEmpty()) { onDone(false); return }
        viewModelScope.launch {
            _state.update { it.copy(infoMessage = "수정 중...") }
            val ok = runCatching {
                memoRepository.updateMemo(spaceId, memo.id, title, content)
            }.onFailure {
                Log.e("ArMemoViewModel", "updateMemo failed", it)
            }.isSuccess
            _state.update { it.copy(infoMessage = if (ok) "수정 완료" else "수정 실패") }
            onDone(ok)
        }
    }

    /**
     * Delete a memo's Firestore document + Storage snapshot.
     *
     * Returns an `AnchorCleanup` via [onDone] so the AR view can detach the
     * on-screen [com.google.ar.core.Anchor] and remove its SceneView node.
     */
    fun deleteMemo(memo: Memo, onDone: (Boolean) -> Unit = {}) {
        val spaceId = _state.value.spaceId
        if (spaceId.isEmpty() || memo.id.isEmpty()) { onDone(false); return }
        viewModelScope.launch {
            _state.update { it.copy(infoMessage = "삭제 중...") }
            val ok = runCatching {
                memoRepository.deleteMemo(spaceId, memo.id, memo.cloudAnchorId)
            }.onFailure {
                Log.e("ArMemoViewModel", "deleteMemo failed", it)
            }.isSuccess
            _state.update { it.copy(infoMessage = if (ok) "삭제 완료" else "삭제 실패") }
            onDone(ok)
        }
    }
}
