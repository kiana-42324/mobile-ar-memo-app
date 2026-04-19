package com.arnote.app.data.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId

/**
 * A single AR memo anchored to a 3D location via ARCore Persistent Cloud Anchor.
 */
data class Memo(
    @DocumentId val id: String = "",
    val title: String = "",
    val content: String = "",
    /** ARCore Persistent Cloud Anchor ID — the key to reproduce the 3D position on other devices. */
    val cloudAnchorId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    /** Firebase Storage download URL of the camera frame captured at creation time. */
    val imageUrl: String = "",
    /** Gemini Vision generated scene description. */
    val aiDescription: String = "",
    val createdAt: Timestamp = Timestamp.now(),
    val updatedAt: Timestamp = Timestamp.now(),
)
