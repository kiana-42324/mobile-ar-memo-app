package com.arnote.app.data.repository

import android.net.Uri
import com.arnote.app.data.model.Memo
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.storage.FirebaseStorage
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MemoRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
    private val storage: FirebaseStorage,
) {
    private fun col(spaceId: String) =
        db.collection("spaces").document(spaceId).collection("memos")

    /**
     * Real-time stream of memos in a space. Firestore SnapshotListener typically
     * delivers changes in <1s (well under the 2s target).
     */
    fun observeMemos(spaceId: String): Flow<List<Memo>> = callbackFlow {
        val sub = col(spaceId)
            .orderBy("createdAt", Query.Direction.DESCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                trySend(snap.toObjects(Memo::class.java))
            }
        awaitClose { sub.remove() }
    }

    suspend fun uploadSnapshot(spaceId: String, memoId: String, bytes: ByteArray): String {
        val ref = storage.reference
            .child("memos/$spaceId/$memoId.jpg")
        ref.putBytes(bytes).await()
        return ref.downloadUrl.await().toString()
    }

    suspend fun createMemo(
        spaceId: String,
        title: String,
        content: String,
        cloudAnchorId: String,
        imageUrl: String,
        aiDescription: String,
    ): Memo {
        val user = auth.currentUser
        val uid = user?.uid.orEmpty()
        val ref = col(spaceId).document()
        val memo = Memo(
            id = ref.id,
            title = title,
            content = content,
            cloudAnchorId = cloudAnchorId,
            authorId = uid,
            authorName = user?.displayName ?: "Guest-${uid.take(4)}",
            imageUrl = imageUrl,
            aiDescription = aiDescription,
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now(),
        )
        ref.set(memo).await()
        return memo
    }

    suspend fun updateMemo(spaceId: String, memoId: String, title: String, content: String) {
        col(spaceId).document(memoId).update(
            mapOf(
                "title" to title,
                "content" to content,
                "updatedAt" to Timestamp.now(),
            )
        ).await()
    }

    /**
     * Delete a memo and, best-effort, its associated scene snapshot from Storage.
     * If [cloudAnchorId] is blank the image cleanup is skipped.
     */
    suspend fun deleteMemo(spaceId: String, memoId: String, cloudAnchorId: String = "") {
        col(spaceId).document(memoId).delete().await()
        if (cloudAnchorId.isNotBlank()) {
            runCatching {
                storage.reference
                    .child("memos/$spaceId/$cloudAnchorId.jpg")
                    .delete()
                    .await()
            }
        }
    }
}
