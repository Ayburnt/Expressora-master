@file:OptIn(UnstableApi::class)

package com.example.expressora.dashboard.admin.communityspacemanagement

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import com.example.expressora.auth.LoginActivity
import com.example.expressora.utils.RoleValidationUtil
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.DismissDirection
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.SwipeToDismiss
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.ModeComment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.rememberDismissState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.expressora.R
import com.example.expressora.components.admin_bottom_nav.BottomNav2
import com.example.expressora.components.admin_top_nav2.TopTabNav_2
import com.example.expressora.components.top_nav.TopNav
import com.example.expressora.components.top_nav.rememberNotificationCount
import com.example.expressora.backend.PostRepository
import com.example.expressora.backend.FlaggedPostsResponse
import com.example.expressora.backend.CreatePostRequest
import com.example.expressora.models.Post as BackendPost
import com.example.expressora.dashboard.admin.analytics.AnalyticsDashboardActivity
import com.example.expressora.dashboard.admin.learningmanagement.LearningManagementActivity
import com.example.expressora.dashboard.admin.notification.NotificationActivity
import com.example.expressora.dashboard.admin.quizmanagement.QuizManagementActivity
import com.example.expressora.dashboard.admin.settings.AdminSettingsActivity
import com.example.expressora.ui.theme.InterFontFamily
import com.google.accompanist.swiperefresh.SwipeRefresh
import com.google.accompanist.swiperefresh.rememberSwipeRefreshState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

sealed class TempMedia {
    data class Image(val uri: Uri) : TempMedia()
    data class Video(val uri: Uri) : TempMedia()
}

data class Comment(
    val id: Int,
    val author: String,
    val avatarRes: Int = R.drawable.profile,
    val profileUrl: String = "",
    val firstName: String = "",
    val message: String,
    val timestamp: Long = System.currentTimeMillis(),
    var edited: Boolean = false,
    val userId: String = "",
    val backendCommentId: String = "" // Store backend String ID for API calls
)

data class Post(
    val id: Int,
    val author: String,
    val avatarRes: Int,
    val profileUrl: String = "",
    val firstName: String = "",
    val content: String,
    val imageUris: List<Uri> = emptyList(),
    val videoUris: List<Uri> = emptyList(),
    val videoThumbnailUrls: List<String> = emptyList(), // Base64 thumbnails for videos
    var likes: Int = 0,
    var comments: MutableList<Comment> = mutableListOf(),
    var commentsCount: Int = 0,
    var isLiked: Boolean = false,
    var showComments: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(), // Display timestamp (updatedAt if edited, createdAt if not)
    var edited: Boolean = false,
    val updatedAt: Long? = null, // Store updatedAt for sorting edited posts correctly
    // For flagged posts
    val backendPostId: String = "", // Store backend ID for API calls
    val authorId: String = "", // Store author user ID
    val status: String = "pending", // "approved", "pending", "rejected"
    val moderationReason: String = "",
    val moderationDetails: Map<String, Any>? = null, // Moderation details from Firebase
    val flags: List<Map<String, Any>> = emptyList() // Flag details from backend
)

fun getVideoFrame(context: Context, uri: Uri): Bitmap? {
    return try {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(context, uri)
        val bitmap = retriever.getFrameAtTime(1_000_000)
        retriever.release()
        bitmap
    } catch (e: Exception) {
        null
    }
}

fun getVideoThumbnail(uri: Uri, context: Context): Bitmap? {
    return try {
        val uriString = uri.toString()
        // MediaMetadataRetriever doesn't work well with network URIs
        // For network URIs, return null and let the UI show a placeholder
        if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
            android.util.Log.d("getVideoThumbnail", "Network URI detected, skipping thumbnail generation")
            return null
        }
        
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(context, uri)
        val thumbnail = retriever.frameAtTime
        retriever.release()
        thumbnail
    } catch (e: Exception) {
        android.util.Log.e("getVideoThumbnail", "Error getting video thumbnail: ${e.message}", e)
        null
    }
}

fun getTimeAgo(time: Long): String {
    val now = System.currentTimeMillis()
    val diff = now - time
    val minutes = TimeUnit.MILLISECONDS.toMinutes(diff)
    val hours = TimeUnit.MILLISECONDS.toHours(diff)
    val days = TimeUnit.MILLISECONDS.toDays(diff)

    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "$minutes min ago"
        hours < 24 -> "$hours hr ago"
        else -> "$days day${if (days > 1) "s" else ""} ago"
    }
}

// Reusable Avatar Component (like user CommunitySpace)
@Composable
fun CommunityAvatar(
    profileUrl: String,
    firstName: String,
    size: Dp = 40.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when {
            // Priority 1: Show profile picture from base64 data URI
            profileUrl.isNotEmpty() && profileUrl.startsWith("data:image") -> {
                val bitmap = remember(profileUrl) {
                    try {
                        val base64String = profileUrl.substringAfter(",")
                        if (base64String.isNotEmpty()) {
                            val imageBytes = Base64.decode(base64String, Base64.NO_WRAP)
                            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                        } else null
                    } catch (e: Exception) {
                        null
                    }
                }
                
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Profile Image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val fontSize = when (size) {
                        24.dp -> 10.sp
                        28.dp -> 12.sp
                        32.dp -> 14.sp
                        40.dp -> 18.sp
                        else -> 16.sp
                    }
                    AestheticProfilePlaceholder(firstName = firstName, drawableRes = R.drawable.profile, fontSize = fontSize)
                }
            }
            // Priority 2: Show profile picture from URL (http/https)
            profileUrl.isNotEmpty() && (profileUrl.startsWith("http://") || profileUrl.startsWith("https://")) -> {
                AsyncImage(
                    model = profileUrl,
                    contentDescription = "Profile Image",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    error = painterResource(id = R.drawable.profile),
                    placeholder = painterResource(id = R.drawable.profile),
                    onError = {
                        // Fallback to placeholder on error
                    }
                )
            }
            // Priority 3: Show profile picture from local URI
            profileUrl.isNotEmpty() -> {
                val parsedUri = runCatching { Uri.parse(profileUrl) }.getOrNull()
                if (parsedUri != null && (parsedUri.scheme == "content" || parsedUri.scheme == "file")) {
                    AsyncImage(
                        model = parsedUri,
                        contentDescription = "Profile Image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        error = painterResource(id = R.drawable.profile),
                        placeholder = painterResource(id = R.drawable.profile)
                    )
                } else {
                    val fontSize = when (size) {
                        24.dp -> 10.sp
                        28.dp -> 12.sp
                        32.dp -> 14.sp
                        40.dp -> 18.sp
                        else -> 16.sp
                    }
                    AestheticProfilePlaceholder(firstName = firstName, drawableRes = R.drawable.profile, fontSize = fontSize)
                }
            }
            // Priority 4: Show placeholder (first letter or default)
            else -> {
                val fontSize = when (size) {
                    24.dp -> 10.sp
                    28.dp -> 12.sp
                    32.dp -> 14.sp
                    40.dp -> 18.sp
                    else -> 16.sp
                }
                AestheticProfilePlaceholder(firstName = firstName, drawableRes = R.drawable.profile, fontSize = fontSize)
            }
        }
    }
}

@Composable
fun AestheticProfilePlaceholder(firstName: String, drawableRes: Int, fontSize: androidx.compose.ui.unit.TextUnit = 16.sp) {
    val initial = firstName.firstOrNull()?.uppercaseChar()?.toString() ?: ""
    
    if (firstName.isEmpty()) {
        Image(
            painter = painterResource(id = drawableRes),
            contentDescription = "Default Profile",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.linearGradient(
                        colorStops = arrayOf(
                            0.0f to Color(0xFFF5F5F5), 1.0f to Color(0xFFBEBEBE)
                        )
                    ), shape = CircleShape
                ), contentAlignment = Alignment.Center
        ) {
            Text(
                text = initial,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                textAlign = TextAlign.Center,
                fontFamily = InterFontFamily
            )
        }
    }
}

private fun nextPostId(posts: List<Post>): Int = (posts.maxOfOrNull { it.id } ?: 0) + 1
private fun nextCommentId(post: Post): Int = (post.comments.maxOfOrNull { it.id } ?: 0) + 1

// Helper function to validate user exists in Firestore with correct role
fun ComponentActivity.validateUserAndRole(requiredRole: String, callback: (Boolean) -> Unit) {
    val sharedPref = getSharedPreferences("user_session", Context.MODE_PRIVATE)
    val userEmail = sharedPref.getString("user_email", null)
    
    if (userEmail == null) {
        callback(false)
        return
    }
    
    val firestore = FirebaseFirestore.getInstance()
    firestore.collection("users")
        .whereEqualTo("email", userEmail)
        .whereEqualTo("role", requiredRole)
        .get()
        .addOnSuccessListener { snapshot ->
            callback(!snapshot.isEmpty)
        }
        .addOnFailureListener {
            callback(false)
        }
}

// Helper function to perform logout
fun performLogout(context: Context) {
    FirebaseAuth.getInstance().signOut()
    FirebaseFirestore.getInstance().clearPersistence()

    val sharedPref = context.getSharedPreferences("user_session", Context.MODE_PRIVATE)
    with(sharedPref.edit()) {
        clear()
        apply()
    }

    val intent = Intent(context, LoginActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
    }
    context.startActivity(intent)
}

class CommunitySpaceManagementActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Get postId, commentId, and notificationType from Intent (from notification click)
        val postId = intent.getStringExtra("postId")
        val commentId = intent.getStringExtra("commentId")
        val notificationType = intent.getStringExtra("notificationType") // Get notification type to detect flagged posts
        
        // Validate role before showing screen - redirect to login if not admin role
        RoleValidationUtil.validateRoleAndRedirect(this, "admin") { isValid ->
            if (!isValid) {
                return@validateRoleAndRedirect // Will redirect to login
            }
            
            // Show screen only if role is valid
            setContent {
            val customSelectionColors = TextSelectionColors(
                handleColor = Color(0xFFFACC15),
                backgroundColor = Color(0x33FACC15)
            )

            CompositionLocalProvider(LocalTextSelectionColors provides customSelectionColors) {
                CommunitySpaceManagementScreen(
                    targetPostId = postId, 
                    targetCommentId = commentId,
                    notificationType = notificationType
                )
            }
            } // Close setContent
        } // Close validateRoleAndRedirect lambda
    } // Close onCreate
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterialApi::class)
@Composable
fun CommunitySpaceManagementScreen(
    targetPostId: String? = null, 
    targetCommentId: String? = null,
    notificationType: String? = null // Notification type to detect flagged posts
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sharedPref = remember { context.getSharedPreferences("user_session", Context.MODE_PRIVATE) }
    val userEmail = remember { sharedPref.getString("user_email", "") ?: "" }
    val userRole = remember { sharedPref.getString("user_role", "admin") ?: "admin" }
    
    // Track highlighted post/comment for notification navigation
    var highlightedPostId by remember { mutableStateOf<String?>(null) }
    var highlightedCommentId by remember { mutableStateOf<String?>(null) }
    
    // Get userId from Firestore using email
    var userId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(userEmail) {
        if (userEmail.isNotEmpty()) {
            try {
                val firestore = FirebaseFirestore.getInstance()
                val userQuery = firestore.collection("users")
                    .whereEqualTo("email", userEmail)
                    .limit(1)
                    .get()
                    .await()
                
                if (!userQuery.isEmpty) {
                    userId = userQuery.documents.firstOrNull()?.id
                }
            } catch (e: Exception) {
                android.util.Log.e("CommunitySpaceManagement", "Error fetching userId", e)
            }
        }
    }
    
    // Dynamic notification count from Firebase
    val notificationCount = rememberNotificationCount(userEmail, userRole)
    
    val postRepository = remember { PostRepository() }
    var isLoadingPosts by remember { mutableStateOf(true) }

    val currentUserName = remember { "Hyein Lee" }
    val bgColor = Color(0xFFF8F8F8)
    val subtitleColor = Color(0xFF666666)
    val tempMedia = remember { mutableStateListOf<TempMedia>() }

    var posts by remember {
        mutableStateOf(listOf<Post>())
    }
    
    // Separate state for my posts (admin's own posts)
    var myPosts by remember {
        mutableStateOf(listOf<Post>())
    }
    var isLoadingMyPosts by remember { mutableStateOf(true) }
    
    // Separate state for flagged posts
    var flaggedPosts by remember {
        mutableStateOf(listOf<Post>())
    }
    var isLoadingFlaggedPosts by remember { mutableStateOf(true) }
    
    // Store flag details for each post
    var postsWithFlags by remember {
        mutableStateOf<Map<String, List<Map<String, Any>>>>(emptyMap())
    }
    
    // Dialog states
    var showFlagDetailsDialog by remember { mutableStateOf(false) }
    var selectedPostForDetails by remember { mutableStateOf<Post?>(null) }
    var showModerateDialog by remember { mutableStateOf(false) }
    var selectedPostForModeration by remember { mutableStateOf<Post?>(null) }
    var showApproveConfirmDialog by remember { mutableStateOf(false) }
    var showRejectConfirmDialog by remember { mutableStateOf(false) }
    var postToApprove by remember { mutableStateOf<Post?>(null) }
    var postToReject by remember { mutableStateOf<Post?>(null) }

    var searchQuery by remember { mutableStateOf("") }
    var isRefreshing by remember { mutableStateOf(false) }
    val swipeRefreshState = rememberSwipeRefreshState(isRefreshing)
    val listState = rememberLazyListState()
    
    // Tab state: 0 = All Posts, 1 = My Posts, 2 = Flagged Posts
    var selectedTabIndex by remember { mutableStateOf(0) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var newPostText by remember { mutableStateOf("") }
    var previewImageUri by remember { mutableStateOf<Uri?>(null) }
    var previewVideoUri by remember { mutableStateOf<Uri?>(null) }
    var isCreatingPost by remember { mutableStateOf(false) }
    var isEditingPost by remember { mutableStateOf(false) }
    var isEditingComment by remember { mutableStateOf(false) }
    
    // Loading states for interactions
    var isLikingPost by remember { mutableStateOf<String?>(null) } // Post ID being liked
    var isAddingComment by remember { mutableStateOf<String?>(null) } // Post ID being commented on

    val imagePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let { tempMedia.add(TempMedia.Image(it)) }
        }
    val videoPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            uri?.let { tempMedia.add(TempMedia.Video(it)) }
        }

    var editingPost by remember { mutableStateOf<Post?>(null) }
    var editingPostMedia by remember { mutableStateOf(listOf<TempMedia>()) }
    var showEditPostDialog by remember { mutableStateOf(false) }

    var editingCommentPair by remember { mutableStateOf<Pair<Post, Comment>?>(null) }
    var showEditCommentDialog by remember { mutableStateOf(false) }

    var showDeletePostId by remember { mutableStateOf<Int?>(null) }
    var showDeleteCommentPair by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    var fabOffsetX by rememberSaveable { mutableStateOf(0f) }
    var fabOffsetY by rememberSaveable { mutableStateOf(0f) }

    // Helper functions to fetch user profile data from Firestore (defined early for forward reference)
    suspend fun getProfileUrlFromId(userId: String): String {
        return try {
            val firestore = FirebaseFirestore.getInstance()
            val userDoc = firestore.collection("users").document(userId).get().await()
            if (userDoc.exists()) {
                // Check both "profile" and "profilePicture" fields (like user side)
                userDoc.getString("profile") ?: userDoc.getString("profilePicture") ?: ""
            } else {
                ""
            }
        } catch (e: Exception) {
            android.util.Log.e("CommunitySpaceManagement", "Error fetching profile URL for $userId", e)
            ""
        }
    }
    
    suspend fun getUserNameFromId(userId: String): String {
        return try {
            val firestore = FirebaseFirestore.getInstance()
            val userDoc = firestore.collection("users").document(userId).get().await()
            if (userDoc.exists()) {
                val firstName = userDoc.getString("firstName") ?: ""
                val lastName = userDoc.getString("lastName") ?: ""
                if (firstName.isNotEmpty() || lastName.isNotEmpty()) {
                    "$firstName $lastName".trim()
                } else {
                    userDoc.getString("email")?.substringBefore("@") ?: "User"
                }
            } else {
                "User"
            }
        } catch (e: Exception) {
            android.util.Log.e("CommunitySpaceManagement", "Error fetching user name for $userId", e)
            "User"
        }
    }
    
    suspend fun getFirstNameFromId(userId: String): String {
        return try {
            val firestore = FirebaseFirestore.getInstance()
            val userDoc = firestore.collection("users").document(userId).get().await()
            if (userDoc.exists()) {
                userDoc.getString("firstName") ?: ""
            } else {
                ""
            }
        } catch (e: Exception) {
            android.util.Log.e("CommunitySpaceManagement", "Error fetching first name for $userId", e)
            ""
        }
    }

    // Load comments for a post (defined early for forward reference)
    fun loadCommentsForPost(
        repo: PostRepository,
        postId: String,
        onLoaded: (List<Comment>) -> Unit
    ) {
        scope.launch {
            Log.d("CommunitySpaceManagement", "Loading comments for post: $postId")
            val result = repo.getComments(postId)
            when {
                result.isSuccess -> {
                    val response = result.getOrNull()
                    if (response != null && response.success) {
                        Log.d("CommunitySpaceManagement", "Comments loaded successfully - total: ${response.comments.size}")
                        // Convert PostComment to admin Comment with profile data (async)
                        val commentsList = response.comments.toList()
                        val convertedComments = commentsList.map { comment ->
                            async {
                                // Fetch profile data from Firestore
                                val profileUrl = getProfileUrlFromId(comment.userId)
                                val authorNameFromFirestore = getUserNameFromId(comment.userId)
                                val firstName = getFirstNameFromId(comment.userId)
                                
                                // Check if comment has been TRULY edited by owner (not from like)
                                // Threshold: at least 2 seconds difference to avoid false positives
                                val isEdited = if (comment.updatedAt != null && comment.createdAt != null) {
                                    val updatedTime = comment.updatedAt!!.time
                                    val createdTime = comment.createdAt!!.time
                                    val timeDifference = updatedTime - createdTime
                                    // Only consider edited if difference is at least 2 seconds
                                    timeDifference >= 2000 // 2 seconds threshold
                                } else {
                                    false
                                }
                                
                                // Use updatedAt timestamp if comment was edited (edit time), otherwise use createdAt (creation time)
                                // Edited comments show edit time, non-edited comments show creation time
                                val timestamp = if (isEdited && comment.updatedAt != null) {
                                    comment.updatedAt!!.time // Edit time for edited comments
                                } else {
                                    comment.createdAt?.time ?: System.currentTimeMillis() // Creation time for non-edited comments
                                }
                                
                                Comment(
                                    id = kotlin.math.abs(comment.id.hashCode()), // Convert String ID to Int
                                    author = authorNameFromFirestore.ifEmpty { comment.userEmail.substringBefore("@") },
                                    avatarRes = R.drawable.profile,
                                    profileUrl = profileUrl,
                                    firstName = firstName,
                                    message = comment.message,
                                    timestamp = timestamp,
                                    edited = isEdited,
                                    userId = comment.userId,
                                    backendCommentId = comment.id // Store backend String ID
                                )
                            }
                        }.awaitAll()
                        
                        Log.d("CommunitySpaceManagement", "Converted ${convertedComments.size} comments")
                        onLoaded(convertedComments)
                    } else {
                        Log.w("CommunitySpaceManagement", "Failed to load comments - response was null or not successful")
                    }
                }
                result.isFailure -> {
                    val exception = result.exceptionOrNull()
                    Log.e(
                        "CommunitySpaceManagement",
                        "Error loading comments: ${exception?.message ?: "Unknown error"}"
                    )
                }
            }
        }
    }
    
    // Define refreshPosts as a lambda that will be initialized after load functions
    var refreshPosts: () -> Unit = {}

    fun deletePost(postId: Int) {
        // Find the post to get backendPostId
        val postToDelete = when (selectedTabIndex) {
            0 -> posts.find { it.id == postId }
            1 -> myPosts.find { it.id == postId }
            2 -> flaggedPosts.find { it.id == postId }
            else -> null
        }
        
        if (postToDelete == null || postToDelete.backendPostId.isEmpty()) {
            Toast.makeText(context, "Post not found", Toast.LENGTH_SHORT).show()
            return
        }
        
        userId?.let { uid ->
            scope.launch {
                val result = postRepository.deletePost(postToDelete.backendPostId, uid)
                when {
                    result.isSuccess -> {
                        val success = result.getOrNull() ?: false
                        if (success) {
                            // Remove from UI
                            when (selectedTabIndex) {
                                0 -> posts = posts.filter { it.id != postId }
                                1 -> myPosts = myPosts.filter { it.id != postId }
                                2 -> flaggedPosts = flaggedPosts.filter { it.id != postId }
                            }
                            Toast.makeText(context, "Post deleted", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Failed to delete post", Toast.LENGTH_SHORT).show()
                        }
                    }
                    result.isFailure -> {
                        val exception = result.exceptionOrNull()
                        Toast.makeText(context, "Error: ${exception?.message ?: "Unknown error"}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } ?: Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
    }

    fun editPost(postId: Int, newContent: String, newMedia: List<TempMedia>) {
        android.util.Log.d("CommunitySpaceManagement", "=".repeat(70))
        android.util.Log.d("CommunitySpaceManagement", "📝 EDIT POST REQUEST - ADMIN SIDE")
        android.util.Log.d("CommunitySpaceManagement", "=".repeat(70))
        android.util.Log.d("CommunitySpaceManagement", "Post ID (local): $postId")
        android.util.Log.d("CommunitySpaceManagement", "Content length: ${newContent.length}")
        android.util.Log.d("CommunitySpaceManagement", "Media count: ${newMedia.size}")
        android.util.Log.d("CommunitySpaceManagement", "Selected tab: $selectedTabIndex")
        
        // Find the post to get backendPostId
        val postToEdit = when (selectedTabIndex) {
            0 -> posts.find { it.id == postId }
            1 -> myPosts.find { it.id == postId }
            2 -> flaggedPosts.find { it.id == postId }
            else -> null
        }
        
        if (postToEdit == null || postToEdit.backendPostId.isEmpty()) {
            android.util.Log.e("CommunitySpaceManagement", "❌ Post not found or backendPostId is empty")
            android.util.Log.e("CommunitySpaceManagement", "   Post found: ${postToEdit != null}")
            android.util.Log.e("CommunitySpaceManagement", "   Backend Post ID: ${postToEdit?.backendPostId ?: "null"}")
            Toast.makeText(context, "Post not found", Toast.LENGTH_SHORT).show()
            isEditingPost = false
            return
        }
        
        android.util.Log.d("CommunitySpaceManagement", "✅ Post found")
        android.util.Log.d("CommunitySpaceManagement", "   Backend Post ID: ${postToEdit.backendPostId}")
        android.util.Log.d("CommunitySpaceManagement", "   User ID: $userId")
        android.util.Log.d("CommunitySpaceManagement", "   User Email: $userEmail")
        
        userId?.let { uid ->
            scope.launch {
                isEditingPost = true
                try {
                    android.util.Log.d("CommunitySpaceManagement", "🔄 Processing media files...")
                    // Upload media files
                    val imageUrls = mutableListOf<String>()
                    val videoUrls = mutableListOf<String>()
                    val videoThumbnailUrls = mutableListOf<String>()
                    
                    for (media in newMedia) {
                        when (media) {
                            is TempMedia.Image -> {
                                val uriString = media.uri.toString()
                                
                                // Check if image is already a base64 data URI or network URL - preserve as-is
                                if (uriString.startsWith("data:image") || 
                                    uriString.startsWith("http://") || 
                                    uriString.startsWith("https://")) {
                                    // Already processed - use as-is
                                    imageUrls.add(uriString)
                                    android.util.Log.d("CommunitySpaceManagement", "✅ Preserved existing image URI (base64/network)")
                                } else {
                                    // New image - convert to base64
                                    val imageResult = postRepository.convertImageToBase64(context, media.uri)
                                    when {
                                        imageResult.isSuccess -> {
                                            val dataUri = imageResult.getOrNull()
                                            if (dataUri != null) {
                                                imageUrls.add(dataUri)
                                            } else {
                                                Toast.makeText(context, "Failed to process image", Toast.LENGTH_SHORT).show()
                                                isEditingPost = false
                                                return@launch
                                            }
                                        }
                                        imageResult.isFailure -> {
                                            val exception = imageResult.exceptionOrNull()
                                            Toast.makeText(context, "Failed to process image: ${exception?.message ?: "Unknown error"}", Toast.LENGTH_SHORT).show()
                                            isEditingPost = false
                                            return@launch
                                        }
                                    }
                                }
                            }
                            is TempMedia.Video -> {
                                val uriString = media.uri.toString()
                                
                                // Check if video is already a network URL or cached file - preserve as-is
                                if (uriString.startsWith("http://") || 
                                    uriString.startsWith("https://") ||
                                    uriString.startsWith("file://") ||
                                    uriString.startsWith("content://")) {
                                    // Already processed - use as-is, but still need thumbnail
                                    videoUrls.add(uriString)
                                    
                                    // Try to get existing thumbnail from post if available
                                    // Otherwise generate new thumbnail
                                    val thumbnailResult = postRepository.convertVideoToBase64(context, media.uri)
                                    when {
                                        thumbnailResult.isSuccess -> {
                                            val thumbnailDataUri = thumbnailResult.getOrNull()
                                            if (thumbnailDataUri != null) {
                                                videoThumbnailUrls.add(thumbnailDataUri)
                                            }
                                        }
                                        thumbnailResult.isFailure -> {
                                            // Continue even if thumbnail generation fails
                                            android.util.Log.w("CommunitySpaceManagement", "Failed to generate video thumbnail: ${thumbnailResult.exceptionOrNull()?.message}")
                                        }
                                    }
                                    android.util.Log.d("CommunitySpaceManagement", "✅ Preserved existing video URI")
                                } else {
                                    // New video - copy to cache and process
                                    val videoUriToUse = postRepository.copyVideoToCache(context, media.uri)
                                        .getOrElse {
                                            try {
                                                context.contentResolver.takePersistableUriPermission(
                                                    media.uri,
                                                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                )
                                                media.uri
                                            } catch (e: Exception) {
                                                media.uri
                                            }
                                        }
                                    
                                    val thumbnailResult = postRepository.convertVideoToBase64(context, videoUriToUse)
                                    when {
                                        thumbnailResult.isSuccess -> {
                                            val thumbnailDataUri = thumbnailResult.getOrNull()
                                            if (thumbnailDataUri != null) {
                                                videoThumbnailUrls.add(thumbnailDataUri)
                                            }
                                        }
                                        thumbnailResult.isFailure -> {
                                            android.util.Log.w("CommunitySpaceManagement", "Failed to generate video thumbnail: ${thumbnailResult.exceptionOrNull()?.message}")
                                        }
                                    }
                                    videoUrls.add(postRepository.getVideoUriAsString(videoUriToUse))
                                }
                            }
                        }
                    }
                    
                    android.util.Log.d("CommunitySpaceManagement", "✅ Media processing complete")
                    android.util.Log.d("CommunitySpaceManagement", "   Image URLs: ${imageUrls.size}")
                    android.util.Log.d("CommunitySpaceManagement", "   Video URLs: ${videoUrls.size}")
                    android.util.Log.d("CommunitySpaceManagement", "   Video Thumbnail URLs: ${videoThumbnailUrls.size}")
                    android.util.Log.d("CommunitySpaceManagement", "🔄 Calling editPost API...")
                    
                    // Edit post via API with AI moderation and retry logic
                    var result = postRepository.editPost(
                        postId = postToEdit.backendPostId,
                        userId = uid,
                        authorEmail = userEmail,
                        content = newContent,
                        imageUrls = imageUrls,
                        videoUrls = videoUrls,
                        videoThumbnailUrls = videoThumbnailUrls
                    )
                    
                    var retryCount = 0
                    val maxRetries = 2
                    
                    // Retry logic for network errors
                    while (result.isFailure && retryCount < maxRetries) {
                        val exception = result.exceptionOrNull()
                        val errorMessage = exception?.message?.lowercase() ?: ""
                        
                        // Only retry for network-related errors
                        if (errorMessage.contains("network") || 
                            errorMessage.contains("timeout") || 
                            errorMessage.contains("connection") ||
                            errorMessage.contains("unable to resolve") ||
                            errorMessage.contains("failed to connect")) {
                            retryCount++
                            android.util.Log.w("CommunitySpaceManagement", "⚠️ Network error, retrying edit ($retryCount/$maxRetries)...")
                            android.util.Log.w("CommunitySpaceManagement", "   Error: ${exception?.message}")
                            kotlinx.coroutines.delay(1000L * retryCount) // Exponential backoff
                            result = postRepository.editPost(
                                postId = postToEdit.backendPostId,
                                userId = uid,
                                authorEmail = userEmail,
                                content = newContent,
                                imageUrls = imageUrls,
                                videoUrls = videoUrls,
                                videoThumbnailUrls = videoThumbnailUrls
                            )
                        } else {
                            break // Don't retry for non-network errors
                        }
                    }
                    
                    when {
                        result.isSuccess -> {
                            val response = result.getOrNull()
                            android.util.Log.d("CommunitySpaceManagement", "✅ API call successful")
                            android.util.Log.d("CommunitySpaceManagement", "   Response success: ${response?.success}")
                            android.util.Log.d("CommunitySpaceManagement", "   Response status: ${response?.status}")
                            android.util.Log.d("CommunitySpaceManagement", "   Response message: ${response?.message}")
                            
                            if (response != null && response.success) {
                                isEditingPost = false
                                showEditPostDialog = false
                                editingPost = null
                                editingPostMedia = emptyList()
                                
                                // Reload posts to get updated status
                                refreshPosts()
                                
                                android.util.Log.d("CommunitySpaceManagement", "✅ Post edit completed successfully")
                                android.util.Log.d("CommunitySpaceManagement", "   Status: ${response.status}")

                                when (response.status) {
                                    "approved" -> Toast.makeText(context, "Post updated and approved!", Toast.LENGTH_SHORT).show()
                                    "pending" -> Toast.makeText(context, "Post updated and flagged for review", Toast.LENGTH_SHORT).show()
                                    "rejected" -> Toast.makeText(context, "Post updated but rejected: ${response.message}", Toast.LENGTH_SHORT).show()
                                    else -> Toast.makeText(context, response.message ?: "Post updated", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                isEditingPost = false
                                val errorMsg = response?.message ?: "Failed to update post"
                                android.util.Log.e("CommunitySpaceManagement", "❌ Post edit failed: $errorMsg")
                                
                                // Check if it's a quota/AI error - backend should still update with fallback
                                if (errorMsg.contains("quota", ignoreCase = true) || 
                                    errorMsg.contains("AI", ignoreCase = true) ||
                                    errorMsg.contains("moderation", ignoreCase = true)) {
                                    Toast.makeText(context, "Post updated using fallback moderation. Please review manually.", Toast.LENGTH_LONG).show()
                                    // Still try to refresh posts in case it was updated
                                    refreshPosts()
                                } else {
                                    Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        result.isFailure -> {
                            isEditingPost = false
                            val exception = result.exceptionOrNull()
                            val errorMsg = exception?.message ?: "Unknown error"
                            
                            android.util.Log.e("CommunitySpaceManagement", "=".repeat(70))
                            android.util.Log.e("CommunitySpaceManagement", "❌ ERROR EDITING POST - ADMIN SIDE")
                            android.util.Log.e("CommunitySpaceManagement", "=".repeat(70))
                            android.util.Log.e("CommunitySpaceManagement", "Post ID (local): $postId")
                            android.util.Log.e("CommunitySpaceManagement", "Backend Post ID: ${postToEdit.backendPostId}")
                            android.util.Log.e("CommunitySpaceManagement", "Error: $errorMsg")
                            android.util.Log.e("CommunitySpaceManagement", "Exception: ${exception?.javaClass?.simpleName}")
                            android.util.Log.e("CommunitySpaceManagement", "Retry count: $retryCount")
                            exception?.printStackTrace()
                            android.util.Log.e("CommunitySpaceManagement", "=".repeat(70))
                            
                            // Provide more helpful error messages
                            val userFriendlyMessage = when {
                                errorMsg.contains("network", ignoreCase = true) || 
                                errorMsg.contains("timeout", ignoreCase = true) ||
                                errorMsg.contains("connection", ignoreCase = true) -> 
                                    "Network error. Please check your internet connection and try again."
                                errorMsg.contains("quota", ignoreCase = true) ||
                                errorMsg.contains("AI", ignoreCase = true) ||
                                errorMsg.contains("moderation", ignoreCase = true) ->
                                    "AI moderation unavailable, but post update should still work with fallback. Please try again."
                                else -> "Error updating post: $errorMsg"
                            }
                            
                            Toast.makeText(context, userFriendlyMessage, Toast.LENGTH_LONG).show()
                        }
                    }
                } catch (e: Exception) {
                    isEditingPost = false
                    android.util.Log.e("CommunitySpaceManagement", "=".repeat(70))
                    android.util.Log.e("CommunitySpaceManagement", "❌ EXCEPTION IN EDIT POST - ADMIN SIDE")
                    android.util.Log.e("CommunitySpaceManagement", "=".repeat(70))
                    android.util.Log.e("CommunitySpaceManagement", "Post ID (local): $postId")
                    android.util.Log.e("CommunitySpaceManagement", "Error: ${e.message}")
                    android.util.Log.e("CommunitySpaceManagement", "Exception: ${e.javaClass.simpleName}")
                    e.printStackTrace()
                    android.util.Log.e("CommunitySpaceManagement", "=".repeat(70))
                    Toast.makeText(context, "Error processing media: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        } ?: run {
            isEditingPost = false
            Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
        }
    }

    fun deleteComment(postId: Int, commentId: Int) {
        // Find the post and comment to get backend IDs
        val postToDeleteFrom = when (selectedTabIndex) {
            0 -> posts.find { it.id == postId }
            1 -> myPosts.find { it.id == postId }
            2 -> flaggedPosts.find { it.id == postId }
            else -> null
        }
        
        val commentToDelete = postToDeleteFrom?.comments?.find { it.id == commentId }
        
        if (postToDeleteFrom == null || commentToDelete == null || commentToDelete.backendCommentId.isEmpty()) {
            Toast.makeText(context, "Comment not found", Toast.LENGTH_SHORT).show()
            return
        }
        
        userId?.let { uid ->
            scope.launch {
                val result = postRepository.deleteComment(commentToDelete.backendCommentId, postToDeleteFrom.backendPostId, uid)
                when {
                    result.isSuccess -> {
                        val success = result.getOrNull() ?: false
                        if (success) {
                            // Remove from UI and update comment count
                            val updatePost = { p: Post ->
                                if (p.id == postId) {
                                    val updatedComments = p.comments.filter { it.id != commentId }.toMutableList()
                                    p.copy(
                                        comments = updatedComments,
                                        commentsCount = updatedComments.size
                                    )
                                } else p
                            }
                            when (selectedTabIndex) {
                                0 -> posts = posts.map(updatePost)
                                1 -> myPosts = myPosts.map(updatePost)
                                2 -> flaggedPosts = flaggedPosts.map(updatePost)
                            }
                            Toast.makeText(context, "Comment deleted", Toast.LENGTH_SHORT).show()
                            // Update in place only - don't refresh/re-sort
                        } else {
                            Toast.makeText(context, "Failed to delete comment", Toast.LENGTH_SHORT).show()
                        }
                    }
                    result.isFailure -> {
                        val exception = result.exceptionOrNull()
                        Toast.makeText(context, "Error: ${exception?.message ?: "Unknown error"}", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        } ?: Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
    }

    fun editComment(postId: Int, commentId: Int, newMessage: String) {
        // Find the post and comment to get backend IDs
        val postToEdit = when (selectedTabIndex) {
            0 -> posts.find { it.id == postId }
            1 -> myPosts.find { it.id == postId }
            2 -> flaggedPosts.find { it.id == postId }
            else -> null
        }
        
        val commentToEdit = postToEdit?.comments?.find { it.id == commentId }
        
        if (postToEdit == null || commentToEdit == null || commentToEdit.backendCommentId.isEmpty()) {
            Toast.makeText(context, "Comment not found", Toast.LENGTH_SHORT).show()
            return
        }
        
        userId?.let { uid ->
            scope.launch {
                // Try to edit comment with retry logic for network errors
                var result = postRepository.editComment(commentToEdit.backendCommentId, postToEdit.backendPostId, uid, userEmail, newMessage)
                var retryCount = 0
                val maxRetries = 2
                
                // Retry logic for network errors
                while (result.isFailure && retryCount < maxRetries) {
                    val exception = result.exceptionOrNull()
                    val errorMessage = exception?.message?.lowercase() ?: ""
                    
                    // Only retry for network-related errors
                    if (errorMessage.contains("network") || 
                        errorMessage.contains("timeout") || 
                        errorMessage.contains("connection") ||
                        errorMessage.contains("unable to resolve") ||
                        errorMessage.contains("failed to connect")) {
                        retryCount++
                        android.util.Log.w("CommunitySpaceManagement", "Network error, retrying edit comment ($retryCount/$maxRetries)...")
                        kotlinx.coroutines.delay(1000L * retryCount) // Exponential backoff
                        result = postRepository.editComment(commentToEdit.backendCommentId, postToEdit.backendPostId, uid, userEmail, newMessage)
                    } else {
                        break // Don't retry for non-network errors
                    }
                }
                
                when {
                    result.isSuccess -> {
                        val response = result.getOrNull()
                        val success = response?.success ?: false
                        if (success) {
                            // Reload comments to get updated data
                            // IMPORTANT: Only update comments, NOT the post card (timestamp, edited status, etc.)
                            loadCommentsForPost(postRepository, postToEdit.backendPostId) { comments: List<Comment> ->
                                val updatePost = { p: Post ->
                                    if (p.id == postId) {
                                        // Only update comments list and count - preserve all post properties (timestamp, edited, updatedAt, etc.)
                                        p.copy(
                                            comments = comments.toMutableList(),
                                            commentsCount = comments.size
                                        )
                                    } else p
                                }
                                when (selectedTabIndex) {
                                    0 -> posts = posts.map(updatePost)
                                    1 -> myPosts = myPosts.map(updatePost)
                                    2 -> flaggedPosts = flaggedPosts.map(updatePost)
                                }
                            }
                            Toast.makeText(context, "Comment edited", Toast.LENGTH_SHORT).show()
                        } else {
                            val errorMsg = response?.message ?: "Failed to edit comment"
                            // Check if it's a quota/AI error - backend should still update with fallback
                            if (errorMsg.contains("quota", ignoreCase = true) || 
                                errorMsg.contains("AI", ignoreCase = true) ||
                                errorMsg.contains("moderation", ignoreCase = true)) {
                                Toast.makeText(context, "Comment updated using fallback moderation. Please review manually.", Toast.LENGTH_LONG).show()
                                // Still try to reload comments in case it was updated
                                // IMPORTANT: Only update comments, NOT the post card (timestamp, edited status, etc.)
                                loadCommentsForPost(postRepository, postToEdit.backendPostId) { comments: List<Comment> ->
                                    val updatePost = { p: Post ->
                                        if (p.id == postId) {
                                            // Only update comments list and count - preserve all post properties (timestamp, edited, updatedAt, etc.)
                                            p.copy(
                                                comments = comments.toMutableList(),
                                                commentsCount = comments.size
                                            )
                                        } else p
                                    }
                                    when (selectedTabIndex) {
                                        0 -> posts = posts.map(updatePost)
                                        1 -> myPosts = myPosts.map(updatePost)
                                        2 -> flaggedPosts = flaggedPosts.map(updatePost)
                                    }
                                }
                            } else {
                                Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                    result.isFailure -> {
                        val exception = result.exceptionOrNull()
                        val errorMsg = exception?.message ?: "Unknown error"
                        
                        // Provide more helpful error messages
                        val userFriendlyMessage = when {
                            errorMsg.contains("network", ignoreCase = true) || 
                            errorMsg.contains("timeout", ignoreCase = true) ||
                            errorMsg.contains("connection", ignoreCase = true) -> 
                                "Network error. Please check your internet connection and try again."
                            errorMsg.contains("quota", ignoreCase = true) ||
                            errorMsg.contains("AI", ignoreCase = true) ||
                            errorMsg.contains("moderation", ignoreCase = true) ->
                                "AI moderation unavailable, but comment edit should still work with fallback. Please try again."
                            else -> "Error editing comment: $errorMsg"
                        }
                        
                        Toast.makeText(context, userFriendlyMessage, Toast.LENGTH_LONG).show()
                        android.util.Log.e("CommunitySpaceManagement", "Failed to edit comment after $retryCount retries: $errorMsg")
                    }
                }
            }
        } ?: Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
    }

    // Helper function to convert BackendPost to UI Post (suspend to fetch profile data)
    suspend fun convertBackendPostToUI(backendPost: BackendPost, index: Int, flags: List<Map<String, Any>> = emptyList()): Post {
        // Fetch profile picture URL, author name, and firstName from Firestore
        val profileUrl = getProfileUrlFromId(backendPost.authorId)
        val authorNameFromFirestore = getUserNameFromId(backendPost.authorId)
        val firstName = getFirstNameFromId(backendPost.authorId)
        
        // Check if post has been TRULY edited by owner (content edit: text, image, or video)
        // Threshold: at least 10 seconds difference to ensure it's an actual edit, not just creation
        // Backend only updates updatedAt when owner edits content (not on likes/comments/moderation)
        val isEdited = if (backendPost.updatedAt != null && backendPost.createdAt != null) {
            val updatedTime = backendPost.updatedAt!!.time
            val createdTime = backendPost.createdAt!!.time
            val timeDifference = updatedTime - createdTime
            // Only consider edited if difference is at least 10 seconds
            // This ensures only actual content edits are marked as edited
            timeDifference >= 10000 // 10 seconds threshold
        } else {
            false
        }
        
        // Use updatedAt timestamp if post was edited (edit time), otherwise use createdAt (creation time)
        // Edited posts show edit time, non-edited posts show creation time
        val timestamp = if (isEdited && backendPost.updatedAt != null) {
            backendPost.updatedAt!!.time // Edit time for edited posts
        } else {
            backendPost.createdAt?.time ?: System.currentTimeMillis() // Creation time for non-edited posts
        }
        
        return Post(
            id = index + 1, // Use index as ID for UI (since backend uses String IDs)
            author = if (authorNameFromFirestore.isEmpty()) backendPost.authorEmail.substringBefore("@") else authorNameFromFirestore,
            avatarRes = R.drawable.profile, // Fallback if profileUrl is empty
            profileUrl = profileUrl,
            firstName = firstName,
            content = backendPost.content,
            imageUris = backendPost.imageUrls.mapNotNull { 
                try {
                    Uri.parse(it)
                } catch (e: Exception) {
                    android.util.Log.e("CommunitySpaceManagement", "Failed to parse URI: $it", e)
                    null
                }
            },
            videoUris = backendPost.videoUrls.mapNotNull { 
                try {
                    Uri.parse(it)
                } catch (e: Exception) {
                    android.util.Log.e("CommunitySpaceManagement", "Failed to parse URI: $it", e)
                    null
                }
            },
            videoThumbnailUrls = backendPost.videoThumbnailUrls, // Store video thumbnails
            likes = backendPost.likes,
            comments = mutableListOf(), // Comments loaded separately if needed
            commentsCount = backendPost.commentsCount,
            isLiked = backendPost.isLiked,
            showComments = false,
            timestamp = timestamp,
            edited = isEdited,
            updatedAt = backendPost.updatedAt?.time, // Store updatedAt for sorting
            backendPostId = backendPost.id,
            status = backendPost.status,
            moderationReason = backendPost.moderationReason,
            moderationDetails = backendPost.moderationDetails,
            flags = flags,
            authorId = backendPost.authorId
        )
    }

    // Load all approved posts
    fun loadAllPosts() {
        if (userEmail.isEmpty()) {
            isLoadingPosts = false
            return
        }
        
        scope.launch {
            isLoadingPosts = true
            try {
                // Get userId from Firestore to get accurate isLiked state from backend
                val firestore = FirebaseFirestore.getInstance()
                val userQuery = firestore.collection("users")
                    .whereEqualTo("email", userEmail)
                    .limit(1)
                    .get()
                    .await()
                
                val currentUserId = if (!userQuery.isEmpty) {
                    userQuery.documents.firstOrNull()?.id ?: ""
                } else {
                    ""
                }
                
                val result = postRepository.getPosts(page = 1, limit = 50, userId = currentUserId.ifEmpty { null })
                when {
                    result.isSuccess -> {
                        val response = result.getOrNull()
                        if (response != null && response.success) {
                            // Convert backend posts to UI posts with profile data (async)
                            val postsList = response.posts.toList()
                            val uiPosts = postsList.mapIndexed { index, backendPost ->
                                async {
                                    // Compute isLiked state from likedBy array if currentUserId is available
                                    val computedIsLiked = if (currentUserId.isNotEmpty()) {
                                        backendPost.likedBy.contains(currentUserId)
                                    } else {
                                        backendPost.isLiked
                                    }
                                    // Create a modified backendPost with computed isLiked
                                    val modifiedBackendPost = backendPost.copy(isLiked = computedIsLiked)
                                    convertBackendPostToUI(modifiedBackendPost, index)
                                }
                            }.awaitAll()
                            // Sort all posts by timestamp (most recent first), regardless of edited status
                            posts = uiPosts.sortedByDescending { it.updatedAt ?: it.timestamp }
                            
                            // Pre-load comments for each post (like user side)
                            posts.forEach { post ->
                                loadCommentsForPost(postRepository, post.backendPostId) { comments: List<Comment> ->
                                    posts = posts.map { p ->
                                        if (p.id == post.id) p.copy(
                                            comments = comments.toMutableList(),
                                            commentsCount = comments.size
                                        ) else p
                                    }
                                }
                            }
                        }
                    }
                    result.isFailure -> {
                        val exception = result.exceptionOrNull()
                        Toast.makeText(
                            context,
                            "Error loading posts: ${exception?.message ?: "Unknown error"}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
        } catch (e: Exception) {
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
        } finally {
                isLoadingPosts = false
            }
        }
    }
    
    // Load my posts (admin's own posts)
    fun loadMyPosts() {
        if (userEmail.isEmpty()) {
            isLoadingMyPosts = false
            return
        }
        
        scope.launch {
            isLoadingMyPosts = true
            try {
                // Get userId from Firestore using email
                val firestore = FirebaseFirestore.getInstance()
                val userQuery = firestore.collection("users")
                    .whereEqualTo("email", userEmail)
                    .limit(1)
                    .get()
                    .await()
                
                if (userQuery.isEmpty) {
                    isLoadingMyPosts = false
                    return@launch
                }
                
                val adminUserId = userQuery.documents.firstOrNull()?.id
                if (adminUserId == null) {
                    isLoadingMyPosts = false
                    return@launch
                }
                
                // Pass userId to get accurate isLiked state from backend
                val result = postRepository.getPosts(page = 1, limit = 50, userId = adminUserId)
                when {
                    result.isSuccess -> {
                        val response = result.getOrNull()
                        if (response != null && response.success) {
                            // Filter posts by current admin's userId
                            val adminPosts = response.posts.filter { it.authorId == adminUserId }
                            // Convert backend posts to UI posts with profile data (async)
                            val adminPostsList = adminPosts.toList()
                            val uiPosts = adminPostsList.mapIndexed { index, backendPost ->
                                async {
                                    // Compute isLiked state from likedBy array if adminUserId is available
                                    val computedIsLiked = if (adminUserId.isNotEmpty()) {
                                        backendPost.likedBy.contains(adminUserId)
                                    } else {
                                        backendPost.isLiked
                                    }
                                    // Create a modified backendPost with computed isLiked
                                    val modifiedBackendPost = backendPost.copy(isLiked = computedIsLiked)
                                    convertBackendPostToUI(modifiedBackendPost, index)
                                }
                            }.awaitAll()
                            // Sort all posts by timestamp (most recent first), regardless of edited status
                            myPosts = uiPosts.sortedByDescending { it.updatedAt ?: it.timestamp }
                            
                            // Pre-load comments for each post (like user side)
                            myPosts.forEach { post ->
                                loadCommentsForPost(postRepository, post.backendPostId) { comments: List<Comment> ->
                                    myPosts = myPosts.map { p ->
                                        if (p.id == post.id) p.copy(
                                            comments = comments.toMutableList(),
                                            commentsCount = comments.size
                                        ) else p
                                    }
                                }
                            }
                        }
                    }
                    result.isFailure -> {
                        val exception = result.exceptionOrNull()
                        Toast.makeText(
                            context,
                            "Error loading my posts: ${exception?.message ?: "Unknown error"}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                isLoadingMyPosts = false
            }
        }
    }

    // Load flagged posts from backend
    fun loadFlaggedPosts() {
        if (userEmail.isEmpty()) {
            android.util.Log.d("CommunitySpaceManagement", "userEmail is empty, cannot load flagged posts")
            isLoadingFlaggedPosts = false
            return
        }
        
        scope.launch {
            isLoadingFlaggedPosts = true
            android.util.Log.d("CommunitySpaceManagement", "Loading flagged posts for admin: $userEmail")
            try {
                // Get admin userId from Firestore to compute isLiked state
                val firestore = FirebaseFirestore.getInstance()
                val userQuery = firestore.collection("users")
                    .whereEqualTo("email", userEmail)
                    .limit(1)
                    .get()
                    .await()
                
                val adminUserId = if (!userQuery.isEmpty) {
                    userQuery.documents.firstOrNull()?.id ?: ""
                } else {
                    ""
                }
                
                val result = postRepository.getFlaggedPosts(userEmail)
                when {
                    result.isSuccess -> {
                        val response = result.getOrNull()
                        android.util.Log.d("CommunitySpaceManagement", "Response received: success=${response?.success}, posts count=${response?.posts?.size ?: 0}")
                        if (response != null && response.success) {
                            // Store flags data
                            postsWithFlags = response.postsWithFlags
                            
                            // Convert backend posts to UI posts with flags and profile data (async)
                            val postsList = response.posts.toList()
                            val uiPosts = postsList.mapIndexed { index, backendPost ->
                                async {
                                    val flags = response.postsWithFlags[backendPost.id] ?: emptyList()
                                    // Compute isLiked state from likedBy array if adminUserId is available
                                    val computedIsLiked = if (adminUserId.isNotEmpty()) {
                                        backendPost.likedBy.contains(adminUserId)
                                    } else {
                                        backendPost.isLiked
                                    }
                                    // Create a modified backendPost with computed isLiked
                                    val modifiedBackendPost = backendPost.copy(isLiked = computedIsLiked)
                                    convertBackendPostToUI(modifiedBackendPost, index, flags)
                                }
                            }.awaitAll()
                            android.util.Log.d("CommunitySpaceManagement", "Converted ${uiPosts.size} posts to UI format")
                            // Sort all posts by timestamp (most recent first), regardless of edited status
                            flaggedPosts = uiPosts.sortedByDescending { it.updatedAt ?: it.timestamp }
                            
                            // Pre-load comments for each post (like user side)
                            flaggedPosts.forEach { post ->
                                loadCommentsForPost(postRepository, post.backendPostId) { comments: List<Comment> ->
                                    flaggedPosts = flaggedPosts.map { p ->
                                        if (p.id == post.id) p.copy(
                                            comments = comments.toMutableList(),
                                            commentsCount = comments.size
                                        ) else p
                                    }
                                }
                            }
                            if (uiPosts.isEmpty()) {
                                android.util.Log.d("CommunitySpaceManagement", "No flagged posts found")
                            }
                        } else {
                            android.util.Log.e("CommunitySpaceManagement", "Failed to load flagged posts: ${response?.message}")
                        }
                    }
                    result.isFailure -> {
                        val exception = result.exceptionOrNull()
                        android.util.Log.e("CommunitySpaceManagement", "Error loading flagged posts", exception)
                    }
                }
            } catch (e: Exception) {
                android.util.Log.e("CommunitySpaceManagement", "Exception loading flagged posts", e)
            } finally {
                isLoadingFlaggedPosts = false
            }
        }
    }
    
    // Initialize refreshPosts lambda after load functions are defined
    // OPTIONAL manual refresh function (lightweight)
    // Real-time listener is the primary update mechanism (automatic)
    // This provides visual feedback and scrolls to top
    refreshPosts = {
        scope.launch {
            if (isRefreshing) return@launch // Prevent multiple simultaneous refreshes
            
            isRefreshing = true
            try {
                // Lightweight: Visual feedback + scroll to top
                // Real-time listener will handle actual updates automatically
                delay(300) // Brief visual feedback
                // Scroll to top to show latest posts
                if (listState.firstVisibleItemIndex > 0) {
                    listState.animateScrollToItem(0)
                }
            } catch (e: Exception) {
                Log.e("CommunitySpaceManagement", "Refresh error: ${e.message}", e)
            } finally {
                isRefreshing = false
            }
        }
    }
    
    // Helper function to format moderation reason from moderationDetails (same format as FlagDetailsDialog)
    fun formatModerationReason(post: Post): String {
        val reasons = mutableListOf<String>()
        
        // Add general moderation reason if available
        if (post.moderationReason.isNotEmpty()) {
            reasons.add(post.moderationReason)
        }
        
        // Check moderation details
        val moderationDetails = post.moderationDetails
        if (moderationDetails != null) {
            // Check textModeration
            val textMod = moderationDetails["textModeration"] as? Map<*, *>
            if (textMod != null && textMod["isFlagged"] == true) {
                val textReason = textMod["reason"] as? String ?: ""
                if (textReason.isNotEmpty()) {
                    reasons.add("Text Moderation: $textReason")
                }
            }
            
            // Check imageModeration
            val imageMod = moderationDetails["imageModeration"] as? List<*>
            val flaggedImage = imageMod?.firstOrNull { 
                (it as? Map<*, *>)?.get("isFlagged") == true 
            } as? Map<*, *>
            if (flaggedImage != null) {
                val imageReason = flaggedImage["reason"] as? String ?: ""
                if (imageReason.isNotEmpty()) {
                    reasons.add("Image Moderation: $imageReason")
                }
            }
            
            // Check videoModeration
            val videoMod = moderationDetails["videoModeration"] as? List<*>
            val flaggedVideo = videoMod?.firstOrNull { 
                (it as? Map<*, *>)?.get("isFlagged") == true 
            } as? Map<*, *>
            if (flaggedVideo != null) {
                val videoReason = flaggedVideo["reason"] as? String ?: ""
                if (videoReason.isNotEmpty()) {
                    reasons.add("Video Moderation: $videoReason")
                }
            }
        }
        
        return reasons.joinToString("\n")
    }
    
    // Moderate post (approve or reject)
    fun moderatePost(post: Post, action: String, reason: String? = null) {
        if (post.backendPostId.isEmpty()) {
            Toast.makeText(context, "Invalid post ID", Toast.LENGTH_SHORT).show()
            return
        }
        
        scope.launch {
            try {
                val result = postRepository.moderatePost(post.backendPostId, userEmail, action, reason)
                when {
                    result.isSuccess -> {
                        val success = result.getOrNull() ?: false
                        if (success) {
                            Toast.makeText(
                                context,
                                when (action) {
                                    "approve" -> "Post approved successfully"
                                    "delete" -> "Post deleted successfully"
                                    else -> "Post rejected"
                                },
                                Toast.LENGTH_SHORT
                            ).show()
                            // Remove from flagged posts list
                            flaggedPosts = flaggedPosts.filter { it.id != post.id }
                            showModerateDialog = false
                            selectedPostForModeration = null
                        } else {
                            Toast.makeText(context, "Failed to moderate post", Toast.LENGTH_SHORT).show()
                        }
                    }
                    result.isFailure -> {
                        val exception = result.exceptionOrNull()
                        Toast.makeText(
                            context,
                            "Error: ${exception?.message ?: "Unknown error"}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }
    
    // Load posts on initial composition and when tab changes
    LaunchedEffect(selectedTabIndex) {
        when (selectedTabIndex) {
            0 -> {
                if (posts.isEmpty()) {
                    loadAllPosts()
                }
            }
            1 -> {
                if (myPosts.isEmpty()) {
                    loadMyPosts()
                }
            }
            2 -> {
                if (flaggedPosts.isEmpty()) {
                    loadFlaggedPosts()
                }
            }
        }
    }
    
    // Real-time listener for posts - updates automatically (All Posts and My Posts tabs only)
    LaunchedEffect(userId, selectedTabIndex) {
        userId?.let { uid ->
            // Only enable real-time for All Posts (0) and My Posts (1) tabs
            // Flagged Posts (2) doesn't need real-time as it's admin-specific
            if (selectedTabIndex == 0 || selectedTabIndex == 1) {
                val isMyPostsTab = selectedTabIndex == 1
                
                // Start real-time listener
                postRepository.getPostsRealtime(userId = if (isMyPostsTab) uid else null)
                    .collectLatest { firebasePosts ->
                        // Convert Firebase posts to UI posts
                        scope.launch(Dispatchers.IO) {
                            val uiPosts = firebasePosts.mapIndexed { index, backendPost ->
                                async {
                                    // Compute isLiked state from likedBy array if uid is available (same as initial load)
                                    val computedIsLiked = if (uid.isNotEmpty()) {
                                        backendPost.likedBy.contains(uid)
                                    } else {
                                        backendPost.isLiked
                                    }
                                    // Create a modified backendPost with computed isLiked
                                    val modifiedBackendPost = backendPost.copy(isLiked = computedIsLiked)
                                    convertBackendPostToUI(modifiedBackendPost, index)
                                }
                            }.awaitAll()
                            
                            // Sort all posts by timestamp (most recent first), regardless of edited status
                            val finalSortedPosts = uiPosts.sortedByDescending { it.updatedAt ?: it.timestamp }
                            
                            // Update posts on Main thread
                            withContext(Dispatchers.Main) {
                                if (isMyPostsTab) {
                                    myPosts = finalSortedPosts
                                    isLoadingMyPosts = false
                                } else {
                                    posts = finalSortedPosts
                                    
                                    // Also update myPosts for "My Posts" tab
                                    val allMyPosts = finalSortedPosts.filter { it.authorId == uid }
                                    // Sort all posts by timestamp (most recent first), regardless of edited status
                                    myPosts = allMyPosts.sortedByDescending { it.updatedAt ?: it.timestamp }
                                    
                                    isLoadingPosts = false
                                }
                                
                                // Load comments for each post
                                val postsToUpdate = if (isMyPostsTab) myPosts else posts
                                postsToUpdate.forEach { post ->
                                    loadCommentsForPost(postRepository, post.backendPostId) { comments ->
                                        if (isMyPostsTab) {
                                            myPosts = myPosts.map { p ->
                                                if (p.id == post.id) p.copy(
                                                    comments = comments.toMutableList(),
                                                    commentsCount = comments.size
                                                ) else p
                                            }
                                        } else {
                                            posts = posts.map { p ->
                                                if (p.id == post.id) p.copy(
                                                    comments = comments.toMutableList(),
                                                    commentsCount = comments.size
                                                ) else p
                                            }
                                            // Also update myPosts
                                            myPosts = myPosts.map { p ->
                                                if (p.id == post.id) p.copy(
                                                    comments = comments.toMutableList(),
                                                    commentsCount = comments.size
                                                ) else p
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
            }
        }
    }
    
    // Switch to Flagged Posts tab if notification is for flagged post
    LaunchedEffect(notificationType) {
        if (notificationType == "post_flagged") {
            selectedTabIndex = 2 // Switch to Flagged Posts tab
            // Load flagged posts if not loaded yet
            if (flaggedPosts.isEmpty()) {
                loadFlaggedPosts()
            }
        }
    }
    
    // Scroll to target post when opened from notification
    LaunchedEffect(targetPostId, posts, myPosts, flaggedPosts, selectedTabIndex) {
        if (targetPostId != null) {
            // Wait for posts to load and tab to switch (if needed)
            val postsToShow = when (selectedTabIndex) {
                0 -> posts
                1 -> myPosts
                2 -> flaggedPosts
                else -> posts
            }
            
            if (postsToShow.isNotEmpty()) {
                // Find the post by backendPostId (since targetPostId is the backend ID)
                val postIndex = postsToShow.indexOfFirst { it.backendPostId == targetPostId }
                if (postIndex != -1) {
                    // Set highlight for post
                    highlightedPostId = targetPostId
                    highlightedCommentId = targetCommentId
                    
                    // Scroll to the post (increased delay to ensure tab switch and posts are loaded)
                    delay(500) // Increased delay to ensure tab switch and posts are loaded
                    listState.animateScrollToItem(postIndex)
                    
                    // Open comments if commentId is provided
                    if (targetCommentId != null) {
                        delay(500) // Wait for scroll animation
                        // Open comments for the post
                        val updatePost = { p: Post ->
                            if (p.backendPostId == targetPostId) {
                                p.copy(showComments = true)
                            } else p
                        }
                        when (selectedTabIndex) {
                            0 -> posts = posts.map(updatePost)
                            1 -> myPosts = myPosts.map(updatePost)
                            2 -> flaggedPosts = flaggedPosts.map(updatePost)
                        }
                    }
                    
                    // Keep highlight visible - don't auto-clear
                    // Highlight will stay until user navigates away or clicks another notification
                }
            }
        }
    }

    Scaffold(topBar = {
        Column {
            TopNav(
                notificationCount = notificationCount,
                onProfileClick = {
                    context.startActivity(
                        Intent(
                            context, AdminSettingsActivity::class.java
                        )
                    )
                },
                onTranslateClick = { { /* already in community space management */ } },
                onNotificationClick = {
                    context.startActivity(
                        Intent(
                            context, NotificationActivity::class.java
                        )
                    )
                })
            // Always set selectedTab to 0 for Community screen
            val selectedTab = 0
            TopTabNav_2(selectedTab = selectedTab, onTabSelected = { /* Tab selection handled by navigation */ })
            
            // Internal tab switcher for All Posts / Flagged Posts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // All Posts tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selectedTabIndex == 0) Color(0xFFFACC15) else Color.White)
                        .clickable { 
                            selectedTabIndex = 0
                            searchQuery = "" // Clear search when switching tabs
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "All Posts",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = InterFontFamily,
                        color = Color.Black
                    )
                }
                
                // My Posts tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selectedTabIndex == 1) Color(0xFFFACC15) else Color.White)
                        .clickable { 
                            selectedTabIndex = 1
                            searchQuery = "" // Clear search when switching tabs
                            // Close all comments when switching to My Posts
                            myPosts = myPosts.map { it.copy(showComments = false) }
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "My Posts",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = InterFontFamily,
                        color = Color.Black
                    )
                }
                
                // Flagged Posts tab
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selectedTabIndex == 2) Color(0xFFFACC15) else Color.White)
                        .clickable { 
                            selectedTabIndex = 2
                            searchQuery = "" // Clear search when switching tabs
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        "Flagged Posts",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = InterFontFamily,
                        color = Color.Black
                    )
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search posts", color = Color(0xFF666666)) },
                leadingIcon = {
                    Icon(
                        Icons.Default.Search, contentDescription = "Search", tint = Color.Black
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White, RoundedCornerShape(50))
                    .shadow(2.dp, RoundedCornerShape(50)),
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedTextColor = Color.Black,
                    unfocusedTextColor = Color(0xFF666666),
                    cursorColor = Color.Black,
                    focusedContainerColor = Color.White,
                    unfocusedContainerColor = Color.White
                )
            )
        }
    }, bottomBar = {
        BottomNav2(onLearnClick = {
            context.startActivity(
                Intent(
                    context, LearningManagementActivity::class.java
                )
            )
        }, onAnalyticsClick = {
            context.startActivity(
                Intent(
                    context, AnalyticsDashboardActivity::class.java
                )
            )
        }, onQuizClick = {
            context.startActivity(
                Intent(
                    context, QuizManagementActivity::class.java
                )
            )
        })
    }, floatingActionButton = {
        // Only show FAB for All Posts tab, not for My Posts or Flagged Posts
        if (selectedTabIndex == 0) {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = Color(0xFFFACC15),
                contentColor = Color.Black,
                shape = CircleShape,
                modifier = Modifier
                    .offset {
                        IntOffset(
                            fabOffsetX.roundToInt(), fabOffsetY.roundToInt()
                        )
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            fabOffsetX += dragAmount.x
                            fabOffsetY += dragAmount.y
                        }
                    }) {
                Icon(
                    Icons.Default.Add, contentDescription = "Add Post", tint = Color.Black
                )
            }
        }
    }) { paddingValues ->
        // Reset FAB position when refresh finishes
        LaunchedEffect(isRefreshing) {
            if (!isRefreshing) {
                fabOffsetX = 0f
                fabOffsetY = 0f
            }
        }
        
        // Reset FAB position when tab switches
        LaunchedEffect(selectedTabIndex) {
            fabOffsetX = 0f
            fabOffsetY = 0f
        }
        
        // Show loading spinner on initial load (no swipe refresh)
        val postsToShow = when (selectedTabIndex) {
            0 -> posts
            1 -> myPosts
            2 -> flaggedPosts
            else -> posts
        }
        val isLoading = when (selectedTabIndex) {
            0 -> isLoadingPosts
            1 -> isLoadingMyPosts
            2 -> isLoadingFlaggedPosts
            else -> isLoadingPosts
        }
        // Show loading indicator when loading (always show loading when switching tabs, same for all tabs)
        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor)
                    .padding(paddingValues),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = Color.Black,
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp
                )
            }
        } else {
            Box(modifier = Modifier
                .fillMaxSize()
                .background(bgColor)
                .padding(paddingValues)) {
            SwipeRefresh(
                state = swipeRefreshState,
                onRefresh = { refreshPosts() },
                modifier = Modifier.fillMaxSize()
            ) {
                // Determine which posts to show based on selected tab
                val currentPosts = postsToShow
                
                // Search functionality: All Posts tab searches by content OR author, My Posts tab searches by content only
                val filteredPosts = if (searchQuery.isBlank()) currentPosts else currentPosts.filter {
                    if (selectedTabIndex == 0) {
                        // All Posts: search by content or author
                        it.content.contains(searchQuery, ignoreCase = true) || it.author.contains(
                            searchQuery, ignoreCase = true
                        )
                    } else if (selectedTabIndex == 1) {
                        // My Posts: search by content only (all posts are by same user)
                        it.content.contains(searchQuery, ignoreCase = true)
                    } else {
                        // Flagged Posts: search by content or author
                        it.content.contains(searchQuery, ignoreCase = true) || it.author.contains(
                            searchQuery, ignoreCase = true
                        )
                    }
                }

                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(
                        top = 0.dp, bottom = 12.dp, start = 24.dp, end = 24.dp
                    ),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Show empty state when no posts
                    if (filteredPosts.isEmpty() && !isLoading) {
                        item {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    if (searchQuery.isNotBlank()) {
                                        // Show search-specific message
                                        "No posts found matching \"$searchQuery\"."
                                    } else {
                                        // Show appropriate message based on tab
                                        when (selectedTabIndex) {
                                            0 -> "No posts found yet."
                                            1 -> "You haven't posted anything yet."
                                            2 -> "No flagged posts found."
                                            else -> "No posts found yet."
                                        }
                                    },
                                    textAlign = TextAlign.Center,
                                    color = Color(0xFF666666),
                                    fontSize = 16.sp,
                                    fontFamily = InterFontFamily
                                )
                            }
                        }
                    }


                    itemsIndexed(filteredPosts, key = { _, post -> post.id }) { _, post ->
                        if (selectedTabIndex == 2) {
                            // Flagged Posts: Show with status, view details, and moderation buttons
                            FlaggedPostCard(
                                post = post,
                                subtitleColor = subtitleColor,
                                currentUser = currentUserName,
                                userId = userId,
                                isHighlighted = highlightedPostId == post.backendPostId && highlightedCommentId == null,
                                highlightedCommentId = highlightedCommentId,
                                onLikeToggle = {
                                    userId?.let { uid ->
                                        scope.launch {
                                            isLikingPost = post.backendPostId
                                            val likerName = getUserNameFromId(uid)
                                            val likeResult = postRepository.likePost(post.backendPostId, uid, userEmail, likerName)
                                            when {
                                                likeResult.isSuccess -> {
                                                    val isLiked = likeResult.getOrNull() ?: false
                                                    // Update UI using API response (accurate like user side)
                                                    flaggedPosts = flaggedPosts.map {
                                                        if (it.id == post.id) {
                                                            it.copy(
                                                                isLiked = isLiked,
                                                                likes = if (isLiked) it.likes + 1 else maxOf(0, it.likes - 1)
                                                            )
                                                        } else it
                                                    }
                                                    // Update in place only - don't refresh/re-sort
                                                }
                                                likeResult.isFailure -> {
                                                    val exception = likeResult.exceptionOrNull()
                                                    Toast.makeText(context, "Error: ${exception?.message ?: "Unknown error"}", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            isLikingPost = null
                                        }
                                    } ?: Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
                                },
                                onCommentToggle = {
                                    val updatePost = { p: Post ->
                                        if (p.id == post.id) {
                                            val showComments = !p.showComments
                                            if (showComments && p.comments.isEmpty()) {
                                                // Load comments when opening (like user side)
                                                loadCommentsForPost(
                                                    postRepository,
                                                    post.backendPostId
                                                ) { comments: List<Comment> ->
                                                    flaggedPosts = flaggedPosts.map { p2 ->
                                                        if (p2.id == post.id) {
                                                            p2.copy(
                                                                comments = comments.toMutableList(),
                                                                showComments = true
                                                            )
                                                        } else p2
                                                    }
                                                }
                                            }
                                            p.copy(showComments = showComments)
                                        } else p
                                    }
                                    flaggedPosts = flaggedPosts.map(updatePost)
                                },
                                onAddComment = { message ->
                                    userId?.let { uid ->
                                        scope.launch {
                                            isAddingComment = post.backendPostId
                                            val commenterName = getUserNameFromId(uid)
                                            
                                            // Try to add comment with retry logic for network errors
                                            var result = postRepository.addComment(post.backendPostId, uid, userEmail, commenterName, message)
                                            var retryCount = 0
                                            val maxRetries = 2
                                            
                                            // Retry logic for network errors
                                            while (result.isFailure && retryCount < maxRetries) {
                                                val exception = result.exceptionOrNull()
                                                val errorMessage = exception?.message?.lowercase() ?: ""
                                                
                                                // Only retry for network-related errors
                                                if (errorMessage.contains("network") || 
                                                    errorMessage.contains("timeout") || 
                                                    errorMessage.contains("connection") ||
                                                    errorMessage.contains("unable to resolve") ||
                                                    errorMessage.contains("failed to connect")) {
                                                    retryCount++
                                                    android.util.Log.w("CommunitySpaceManagement", "Network error, retrying comment ($retryCount/$maxRetries)...")
                                                    delay(1000L * retryCount) // Exponential backoff
                                                    result = postRepository.addComment(post.backendPostId, uid, userEmail, commenterName, message)
                                                } else {
                                                    break // Don't retry for non-network errors
                                                }
                                            }
                                            
                                            when {
                                                result.isSuccess -> {
                                                    val comment = result.getOrNull()
                                                    if (comment != null) {
                                                        // Reload comments to get the new one with profile data
                                                        loadCommentsForPost(postRepository, post.backendPostId) { comments: List<Comment> ->
                                                            flaggedPosts = flaggedPosts.map { p ->
                                                                if (p.id == post.id) {
                                                                    p.copy(
                                                                        comments = comments.toMutableList(),
                                                                        commentsCount = comments.size,
                                                                        showComments = true
                                                                    )
                                                                } else p
                                                            }
                                                        }
                                                        Toast.makeText(context, "Comment posted", Toast.LENGTH_SHORT).show()
                                                        // Update in place only - don't refresh/re-sort
                                                    } else {
                                                        Toast.makeText(context, "Comment posted but may need manual review", Toast.LENGTH_SHORT).show()
                                                        // Update in place only - don't refresh/re-sort
                                                    }
                                                }
                                                result.isFailure -> {
                                                    val exception = result.exceptionOrNull()
                                                    val errorMsg = exception?.message ?: "Unknown error"
                                                    
                                                    // Provide more helpful error messages
                                                    val userFriendlyMessage = when {
                                                        errorMsg.contains("network", ignoreCase = true) || 
                                                        errorMsg.contains("timeout", ignoreCase = true) ||
                                                        errorMsg.contains("connection", ignoreCase = true) -> 
                                                            "Network error. Please check your internet connection and try again."
                                                        errorMsg.contains("quota", ignoreCase = true) ||
                                                        errorMsg.contains("AI", ignoreCase = true) ||
                                                        errorMsg.contains("moderation", ignoreCase = true) ->
                                                            "AI moderation unavailable, but comment should still work with fallback. Please try again."
                                                        else -> "Error posting comment: $errorMsg"
                                                    }
                                                    
                                                    Toast.makeText(context, userFriendlyMessage, Toast.LENGTH_LONG).show()
                                                    android.util.Log.e("CommunitySpaceManagement", "Failed to add comment after $retryCount retries: $errorMsg")
                                                }
                                            }
                                            isAddingComment = null
                                        }
                                    } ?: Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
                                },
                                onImageClick = { previewImageUri = it },
                                onVideoClick = { previewVideoUri = it },
                                onEditPost = {
                                    editingPost = post
                                    val combined = mutableListOf<TempMedia>()
                                    post.imageUris.forEach { combined.add(TempMedia.Image(it)) }
                                    post.videoUris.forEach { combined.add(TempMedia.Video(it)) }
                                    editingPostMedia = combined
                                    showEditPostDialog = true
                                },
                                onDeletePost = { showDeletePostId = it.id },
                                onEditComment = { comment ->
                                    editingCommentPair = post to comment
                                    showEditCommentDialog = true
                                },
                                onDeleteComment = { comment ->
                                    showDeleteCommentPair = post.id to comment.id
                                },
                                onViewDetails = {
                                    selectedPostForDetails = post
                                    showFlagDetailsDialog = true
                                },
                                onApprove = {
                                    postToApprove = post
                                    showApproveConfirmDialog = true
                                },
                                onReject = {
                                    postToReject = post
                                    showRejectConfirmDialog = true
                                }
                            )
                        } else {
                            // For All Posts and My Posts tabs, use regular PostCard (same design as user side)
                            PostCard(
                                post = post,
                                subtitleColor = subtitleColor,
                                currentUser = currentUserName,
                                userId = userId,
                                isLiking = isLikingPost == post.backendPostId,
                                isHighlighted = highlightedPostId == post.backendPostId && highlightedCommentId == null,
                                highlightedCommentId = highlightedCommentId,
                                onLikeToggle = {
                                    userId?.let { uid ->
                                        scope.launch {
                                            isLikingPost = post.backendPostId
                                            val likerName = getUserNameFromId(uid)
                                            val likeResult = postRepository.likePost(post.backendPostId, uid, userEmail, likerName)
                                            when {
                                                likeResult.isSuccess -> {
                                                    val isLiked = likeResult.getOrNull() ?: false
                                                    // Update UI using API response (accurate like user side)
                                                    // Update both lists to keep them in sync (like user side)
                                                    val updatePost = { p: Post ->
                                                        if (p.id == post.id) {
                                                            p.copy(
                                                                isLiked = isLiked,
                                                                likes = if (isLiked) p.likes + 1 else maxOf(0, p.likes - 1)
                                                            )
                                                        } else p
                                                    }
                                                    posts = posts.map(updatePost)
                                                    myPosts = myPosts.map(updatePost)
                                                    // Update in place only - don't refresh/re-sort
                                                }
                                                likeResult.isFailure -> {
                                                    val exception = likeResult.exceptionOrNull()
                                                    Toast.makeText(context, "Error: ${exception?.message ?: "Unknown error"}", Toast.LENGTH_SHORT).show()
                                                }
                                            }
                                            isLikingPost = null
                                        }
                                    } ?: Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
                                },
                                onCommentToggle = {
                                    val updatePost = { p: Post ->
                                        if (p.id == post.id) {
                                            val showComments = !p.showComments
                                            if (showComments && p.comments.isEmpty()) {
                                                // Load comments when opening (like user side)
                                                loadCommentsForPost(
                                                    postRepository,
                                                    post.backendPostId
                                                ) { comments: List<Comment> ->
                                                    val updatePostWithComments = { p2: Post ->
                                                        if (p2.id == post.id) {
                                                            p2.copy(
                                                                comments = comments.toMutableList(),
                                                                commentsCount = comments.size,
                                                                showComments = true
                                                            )
                                                        } else p2
                                                    }
                                                    if (selectedTabIndex == 0) {
                                                        posts = posts.map(updatePostWithComments)
                                                    } else if (selectedTabIndex == 1) {
                                                        myPosts = myPosts.map(updatePostWithComments)
                                                    }
                                                }
                                            }
                                            p.copy(showComments = showComments)
                                        } else p
                                    }
                                    if (selectedTabIndex == 0) {
                                        posts = posts.map(updatePost)
                                    } else if (selectedTabIndex == 1) {
                                        myPosts = myPosts.map(updatePost)
                                    }
                                },
                                onAddComment = { message ->
                                    userId?.let { uid ->
                                        scope.launch {
                                            isAddingComment = post.backendPostId
                                            val commenterName = getUserNameFromId(uid)
                                            
                                            // Try to add comment with retry logic for network errors
                                            var result = postRepository.addComment(post.backendPostId, uid, userEmail, commenterName, message)
                                            var retryCount = 0
                                            val maxRetries = 2
                                            
                                            // Retry logic for network errors
                                            while (result.isFailure && retryCount < maxRetries) {
                                                val exception = result.exceptionOrNull()
                                                val errorMessage = exception?.message?.lowercase() ?: ""
                                                
                                                // Only retry for network-related errors
                                                if (errorMessage.contains("network") || 
                                                    errorMessage.contains("timeout") || 
                                                    errorMessage.contains("connection") ||
                                                    errorMessage.contains("unable to resolve") ||
                                                    errorMessage.contains("failed to connect")) {
                                                    retryCount++
                                                    android.util.Log.w("CommunitySpaceManagement", "Network error, retrying comment ($retryCount/$maxRetries)...")
                                                    delay(1000L * retryCount) // Exponential backoff
                                                    result = postRepository.addComment(post.backendPostId, uid, userEmail, commenterName, message)
                                                } else {
                                                    break // Don't retry for non-network errors
                                                }
                                            }
                                            
                                            when {
                                                result.isSuccess -> {
                                                    val comment = result.getOrNull()
                                                    if (comment != null) {
                                                        // Reload comments to get the new one with profile data
                                                        loadCommentsForPost(postRepository, post.backendPostId) { comments: List<Comment> ->
                                                            val updatePost = { p: Post ->
                                                                if (p.id == post.id) {
                                                                    p.copy(
                                                                        comments = comments.toMutableList(),
                                                                        commentsCount = comments.size, // Update comment count immediately
                                                                        showComments = true
                                                                    )
                                                                } else p
                                                            }
                                                            if (selectedTabIndex == 0) {
                                                                posts = posts.map(updatePost)
                                                            } else if (selectedTabIndex == 1) {
                                                                myPosts = myPosts.map(updatePost)
                                                            }
                                                        }
                                                        Toast.makeText(context, "Comment posted", Toast.LENGTH_SHORT).show()
                                                        // Update in place only - don't refresh/re-sort
                                                    } else {
                                                        Toast.makeText(context, "Comment posted but may need manual review", Toast.LENGTH_SHORT).show()
                                                        // Update in place only - don't refresh/re-sort
                                                    }
                                                }
                                                result.isFailure -> {
                                                    val exception = result.exceptionOrNull()
                                                    val errorMsg = exception?.message ?: "Unknown error"
                                                    
                                                    // Provide more helpful error messages
                                                    val userFriendlyMessage = when {
                                                        errorMsg.contains("network", ignoreCase = true) || 
                                                        errorMsg.contains("timeout", ignoreCase = true) ||
                                                        errorMsg.contains("connection", ignoreCase = true) -> 
                                                            "Network error. Please check your internet connection and try again."
                                                        errorMsg.contains("quota", ignoreCase = true) ||
                                                        errorMsg.contains("AI", ignoreCase = true) ||
                                                        errorMsg.contains("moderation", ignoreCase = true) ->
                                                            "AI moderation unavailable, but comment should still work with fallback. Please try again."
                                                        else -> "Error posting comment: $errorMsg"
                                                    }
                                                    
                                                    Toast.makeText(context, userFriendlyMessage, Toast.LENGTH_LONG).show()
                                                    android.util.Log.e("CommunitySpaceManagement", "Failed to add comment after $retryCount retries: $errorMsg")
                                                }
                                            }
                                            isAddingComment = null
                                        }
                                    } ?: Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
                                },
                                onImageClick = { previewImageUri = it },
                                onVideoClick = { previewVideoUri = it },
                                onEditPost = {
                                    editingPost = post
                                    val combined = mutableListOf<TempMedia>()
                                    post.imageUris.forEach { combined.add(TempMedia.Image(it)) }
                                    post.videoUris.forEach { combined.add(TempMedia.Video(it)) }
                                    editingPostMedia = combined
                                    showEditPostDialog = true
                                },
                                onDeletePost = { showDeletePostId = it.id },
                                onEditComment = { comment ->
                                    editingCommentPair = post to comment
                                    showEditCommentDialog = true
                                },
                                onDeleteComment = { comment ->
                                    showDeleteCommentPair = post.id to comment.id
                                })
                        }
                    }
                }
            }
            }
        }
    }

    if (showCreateDialog) {
        CreatePostDialog(
            newPostText = newPostText,
            tempMedia = tempMedia,
            isModerating = isCreatingPost,
            onTextChange = { newPostText = it },
            onDismiss = {
                if (!isCreatingPost) {
                    showCreateDialog = false
                    newPostText = ""
                    tempMedia.clear()
                }
            },
            onPost = {
                isCreatingPost = true
                if (userId == null) {
                    Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
                    isCreatingPost = false
                    return@CreatePostDialog
                }
                
                scope.launch {
                    if (newPostText.isNotBlank() || tempMedia.isNotEmpty()) {
                        try {
                            // Upload media files
                            val imageUrls = mutableListOf<String>()
                            val videoUrls = mutableListOf<String>()
                            val videoThumbnailUrls = mutableListOf<String>()
                            
                            for (media in tempMedia) {
                                when (media) {
                                    is TempMedia.Image -> {
                                        val imageResult = postRepository.convertImageToBase64(context, media.uri)
                                        when {
                                            imageResult.isSuccess -> {
                                                val dataUri = imageResult.getOrNull()
                                                if (dataUri != null) {
                                                    imageUrls.add(dataUri)
                                                } else {
                                                    Toast.makeText(context, "Failed to process image", Toast.LENGTH_SHORT).show()
                                                    isCreatingPost = false
                                                    return@launch
                                                }
                                            }
                                            imageResult.isFailure -> {
                                                val exception = imageResult.exceptionOrNull()
                                                Toast.makeText(context, "Failed to process image: ${exception?.message ?: "Unknown error"}", Toast.LENGTH_SHORT).show()
                                                isCreatingPost = false
                                                return@launch
                                            }
                                        }
                                    }
                                    is TempMedia.Video -> {
                                        val videoUriToUse = postRepository.copyVideoToCache(context, media.uri)
                                            .getOrElse {
                                                try {
                                                    context.contentResolver.takePersistableUriPermission(
                                                        media.uri,
                                                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                    )
                                                    media.uri
                                                } catch (e: Exception) {
                                                    media.uri
                                                }
                                            }
                                        
                                        val thumbnailResult = postRepository.convertVideoToBase64(context, videoUriToUse)
                                        when {
                                            thumbnailResult.isSuccess -> {
                                                val thumbnailDataUri = thumbnailResult.getOrNull()
                                                if (thumbnailDataUri != null) {
                                                    videoThumbnailUrls.add(thumbnailDataUri)
                                                }
                                            }
                                            thumbnailResult.isFailure -> {
                                                // Continue even if thumbnail generation fails
                                                android.util.Log.w("CommunitySpaceManagement", "Failed to generate video thumbnail: ${thumbnailResult.exceptionOrNull()?.message}")
                                            }
                                        }
                                        videoUrls.add(postRepository.getVideoUriAsString(videoUriToUse))
                                    }
                                }
                            }
                            
                            // Get fresh user name from Firestore
                            val authorName = getUserNameFromId(userId!!)
                            
                            // Create post via API with AI moderation
                            val request = CreatePostRequest(
                                authorId = userId!!,
                                authorEmail = userEmail,
                                authorName = authorName.ifEmpty { currentUserName },
                                content = newPostText,
                                imageUrls = imageUrls,
                                videoUrls = videoUrls,
                                videoThumbnailUrls = videoThumbnailUrls
                            )
                            
                            // Try to create post with retry logic for network errors
                            var createPostResult = postRepository.createPost(request)
                            var retryCount = 0
                            val maxRetries = 2
                            
                            // Retry logic for network errors
                            while (createPostResult.isFailure && retryCount < maxRetries) {
                                val exception = createPostResult.exceptionOrNull()
                                val errorMessage = exception?.message?.lowercase() ?: ""
                                
                                // Only retry for network-related errors
                                if (errorMessage.contains("network") || 
                                    errorMessage.contains("timeout") || 
                                    errorMessage.contains("connection") ||
                                    errorMessage.contains("unable to resolve") ||
                                    errorMessage.contains("failed to connect")) {
                                    retryCount++
                                    android.util.Log.w("CommunitySpaceManagement", "Network error, retrying ($retryCount/$maxRetries)...")
                                    delay(1000L * retryCount) // Exponential backoff
                                    createPostResult = postRepository.createPost(request)
                                } else {
                                    break // Don't retry for non-network errors
                                }
                            }
                            
                            when {
                                createPostResult.isSuccess -> {
                                    val response = createPostResult.getOrNull()
                                    if (response != null && response.success) {
                                        isCreatingPost = false
                                        newPostText = ""
                                        tempMedia.clear()
                                        showCreateDialog = false
                                        
                                        when (response.status) {
                                            "approved" -> Toast.makeText(context, "Post created and approved!", Toast.LENGTH_SHORT).show()
                                            "pending" -> Toast.makeText(context, "Post created and flagged for review", Toast.LENGTH_SHORT).show()
                                            "rejected" -> Toast.makeText(context, "Post rejected: ${response.message}", Toast.LENGTH_SHORT).show()
                                            else -> Toast.makeText(context, response.message ?: "Post created", Toast.LENGTH_SHORT).show()
                                        }
                                        
                                        // Reload posts
                                        refreshPosts()
                                    } else {
                                        isCreatingPost = false
                                        val errorMsg = response?.message ?: "Failed to create post"
                                        // Check if it's a quota/AI error - backend should still create with fallback
                                        if (errorMsg.contains("quota", ignoreCase = true) || 
                                            errorMsg.contains("AI", ignoreCase = true) ||
                                            errorMsg.contains("moderation", ignoreCase = true)) {
                                            Toast.makeText(context, "Post created using fallback moderation. Please review manually.", Toast.LENGTH_LONG).show()
                                            // Still try to refresh posts in case it was created
                                            refreshPosts()
                                        } else {
                                            Toast.makeText(context, errorMsg, Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                createPostResult.isFailure -> {
                                    isCreatingPost = false
                                    val exception = createPostResult.exceptionOrNull()
                                    val errorMsg = exception?.message ?: "Unknown error"
                                    
                                    // Provide more helpful error messages
                                    val userFriendlyMessage = when {
                                        errorMsg.contains("network", ignoreCase = true) || 
                                        errorMsg.contains("timeout", ignoreCase = true) ||
                                        errorMsg.contains("connection", ignoreCase = true) -> 
                                            "Network error. Please check your internet connection and try again."
                                        errorMsg.contains("quota", ignoreCase = true) ||
                                        errorMsg.contains("AI", ignoreCase = true) ||
                                        errorMsg.contains("moderation", ignoreCase = true) ->
                                            "AI moderation unavailable, but post creation should still work with fallback. Please try again."
                                        else -> "Error creating post: $errorMsg"
                                    }
                                    
                                    Toast.makeText(context, userFriendlyMessage, Toast.LENGTH_LONG).show()
                                    android.util.Log.e("CommunitySpaceManagement", "Failed to create post after $retryCount retries: $errorMsg")
                                }
                            }
                        } catch (e: Exception) {
                            isCreatingPost = false
                            Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        isCreatingPost = false
                        Toast.makeText(context, "Post must have content, image, or video", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onPickImage = { imagePicker.launch("image/*") },
            onPickVideo = { videoPicker.launch("video/*") },
            onRemoveMedia = { removeTempMedia(it, tempMedia) })
        }

        if (showEditPostDialog && editingPost != null) {
            EditPostDialog(
                initialPost = editingPost!!,
                initialMedia = editingPostMedia,
                isModerating = isEditingPost,
                onDismiss = {
                    if (!isEditingPost) {
                        editingPost = null
                        editingPostMedia = emptyList()
                        showEditPostDialog = false
                    }
                },
            onSave = { newText, newMedia ->
                    val pid = editingPost!!.id
                    editPost(pid, newText, newMedia)
                },
            onPickImage = { uri -> editingPostMedia = editingPostMedia + TempMedia.Image(uri) },
            onPickVideo = { uri -> editingPostMedia = editingPostMedia + TempMedia.Video(uri) },
            onRemoveMedia = { item -> editingPostMedia = editingPostMedia.filter { it != item } })
        }

        if (showEditCommentDialog && editingCommentPair != null) {
            val (post, comment) = editingCommentPair!!
            EditCommentDialogStyled(initialMessage = comment.message, onDismiss = {
                showEditCommentDialog = false
                editingCommentPair = null
        }, onSave = { newMsg ->
                editComment(post.id, comment.id, newMsg)
                showEditCommentDialog = false
                editingCommentPair = null
            })
        }

        showDeletePostId?.let { pid ->
            ConfirmDeleteDialogStyled(
                title = "Delete Post",
                message = "Are you sure you want to delete this post? This action cannot be undone.",
                onDismiss = { showDeletePostId = null },
                onConfirm = {
                    deletePost(pid)
                    showDeletePostId = null
                })
        }

        showDeleteCommentPair?.let { (postId, commentId) ->
            ConfirmDeleteDialogStyled(
                title = "Delete Comment",
                message = "Are you sure you want to delete this comment? This action cannot be undone.",
                onDismiss = { showDeleteCommentPair = null },
                onConfirm = {
                    deleteComment(postId, commentId)
                    showDeleteCommentPair = null
                })
        }

    previewImageUri?.let { uri: Uri ->
            Dialog(
                onDismissRequest = { previewImageUri = null },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.8f))
                        .clickable { previewImageUri = null },
                    contentAlignment = Alignment.Center
                ) {
                    val uriString = uri.toString()
                    val isBase64Image = uriString.startsWith("data:image")

                    if (isBase64Image) {
                        val bitmap = remember(uriString) {
                            try {
                                val base64String = uriString.substringAfter(",")
                                if (base64String.isNotEmpty()) {
                                    val imageBytes = Base64.decode(base64String, Base64.NO_WRAP)
                                    BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                                } else null
                            } catch (e: Exception) {
                                android.util.Log.e("ImageDialog", "Error decoding base64 image: ${e.message}", e)
                                null
                            }
                        }

                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Preview Image",
                                modifier = Modifier
                                    .fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            // Fallback for base64 decode failure
                            AsyncImage(
                                model = uriString,
                                contentDescription = "Preview Image",
                                modifier = Modifier
                                    .fillMaxSize(),
                                contentScale = ContentScale.Fit,
                                error = painterResource(id = R.drawable.profile),
                                placeholder = painterResource(id = R.drawable.profile),
                                onError = {
                                    android.util.Log.w("ImagePreviewDialog", "Error loading base64 preview image")
                                }
                            )
                        }
                    } else {
                        // Regular URI (file://, content://, http://, https://)
                        // Convert network URIs to strings for better Coil compatibility
                        val imageModel = if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
                            uriString // Coil works better with string URLs for network images
                        } else {
                            uri // Local URIs work fine as Uri objects
                        }
                        AsyncImage(
                            model = imageModel,
                            contentDescription = "Preview Image",
                            modifier = Modifier
                                .fillMaxSize(),
                            contentScale = ContentScale.Fit,
                            error = painterResource(id = R.drawable.profile),
                            placeholder = painterResource(id = R.drawable.profile),
                            onError = {
                                android.util.Log.w("ImagePreviewDialog", "Error loading preview image: $imageModel")
                            }
                        )
                    }
                }
            }
        }

    previewVideoUri?.let { uri ->
            VideoPreviewDialog(videoUri = uri, onDismiss = { previewVideoUri = null })
    }
    
    // Flag Details Dialog
    if (showFlagDetailsDialog && selectedPostForDetails != null) {
        FlagDetailsDialog(
            post = selectedPostForDetails!!,
            onDismiss = {
                showFlagDetailsDialog = false
                selectedPostForDetails = null
            }
        )
    }
    
    // Approve Confirmation Dialog
    if (showApproveConfirmDialog && postToApprove != null) {
        ConfirmDeleteDialogStyled(
            title = "Approve Post",
            message = "Are you sure you want to approve this post?",
            onDismiss = {
                showApproveConfirmDialog = false
                postToApprove = null
            },
            onConfirm = {
                moderatePost(postToApprove!!, "approve")
                showApproveConfirmDialog = false
                postToApprove = null
            },
            confirmButtonText = "Approve",
            confirmButtonColor = Color(0xFFFACC15),
            confirmButtonTextColor = Color.Black
        )
    }

    // Reject Confirmation Dialog
    if (showRejectConfirmDialog && postToReject != null) {
        ConfirmDeleteDialogStyled(
            title = "Reject Post",
            message = "Are you sure you want to reject this post? This action cannot be undone.",
            onDismiss = {
                showRejectConfirmDialog = false
                postToReject = null
            },
            onConfirm = {
                // Reject post with AI moderation reason from View Details (same as FlagDetailsDialog)
                val aiModerationReason = formatModerationReason(postToReject!!)
                moderatePost(postToReject!!, "reject", aiModerationReason.ifEmpty { null })
                showRejectConfirmDialog = false
                postToReject = null
            },
            confirmButtonText = "Reject"
        )
    }
    
    // Moderate Dialog
    if (showModerateDialog && selectedPostForModeration != null) {
        ModerateDialog(
            post = selectedPostForModeration!!,
            onDismiss = {
                showModerateDialog = false
                selectedPostForModeration = null
            },
            onApprove = {
                moderatePost(selectedPostForModeration!!, "approve")
            },
            onReject = { reason ->
                moderatePost(selectedPostForModeration!!, "reject", reason)
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterialApi::class)
@Composable
fun ReportPostDialog(
    onDismiss: () -> Unit, onConfirm: (selectedReason: String, optionalComment: String) -> Unit
) {
    var selectedReason by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }
    var comment by remember { mutableStateOf("") }
    val reasons = listOf("Spam", "Harassment", "Inappropriate Content", "Misinformation", "Other")
    val isReportEnabled =
        selectedReason.isNotBlank() && (selectedReason != "Other" || comment.isNotBlank())

    var textFieldWidth by remember { mutableStateOf(0) }
    val reasonFontSize = 16.sp

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
            color = Color.White
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Remove Post",
                    fontSize = 18.sp,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                Text("Select reason for removing this post:")
                Spacer(Modifier.height(8.dp))

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedReason,
                        onValueChange = {},
                        readOnly = true,
                        placeholder = { Text("Reason", fontSize = reasonFontSize) },
                        trailingIcon = {
                            Icon(
                                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        if (selectedReason.isEmpty() || reasons.size > 1) expanded =
                                            !expanded
                                    })
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { coordinates ->
                                textFieldWidth = coordinates.size.width
                            }
                            .clickable {
                                if (selectedReason.isEmpty() || reasons.size > 1) expanded =
                                    !expanded
                            },
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color.Black,
                            cursorColor = Color.Black,
                            unfocusedTextColor = Color(0xFF666666),
                            focusedBorderColor = Color.Black,
                            unfocusedBorderColor = Color(0xFF666666)
                        ),
                        textStyle = TextStyle(fontSize = reasonFontSize)
                    )

                    if (expanded) {
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            modifier = Modifier
                                .width(with(LocalDensity.current) { textFieldWidth.toDp() })
                                .background(Color.White)
                        ) {
                            reasons.filter { it != selectedReason }.forEach { reason ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(Color.White)
                                        .clickable(
                                            indication = null,
                                            interactionSource = remember { MutableInteractionSource() }) {
                                            selectedReason = reason
                                            expanded = false
                                            if (reason != "Other") comment = ""
                                        }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)) {
                                    Text(reason, color = Color.Black, fontSize = reasonFontSize)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                if (selectedReason == "Other") {
                    OutlinedTextField(
                        value = comment,
                        onValueChange = { comment = it },
                        label = { Text("Please specify", color = Color(0xFF666666)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            cursorColor = Color.Black,
                            focusedTextColor = Color.Black,
                            unfocusedTextColor = Color(0xFF666666),
                            focusedBorderColor = Color.Black,
                            unfocusedBorderColor = Color(0xFF666666)
                        ),
                        maxLines = 5,
                        singleLine = false
                    )
                    Spacer(Modifier.height(12.dp))
                }

                Divider()
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.Gray)
                    ) {
                        Text("Cancel", color = Color(0xFF666666))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { onConfirm(selectedReason, comment) },
                        enabled = isReportEnabled,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isReportEnabled) Color(0xFFFACC15) else Color(
                                0xFFEEEEEE
                            ), contentColor = Color.Black
                        )
                    ) {
                        Text("Remove")
                    }
                }
            }
        }
    }
}

@Composable
fun FlagDetailsDialog(
    post: Post,
    onDismiss: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
            color = Color.White
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Header with title and X icon
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Flag Details",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = InterFontFamily
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color(0xFFFACC15)
                        )
                    }
                }
                
                // Horizontal line after title
                Spacer(Modifier.height(8.dp))
                Divider()
                Spacer(Modifier.height(12.dp))
                
                // AI Moderation Reason
                if (post.moderationReason.isNotEmpty()) {
                    Text(
                        "AI Moderation Reason:",
                        fontSize = 14.sp,
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                    Text(
                        post.moderationReason,
                        fontSize = 14.sp,
                        fontFamily = InterFontFamily,
                        color = Color(0xFF666666),
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                
                // Show moderation details from Firebase
                val moderationDetails = post.moderationDetails
                if (moderationDetails != null) {
                    // Check textModeration
                    val textMod = moderationDetails["textModeration"] as? Map<*, *>
                    if (textMod != null && textMod["isFlagged"] == true) {
                        val textReason = textMod["reason"] as? String ?: ""
                        if (textReason.isNotEmpty()) {
                            Text(
                                "Text Moderation:",
                                fontSize = 14.sp,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            Text(
                                textReason,
                                fontSize = 14.sp,
                                fontFamily = InterFontFamily,
                                color = Color(0xFF666666),
                                textAlign = TextAlign.Justify,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                    }
                    
                    // Check imageModeration
                    val imageMod = moderationDetails["imageModeration"] as? List<*>
                    val flaggedImage = imageMod?.firstOrNull { 
                        (it as? Map<*, *>)?.get("isFlagged") == true 
                    } as? Map<*, *>
                    if (flaggedImage != null) {
                        val imageReason = flaggedImage["reason"] as? String ?: ""
                        if (imageReason.isNotEmpty()) {
                            Text(
                                "Image Moderation:",
                                fontSize = 14.sp,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            Text(
                                imageReason,
                                fontSize = 14.sp,
                                fontFamily = InterFontFamily,
                                color = Color(0xFF666666),
                                textAlign = TextAlign.Justify,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                    }
                    
                    // Check videoModeration
                    val videoMod = moderationDetails["videoModeration"] as? List<*>
                    val flaggedVideo = videoMod?.firstOrNull { 
                        (it as? Map<*, *>)?.get("isFlagged") == true 
                    } as? Map<*, *>
                    if (flaggedVideo != null) {
                        val videoReason = flaggedVideo["reason"] as? String ?: ""
                        if (videoReason.isNotEmpty()) {
                            Text(
                                "Video Moderation:",
                                fontSize = 14.sp,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = Color.Black,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                            Text(
                                videoReason,
                                fontSize = 14.sp,
                                fontFamily = InterFontFamily,
                                color = Color(0xFF666666),
                                textAlign = TextAlign.Justify,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ModerateDialog(
    post: Post,
    onDismiss: () -> Unit,
    onApprove: () -> Unit,
    onReject: (String) -> Unit
) {
    var rejectReason by remember { mutableStateOf("") }
    var showRejectReason by remember { mutableStateOf(false) }
    
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
            color = Color.White
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Moderate Post",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = InterFontFamily,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                
                Text(
                    "What action would you like to take?",
                    fontSize = 14.sp,
                    fontFamily = InterFontFamily,
                    color = Color(0xFF666666),
                    modifier = Modifier.padding(bottom = 16.dp)
                )
                
                if (showRejectReason) {
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it },
                        label = { Text("Rejection reason (optional)", color = Color(0xFF666666)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            cursorColor = Color.Black,
                            focusedTextColor = Color.Black,
                            unfocusedTextColor = Color(0xFF666666),
                            focusedBorderColor = Color.Black,
                            unfocusedBorderColor = Color(0xFF666666)
                        ),
                        maxLines = 3
                    )
                    Spacer(Modifier.height(12.dp))
                }
                
                Spacer(Modifier.height(12.dp))
                Divider()
                Spacer(Modifier.height(12.dp))
                
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.Gray)
                    ) {
                        Text("Cancel", color = Color(0xFF666666), fontFamily = InterFontFamily)
                    }
                    
                    Row {
                        if (!showRejectReason) {
                            Button(
                                onClick = { showRejectReason = true },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF44336))
                            ) {
                                Text("Reject", color = Color.White, fontFamily = InterFontFamily)
                            }
                            Spacer(Modifier.width(8.dp))
                        } else {
                            Button(
                                onClick = { onReject(rejectReason) },
                                enabled = true,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF44336))
                            ) {
                                Text("Confirm Reject", color = Color.White, fontFamily = InterFontFamily)
                            }
                            Spacer(Modifier.width(8.dp))
                        }
                        Button(
                            onClick = onApprove,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                        ) {
                            Text("Approve", color = Color.White, fontFamily = InterFontFamily)
                        }
                    }
                }
            }
        }
    }
}

private fun removeTempMedia(it: TempMedia, tempMedia: SnapshotStateList<TempMedia>) {
    tempMedia.remove(it)
}

@Composable
fun PostCard(
    post: Post,
    subtitleColor: Color,
    currentUser: String,
    userId: String? = null, // User ID for checking ownership
    onLikeToggle: () -> Unit,
    onCommentToggle: () -> Unit,
    onAddComment: (String) -> Unit,
    onImageClick: (Uri) -> Unit,
    onVideoClick: (Uri) -> Unit,
    onEditPost: (Post) -> Unit,
    onDeletePost: (Post) -> Unit,
    onEditComment: (Comment) -> Unit,
    onDeleteComment: (Comment) -> Unit,
    isLiking: Boolean = false,
    isHighlighted: Boolean = false, // For notification navigation highlight
    highlightedCommentId: String? = null // For highlighting specific comment
) {
    var newComment by remember { mutableStateOf("") }
    var expanded by remember { mutableStateOf(false) }

    // Highlight effect - similar to tutorial card "mark as unread"
    // Show highlight immediately when isHighlighted is true - STAYS HIGHLIGHTED (no fade out)
    val highlightColor = if (isHighlighted) {
        // Highlight color matching unread notification color (same as tutorial card unread)
        Color(0xFFFFF4C2)
    } else {
        Color.White
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = highlightColor // Change card color directly when highlighted
        ),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CommunityAvatar(
                        profileUrl = post.profileUrl,
                        firstName = post.firstName,
                        size = 40.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        val editedLabel = if (post.edited) " (edited)" else ""
                        Text(
                            "${post.author}$editedLabel",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = InterFontFamily
                        )
                        Text(
                            getTimeAgo(post.timestamp),
                            fontSize = 12.sp,
                            fontFamily = InterFontFamily,
                            color = subtitleColor
                        )
                    }
                }

                // Check ownership using authorId (reliable) instead of author name
                val isOwner = userId != null && post.authorId.isNotEmpty() && post.authorId == userId
                if (isOwner) {
                    Row {
                        IconButton(onClick = { onEditPost(post) }) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit Post",
                                tint = Color.Black
                            )
                        }
                        IconButton(onClick = { onDeletePost(post) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete Post",
                                tint = Color.Red
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            if (post.content.isNotBlank()) {
                Text(
                    text = post.content,
                    fontSize = 14.sp,
                    fontFamily = InterFontFamily,
                    color = subtitleColor,
                    textAlign = TextAlign.Justify,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val isLongContent = post.content.length > 120
            if (isLongContent) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (expanded) "Show less" else "See more",
                        modifier = Modifier.clickable { expanded = !expanded },
                        fontSize = 14.sp,
                        fontFamily = InterFontFamily,
                        color = Color(0xFF666666)
                    )
                }
            }

            // Combine images and videos with their thumbnails
            val mediaItems = remember(post.imageUris, post.videoUris, post.videoThumbnailUrls) {
                post.imageUris.mapIndexed { index, uri -> 
                    Triple(uri, true, null as String?)
                } + post.videoUris.mapIndexed { index, uri ->
                    val thumbnail = if (index < post.videoThumbnailUrls.size) {
                        post.videoThumbnailUrls[index]
                    } else null
                    Triple(uri, false, thumbnail)
                }
            }

            if (mediaItems.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))

                when {
                    mediaItems.size == 1 -> {
                        val (uri, isImage, thumbnail) = mediaItems.first()
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { if (isImage) onImageClick(uri) else onVideoClick(uri) },
                            contentAlignment = Alignment.Center
                        ) {
                            MediaContent(uri, isImage, thumbnail)
                        }
                    }

                    mediaItems.size == 2 -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            mediaItems.forEach { (uri, isImage, thumbnail) ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { if (isImage) onImageClick(uri) else onVideoClick(uri) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    MediaContent(uri, isImage, thumbnail)
                                }
                            }
                        }
                    }

                    else -> {
                        val remainingMedia = mediaItems.size - 2
                        val scrollState = rememberLazyListState()

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp), state = scrollState
                        ) {

                            itemsIndexed(
                                items = mediaItems.take(2),
                                key = { index: Int, item: Triple<Uri, Boolean, String?> -> index }
                            ) { index: Int, item: Triple<Uri, Boolean, String?> ->
                                val (uri, isImage, thumbnail) = item
                                Box(
                                    modifier = Modifier
                                        .width(180.dp)
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (isImage) onImageClick(uri) else onVideoClick(uri)
                                        }, contentAlignment = Alignment.Center
                                ) {
                                    MediaContent(uri, isImage, thumbnail)

                                    if (index == 1) {
                                        val showOverlay by remember {
                                            derivedStateOf {
                                                val visibleIndices =
                                                    scrollState.layoutInfo.visibleItemsInfo.map { it.index }
                                                val remainingVisible =
                                                    (2 until mediaItems.size).any { it in visibleIndices }
                                                !remainingVisible
                                            }
                                        }
                                        if (showOverlay) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = 0.5f))
                                                    .clip(RoundedCornerShape(12.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    "+$remainingMedia",
                                                    color = Color.White,
                                                    fontSize = 24.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = InterFontFamily
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            items(mediaItems.drop(2)) { item ->
                                val (uri, isImage, thumbnail) = item
                                Box(
                                    modifier = Modifier
                                        .width(180.dp)
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (isImage) onImageClick(uri) else onVideoClick(uri)
                                        }, contentAlignment = Alignment.Center
                                ) {
                                    MediaContent(uri, isImage, thumbnail)
                                }
                            }
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onLikeToggle,
                    enabled = !isLiking
                ) {
                    if (isLiking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFFFACC15) // Yellow loading indicator
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.ThumbUp,
                            contentDescription = "Like",
                            modifier = Modifier.size(20.dp),
                            tint = if (post.isLiked) Color(0xFFFACC15) else Color.Black
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    "${post.likes}",
                    fontSize = 14.sp,
                    fontFamily = InterFontFamily,
                    color = subtitleColor
                )

                Spacer(Modifier.width(16.dp))
                IconButton(onClick = onCommentToggle) {
                    Icon(
                        Icons.Default.ModeComment,
                        contentDescription = "Comment",
                        modifier = Modifier.size(20.dp),
                        tint = Color.Black
                    )
                }
                Spacer(Modifier.width(4.dp))
                    Text(
                        "${post.comments.size}",
                        fontSize = 14.sp,
                        fontFamily = InterFontFamily,
                        color = subtitleColor
                    )
            }

            if (post.showComments) {
                Column {
                    post.comments.forEach { comment ->
                        // Highlight effect for comments - similar to tutorial card "mark as unread"
                        // Show highlight immediately when isHighlighted is true - STAYS HIGHLIGHTED (no fade out)
                        val isCommentHighlighted = highlightedCommentId == comment.backendCommentId
                        val commentHighlightColor = if (isCommentHighlighted) {
                            // Highlight color matching unread notification color (same as tutorial card unread)
                            Color(0xFFFFF4C2)
                        } else {
                            Color.Transparent
                        }
                        
                        // Simple comment display - original design
                        // Layout: Buttons always visible on right, comment text can wrap on left
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .background(
                                    commentHighlightColor,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            // Comment content area - takes available space, allows wrapping
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.Top
                            ) {
                                CommunityAvatar(
                                    profileUrl = comment.profileUrl,
                                    firstName = comment.firstName,
                                    size = 28.dp
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val editedTag = if (comment.edited) " (edited)" else ""
                                    Text(
                                        comment.author + editedTag,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = InterFontFamily,
                                        fontSize = 14.sp
                                    )
                                    Text(
                                        "${comment.message} ${getTimeAgo(comment.timestamp)}",
                                        fontSize = 14.sp,
                                        fontFamily = InterFontFamily,
                                        color = subtitleColor,
                                        textAlign = TextAlign.Justify,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                            // Show edit/delete buttons if user owns the comment - always visible on right
                            if (comment.author == currentUser) {
                                Row(
                                    modifier = Modifier.padding(start = 8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    IconButton(
                                        onClick = { onEditComment(comment) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Edit,
                                            contentDescription = "Edit Comment",
                                            tint = Color.Black,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteComment(comment) },
                                        modifier = Modifier.size(40.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Delete,
                                            contentDescription = "Delete Comment",
                                            tint = Color.Red,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = newComment,
                            onValueChange = { newComment = it },
                            placeholder = { Text("Write a reply...", color = Color(0xFF666666)) },
                            modifier = Modifier.weight(1f),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.Black,
                                cursorColor = Color.Black,
                                unfocusedTextColor = Color(0xFF666666),
                                focusedBorderColor = Color.Black,
                                unfocusedBorderColor = Color(0xFF666666)
                            )
                        )
                        IconButton(
                            onClick = {
                                onAddComment(newComment)
                                newComment = ""
                            }, enabled = newComment.isNotBlank()
                        ) {
                            Icon(
                                Icons.Default.Send,
                                contentDescription = "Reply",
                                tint = if (newComment.isNotBlank()) Color.Black else Color(
                                    0xFFEEEEEE
                                )
                            )
                        }
                    }

                }
            }
        }
    }
}

@Composable
fun FlaggedPostCard(
    post: Post,
    subtitleColor: Color,
    currentUser: String,
    userId: String? = null, // User ID for checking ownership
    onLikeToggle: () -> Unit,
    onCommentToggle: () -> Unit,
    onAddComment: (String) -> Unit,
    onImageClick: (Uri) -> Unit,
    onVideoClick: (Uri) -> Unit,
    onEditPost: (Post) -> Unit,
    onDeletePost: (Post) -> Unit,
    onEditComment: (Comment) -> Unit,
    onDeleteComment: (Comment) -> Unit,
    onViewDetails: () -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    isHighlighted: Boolean = false, // For notification navigation highlight
    highlightedCommentId: String? = null // For highlighting specific comment
) {
    // Status badge color
    val statusColor = when (post.status.lowercase()) {
        "approved" -> Color(0xFF4CAF50)
        "rejected" -> Color(0xFFF44336)
        else -> Color(0xFFFF9800) // pending
    }
    
    val statusText = when (post.status.lowercase()) {
        "approved" -> "Approved"
        "rejected" -> "Rejected"
        else -> "Pending"
    }
    
    // Dropdown state for moderation actions
    var expandedDropdown by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) } // For content expansion

    // Card background - match PostCard style (white background)
    val highlightColor = if (isHighlighted) {
        // Highlight color matching unread notification color (same as tutorial card unread)
        Color(0xFFFFF4C2)
    } else {
        Color.White
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = highlightColor
        ),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Status badge and action buttons row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Status badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(statusColor.copy(alpha = 0.15f))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = statusText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = InterFontFamily,
                        color = statusColor
                    )
                }
                
                // Action buttons - Dropdown only (no border, just arrow icon)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Dropdown for moderation - only arrow icon (bigger, black when highlighted)
                    Box {
                        IconButton(
                            onClick = { expandedDropdown = !expandedDropdown }
                        ) {
                            Icon(
                                imageVector = if (expandedDropdown) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                contentDescription = "Actions",
                                tint = if (isHighlighted) Color.Black else Color(0xFFFACC15),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        
                        DropdownMenu(
                            expanded = expandedDropdown,
                            onDismissRequest = { expandedDropdown = false },
                            modifier = Modifier
                                .width(120.dp)
                                .background(Color.White)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.White)
                                    .clickable(
                                        indication = null,
                                        interactionSource = remember { MutableInteractionSource() }
                                    ) {
                                        onApprove()
                                        expandedDropdown = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.ThumbUp,
                                        contentDescription = "Approve",
                                        tint = Color(0xFF4CAF50),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Approve", color = Color(0xFF4CAF50), fontSize = 14.sp, fontFamily = InterFontFamily)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color.White)
                                    .clickable(
                                        indication = null,
                                        interactionSource = remember { MutableInteractionSource() }
                                    ) {
                                        onReject()
                                        expandedDropdown = false
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Reject",
                                        tint = Color(0xFFF44336),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Reject", color = Color(0xFFF44336), fontSize = 14.sp, fontFamily = InterFontFamily)
                                }
                            }
                        }
                    }
                }
            }
            
            Spacer(Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CommunityAvatar(
                        profileUrl = post.profileUrl,
                        firstName = post.firstName,
                        size = 40.dp
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        val editedLabel = if (post.edited) " (edited)" else ""
                        Text(
                            "${post.author}$editedLabel",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = InterFontFamily
                        )
                        Text(
                            getTimeAgo(post.timestamp),
                            fontSize = 12.sp,
                            fontFamily = InterFontFamily,
                            color = subtitleColor
                        )
                    }
                }
                if (post.author == currentUser) {
                    Row {
                        IconButton(onClick = { onEditPost(post) }) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit Post",
                                tint = Color.Black
                            )
                        }
                        IconButton(onClick = { onDeletePost(post) }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete Post",
                                tint = Color.Red
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            if (post.content.isNotBlank()) {
                Text(
                    text = post.content,
                    fontSize = 14.sp,
                    fontFamily = InterFontFamily,
                    color = subtitleColor,
                    textAlign = TextAlign.Justify,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val isLongContent = post.content.length > 120
            if (isLongContent) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (expanded) "Show less" else "See more",
                        modifier = Modifier.clickable { expanded = !expanded },
                        fontSize = 14.sp,
                        fontFamily = InterFontFamily,
                        color = Color(0xFF666666)
                    )
                }
            }

            // Combine images and videos with their thumbnails
            val mediaItems = remember(post.imageUris, post.videoUris, post.videoThumbnailUrls) {
                post.imageUris.mapIndexed { index, uri -> 
                    Triple(uri, true, null as String?)
                } + post.videoUris.mapIndexed { index, uri ->
                    val thumbnail = if (index < post.videoThumbnailUrls.size) {
                        post.videoThumbnailUrls[index]
                    } else null
                    Triple(uri, false, thumbnail)
                }
            }
            
            if (mediaItems.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                when {
                    mediaItems.size == 1 -> {
                        val (uri, isImage, thumbnail) = mediaItems.first()
                        MediaItem(
                            uri,
                            isImage,
                            Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            onImageClick,
                            onVideoClick,
                            thumbnail
                        )
                    }
                    mediaItems.size == 2 -> {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            mediaItems.forEach { (uri, isImage, thumbnail) ->
                                MediaItem(
                                    uri,
                                    isImage,
                                    Modifier
                                        .weight(1f)
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp)),
                                    onImageClick,
                                    onVideoClick,
                                    thumbnail
                                )
                            }
                        }
                    }
                    else -> {
                        val remainingMedia = mediaItems.size - 2
                        val scrollState = rememberLazyListState()
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp), state = scrollState
                        ) {
                            itemsIndexed(mediaItems.take(2)) { index, item ->
                                val (uri, isImage, thumbnail) = item
                                Box(
                                    modifier = Modifier
                                        .width(180.dp)
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (isImage) onImageClick(uri) else onVideoClick(uri)
                                        }, contentAlignment = Alignment.Center
                                ) {
                                    MediaContent(uri, isImage, thumbnail)
                                    if (index == 1) {
                                        val showOverlay by remember {
                                            derivedStateOf {
                                                val visibleIndices =
                                                    scrollState.layoutInfo.visibleItemsInfo.map { it.index }
                                                val remainingVisible =
                                                    (2 until mediaItems.size).any { it in visibleIndices }
                                                !remainingVisible
                                            }
                                        }
                                        if (showOverlay) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(Color.Black.copy(alpha = 0.5f))
                                                    .clip(RoundedCornerShape(12.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(
                                                    "+$remainingMedia",
                                                    color = Color.White,
                                                    fontSize = 24.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    fontFamily = InterFontFamily
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            items(mediaItems.drop(2)) { item ->
                                val (uri, isImage, thumbnail) = item
                                Box(
                                    modifier = Modifier
                                        .width(180.dp)
                                        .height(180.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (isImage) onImageClick(uri) else onVideoClick(uri)
                                        }, contentAlignment = Alignment.Center
                                ) {
                                    MediaContent(uri, isImage, thumbnail)
                                }
                            }
                        }
                    }
                }
                
                // Add VIEW DETAILS text below content/media (black when highlighted, yellow otherwise)
                Spacer(Modifier.height(12.dp))
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onViewDetails() }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "VIEW DETAILS",
                            fontSize = 14.sp,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = if (isHighlighted) Color.Black else Color(0xFFFACC15),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun MediaItem(
    uri: Uri,
    isImage: Boolean,
    modifier: Modifier = Modifier,
    onImageClick: (Uri) -> Unit,
    onVideoClick: (Uri) -> Unit,
    thumbnailUrl: String? = null
) {
    Box(
        modifier = modifier.clickable { if (isImage) onImageClick(uri) else onVideoClick(uri) },
        contentAlignment = Alignment.Center
    ) {
        MediaContent(uri, isImage, thumbnailUrl)
    }
}

@Composable
fun MediaContent(uri: Uri, isImage: Boolean, thumbnailUrl: String? = null) {
    val context = LocalContext.current
    val uriString = uri.toString()
    val isBase64Image = uriString.startsWith("data:image")

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (isImage) {
            if (isBase64Image) {
                // Handle base64 data URI
                val bitmap = remember(uriString) {
                    try {
                        val base64String = uriString.substringAfter(",")
                        if (base64String.isNotEmpty()) {
                            val imageBytes = Base64.decode(base64String, Base64.NO_WRAP)
                            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                        } else null
                    } catch (e: Exception) {
                        null
                    }
                }

                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    AsyncImage(
                        model = uriString,
                        contentDescription = "Image",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                        error = painterResource(id = R.drawable.profile),
                        placeholder = painterResource(id = R.drawable.profile),
                        onError = {
                            android.util.Log.w("MediaContent", "Error loading base64 image")
                        }
                    )
                }
            } else {
                // Handle both local and network URIs
                val imageModel = if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
                    uriString // Coil works better with string URLs for network images
                } else {
                    uri // Local URIs work fine as Uri objects
                }
                AsyncImage(
                    model = imageModel,
                    contentDescription = "Image",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                    error = painterResource(id = R.drawable.profile),
                    placeholder = painterResource(id = R.drawable.profile),
                    onError = {
                        android.util.Log.w("MediaContent", "Error loading image: $imageModel")
                    }
                )
            }
        } else {
            // Video - ALWAYS show thumbnail like Learn section
            // First try base64 thumbnail from backend, then try to generate from video
            val videoThumbnail = remember(thumbnailUrl, uri) {
                if (thumbnailUrl != null && thumbnailUrl.startsWith("data:image")) {
                    // Use provided base64 thumbnail from backend
                    try {
                        val base64String = thumbnailUrl.substringAfter(",")
                        if (base64String.isNotEmpty()) {
                            val imageBytes = Base64.decode(base64String, Base64.NO_WRAP)
                            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                        } else null
                    } catch (e: Exception) {
                        null
                    }
                } else {
                    // Try to generate thumbnail from video URI (works for local videos)
                    // For network videos, try to get frame using getVideoFrame (like Learn section)
                    val isNetworkUri = uriString.startsWith("http://") || uriString.startsWith("https://")
                    if (!isNetworkUri) {
                        getVideoThumbnail(uri, context)
                    } else {
                        // For network videos, try getVideoFrame (same as Learn section)
                        try {
                            getVideoFrame(context, uri)
                        } catch (e: Exception) {
                            null
                        }
                    }
                }
            }

            // Always show video thumbnail (like Learn section)
            Box(modifier = Modifier.fillMaxSize()) {
                if (videoThumbnail != null) {
                    Image(
                        bitmap = videoThumbnail.asImageBitmap(),
                        contentDescription = "Video Thumbnail",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    // Fallback: show black background with video icon
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.PlayArrow,
                            contentDescription = "Video",
                            tint = Color.White,
                            modifier = Modifier.size(48.dp)
                        )
                    }
                }
                // Play icon overlay with circular black background
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = "Play",
                    tint = Color.White,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.Black.copy(alpha = 0.5f), shape = CircleShape)
                        .padding(12.dp)
                        .align(Alignment.Center)
                )
            }
        }
    }
}

private val PREVIEW_ROW_HEIGHT = 180.dp
private val PREVIEW_ITEM_HEIGHT = 180.dp

@Composable
private fun MediaVerticalScrollbar(
    scrollState: ScrollState, previewHeight: Dp, modifier: Modifier = Modifier
) {
    val density = LocalDensity.current

    Box(
        modifier = modifier
            .width(6.dp)
            .fillMaxHeight(), contentAlignment = Alignment.TopCenter
    ) {
        val maxScroll = scrollState.maxValue
        if (maxScroll > 0) {
            val viewportPx = with(density) { previewHeight.toPx() }
            val thumbHeightPx =
                (viewportPx / (viewportPx + maxScroll)).coerceIn(0.08f, 1f) * viewportPx
            val thumbHeightDp = with(density) { thumbHeightPx.toDp() }.coerceAtLeast(18.dp)
            val availablePx = viewportPx - thumbHeightPx
            val fraction = scrollState.value.toFloat() / maxScroll.toFloat()
            val offsetPx = availablePx * fraction
            val offsetDp = with(density) { offsetPx.toDp() }

            Box(
                modifier = Modifier
                    .offset(y = offsetDp)
                    .width(6.dp)
                    .height(thumbHeightDp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.3f))
            )
        }
    }
}

@Composable
fun CreatePostDialog(
    newPostText: String,
    tempMedia: SnapshotStateList<TempMedia>,
    isModerating: Boolean = false,
    onTextChange: (String) -> Unit,
    onDismiss: () -> Unit,
    onPost: () -> Unit,
    onPickImage: () -> Unit,
    onPickVideo: () -> Unit,
    onRemoveMedia: (TempMedia) -> Unit
) {
    val isPostEnabled by remember(newPostText, tempMedia, isModerating) {
        derivedStateOf { (newPostText.isNotBlank() || tempMedia.isNotEmpty()) && !isModerating }
    }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
            color = Color.White
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Create Post",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = InterFontFamily,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                OutlinedTextField(
                    value = newPostText,
                    onValueChange = onTextChange,
                    label = { Text("What’s on your mind?", color = Color(0xFF666666)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.Black,
                        cursorColor = Color.Black,
                        unfocusedTextColor = Color(0xFF666666),
                        focusedBorderColor = Color.Black,
                        unfocusedBorderColor = Color(0xFF666666)
                    ),
                    maxLines = 5
                )

                Spacer(Modifier.height(12.dp))
                Divider()
                Spacer(Modifier.height(12.dp))

                if (tempMedia.isNotEmpty()) {
                    val scrollState = rememberScrollState()
                    val isScrollable = tempMedia.size > 2
                    val paddingEnd = if (isScrollable) 12.dp else 0.dp

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(PREVIEW_ROW_HEIGHT)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(state = scrollState, enabled = isScrollable)
                                .padding(end = paddingEnd),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tempMedia.chunked(2).forEachIndexed { index, rowItems ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(PREVIEW_ITEM_HEIGHT),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (rowItems.size == 1 && index == tempMedia.chunked(2).lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(12.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val media = rowItems.first()
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .clickable { 
                                                        when (media) {
                                                            is TempMedia.Image -> selectedImageUri = media.uri
                                                            is TempMedia.Video -> selectedVideoUri = media.uri
                                                        }
                                                    }
                                            ) {
                                                when (media) {
                                                    is TempMedia.Image -> AsyncImage(
                                                        model = media.uri,
                                                        contentDescription = "Image Preview",
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )

                                                    is TempMedia.Video -> VideoPreviewThumbnail(uri = media.uri)
                                                }
                                            }
                                            IconButton(
                                                onClick = { onRemoveMedia(media) },
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(28.dp)
                                                    .background(
                                                        Color.Black.copy(alpha = 0.5f), CircleShape
                                                    )
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "Remove",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        rowItems.forEach { media ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(12.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .clickable { 
                                                            when (media) {
                                                                is TempMedia.Image -> selectedImageUri = media.uri
                                                                is TempMedia.Video -> selectedVideoUri = media.uri
                                                            }
                                                        }
                                                ) {
                                                    when (media) {
                                                        is TempMedia.Image -> AsyncImage(
                                                            model = media.uri,
                                                            contentDescription = "Image Preview",
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )

                                                        is TempMedia.Video -> VideoPreviewThumbnail(uri = media.uri)
                                                    }
                                                }

                                                IconButton(
                                                    onClick = { onRemoveMedia(media) },
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .size(28.dp)
                                                        .background(
                                                            Color.Black.copy(alpha = 0.5f),
                                                            CircleShape
                                                        )
                                                ) {
                                                    Icon(
                                                        Icons.Default.Close,
                                                        contentDescription = "Remove",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isScrollable) {
                            MediaVerticalScrollbar(
                                scrollState = scrollState,
                                previewHeight = PREVIEW_ROW_HEIGHT,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 2.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Divider()
                    Spacer(Modifier.height(12.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row {
                        IconButton(onClick = onPickImage) {
                            Icon(
                                Icons.Default.Image,
                                contentDescription = "Add Image",
                                tint = Color.Black
                            )
                        }
                        IconButton(onClick = onPickVideo) {
                            Icon(
                                Icons.Default.Videocam,
                                contentDescription = "Add Video",
                                tint = Color.Black
                            )
                        }
                    }

                    Row {
                        TextButton(
                            onClick = onDismiss,
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.Gray)
                        ) {
                            Text("Cancel", color = Color(0xFF666666))
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = onPost,
                            enabled = isPostEnabled,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPostEnabled) Color(0xFFFACC15) else Color(
                                    0xFFEEEEEE
                                ), contentColor = Color.Black
                            )
                        ) {
                            Text("Post")
                        }
                    }
                }
            }
        }
        
        // Image preview dialog
        selectedImageUri?.let { uri: Uri ->
            Dialog(
                onDismissRequest = { selectedImageUri = null },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.8f))
                        .clickable { selectedImageUri = null },
                    contentAlignment = Alignment.Center
                ) {
                    val uriString = uri.toString()
                    val isBase64Image = uriString.startsWith("data:image")

                    if (isBase64Image) {
                        val bitmap = remember(uriString) {
                            try {
                                val base64String = uriString.substringAfter(",")
                                if (base64String.isNotEmpty()) {
                                    val imageBytes = Base64.decode(base64String, Base64.NO_WRAP)
                                    BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                                } else null
                            } catch (e: Exception) {
                                android.util.Log.e("ImageDialog", "Error decoding base64 image: ${e.message}", e)
                                null
                            }
                        }

                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Preview Image",
                                modifier = Modifier
                                    .fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            AsyncImage(
                                model = uriString,
                                contentDescription = "Preview Image",
                                modifier = Modifier
                                    .fillMaxSize(),
                                contentScale = ContentScale.Fit,
                                error = painterResource(id = R.drawable.profile),
                                placeholder = painterResource(id = R.drawable.profile),
                                onError = {
                                    android.util.Log.w("ImagePreviewDialog", "Error loading base64 preview image")
                                }
                            )
                        }
                    } else {
                        val imageModel = if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
                            uriString
                        } else {
                            uri
                        }
                        AsyncImage(
                            model = imageModel,
                            contentDescription = "Preview Image",
                            modifier = Modifier
                                .fillMaxSize(),
                            contentScale = ContentScale.Fit,
                            error = painterResource(id = R.drawable.profile),
                            placeholder = painterResource(id = R.drawable.profile),
                            onError = {
                                android.util.Log.w("ImagePreviewDialog", "Error loading preview image: $imageModel")
                            }
                        )
                    }
                }
            }
        }
        
        // Video preview dialog
        selectedVideoUri?.let { videoUri: Uri ->
            VideoPreviewDialog(videoUri = videoUri, onDismiss = { selectedVideoUri = null })
        }
    }
}

@Composable
fun EditPostDialog(
    initialPost: Post,
    initialMedia: List<TempMedia>,
    isModerating: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (String, List<TempMedia>) -> Unit,
    onPickImage: (Uri) -> Unit = {},
    onPickVideo: (Uri) -> Unit = {},
    onRemoveMedia: (TempMedia) -> Unit = {}
) {
    var updatedText by remember { mutableStateOf(initialPost.content) }
    val updatedMedia = remember { mutableStateListOf<TempMedia>().apply { addAll(initialMedia) } }
    var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }

    val imagePicker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { selectedUri: Uri? ->
            selectedUri?.let {
                updatedMedia.add(TempMedia.Image(it))
                onPickImage(it)
            }
        }
    val videoPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { selectedUri: Uri? ->
            selectedUri?.let {
                updatedMedia.add(TempMedia.Video(it))
                onPickVideo(it)
            }
        }

    val isSaveEnabled by remember(updatedText, updatedMedia) {
        derivedStateOf {
            val textChanged = updatedText != initialPost.content
            val mediaChanged = updatedMedia.map {
                when (it) {
                    is TempMedia.Image -> it.uri
                    is TempMedia.Video -> it.uri
                }
            } != initialMedia.map {
                when (it) {
                    is TempMedia.Image -> it.uri
                    is TempMedia.Video -> it.uri
                }
            }
            (updatedText.isNotBlank() || updatedMedia.isNotEmpty()) && (textChanged || mediaChanged)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
            color = Color.White
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Edit Post",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = InterFontFamily,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                OutlinedTextField(
                    value = updatedText,
                    onValueChange = { updatedText = it },
                    label = { Text("What’s on your mind?", color = Color(0xFF666666)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.Black,
                        cursorColor = Color.Black,
                        unfocusedTextColor = Color(0xFF666666),
                        focusedBorderColor = Color.Black,
                        unfocusedBorderColor = Color(0xFF666666)
                    ),
                    maxLines = 5
                )

                Spacer(Modifier.height(12.dp))
                Divider()
                Spacer(Modifier.height(12.dp))

                if (updatedMedia.isNotEmpty()) {
                    val scrollState = rememberScrollState()
                    val isScrollable = updatedMedia.size > 2
                    val paddingEnd = if (isScrollable) 12.dp else 0.dp

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(PREVIEW_ROW_HEIGHT)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(state = scrollState, enabled = isScrollable)
                                .padding(end = paddingEnd),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            updatedMedia.chunked(2).forEachIndexed { index, rowItems ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(PREVIEW_ITEM_HEIGHT),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (rowItems.size == 1 && index == updatedMedia.chunked(2).lastIndex) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(12.dp)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val media = rowItems.first()
                                            when (media) {
                                                is TempMedia.Image -> {
                                                    val uriString = media.uri.toString()
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clickable { selectedImageUri = media.uri }
                                                    ) {
                                                        if (uriString.startsWith("data:image")) {
                                                            val bitmap = remember(uriString) {
                                                                try {
                                                                    val base64String = uriString.substringAfter(",")
                                                                    if (base64String.isNotEmpty()) {
                                                                        val imageBytes = Base64.decode(base64String, Base64.NO_WRAP)
                                                                        BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                                                                    } else null
                                                                } catch (e: Exception) {
                                                                    android.util.Log.e("EditPostDialog", "Error decoding base64: ${e.message}")
                                                                    null
                                                                }
                                                            }
                                                            if (bitmap != null) {
                                                                Image(
                                                                    bitmap = bitmap.asImageBitmap(),
                                                                    contentDescription = "Image Preview",
                                                                    contentScale = ContentScale.Crop,
                                                                    modifier = Modifier.fillMaxSize()
                                                                )
                                                            } else {
                                                                AsyncImage(
                                                                    model = uriString,
                                                                    contentDescription = "Image Preview",
                                                                    contentScale = ContentScale.Crop,
                                                                    modifier = Modifier.fillMaxSize()
                                                                )
                                                            }
                                                        } else {
                                                            val imageModel = if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
                                                                uriString
                                                            } else {
                                                                media.uri
                                                            }
                                                            AsyncImage(
                                                                model = imageModel,
                                                                contentDescription = "Image Preview",
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize()
                                                            )
                                                        }
                                                    }
                                                }
                                                is TempMedia.Video -> {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .clickable { selectedVideoUri = media.uri }
                                                    ) {
                                                        VideoPreviewThumbnail(uri = media.uri)
                                                    }
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    updatedMedia.remove(media)
                                                    onRemoveMedia(media)
                                                },
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(28.dp)
                                                    .background(
                                                        Color.Black.copy(alpha = 0.5f), CircleShape
                                                    )
                                            ) {
                                                Icon(
                                                    Icons.Default.Close,
                                                    contentDescription = "Remove",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        rowItems.forEach { media ->
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight()
                                                    .clip(RoundedCornerShape(12.dp)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                when (media) {
                                                    is TempMedia.Image -> {
                                                        val uriString = media.uri.toString()
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .clickable { selectedImageUri = media.uri }
                                                        ) {
                                                            if (uriString.startsWith("data:image")) {
                                                                val bitmap = remember(uriString) {
                                                                    try {
                                                                        val base64String = uriString.substringAfter(",")
                                                                        if (base64String.isNotEmpty()) {
                                                                            val imageBytes = Base64.decode(base64String, Base64.NO_WRAP)
                                                                            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                                                                        } else null
                                                                    } catch (e: Exception) {
                                                                        android.util.Log.e("EditPostDialog", "Error decoding base64: ${e.message}")
                                                                        null
                                                                    }
                                                                }
                                                                if (bitmap != null) {
                                                                    Image(
                                                                        bitmap = bitmap.asImageBitmap(),
                                                                        contentDescription = "Image Preview",
                                                                        contentScale = ContentScale.Crop,
                                                                        modifier = Modifier.fillMaxSize()
                                                                    )
                                                                } else {
                                                                    AsyncImage(
                                                                        model = uriString,
                                                                        contentDescription = "Image Preview",
                                                                        contentScale = ContentScale.Crop,
                                                                        modifier = Modifier.fillMaxSize()
                                                                    )
                                                                }
                                                            } else {
                                                                val imageModel = if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
                                                                    uriString
                                                                } else {
                                                                    media.uri
                                                                }
                                                                AsyncImage(
                                                                    model = imageModel,
                                                                    contentDescription = "Image Preview",
                                                                    contentScale = ContentScale.Crop,
                                                                    modifier = Modifier.fillMaxSize()
                                                                )
                                                            }
                                                        }
                                                    }
                                                    is TempMedia.Video -> {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .clickable { selectedVideoUri = media.uri }
                                                        ) {
                                                            VideoPreviewThumbnail(uri = media.uri)
                                                        }
                                                    }
                                                }

                                                IconButton(
                                                    onClick = {
                                                        updatedMedia.remove(media)
                                                        onRemoveMedia(media)
                                                    },
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .size(28.dp)
                                                        .background(
                                                            Color.Black.copy(alpha = 0.5f),
                                                            CircleShape
                                                        )
                                                ) {
                                                    Icon(
                                                        Icons.Default.Close,
                                                        contentDescription = "Remove",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (isScrollable) {
                            MediaVerticalScrollbar(
                                scrollState = scrollState,
                                previewHeight = PREVIEW_ROW_HEIGHT,
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(end = 2.dp)
                            )
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    Divider()
                    Spacer(Modifier.height(12.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row {
                        IconButton(onClick = { imagePicker.launch("image/*") }) {
                            Icon(
                                Icons.Default.Image,
                                contentDescription = "Add Image",
                                tint = Color.Black
                            )
                        }
                        IconButton(onClick = { videoPicker.launch("video/*") }) {
                            Icon(
                                Icons.Default.Videocam,
                                contentDescription = "Add Video",
                                tint = Color.Black
                            )
                        }
                    }

                    Row {
                        TextButton(
                            onClick = onDismiss,
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.Gray)
                        ) {
                            Text("Cancel", color = Color(0xFF666666))
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { onSave(updatedText, updatedMedia.toList()) },
                            enabled = isSaveEnabled,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSaveEnabled) Color(0xFFFACC15) else Color(
                                    0xFFEEEEEE
                                ), contentColor = Color.Black
                            )
                        ) {
                            Text("Save")
                        }
                    }
                }
            }
        }
        
        // Image preview dialog
        selectedImageUri?.let { uri: Uri ->
            Dialog(
                onDismissRequest = { selectedImageUri = null },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false
                )
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.8f))
                        .clickable { selectedImageUri = null },
                    contentAlignment = Alignment.Center
                ) {
                    val uriString = uri.toString()
                    val isBase64Image = uriString.startsWith("data:image")

                    if (isBase64Image) {
                        val bitmap = remember(uriString) {
                            try {
                                val base64String = uriString.substringAfter(",")
                                if (base64String.isNotEmpty()) {
                                    val imageBytes = Base64.decode(base64String, Base64.NO_WRAP)
                                    BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
                                } else null
                            } catch (e: Exception) {
                                android.util.Log.e("ImageDialog", "Error decoding base64 image: ${e.message}", e)
                                null
                            }
                        }

                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Preview Image",
                                modifier = Modifier
                                    .fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            AsyncImage(
                                model = uriString,
                                contentDescription = "Preview Image",
                                modifier = Modifier
                                    .fillMaxSize(),
                                contentScale = ContentScale.Fit,
                                error = painterResource(id = R.drawable.profile),
                                placeholder = painterResource(id = R.drawable.profile),
                                onError = {
                                    android.util.Log.w("ImagePreviewDialog", "Error loading base64 preview image")
                                }
                            )
                        }
                    } else {
                        val imageModel = if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
                            uriString
                        } else {
                            uri
                        }
                        AsyncImage(
                            model = imageModel,
                            contentDescription = "Preview Image",
                            modifier = Modifier
                                .fillMaxSize(),
                            contentScale = ContentScale.Fit,
                            error = painterResource(id = R.drawable.profile),
                            placeholder = painterResource(id = R.drawable.profile),
                            onError = {
                                android.util.Log.w("ImagePreviewDialog", "Error loading preview image: $imageModel")
                            }
                        )
                    }
                }
            }
        }
        
        // Video preview dialog
        selectedVideoUri?.let { videoUri: Uri ->
            VideoPreviewDialog(videoUri = videoUri, onDismiss = { selectedVideoUri = null })
        }
    }
}

@Composable
fun EditCommentDialogStyled(
    initialMessage: String, onDismiss: () -> Unit, onSave: (String) -> Unit
) {
    var text by remember { mutableStateOf(initialMessage) }

    val isSaveEnabled = text.isNotBlank() && text != initialMessage

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
            color = Color.White
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Edit Comment",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = InterFontFamily,
                    modifier = Modifier.padding(bottom = 12.dp)
                )

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.Black,
                        cursorColor = Color.Black,
                        unfocusedTextColor = Color(0xFF666666),
                        focusedBorderColor = Color.Black,
                        unfocusedBorderColor = Color(0xFF666666)
                    ),
                    maxLines = 5
                )

                Spacer(Modifier.height(12.dp))
                Divider()
                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        colors = ButtonDefaults.textButtonColors(contentColor = Color.Gray)
                    ) {
                        Text("Cancel", color = Color(0xFF666666))
                    }

                    Spacer(Modifier.width(8.dp))

                    Button(
                        onClick = { onSave(text) },
                        enabled = isSaveEnabled,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isSaveEnabled) Color(0xFFFACC15) else Color(
                                0xFFEEEEEE
                            ), contentColor = if (isSaveEnabled) Color.Black else Color.Gray
                        )
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmDeleteDialogStyled(
    title: String, 
    message: String, 
    onDismiss: () -> Unit, 
    onConfirm: () -> Unit,
    confirmButtonText: String = "Delete",
    confirmButtonColor: Color = Color.Red,
    confirmButtonTextColor: Color = Color.White
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 8.dp,
            color = Color.White,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = InterFontFamily,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
                Text(message, color = Color(0xFF666666))

                Spacer(Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(
                        onClick = onDismiss, colors = ButtonDefaults.textButtonColors(
                            contentColor = Color.Gray
                        )
                    ) {
                        Text("Cancel", color = Color(0xFF666666))
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onConfirm, colors = ButtonDefaults.buttonColors(
                            containerColor = confirmButtonColor, contentColor = confirmButtonTextColor
                        )
                    ) {
                        Text(confirmButtonText)
                    }
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun VideoPreviewDialog(videoUri: Uri, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var player: ExoPlayer? by remember { mutableStateOf(null) }

    DisposableEffect(videoUri) {
        val exoPlayer = ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(videoUri))
                prepare()
                playWhenReady = true
            }
            player = exoPlayer

        onDispose {
            exoPlayer.release()
            player = null
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, videoUri)
        val videoWidth =
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt()
                ?: 16
        val videoHeight =
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt()
                ?: 9
        val aspectRatio = videoWidth.toFloat() / videoHeight.toFloat()

        Box(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .aspectRatio(aspectRatio)
        ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            this.player = player
                            this.useController = true
                            this.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            this.setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        }
                }, modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
fun VideoPreviewThumbnail(uri: Uri) {
    val context = LocalContext.current
    val thumbnail = remember(uri) { getVideoThumbnail(uri, context) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(12.dp))
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail.asImageBitmap(),
                contentDescription = "Video Thumbnail",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            )
        }

        Icon(
            imageVector = Icons.Default.PlayArrow,
            contentDescription = "Play Video",
            tint = Color.White,
            modifier = Modifier
                .size(48.dp)
                .align(Alignment.Center)
                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
                .padding(12.dp)
        )
    }
}

@Preview(showBackground = true)
@Composable
fun PreviewCommunitySpaceManagementScreen() {
    CommunitySpaceManagementScreen()
}