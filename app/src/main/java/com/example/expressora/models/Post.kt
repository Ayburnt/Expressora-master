package com.example.expressora.models

import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

data class Post(
    val id: String = "",
    val authorId: String = "",
    val authorEmail: String = "",
    val authorName: String = "",
    val content: String = "",
    val imageUrls: List<String> = emptyList(),
    val videoUrls: List<String> = emptyList(),
    val videoThumbnailUrls: List<String> = emptyList(),
    val likes: Int = 0,
    val commentsCount: Int = 0,
    val flagsCount: Int = 0,
    val status: String = "pending", // "approved", "pending", "rejected"
    val moderationReason: String = "",
    val moderationDetails: Map<String, Any>? = null, // Moderation details from Firebase
    val likedBy: List<String> = emptyList(),
    val isLiked: Boolean = false,
    @ServerTimestamp
    val createdAt: Date? = null,
    val updatedAt: Date? = null
)