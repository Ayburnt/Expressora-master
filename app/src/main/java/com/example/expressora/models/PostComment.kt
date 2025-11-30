package com.example.expressora.models

import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

data class PostComment(
    val id: String = "",
    val postId: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val message: String = "",
    val likes: Int = 0,
    val likedBy: MutableList<String> = mutableListOf(), // List of user IDs who liked the comment
    var isLiked: Boolean = false, // UI-specific, not stored in Firestore directly
    val status: String = "approved", // "approved", "rejected", "deleted"
    val moderationReason: String = "", // Reason for rejection/deletion
    val profileUrl: String = "", // Profile picture URL from Firestore
    val parentCommentId: String? = null, // For replies - ID of parent comment (legacy, replies now nested)
    val replies: MutableList<PostComment> = mutableListOf(), // Nested replies array (Facebook-style)
    @ServerTimestamp
    val createdAt: Date? = null,
    @ServerTimestamp
    val updatedAt: Date? = null
)