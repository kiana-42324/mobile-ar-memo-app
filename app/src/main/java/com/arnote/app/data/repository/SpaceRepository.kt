package com.arnote.app.data.repository

import com.arnote.app.data.model.Space
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.GeoPoint
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SpaceRepository @Inject constructor(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth,
) {
    private val col = db.collection("spaces")

    /**
     * Live list of spaces, sorted by proximity to the given location.
     *
     * Firestore does not support native geo queries, but for a small working set
     * we load the latest spaces and sort client-side. For scale we'd switch to
     * GeoHash prefix queries (see docs/ARCHITECTURE.md).
     */
    fun observeNearby(lat: Double, lng: Double, limit: Long = 50): Flow<List<Space>> = callbackFlow {
        val sub = col.orderBy("createdAt", Query.Direction.DESCENDING)
            .limit(limit)
            .addSnapshotListener { snap, err ->
                if (err != null || snap == null) return@addSnapshotListener
                val list = snap.toObjects(Space::class.java)
                    .sortedBy { it.distanceMetersFrom(lat, lng) }
                trySend(list)
            }
        awaitClose { sub.remove() }
    }

    suspend fun createSpace(name: String, lat: Double, lng: Double): Space {
        val uid = auth.currentUser?.uid.orEmpty()
        val ref = col.document()
        val space = Space(
            id = ref.id,
            name = name,
            location = GeoPoint(lat, lng),
            createdBy = uid,
            memberCount = 1,
        )
        ref.set(space).await()
        return space
    }

    suspend fun getSpace(id: String): Space? =
        col.document(id).get().await().toObject(Space::class.java)
}
