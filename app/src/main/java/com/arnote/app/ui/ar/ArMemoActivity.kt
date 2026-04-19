package com.arnote.app.ui.ar

import android.os.Bundle
import android.view.GestureDetector
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.arnote.app.data.model.Memo
import com.arnote.app.ui.memo.MemoDetailSheet
import com.arnote.app.ui.memo.MemoEditorSheet
import com.google.ar.core.Config
import com.google.ar.core.Plane
import com.google.ar.core.Pose
import com.google.ar.core.Session
import dagger.hilt.android.AndroidEntryPoint
import io.github.sceneview.ar.ARSceneView
import io.github.sceneview.ar.node.AnchorNode
import io.github.sceneview.math.Position
import io.github.sceneview.node.SphereNode
import kotlinx.coroutines.launch
import kotlin.math.sqrt

@AndroidEntryPoint
class ArMemoActivity : AppCompatActivity() {

    private val viewModel: ArMemoViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val spaceId = intent.getStringExtra(EXTRA_SPACE_ID).orEmpty()
        viewModel.bindSpace(spaceId)
        setContent {
            MaterialTheme { ArMemoScreen(viewModel = viewModel, onClose = { finish() }) }
        }
    }

    companion object {
        const val EXTRA_SPACE_ID = "space_id"
    }
}

@Composable
private fun ArMemoScreen(viewModel: ArMemoViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsState()
    val memos by viewModel.memos.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current

    var arView by remember { mutableStateOf<ARSceneView?>(null) }
    var pendingPose by remember { mutableStateOf<Pose?>(null) }
    // We track only the ID — the live Memo is recomputed on every recomposition
    // so edits made via the detail sheet are reflected as soon as Firestore
    // pushes the update back. If the memo is deleted, the lookup goes null and
    // the sheet auto-closes.
    var selectedMemoId by remember { mutableStateOf<String?>(null) }
    val selectedMemo: Memo? = selectedMemoId?.let { id -> memos.firstOrNull { it.id == id } }

    // Live snapshot of memos for the touch closure (same trick as before).
    val memosRef = remember { mutableStateOf<List<Memo>>(emptyList()) }
    LaunchedEffect(memos) { memosRef.value = memos }

    // If the selected memo was deleted from the cloud, clear the selection.
    LaunchedEffect(memos, selectedMemoId) {
        if (selectedMemoId != null && memos.none { it.id == selectedMemoId }) {
            selectedMemoId = null
        }
    }

    // Sync AR scene nodes with the Firestore memo list.
    //  - Resolve newly-arrived memos
    //  - Detach + remove nodes whose memo no longer exists
    LaunchedEffect(memos, arView) {
        val view = arView ?: return@LaunchedEffect
        val session = view.session ?: return@LaunchedEffect

        val currentIds: Set<String> = memos
            .map { it.cloudAnchorId }
            .filter { it.isNotEmpty() }
            .toSet()

        // Remove orphan AnchorNodes (memo deleted server-side)
        val orphans = view.childNodes
            .filterIsInstance<AnchorNode>()
            .filter { (it.name ?: "").isNotEmpty() && it.name !in currentIds }
        orphans.forEach { node ->
            runCatching { node.anchor.detach() }
            runCatching { view.removeChildNode(node) }
        }

        // Resolve any newly-added memos
        val already: Set<String> = view.childNodes
            .filterIsInstance<AnchorNode>()
            .mapNotNull { it.name }
            .toSet()
        memos.forEach { memo ->
            resolveIfNeeded(memo, already, view, session, viewModel, lifecycleOwner)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                ARSceneView(ctx).apply {
                    arView = this
                    lifecycle = lifecycleOwner.lifecycle
                    sessionConfiguration = { _, config ->
                        config.cloudAnchorMode = Config.CloudAnchorMode.ENABLED
                        config.focusMode = Config.FocusMode.AUTO
                        config.updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                    }
                    val gestureDetector = GestureDetector(ctx, object :
                        GestureDetector.SimpleOnGestureListener() {
                        override fun onSingleTapUp(e: MotionEvent): Boolean {
                            // 1) Did the tap land on (or near) an existing memo marker?
                            val picked = pickMemoNear(
                                view = this@apply,
                                memos = memosRef.value,
                                screenX = e.x,
                                screenY = e.y,
                                toleranceDp = 48f,
                            )
                            if (picked != null) {
                                selectedMemoId = picked.id
                                return true
                            }
                            // 2) Otherwise, treat the tap as "create a new memo here".
                            val frame = this@apply.frame ?: return false
                            val hit = frame.hitTest(e.x, e.y).firstOrNull { h ->
                                val t = h.trackable
                                (t is Plane && t.isPoseInPolygon(h.hitPose)) ||
                                    t is com.google.ar.core.Point
                            } ?: return false
                            pendingPose = hit.hitPose
                            return true
                        }
                    })
                    setOnTouchListener { _, event ->
                        gestureDetector.onTouchEvent(event)
                        false // allow SceneView's own gesture handling too
                    }
                }
            },
        )

        IconButton(
            onClick = onClose,
            modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
        ) { Icon(Icons.Default.Close, contentDescription = "닫기", tint = Color.White) }

        state.infoMessage?.let {
            Card(Modifier.align(Alignment.TopCenter).padding(12.dp)) {
                Text(it, modifier = Modifier.padding(12.dp))
            }
        }

        if (pendingPose == null && selectedMemo == null) {
            Surface(
                color = Color.Black.copy(alpha = 0.4f),
                modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp),
            ) {
                Text(
                    "메모 점을 탭하면 상세 보기, 빈 표면을 탭하면 새 메모가 추가됩니다",
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
        }
    }

    val pose = pendingPose
    val session = arView?.session
    if (pose != null && session != null) {
        MemoEditorSheet(
            inFlight = state.hostingInFlight,
            onDismiss = { pendingPose = null },
            onSubmit = { title, content ->
                val view = arView ?: return@MemoEditorSheet
                lifecycleOwner.lifecycleScope.launch {
                    val jpeg = ArFrameUtil.captureJpeg(view)
                    viewModel.createMemo(
                        session = session,
                        pose = pose,
                        title = title,
                        content = content,
                        imageJpeg = jpeg,
                    ) { ok -> if (ok) pendingPose = null }
                }
            },
        )
    }

    selectedMemo?.let { m ->
        val isAuthor = viewModel.currentUserId.isNotEmpty() &&
            viewModel.currentUserId == m.authorId
        MemoDetailSheet(
            memo = m,
            isAuthor = isAuthor,
            busy = state.hostingInFlight, // we reuse this flag while edit/delete is in-flight
            onDismiss = { selectedMemoId = null },
            onEdit = { title, content ->
                viewModel.updateMemo(m, title, content)
            },
            onDelete = {
                viewModel.deleteMemo(m) { ok ->
                    if (ok) {
                        // Eagerly remove the on-screen marker so the user gets
                        // instant feedback (the LaunchedEffect would clean it
                        // up too, but only after Firestore confirms).
                        arView?.let { v ->
                            val node = v.childNodes
                                .filterIsInstance<AnchorNode>()
                                .firstOrNull { it.name == m.cloudAnchorId }
                            if (node != null) {
                                runCatching { node.anchor.detach() }
                                runCatching { v.removeChildNode(node) }
                            }
                        }
                        selectedMemoId = null
                    }
                }
            },
        )
    }
}

/**
 * Screen-space hit test against the currently-resolved memo anchors.
 *
 * Projects each AnchorNode's ARCore world pose through the current frame
 * camera's view × projection matrices and returns the closest memo whose
 * marker is within [toleranceDp] of the tap position.
 */
private fun pickMemoNear(
    view: ARSceneView,
    memos: List<Memo>,
    screenX: Float,
    screenY: Float,
    toleranceDp: Float,
): Memo? {
    if (memos.isEmpty()) return null
    val frame = view.frame ?: return null
    val camera = frame.camera
    val w = view.width
    val h = view.height
    if (w <= 0 || h <= 0) return null

    val tolPx = toleranceDp * view.resources.displayMetrics.density

    val viewMat = FloatArray(16)
    val projMat = FloatArray(16)
    camera.getViewMatrix(viewMat, 0)
    camera.getProjectionMatrix(projMat, 0, 0.1f, 100f)
    val vp = FloatArray(16)
    android.opengl.Matrix.multiplyMM(vp, 0, projMat, 0, viewMat, 0)

    val nodesById: Map<String, AnchorNode> = view.childNodes
        .mapNotNull { it as? AnchorNode }
        .associateBy { it.name.orEmpty() }

    var bestMemo: Memo? = null
    var bestDist = Float.MAX_VALUE
    for (memo in memos) {
        val node = nodesById[memo.cloudAnchorId] ?: continue
        val pose = node.anchor.pose
        val clip = FloatArray(4)
        android.opengl.Matrix.multiplyMV(
            clip, 0, vp, 0,
            floatArrayOf(pose.tx(), pose.ty(), pose.tz(), 1f), 0,
        )
        if (clip[3] <= 0f) continue // behind the camera
        val ndcX = clip[0] / clip[3]
        val ndcY = clip[1] / clip[3]
        if (ndcX < -1f || ndcX > 1f || ndcY < -1f || ndcY > 1f) continue
        val sx = (ndcX + 1f) * 0.5f * w
        val sy = (1f - ndcY) * 0.5f * h
        val dx = sx - screenX
        val dy = sy - screenY
        val dist = sqrt(dx * dx + dy * dy)
        if (dist <= tolPx && dist < bestDist) {
            bestDist = dist
            bestMemo = memo
        }
    }
    return bestMemo
}

private fun resolveIfNeeded(
    memo: Memo,
    already: Set<String>,
    view: ARSceneView,
    session: Session,
    viewModel: ArMemoViewModel,
    lifecycleOwner: androidx.lifecycle.LifecycleOwner,
) {
    if (memo.cloudAnchorId.isEmpty() || memo.cloudAnchorId in already) return
    lifecycleOwner.lifecycleScope.launch {
        val resolved = viewModel.resolveAnchor(session, memo.cloudAnchorId) ?: return@launch
        val node = AnchorNode(view.engine, resolved).apply {
            name = memo.cloudAnchorId
            addChildNode(
                SphereNode(
                    engine = view.engine,
                    radius = 0.05f,
                    center = Position(),
                )
            )
        }
        view.addChildNode(node)
    }
}
