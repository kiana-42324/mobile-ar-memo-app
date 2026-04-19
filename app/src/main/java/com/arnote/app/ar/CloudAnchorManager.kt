package com.arnote.app.ar

import android.util.Log
import com.google.ar.core.Anchor
import com.google.ar.core.Pose
import com.google.ar.core.Session
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Host/Resolve wrapper around ARCore Persistent Cloud Anchors.
 *
 * A Persistent Cloud Anchor is the shared identifier that lets multiple devices
 * converge on the SAME physical 3D location (with typical accuracy of ~15 cm in
 * a well-mapped scene — matching the spec).
 *
 * Prereq: ARCore Cloud Anchor API enabled on the GCP project tied to
 * google-services.json. Android ≥ 7.0 (ARCore 1.20+ uses keyless auth).
 */
@Singleton
class CloudAnchorManager @Inject constructor() {

    /**
     * Host the given local anchor and return a Persistent Cloud Anchor ID.
     * TTL of 1 year.
     */
    suspend fun hostAnchor(session: Session, pose: Pose): String =
        suspendCancellableCoroutine { cont ->
            val local = session.createAnchor(pose)
            val future = session.hostCloudAnchorAsync(local, /* ttlDays = */ 365) { anchorId, state ->
                if (state == Anchor.CloudAnchorState.SUCCESS && anchorId != null) {
                    cont.resume(anchorId)
                } else {
                    cont.resume("")
                    Log.e(TAG, "host failed: $state")
                }
            }
            cont.invokeOnCancellation {
                runCatching { future.cancel() }
                runCatching { local.detach() }
            }
        }

    /**
     * Resolve a previously hosted Cloud Anchor ID back into a local [Anchor].
     * The session's tracking needs sufficient feature points — the caller should
     * guide the user to scan the same scene.
     */
    suspend fun resolveAnchor(session: Session, anchorId: String): Anchor? =
        suspendCancellableCoroutine { cont ->
            val future = session.resolveCloudAnchorAsync(anchorId) { anchor, state ->
                if (state == Anchor.CloudAnchorState.SUCCESS) {
                    cont.resume(anchor)
                } else {
                    cont.resume(null)
                    Log.w(TAG, "resolve failed: $state")
                }
            }
            cont.invokeOnCancellation { runCatching { future.cancel() } }
        }

    companion object { private const val TAG = "CloudAnchorManager" }
}
