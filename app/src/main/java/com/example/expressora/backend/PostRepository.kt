package com.example.expressora.backend

import android.os.Build
import com.example.expressora.models.Post
import com.example.expressora.models.PostComment
import com.example.expressora.models.PostReport
import com.example.expressora.models.ReportReason
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.Base64
import android.util.Log
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Date
import java.util.concurrent.TimeUnit

data class CreatePostRequest(
    val authorId: String,
    val authorEmail: String,
    val authorName: String,
    val content: String = "",
    val imageUrls: List<String> = emptyList(),
    val videoUrls: List<String> = emptyList(),
    val videoThumbnailUrls: List<String> = emptyList()
)

data class CreatePostResponse(
    val success: Boolean,
    val postId: String? = null,
    val status: String? = null,
    val message: String? = null
)

data class PostsResponse(
    val success: Boolean,
    val posts: List<Post> = emptyList(),
    val page: Int = 1,
    val limit: Int = 20,
    val hasMore: Boolean = false,
    val message: String? = null
)

data class FlaggedPostsResponse(
    val success: Boolean,
    val posts: List<Post> = emptyList(),
    val postsWithFlags: Map<String, List<Map<String, Any>>> = emptyMap(), // postId -> flags
    val message: String? = null
)

data class EditPostResponse(
    val success: Boolean,
    val status: String? = null,
    val message: String? = null
)

data class EditCommentResponse(
    val success: Boolean,
    val comment: PostComment? = null,
    val message: String? = null
)

data class CommentsResponse(
    val success: Boolean,
    val comments: List<PostComment> = emptyList(),
    val message: String? = null
)

class PostRepository {
    private val firestore: FirebaseFirestore = FirebaseFirestore.getInstance()
    private val client: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(60, TimeUnit.SECONDS)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private fun isEmulator(): Boolean {
        return Build.FINGERPRINT.startsWith("google/sdk_gphone") ||
                Build.FINGERPRINT.startsWith("unknown") ||
                Build.MODEL.contains("google_sdk") ||
                Build.MODEL.contains("Emulator") ||
                Build.MODEL.contains("Android SDK built for x86") ||
                Build.MANUFACTURER.contains("Genymotion") ||
                (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic")) ||
                "google_sdk" == Build.PRODUCT
    }

    private fun getBaseUrl(): String {
        val LOCAL_HOST_IP = "192.168.1.16" // Update this with your local IP
        return if (isEmulator()) "http://10.0.2.2:3000" else "http://$LOCAL_HOST_IP:3000"
    }

    // Convert image to base64 data URI (like learning management)
    suspend fun convertImageToBase64(context: Context, imageUri: android.net.Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            val contentResolver: android.content.ContentResolver = context.contentResolver
            val inputStream: InputStream? = contentResolver.openInputStream(imageUri)

            if (inputStream == null) {
                return@withContext Result.failure(Exception("Failed to open input stream from URI: $imageUri"))
            }

            // Check image file size (max 5MB)
            val maxFileSize = 5 * 1024 * 1024 // 5MB in bytes
            val availableBytes = inputStream.available()
            if (availableBytes > maxFileSize) {
                inputStream.close()
                return@withContext Result.failure(Exception("Image size exceeds 5MB limit. Please use a smaller image."))
            }

            inputStream.use { stream ->
                // For images, use bitmap conversion
                val bitmap = BitmapFactory.decodeStream(stream)

                if (bitmap == null) {
                    return@withContext Result.failure(Exception("Failed to decode image"))
                }

                // Resize image to reduce size (max 800x800)
                val maxSize = 800
                val width = bitmap.width
                val height = bitmap.height
                val scale = if (width > height) {
                    maxSize.toFloat() / width
                } else {
                    maxSize.toFloat() / height
                }

                val resizedBitmap = if (scale < 1.0f) {
                    Bitmap.createScaledBitmap(
                        bitmap,
                        (width * scale).toInt(),
                        (height * scale).toInt(),
                        true
                    )
                } else {
                    bitmap
                }

                // Compress to JPEG (quality 70%)
                val outputStream = ByteArrayOutputStream()
                resizedBitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, outputStream)
                val imageBytes = outputStream.toByteArray()

                // Convert to base64
                val base64String = Base64.encodeToString(imageBytes, Base64.NO_WRAP)
                val dataUri = "data:image/jpeg;base64,$base64String"

                Result.success(dataUri)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Convert video to base64 data URI (for thumbnail, store video URI as string)
    suspend fun convertVideoToBase64(context: Context, videoUri: android.net.Uri): Result<String> = withContext(Dispatchers.IO) {
        try {
            // For videos, we'll get a thumbnail and convert it to base64
            // The actual video URI will be stored as string (like learning management)
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, videoUri)
            val thumbnail: Bitmap? = retriever.frameAtTime
            retriever.release()

            if (thumbnail == null) {
                // If we can't get thumbnail, return the URI as string
                return@withContext Result.success(videoUri.toString())
            }

            // Resize thumbnail
            val maxSize = 400
            val width = thumbnail.width
            val height = thumbnail.height
            val scale = if (width > height) {
                maxSize.toFloat() / width
            } else {
                maxSize.toFloat() / height
            }

            val resizedThumbnail = if (scale < 1.0f) {
                Bitmap.createScaledBitmap(
                    thumbnail,
                    (width * scale).toInt(),
                    (height * scale).toInt(),
                    true
                )
            } else {
                thumbnail
            }

            // Compress thumbnail to JPEG
            val outputStream = ByteArrayOutputStream()
            resizedThumbnail.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, outputStream)
            val thumbnailBytes = outputStream.toByteArray()

            // Convert to base64
            val base64String = Base64.encodeToString(thumbnailBytes, Base64.NO_WRAP)
            val dataUri = "data:image/jpeg;base64,$base64String"

            Result.success(dataUri)
        } catch (e: Exception) {
            // Fallback: return video URI as string
            Result.success(videoUri.toString())
        }
    }

    // Get video URI as string (for storing in Firestore)
    fun getVideoUriAsString(videoUri: android.net.Uri): String {
        return videoUri.toString()
    }

    // Copy video from content URI to app cache (for videos from external apps like TikTok)
    suspend fun copyVideoToCache(context: Context, videoUri: android.net.Uri): Result<android.net.Uri> = withContext(Dispatchers.IO) {
        try {
            val contentResolver = context.contentResolver
            val inputStream = contentResolver.openInputStream(videoUri)
                ?: return@withContext Result.failure(Exception("Failed to open input stream from URI: $videoUri"))

            // Get file name or generate one
            val fileName = getVideoFileName(context, videoUri) ?: "video_${System.currentTimeMillis()}.mp4"
            
            // Create cache file
            val cacheDir = context.cacheDir
            val videoCacheDir = File(cacheDir, "videos")
            if (!videoCacheDir.exists()) {
                videoCacheDir.mkdirs()
            }
            
            val cacheFile = File(videoCacheDir, fileName)
            
            // Copy video to cache
            inputStream.use { input ->
                FileOutputStream(cacheFile).use { output ->
                    input.copyTo(output)
                }
            }
            
            val cachedUri = android.net.Uri.fromFile(cacheFile)
            Log.d("PostRepository", "Video copied to cache: ${cachedUri.path}")
            Result.success(cachedUri)
        } catch (e: Exception) {
            Log.e("PostRepository", "Error copying video to cache: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Helper function to get video file name
    private fun getVideoFileName(context: Context, uri: android.net.Uri): String? {
        var name: String? = null
        val cursor = context.contentResolver.query(uri, null, null, null, null)
        cursor?.use {
            if (it.moveToFirst()) {
                val index = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (index != -1) name = it.getString(index)
            }
        }
        // Fallback: try to extract filename from URI path
        if (name.isNullOrEmpty()) {
            val uriString = uri.toString()
            val lastSegment = uriString.substringAfterLast("/")
            if (lastSegment.isNotEmpty() && lastSegment != uriString) {
                name = lastSegment.substringBefore("?") // Remove query parameters if any
            }
        }
        return name
    }

    // Create post with AI moderation
    suspend fun createPost(request: CreatePostRequest): Result<CreatePostResponse> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("authorId", request.authorId)
                put("authorEmail", request.authorEmail)
                put("authorName", request.authorName)
                put("content", request.content)
                put("imageUrls", JSONArray(request.imageUrls))
                put("videoUrls", JSONArray(request.videoUrls))
                put("videoThumbnailUrls", JSONArray(request.videoThumbnailUrls))
            }

            val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val url = "${getBaseUrl()}/api/posts/create"
            
            android.util.Log.d("PostRepository", "=".repeat(60))
            android.util.Log.d("PostRepository", "📝 Creating post...")
            android.util.Log.d("PostRepository", "🌐 URL: $url")
            android.util.Log.d("PostRepository", "📦 Request body: ${json.toString()}")
            
            val requestBuilder = Request.Builder()
                .url(url)
                .post(body)
                .addHeader("Content-Type", "application/json")
                .build()

            android.util.Log.d("PostRepository", "📤 Sending request...")
            val response = client.newCall(requestBuilder).execute()
            val responseBody = response.body?.string() ?: ""

            // Log for debugging
            android.util.Log.d("PostRepository", "📥 Response received")
            android.util.Log.d("PostRepository", "   Status Code: ${response.code}")
            android.util.Log.d("PostRepository", "   Response Body: $responseBody")
            
            if (!response.isSuccessful) {
                android.util.Log.e("PostRepository", "❌ Request failed!")
                android.util.Log.e("PostRepository", "   Status: ${response.code}")
                android.util.Log.e("PostRepository", "   Message: ${response.message}")
                android.util.Log.e("PostRepository", "   Body: $responseBody")
            } else {
                android.util.Log.d("PostRepository", "✅ Request successful!")
            }
            android.util.Log.d("PostRepository", "=".repeat(60))

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")

                if (success) {
                    val postId = jsonResponse.optString("postId", "")
                    val status = jsonResponse.optString("status", "pending")
                    val message = jsonResponse.optString("message", "Post created successfully")
                    Result.success(CreatePostResponse(success = true, postId = postId, status = status, message = message))
                } else {
                    val message = jsonResponse.optString("message", "Failed to create post")
                    Result.success(CreatePostResponse(success = false, message = message))
                }
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.success(CreatePostResponse(success = false, message = errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Get approved posts (paginated)
    suspend fun getPosts(page: Int = 1, limit: Int = 20, userId: String? = null): Result<PostsResponse> = withContext(Dispatchers.IO) {
        try {
            val url = "${getBaseUrl()}/api/posts?page=$page&limit=$limit${if (userId != null) "&userId=$userId" else ""}"
            val request = Request.Builder()
                .url(url)
                .get()
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")

                if (success) {
                    val postsArray = jsonResponse.getJSONArray("posts")
                    val posts = mutableListOf<Post>()
                    
                    for (i in 0 until postsArray.length()) {
                        val postJson = postsArray.getJSONObject(i)
                        val post = parsePostFromJson(postJson)
                        posts.add(post)
                    }

                    val pageNum = jsonResponse.optInt("page", page)
                    val limitNum = jsonResponse.optInt("limit", limit)
                    val hasMore = jsonResponse.optBoolean("hasMore", false)

                    Result.success(PostsResponse(
                        success = true,
                        posts = posts,
                        page = pageNum,
                        limit = limitNum,
                        hasMore = hasMore
                    ))
                } else {
                    val message = jsonResponse.optString("message", "Failed to fetch posts")
                    Result.success(PostsResponse(success = false, message = message))
                }
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.success(PostsResponse(success = false, message = errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Real-time listener for posts - updates instantly without polling
    fun getPostsRealtime(userId: String? = null): Flow<List<Post>> = callbackFlow {
        val postsCollection = firestore.collection("posts")
        
        // Build query: only approved posts, ordered by createdAt descending
        val query = if (userId != null) {
            postsCollection
                .whereEqualTo("status", "approved")
                .whereEqualTo("authorId", userId) // For "My Posts" tab
        } else {
            postsCollection
                .whereEqualTo("status", "approved")
        }
        
        val listenerRegistration = query
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(100)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    android.util.Log.e("PostRepository", "Realtime listener error: ${error.message}", error)
                    trySend(emptyList())
                    return@addSnapshotListener
                }

                if (snapshot != null && !snapshot.isEmpty) {
                    val posts = snapshot.documents.mapNotNull { doc ->
                        try {
                            val data = doc.data ?: return@mapNotNull null
                            val likedBy = (data["likedBy"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                            
                            // Parse timestamps
                            val createdAt = (data["createdAt"] as? com.google.firebase.Timestamp)?.toDate() ?: Date()
                            val updatedAt = (data["updatedAt"] as? com.google.firebase.Timestamp)?.toDate()
                            
                            // Parse arrays
                            val imageUrls = (data["imageUrls"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                            val videoUrls = (data["videoUrls"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                            val videoThumbnailUrls = (data["videoThumbnailUrls"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                            
                            Post(
                                id = doc.id,
                                authorId = data["authorId"] as? String ?: "",
                                authorEmail = data["authorEmail"] as? String ?: "",
                                authorName = data["authorName"] as? String ?: "",
                                content = data["content"] as? String ?: "",
                                imageUrls = imageUrls,
                                videoUrls = videoUrls,
                                videoThumbnailUrls = videoThumbnailUrls,
                                likes = (data["likes"] as? Number)?.toInt() ?: 0,
                                commentsCount = (data["commentsCount"] as? Number)?.toInt() ?: 0,
                                flagsCount = (data["flagsCount"] as? Number)?.toInt() ?: 0,
                                status = data["status"] as? String ?: "pending",
                                moderationReason = data["moderationReason"] as? String ?: "",
                                likedBy = likedBy,
                                isLiked = userId != null && likedBy.contains(userId),
                                createdAt = createdAt,
                                updatedAt = updatedAt
                            )
                        } catch (e: Exception) {
                            android.util.Log.e("PostRepository", "Error parsing post: ${e.message}", e)
                            null
                        }
                    }
                    
                    // Sort all posts by timestamp (most recent first), regardless of edited status
                    // Use updatedAt if available, otherwise use createdAt
                    val sortedPosts = posts.sortedByDescending { post ->
                        post.updatedAt?.time ?: post.createdAt?.time ?: 0
                    }
                    
                    trySend(sortedPosts)
                } else {
                    trySend(emptyList())
                }
            }

        awaitClose {
            listenerRegistration.remove()
        }
    }

    // Like/unlike post
    suspend fun likePost(postId: String, userId: String, userEmail: String, userName: String = ""): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("userId", userId)
                put("userEmail", userEmail)
                if (userName.isNotEmpty()) {
                    put("userName", userName)
                }
            }

            val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val request = Request.Builder()
                .url("${getBaseUrl()}/api/posts/$postId/like")
                .post(body)
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")
                if (success) {
                    val isLiked = jsonResponse.getBoolean("isLiked")
                    Result.success(isLiked)
                } else {
                    Result.failure(Exception(jsonResponse.optString("message", "Failed to like post")))
                }
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Add comment
    suspend fun addComment(postId: String, userId: String, userEmail: String, userName: String, message: String): Result<PostComment> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("userId", userId)
                put("userEmail", userEmail)
                put("userName", userName)
                put("message", message)
            }

            val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val request = Request.Builder()
                .url("${getBaseUrl()}/api/posts/$postId/comment")
                .post(body)
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")
                if (success) {
                    val commentJson = jsonResponse.getJSONObject("comment")
                    val comment = parseCommentFromJson(commentJson)
                    Result.success(comment)
                } else {
                    Result.failure(Exception(jsonResponse.optString("message", "Failed to add comment")))
                }
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Get comments
    suspend fun getComments(postId: String, limit: Int = 50): Result<CommentsResponse> = withContext(Dispatchers.IO) {
        try {
            val url = "${getBaseUrl()}/api/posts/$postId/comments?limit=$limit"
            val request = Request.Builder()
                .url(url)
                .get()
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")
                if (success) {
                    val commentsArray = jsonResponse.getJSONArray("comments")
                    val comments = mutableListOf<PostComment>()
                    
                    for (i in 0 until commentsArray.length()) {
                        val commentJson = commentsArray.getJSONObject(i)
                        val comment = parseCommentFromJson(commentJson)
                        comments.add(comment)
                    }

                    Result.success(CommentsResponse(success = true, comments = comments))
                } else {
                    Result.success(CommentsResponse(success = false, message = jsonResponse.optString("message", "Failed to fetch comments")))
                }
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.success(CommentsResponse(success = false, message = errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Flag/Report post
    suspend fun flagPost(postId: String, userId: String, userEmail: String, reason: ReportReason, otherReason: String = ""): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("userId", userId)
                put("userEmail", userEmail)
                // Convert enum to backend format (snake_case)
                val reasonString = when (reason) {
                    ReportReason.IRRELEVANT_OR_OFF_TOPIC -> "irrelevant_or_off_topic"
                    ReportReason.SPAM_OR_ADVERTISEMENT -> "spam_or_advertisement"
                    ReportReason.HARASSMENT_OR_HATE_SPEECH -> "harassment_or_hate_speech"
                    ReportReason.INAPPROPRIATE_NSFW_CONTENT -> "inappropriate_nsfw_content"
                    ReportReason.VIOLENCE_OR_DANGEROUS_CONTENT -> "violence_or_dangerous_content"
                    ReportReason.MISINFORMATION_ABOUT_SIGN_LANGUAGE -> "misinformation_about_sign_language"
                    ReportReason.IMPERSONATION_OR_FAKE_IDENTITY -> "impersonation_or_fake_identity"
                    ReportReason.HARMFUL_OR_OFFENSIVE_GESTURES -> "harmful_or_offensive_gestures"
                    ReportReason.COPYRIGHT_VIOLATION -> "copyright_violation"
                    ReportReason.OTHER -> "other"
                }
                put("reason", reasonString)
                if (reason == ReportReason.OTHER && otherReason.isNotEmpty()) {
                    put("otherReason", otherReason)
                }
            }

            val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val request = Request.Builder()
                .url("${getBaseUrl()}/api/posts/$postId/flag")
                .post(body)
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")
                Result.success(success)
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Get flagged posts (admin only) - returns posts with flags data
    suspend fun getFlaggedPosts(adminEmail: String): Result<FlaggedPostsResponse> = withContext(Dispatchers.IO) {
        try {
            val url = "${getBaseUrl()}/api/posts/flagged?adminEmail=$adminEmail"
            val request = Request.Builder()
                .url(url)
                .get()
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")
                if (success) {
                    val postsArray = jsonResponse.getJSONArray("posts")
                    val posts = mutableListOf<Post>()
                    val postsWithFlags = mutableMapOf<String, List<Map<String, Any>>>() // postId -> flags
                    
                    for (i in 0 until postsArray.length()) {
                        val postJson = postsArray.getJSONObject(i)
                        val post = parsePostFromJson(postJson)
                        posts.add(post)
                        // Parse flags for this post
                        val flags = parseFlagsFromPostJson(postJson)
                        postsWithFlags[post.id] = flags
                    }

                    Result.success(FlaggedPostsResponse(success = true, posts = posts, postsWithFlags = postsWithFlags))
                } else {
                    Result.success(FlaggedPostsResponse(success = false, message = jsonResponse.optString("message", "Failed to fetch flagged posts")))
                }
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.success(FlaggedPostsResponse(success = false, message = errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    // Helper function to parse flags from post JSON (for admin UI)
    fun parseFlagsFromPostJson(postJson: JSONObject): List<Map<String, Any>> {
        val flagsData = mutableListOf<Map<String, Any>>()
        val flagsArray = postJson.optJSONArray("flags")
        if (flagsArray != null) {
            for (i in 0 until flagsArray.length()) {
                val flagJson = flagsArray.getJSONObject(i)
                val createdAtTimestamp = flagJson.opt("createdAt")
                val createdAtLong: Long = when (createdAtTimestamp) {
                    is Long -> createdAtTimestamp
                    is Number -> createdAtTimestamp.toLong()
                    else -> System.currentTimeMillis()
                }
                flagsData.add(mapOf<String, Any>(
                    "id" to flagJson.optString("id", ""),
                    "userId" to flagJson.optString("userId", ""),
                    "userEmail" to flagJson.optString("userEmail", ""),
                    "reason" to flagJson.optString("reason", ""),
                    "otherReason" to flagJson.optString("otherReason", ""),
                    "createdAt" to createdAtLong
                ))
            }
        }
        return flagsData
    }

    // Moderate post (admin only)
    suspend fun moderatePost(postId: String, adminEmail: String, action: String, reason: String? = null): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("adminEmail", adminEmail)
                put("action", action)
                if (reason != null) put("reason", reason)
            }

            val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val request = Request.Builder()
                .url("${getBaseUrl()}/api/posts/$postId/moderate")
                .post(body)
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")
                Result.success(success)
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Edit post (user's own posts only, with AI moderation)
    suspend fun editPost(
        postId: String,
        userId: String,
        authorEmail: String,
        content: String,
        imageUrls: List<String>,
        videoUrls: List<String>,
        videoThumbnailUrls: List<String>
    ): Result<EditPostResponse> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("userId", userId)
                put("authorEmail", authorEmail)
                put("content", content)
                put("imageUrls", JSONArray(imageUrls))
                put("videoUrls", JSONArray(videoUrls))
                put("videoThumbnailUrls", JSONArray(videoThumbnailUrls))
            }

            val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val request = Request.Builder()
                .url("${getBaseUrl()}/api/posts/$postId/edit")
                .put(body)
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")
                if (success) {
                    val status = jsonResponse.optString("status", "pending")
                    val message = jsonResponse.optString("message", "Post updated successfully")
                    Result.success(EditPostResponse(success = true, status = status, message = message))
                } else {
                    val message = jsonResponse.optString("message", "Failed to edit post")
                    Result.success(EditPostResponse(success = false, message = message))
                }
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Delete post (user's own posts only)
    suspend fun deletePost(postId: String, userId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("${getBaseUrl()}/api/posts/$postId?userId=$userId")
                .delete()
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")
                Result.success(success)
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Edit comment (user's own comments only, with AI moderation)
    suspend fun editComment(
        commentId: String,
        postId: String,
        userId: String,
        userEmail: String,
        message: String
    ): Result<EditCommentResponse> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("userId", userId)
                put("userEmail", userEmail)
                put("message", message)
                put("postId", postId)
            }

            val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val request = Request.Builder()
                .url("${getBaseUrl()}/api/comments/$commentId/edit")
                .put(body)
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")
                if (success) {
                    val commentJson = jsonResponse.getJSONObject("comment")
                    val comment = parseCommentFromJson(commentJson)
                    val message = jsonResponse.optString("message", "Comment updated successfully")
                    Result.success(EditCommentResponse(success = true, comment = comment, message = message))
                } else {
                    val message = jsonResponse.optString("message", "Failed to edit comment")
                    Result.success(EditCommentResponse(success = false, message = message))
                }
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Delete comment (user's own comments only)
    suspend fun deleteComment(commentId: String, postId: String, userId: String): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("${getBaseUrl()}/api/comments/$commentId?userId=$userId&postId=$postId")
                .delete()
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")
                Result.success(success)
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // Helper function to parse Post from JSON
    private fun parsePostFromJson(json: JSONObject): Post {
        val imageUrlsArray = json.optJSONArray("imageUrls") ?: JSONArray()
        val videoUrlsArray = json.optJSONArray("videoUrls") ?: JSONArray()
        val videoThumbnailUrlsArray = json.optJSONArray("videoThumbnailUrls") ?: JSONArray()
        val likedByArray = json.optJSONArray("likedBy") ?: JSONArray()

        val imageUrls = mutableListOf<String>()
        for (i in 0 until imageUrlsArray.length()) {
            imageUrls.add(imageUrlsArray.getString(i))
        }

        val videoUrls = mutableListOf<String>()
        for (i in 0 until videoUrlsArray.length()) {
            videoUrls.add(videoUrlsArray.getString(i))
        }

        val videoThumbnailUrls = mutableListOf<String>()
        for (i in 0 until videoThumbnailUrlsArray.length()) {
            videoThumbnailUrls.add(videoThumbnailUrlsArray.getString(i))
        }

        val likedBy = mutableListOf<String>()
        for (i in 0 until likedByArray.length()) {
            likedBy.add(likedByArray.getString(i))
        }

        // Parse createdAt and updatedAt timestamps
        val createdAt = try {
            val createdAtValue = json.opt("createdAt")
            when {
                createdAtValue is Long -> Date(createdAtValue)
                createdAtValue is String -> {
                    // Try to parse ISO 8601 format or timestamp string
                    try {
                        val timestamp = createdAtValue.toLongOrNull()
                        if (timestamp != null) Date(timestamp) else null
                    } catch (e: Exception) {
                        null
                    }
                }
                createdAtValue is JSONObject -> {
                    // Firestore Timestamp format: {"_seconds": 1234567890, "_nanoseconds": 0}
                    val seconds = createdAtValue.optLong("_seconds", 0)
                    val nanoseconds = createdAtValue.optLong("_nanoseconds", 0)
                    if (seconds > 0) Date(seconds * 1000 + nanoseconds / 1000000) else null
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }

        val updatedAt = try {
            val updatedAtValue = json.opt("updatedAt")
            when {
                updatedAtValue is Long -> Date(updatedAtValue)
                updatedAtValue is String -> {
                    // Try to parse ISO 8601 format or timestamp string
                    try {
                        val timestamp = updatedAtValue.toLongOrNull()
                        if (timestamp != null) Date(timestamp) else null
                    } catch (e: Exception) {
                        null
                    }
                }
                updatedAtValue is JSONObject -> {
                    // Firestore Timestamp format: {"_seconds": 1234567890, "_nanoseconds": 0}
                    val seconds = updatedAtValue.optLong("_seconds", 0)
                    val nanoseconds = updatedAtValue.optLong("_nanoseconds", 0)
                    if (seconds > 0) Date(seconds * 1000 + nanoseconds / 1000000) else null
                }
                else -> null
            }
        } catch (e: Exception) {
            null
        }

        // Parse moderationDetails
        val moderationDetails = try {
            val detailsJson = json.optJSONObject("moderationDetails")
            if (detailsJson != null) {
                val detailsMap = mutableMapOf<String, Any>()
                
                // Parse textModeration
                val textMod = detailsJson.optJSONObject("textModeration")
                if (textMod != null) {
                    detailsMap["textModeration"] = mapOf(
                        "isApproved" to textMod.optBoolean("isApproved", false),
                        "isRejected" to textMod.optBoolean("isRejected", false),
                        "isFlagged" to textMod.optBoolean("isFlagged", false),
                        "reason" to textMod.optString("reason", ""),
                        "confidence" to textMod.optDouble("confidence", 0.0)
                    )
                }
                
                // Parse imageModeration array
                val imageModArray = detailsJson.optJSONArray("imageModeration")
                if (imageModArray != null) {
                    val imageModList = mutableListOf<Map<String, Any>>()
                    for (i in 0 until imageModArray.length()) {
                        val imgMod = imageModArray.getJSONObject(i)
                        imageModList.add(mapOf(
                            "isApproved" to imgMod.optBoolean("isApproved", false),
                            "isRejected" to imgMod.optBoolean("isRejected", false),
                            "isFlagged" to imgMod.optBoolean("isFlagged", false),
                            "reason" to imgMod.optString("reason", "")
                        ))
                    }
                    detailsMap["imageModeration"] = imageModList
                }
                
                // Parse videoModeration array
                val videoModArray = detailsJson.optJSONArray("videoModeration")
                if (videoModArray != null) {
                    val videoModList = mutableListOf<Map<String, Any>>()
                    for (i in 0 until videoModArray.length()) {
                        val vidMod = videoModArray.getJSONObject(i)
                        videoModList.add(mapOf(
                            "isApproved" to vidMod.optBoolean("isApproved", false),
                            "isRejected" to vidMod.optBoolean("isRejected", false),
                            "isFlagged" to vidMod.optBoolean("isFlagged", false),
                            "reason" to vidMod.optString("reason", "")
                        ))
                    }
                    detailsMap["videoModeration"] = videoModList
                }
                
                detailsMap
            } else {
                null
            }
        } catch (e: Exception) {
            null
        }

        return Post(
            id = json.optString("id", ""),
            authorId = json.optString("authorId", ""),
            authorEmail = json.optString("authorEmail", ""),
            authorName = json.optString("authorName", ""),
            content = json.optString("content", ""),
            imageUrls = imageUrls,
            videoUrls = videoUrls,
            videoThumbnailUrls = videoThumbnailUrls,
            likes = json.optInt("likes", 0),
            commentsCount = json.optInt("commentsCount", 0),
            flagsCount = json.optInt("flagsCount", 0),
            status = json.optString("status", "pending"),
            moderationReason = json.optString("moderationReason", ""),
            moderationDetails = moderationDetails,
            likedBy = likedBy,
            isLiked = json.optBoolean("isLiked", false),
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    // Helper function to parse PostComment from JSON
    private fun parseCommentFromJson(json: JSONObject): PostComment {
        val likedByArray = json.optJSONArray("likedBy") ?: JSONArray()
        val likedBy = mutableListOf<String>()
        for (i in 0 until likedByArray.length()) {
            likedBy.add(likedByArray.getString(i))
        }
        
        // Parse nested replies (Facebook-style structure)
        val replies = mutableListOf<PostComment>()
        val repliesArray = json.optJSONArray("replies")
        if (repliesArray != null) {
            for (i in 0 until repliesArray.length()) {
                val replyJson = repliesArray.getJSONObject(i)
                val reply = parseCommentFromJson(replyJson) // Recursive parsing
                replies.add(reply)
            }
        }
        
        // Parse createdAt and updatedAt timestamps
        val createdAtJson = json.opt("createdAt")
        val createdAt = when (createdAtJson) {
            is Long -> Date(createdAtJson)
            is Number -> Date(createdAtJson.toLong())
            is String -> try { Date(createdAtJson.toLong()) } catch (e: Exception) { null }
            is JSONObject -> {
                val seconds = createdAtJson.optLong("_seconds")
                if (seconds > 0) Date(seconds * 1000) else null
            }
            else -> null
        }
        
        val updatedAtJson = json.opt("updatedAt")
        val updatedAt = when (updatedAtJson) {
            is Long -> Date(updatedAtJson)
            is Number -> Date(updatedAtJson.toLong())
            is String -> try { Date(updatedAtJson.toLong()) } catch (e: Exception) { null }
            is JSONObject -> {
                val seconds = updatedAtJson.optLong("_seconds")
                if (seconds > 0) Date(seconds * 1000) else null
            }
            else -> null
        }
        
        return PostComment(
            id = json.optString("id", ""),
            postId = json.optString("postId", ""),
            userId = json.optString("userId", ""),
            userEmail = json.optString("userEmail", ""),
            userName = json.optString("userName", ""),
            message = json.optString("message", ""),
            likes = json.optInt("likes", 0),
            likedBy = likedBy,
            isLiked = json.optBoolean("isLiked", false),
            status = json.optString("status", "approved"),
            moderationReason = json.optString("moderationReason", ""),
            parentCommentId = if (json.has("parentCommentId") && !json.isNull("parentCommentId")) json.optString("parentCommentId") else null,
            replies = replies, // Nested replies (Facebook-style)
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }
    
    // Like comment
    suspend fun likeComment(commentId: String, postId: String, userId: String, userEmail: String, userName: String = ""): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("userId", userId)
                put("userEmail", userEmail)
                if (userName.isNotEmpty()) {
                    put("userName", userName)
                }
            }

            val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val request = Request.Builder()
                .url("${getBaseUrl()}/api/comments/$commentId/like?postId=$postId")
                .post(body)
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")
                Result.success(success)
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    
    // Reply to comment
    suspend fun replyToComment(commentId: String, postId: String, userId: String, userEmail: String, userName: String, message: String): Result<PostComment> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("userId", userId)
                put("userEmail", userEmail)
                put("userName", userName)
                put("message", message)
            }

            val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val request = Request.Builder()
                .url("${getBaseUrl()}/api/comments/$commentId/reply?postId=$postId")
                .post(body)
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")
                if (success) {
                    val commentJson = jsonResponse.getJSONObject("comment")
                    val comment = parseCommentFromJson(commentJson)
                    Result.success(comment)
                } else {
                    Result.failure(Exception(jsonResponse.optString("message", "Failed to reply to comment")))
                }
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.failure(Exception(errorMessage))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}