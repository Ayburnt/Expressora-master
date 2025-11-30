package com.example.expressora.examples

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.example.expressora.backend.PostRepository
import com.example.expressora.backend.CreatePostRequest
import com.example.expressora.models.Post
import com.example.expressora.models.PostComment
import com.example.expressora.models.ReportReason
import kotlinx.coroutines.launch

/**
 * Example showing how to integrate PostRepository into UI components
 * 
 * This demonstrates the pattern for:
 * - Loading posts
 * - Creating posts with media upload
 * - Liking posts
 * - Adding comments
 * - Flagging posts
 */

@Composable
fun PostIntegrationExample() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val postRepository = remember { PostRepository() }
    
    var posts by remember { mutableStateOf<List<Post>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var currentPage by remember { mutableStateOf(1) }
    var hasMore by remember { mutableStateOf(true) }
    
    // Get user info from SharedPreferences
    val sharedPref = remember { context.getSharedPreferences("user_session", Context.MODE_PRIVATE) }
    val userId = remember { sharedPref.getString("user_id", "") ?: "" }
    val userEmail = remember { sharedPref.getString("user_email", "") ?: "" }
    val userName = remember { sharedPref.getString("user_name", "") ?: "" }
    
    // Load posts on start
    LaunchedEffect(Unit) {
        loadPosts(postRepository, userId, currentPage) { result: Result<com.example.expressora.backend.PostsResponse> ->
            result.onSuccess { response: com.example.expressora.backend.PostsResponse ->
                if (response.success) {
                    posts = response.posts
                    hasMore = response.hasMore
                } else {
                    Toast.makeText(context, response.message ?: "Failed to load posts", Toast.LENGTH_SHORT).show()
                }
            }.onFailure { error: Throwable ->
                Toast.makeText(context, "Error: ${error.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    // Example: Create post with images
    fun createPost(content: String, imageUris: List<Uri>) {
        if (userId.isEmpty() || userEmail.isEmpty() || userName.isEmpty()) {
            Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
            return
        }
        
        isLoading = true
        scope.launch {
            try {
                // Step 1: Convert images to base64 (like learning management)
                val imageUrls = mutableListOf<String>()
                for (imageUri in imageUris) {
                    postRepository.convertImageToBase64(context, imageUri).onSuccess { dataUri: String ->
                        imageUrls.add(dataUri)
                    }.onFailure {
                        Toast.makeText(context, "Failed to process image: ${it.message}", Toast.LENGTH_SHORT).show()
                        isLoading = false
                        return@launch
                    }
                }
                
                // Step 2: Create post via API (with AI moderation)
                val request = CreatePostRequest(
                    authorId = userId,
                    authorEmail = userEmail,
                    authorName = userName,
                    content = content,
                    imageUrls = imageUrls,
                    videoUrls = emptyList(),
                    videoThumbnailUrls = emptyList()
                )
                
                postRepository.createPost(request).onSuccess { response ->
                    isLoading = false
                    if (response.success) {
                        when (response.status) {
                            "approved" -> Toast.makeText(context, "Post created and approved!", Toast.LENGTH_SHORT).show()
                            "pending" -> Toast.makeText(context, "Post created and flagged for review", Toast.LENGTH_SHORT).show()
                            "rejected" -> Toast.makeText(context, "Post rejected: ${response.message}", Toast.LENGTH_SHORT).show()
                        }
                        // Reload posts
                        loadPosts(postRepository, userId, 1) { result: Result<com.example.expressora.backend.PostsResponse> ->
                            result.onSuccess { postsResponse: com.example.expressora.backend.PostsResponse ->
                                if (postsResponse.success) {
                                    posts = postsResponse.posts
                                }
                            }
                        }
                    } else {
                        Toast.makeText(context, response.message ?: "Failed to create post", Toast.LENGTH_SHORT).show()
                    }
                }.onFailure {
                    isLoading = false
                    Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                isLoading = false
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    // Example: Like/Unlike post
    fun toggleLike(post: Post) {
        scope.launch {
            postRepository.likePost(post.id, userId, userEmail).onSuccess { isLiked ->
                // Update local state
                posts = posts.map { p ->
                    if (p.id == post.id) {
                        p.copy(
                            isLiked = isLiked,
                            likes = if (isLiked) p.likes + 1 else p.likes - 1
                        )
                    } else p
                }
            }.onFailure {
                Toast.makeText(context, "Failed to like post: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    // Example: Add comment
    fun addComment(post: Post, message: String) {
        scope.launch {
            postRepository.addComment(post.id, userId, userEmail, userName, message)
                .onSuccess { comment ->
                    Toast.makeText(context, "Comment added", Toast.LENGTH_SHORT).show()
                    // Reload comments or update local state
                }.onFailure {
                    Toast.makeText(context, "Failed to add comment: ${it.message}", Toast.LENGTH_SHORT).show()
                }
        }
    }
    
    // Example: Flag post
    fun flagPost(post: Post, reason: ReportReason, otherReason: String = "") {
        scope.launch {
            postRepository.flagPost(post.id, userId, userEmail, reason, otherReason).onSuccess { success ->
                if (success) {
                    Toast.makeText(context, "Post reported successfully", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Failed to report post", Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                Toast.makeText(context, "Error: ${it.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    // Example: Get all report reasons for UI dropdown
    fun getAllReportReasons(): List<ReportReason> {
        return ReportReason.values().toList()
    }
    
    // Example: Load more posts (pagination)
    fun loadMore() {
        if (!hasMore || isLoading) return
        currentPage++
        loadPosts(postRepository, userId, currentPage) { result: Result<com.example.expressora.backend.PostsResponse> ->
            result.onSuccess { response: com.example.expressora.backend.PostsResponse ->
                if (response.success) {
                    posts = posts + response.posts
                    hasMore = response.hasMore
                }
            }
        }
    }
}

// Helper function to load posts
private fun loadPosts(
    postRepository: PostRepository,
    userId: String?,
    page: Int,
    onResult: (Result<com.example.expressora.backend.PostsResponse>) -> Unit
) {
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
        val result = postRepository.getPosts(page = page, limit = 20, userId = userId)
        onResult(result)
    }
}
