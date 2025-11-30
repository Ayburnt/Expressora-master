@file:OptIn(UnstableApi::class)

package com.example.expressora.dashboard.user.community_space

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.util.Log
import android.widget.Toast
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.example.expressora.auth.LoginActivity
import com.example.expressora.utils.RoleValidationUtil
import com.example.expressora.backend.PostRepository
import com.example.expressora.backend.CreatePostRequest
import com.example.expressora.models.Post as BackendPost
import com.example.expressora.models.PostComment
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ModeComment
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Divider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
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
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.expressora.R
import com.example.expressora.components.top_nav.TopNav
import com.example.expressora.components.top_nav.rememberNotificationCount
import com.example.expressora.components.user_bottom_nav.BottomNav
import com.example.expressora.components.user_top_nav2.TopTabNav2
import com.example.expressora.dashboard.user.learn.LearnActivity
import com.example.expressora.dashboard.user.notification.NotificationActivity
import com.example.expressora.dashboard.user.quiz.QuizActivity
import com.example.expressora.dashboard.user.settings.SettingsActivity
import com.example.expressora.dashboard.user.translation.TranslationActivity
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

// UI Models (for display, mapped from backend models)
data class Comment(
    val id: String,
    val author: String,
    val avatarRes: Int = R.drawable.profile,
    val profileUrl: String = "", // Profile picture URL from Firestore
    val firstName: String = "", // First name for avatar display
    val message: String,
    val timestamp: Long = System.currentTimeMillis(),
    var edited: Boolean = false,
    val status: String = "approved", // "approved", "rejected", "deleted"
    val userId: String = "", // User ID of comment author
    var likes: Int = 0, // Number of likes
    var isLiked: Boolean = false, // Whether current user liked this comment
    val parentCommentId: String? = null, // For replies - ID of parent comment
    val replies: MutableList<Comment> = mutableListOf() // Replies to this comment
)

data class Post(
    val id: String,
    val author: String,
    val avatarRes: Int = R.drawable.profile,
    val profileUrl: String = "", // Profile picture URL from Firestore
    val firstName: String = "", // First name for avatar display
    val content: String,
    val imageUris: List<Uri> = emptyList(),
    val videoUris: List<Uri> = emptyList(),
    val videoThumbnailUrls: List<String> = emptyList(), // Base64 thumbnails for videos
    var likes: Int = 0,
    var comments: MutableList<Comment> = mutableListOf(),
    var isLiked: Boolean = false,
    var showComments: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(), // Display timestamp (updatedAt if edited, createdAt if not)
    var edited: Boolean = false,
    val updatedAt: Long? = null, // Store updatedAt for sorting edited posts correctly
    val status: String = "approved", // For filtering
    val authorId: String = "" // Author user ID for filtering
)

// Reusable Avatar Component (like Settings)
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

// Helper function to get userId from email
suspend fun getUserIdFromEmail(email: String): String? {
    return try {
        val firestore = FirebaseFirestore.getInstance()
        val snapshot = firestore.collection("users").whereEqualTo("email", email).get().await()
        if (!snapshot.isEmpty) snapshot.documents[0].id else null
    } catch (e: Exception) {
        null
    }
}

// Helper function to get userName from userId
suspend fun getUserNameFromId(userId: String): String {
    return try {
        val firestore = FirebaseFirestore.getInstance()
        val doc = firestore.collection("users").document(userId).get().await()
        if (doc.exists()) {
            val firstName = doc.getString("firstName") ?: ""
            val lastName = doc.getString("lastName") ?: ""
            if (firstName.isNotEmpty() || lastName.isNotEmpty()) {
                "$firstName $lastName".trim()
            } else {
                doc.getString("email")?.substringBefore("@") ?: "User"
            }
        } else {
            "User"
        }
    } catch (e: Exception) {
        "User"
    }
}

// Helper function to get firstName from userId
suspend fun getFirstNameFromId(userId: String): String {
    return try {
        val firestore = FirebaseFirestore.getInstance()
        val doc = firestore.collection("users").document(userId).get().await()
        if (doc.exists()) {
            doc.getString("firstName") ?: ""
        } else {
            ""
        }
    } catch (e: Exception) {
        ""
    }
}

// Helper function to get profile picture URL from userId
suspend fun getProfileUrlFromId(userId: String): String {
    return try {
        val firestore = FirebaseFirestore.getInstance()
        val doc = firestore.collection("users").document(userId).get().await()
        if (doc.exists()) {
            // Check both "profile" and "profilePicture" fields
            doc.getString("profile") ?: doc.getString("profilePicture") ?: ""
        } else {
            ""
        }
    } catch (e: Exception) {
        ""
    }
}

// Helper function to check if user has firstname and lastname set
suspend fun hasFirstNameLastName(userId: String): Boolean {
    return try {
        val firestore = FirebaseFirestore.getInstance()
        val doc = firestore.collection("users").document(userId).get().await()
        if (doc.exists()) {
            val firstName = doc.getString("firstName") ?: ""
            val lastName = doc.getString("lastName") ?: ""
            firstName.isNotEmpty() && lastName.isNotEmpty()
        } else {
            false
        }
    } catch (e: Exception) {
        false
    }
}

// Helper function to convert BackendPost to UI Post
suspend fun BackendPost.toUIPost(context: Context): Post {
    val imageUris = imageUrls.mapNotNull { url ->
        try {
            Uri.parse(url)
        } catch (e: Exception) {
            android.util.Log.e("toUIPost", "Error parsing image URI: $url", e)
            null
        }
    }
    val videoUris = videoUrls.mapNotNull { url ->
        try {
            Uri.parse(url)
        } catch (e: Exception) {
            android.util.Log.e("toUIPost", "Error parsing video URI: $url", e)
            null
        }
    }
    
    // Check if post has been TRULY edited by owner (content edit: text, image, or video)
    // Threshold: at least 10 seconds difference to ensure it's an actual edit, not just creation
    // Backend only updates updatedAt when owner edits content (not on likes/comments/moderation)
    val isEdited = if (updatedAt != null && createdAt != null) {
        val updatedTime = updatedAt.time
        val createdTime = createdAt.time
        val timeDifference = updatedTime - createdTime
        // Only consider edited if difference is at least 10 seconds
        // This ensures only actual content edits are marked as edited
        timeDifference >= 10000 // 10 seconds threshold
    } else {
        false
    }
    
    // Use the most recent timestamp (max of createdAt and updatedAt) for sorting
    // This ensures newly created posts appear before older edited posts
    val timestamp = maxOf(
        createdAt?.time ?: 0L,
        updatedAt?.time ?: 0L
    ).takeIf { it > 0 } ?: System.currentTimeMillis()
    
    // Fetch profile picture URL, author name, and firstName from Firestore (accurate data)
    val profileUrl = getProfileUrlFromId(authorId)
    val authorNameFromFirestore = getUserNameFromId(authorId)
    val firstName = getFirstNameFromId(authorId)
    
    return Post(
        id = id,
        author = authorNameFromFirestore.ifEmpty { authorEmail.substringBefore("@") },
        avatarRes = R.drawable.profile, // Fallback if profileUrl is empty
        profileUrl = profileUrl,
        firstName = firstName,
        content = content,
        imageUris = imageUris,
        videoUris = videoUris,
        videoThumbnailUrls = videoThumbnailUrls, // Store video thumbnails
        likes = likes,
        comments = mutableListOf(), // Will be loaded separately
        isLiked = isLiked,
        showComments = false,
        timestamp = timestamp,
        edited = isEdited,
        updatedAt = updatedAt?.time, // Store updatedAt for sorting
        status = status,
        authorId = authorId
    )
}

// Helper function to convert PostComment to UI Comment
suspend fun PostComment.toUIComment(): Comment {
    // Check if comment has been TRULY edited by owner (not from like)
    // Threshold: at least 2 seconds difference to avoid false positives
    val isEdited = if (updatedAt != null && createdAt != null) {
        val updatedTime = updatedAt.time
        val createdTime = createdAt.time
        val timeDifference = updatedTime - createdTime
        // Only consider edited if difference is at least 2 seconds
        timeDifference >= 2000 // 2 seconds threshold
    } else {
        false
    }
    
    // Use updatedAt timestamp if comment was edited (edit time), otherwise use createdAt (creation time)
    // Edited comments show edit time, non-edited comments show creation time
    val timestamp = if (isEdited && updatedAt != null) {
        updatedAt.time // Edit time for edited comments
    } else {
        createdAt?.time ?: System.currentTimeMillis() // Creation time for non-edited comments
    }
    
    // Fetch profile picture URL, author name, and firstName from Firestore (accurate data)
    val profileUrl = getProfileUrlFromId(userId)
    val authorNameFromFirestore = getUserNameFromId(userId)
    val firstName = getFirstNameFromId(userId)
    
    // Convert nested replies (Facebook-style structure)
    val uiReplies = replies.map { reply ->
        // Recursively convert reply to UI Comment
        val replyProfileUrl = getProfileUrlFromId(reply.userId)
        val replyAuthorName = getUserNameFromId(reply.userId)
        val replyFirstName = getFirstNameFromId(reply.userId)
        val replyIsEdited = if (reply.updatedAt != null && reply.createdAt != null) {
            val timeDifference = reply.updatedAt.time - reply.createdAt.time
            timeDifference >= 2000 // 2 seconds threshold
        } else false
        val replyTimestamp = if (replyIsEdited && reply.updatedAt != null) {
            reply.updatedAt.time // Edit time for edited replies
        } else {
            reply.createdAt?.time ?: System.currentTimeMillis() // Creation time for non-edited replies
        }
        
        Comment(
            id = reply.id,
            author = replyAuthorName.ifEmpty { reply.userEmail.substringBefore("@") },
            avatarRes = R.drawable.profile,
            profileUrl = replyProfileUrl,
            firstName = replyFirstName,
            message = reply.message,
            timestamp = replyTimestamp,
            edited = replyIsEdited,
            status = reply.status,
            userId = reply.userId,
            likes = reply.likes,
            isLiked = reply.isLiked,
            parentCommentId = parentCommentId, // Replies have parent comment ID
            replies = mutableListOf() // Replies don't have nested replies (flat structure)
        )
    }.toMutableList()
    
    return Comment(
        id = id,
        author = authorNameFromFirestore.ifEmpty { userEmail.substringBefore("@") },
        avatarRes = R.drawable.profile, // Fallback if profileUrl is empty
        profileUrl = profileUrl,
        firstName = firstName,
        message = message,
        timestamp = timestamp,
        edited = isEdited,
        status = status,
        userId = userId,
        likes = likes,
        isLiked = isLiked,
        parentCommentId = parentCommentId, // Set from PostComment
        replies = uiReplies // Nested replies from backend (Facebook-style)
    )
}

// Get video frame (like Learn section) - works for both local and network videos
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

// Removed - using backend-generated IDs now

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

class CommunitySpaceActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Get postId and commentId from Intent (from notification click)
        val postId = intent.getStringExtra("postId")
        val commentId = intent.getStringExtra("commentId")
        
        // Validate role before showing screen - redirect to login if not user role
        RoleValidationUtil.validateRoleAndRedirect(this, "user") { isValid ->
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
                CommunitySpaceScreen(targetPostId = postId, targetCommentId = commentId)
            }
            } // Close setContent
        } // Close validateRoleAndRedirect lambda
    } // Close onCreate
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunitySpaceScreen(targetPostId: String? = null, targetCommentId: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sharedPref = remember { context.getSharedPreferences("user_session", Context.MODE_PRIVATE) }
    val userEmail = remember { sharedPref.getString("user_email", "") ?: "" }
    val userRole = remember { sharedPref.getString("user_role", "user") ?: "user" }

    // Dynamic notification count from Firebase
    val notificationCount = rememberNotificationCount(userEmail, userRole)
    
    // Track highlighted post/comment for notification navigation
    var highlightedPostId by remember { mutableStateOf<String?>(null) }
    var highlightedCommentId by remember { mutableStateOf<String?>(null) }

    val postRepository = remember { PostRepository() }
    var userId by remember { mutableStateOf<String?>(null) }
    var currentUserName by remember { mutableStateOf("User") }
    var isLoadingPosts by remember { mutableStateOf(true) } // Start with true for initial load
    var isLoadingMyPosts by remember { mutableStateOf(true) } // Separate loading state for My Posts tab

    val bgColor = Color(0xFFF8F8F8)
    val subtitleColor = Color(0xFF666666)

    val tempMedia = remember { mutableStateListOf<TempMedia>() }

    var posts by remember { mutableStateOf<List<Post>>(emptyList()) }
    var myPosts by remember { mutableStateOf<List<Post>>(emptyList()) }
    var selectedPostTab by remember { mutableStateOf(0) } // 0 = All Posts, 1 = My Posts
    
    // Loading states for interactions
    var isLikingPost by remember { mutableStateOf<String?>(null) } // Post ID being liked
    var isLikingComment by remember { mutableStateOf<Pair<String, String>?>(null) } // (postId, commentId) being liked
    var isReplyingComment by remember { mutableStateOf<Pair<String, String>?>(null) } // (postId, commentId) being replied to
    var isAddingComment by remember { mutableStateOf<String?>(null) } // Post ID being commented on

    var searchQuery by remember { mutableStateOf("") }
    var isRefreshing by remember { mutableStateOf(false) }
    val swipeRefreshState = rememberSwipeRefreshState(isRefreshing)
    val listState = rememberLazyListState()

    var previewImageUri by remember { mutableStateOf<Uri?>(null) }
    var previewVideoUri by remember { mutableStateOf<Uri?>(null) }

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
    var isEditingPost by remember { mutableStateOf(false) }

    var editingCommentPair by remember { mutableStateOf<Pair<Post, Comment>?>(null) }
    var showEditCommentDialog by remember { mutableStateOf(false) }
    var isEditingComment by remember { mutableStateOf(false) }

    var showDeletePostId by remember { mutableStateOf<String?>(null) }
    var showDeleteCommentPair by remember { mutableStateOf<Pair<String, String>?>(null) }
    var showReportDialog by remember { mutableStateOf<String?>(null) }

    var newPostText by remember { mutableStateOf("") }
    var showCreateDialog by remember { mutableStateOf(false) }
    var isCreatingPost by remember { mutableStateOf(false) }

    var fabOffsetX by rememberSaveable { mutableStateOf(0f) }
    var fabOffsetY by rememberSaveable { mutableStateOf(0f) }

    // Update time display every minute
    var currentTime by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60000) // Update every minute
            currentTime = System.currentTimeMillis()
        }
    }

    // Load comments for a post
    fun loadCommentsForPost(
        repo: PostRepository,
        postId: String,
        onLoaded: (List<Comment>) -> Unit
    ) {
        scope.launch {
            Log.d("CommunitySpace", "Loading comments for post: $postId")
            val result = repo.getComments(postId)
            when {
                result.isSuccess -> {
                    val response = result.getOrNull()
                    if (response != null && response.success) {
                        Log.d("CommunitySpace", "Comments loaded successfully - total: ${response.comments.size}")
                        // Convert comments with profile pictures (suspend function) - properly await all
                        // Handle replies - attach them to parent comments
                        val allComments = response.comments.map { comment ->
                            async {
                                comment.toUIComment()
                            }
                        }.awaitAll()
                        
                        // Separate parent comments and replies
                        val parentComments = allComments.filter { it.parentCommentId == null }
                        val replies = allComments.filter { it.parentCommentId != null }
                        
                        Log.d("CommunitySpace", "Parent comments: ${parentComments.size}, Replies: ${replies.size}")
                        
                        // Attach replies to their parent comments
                        val commentsWithReplies = parentComments.map { parent ->
                            val commentReplies = replies.filter { it.parentCommentId == parent.id }
                            if (commentReplies.isNotEmpty()) {
                                Log.d("CommunitySpace", "Comment ${parent.id} has ${commentReplies.size} replies")
                            }
                            parent.copy(replies = commentReplies.toMutableList())
                        }
                        
                        Log.d("CommunitySpace", "Final comments with replies: ${commentsWithReplies.size}")
                        onLoaded(commentsWithReplies)
                    } else {
                        Log.w("CommunitySpace", "Failed to load comments - response was null or not successful")
                    }
                }

                result.isFailure -> {
                    val exception = result.exceptionOrNull()
                    Log.e(
                        "CommunitySpace",
                        "Error loading comments: ${exception?.message ?: "Unknown error"}"
                    )
                }
            }
        }
    }

    // Load posts from backend
    fun loadPostsFromBackend(repo: PostRepository, uid: String, ctx: Context) {
        scope.launch {
            isLoadingPosts = true
            isLoadingMyPosts = true
            try {
                // Load all posts
                val allPostsResult = repo.getPosts(page = 1, limit = 100, userId = uid)
                when {
                    allPostsResult.isSuccess -> {
                        val response = allPostsResult.getOrNull()
                        if (response != null && response.success) {
                            // Convert posts with profile pictures (suspend function) - properly await all
                            // Use async/awaitAll within coroutine scope
                            val uiPosts = response.posts.map { backendPost ->
                                async {
                                    // Compute isLiked state from likedBy array if uid is available
                                    val computedIsLiked = if (uid.isNotEmpty()) {
                                        backendPost.likedBy.contains(uid)
                                    } else {
                                        backendPost.isLiked
                                    }
                                    // Create a modified backendPost with computed isLiked
                                    val modifiedBackendPost = backendPost.copy(isLiked = computedIsLiked)
                                    modifiedBackendPost.toUIPost(ctx)
                                }
                            }.awaitAll()
                            // Sort posts: edited posts first (by updatedAt desc), then non-edited (by createdAt desc)
                            // This ensures only truly edited posts appear at the top
                            // Sort all posts by timestamp (most recent first), regardless of edited status
                            posts = uiPosts.sortedByDescending { it.updatedAt ?: it.timestamp }
                            
                            // Filter my posts by authorId and ensure comments are closed
                            // Sort all posts by timestamp (most recent first), regardless of edited status
                            val allMyPosts = uiPosts.filter { post ->
                                post.authorId == uid
                            }.map { post ->
                                post.copy(showComments = false) // Ensure comments are closed in My Posts
                            }
                            myPosts = allMyPosts.sortedByDescending { it.updatedAt ?: it.timestamp }
                            
                            // Load comments for each post
                            posts.forEach { post ->
                                loadCommentsForPost(repo, post.id) { comments: List<Comment> ->
                                    posts = posts.map { p ->
                                        if (p.id == post.id) p.copy(comments = comments.toMutableList()) else p
                                    }
                                    myPosts = myPosts.map { p ->
                                        if (p.id == post.id) p.copy(comments = comments.toMutableList()) else p
                                    }
                                }
                            }
                        } else {
                            Toast.makeText(
                                ctx,
                                response?.message ?: "Failed to load posts",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }

                    allPostsResult.isFailure -> {
                        val exception = allPostsResult.exceptionOrNull()
                        Toast.makeText(
                            ctx,
                            "Error loading posts: ${exception?.message ?: "Unknown error"}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: Exception) {
                Toast.makeText(ctx, "Error: ${e.message}", Toast.LENGTH_SHORT).show()
            } finally {
                isLoadingPosts = false
                isLoadingMyPosts = false
            }
        }
    }

    // Load user info and posts on start
    LaunchedEffect(userEmail) {
        if (userEmail.isNotEmpty()) {
            // Get userId from Firestore
            userId = getUserIdFromEmail(userEmail)
            userId?.let { uid ->
                // Get user name
                currentUserName = getUserNameFromId(uid)
                // Load posts
                loadPostsFromBackend(postRepository, uid, context)
            }
        }
    }
    
    // Load posts on initial composition and when tab changes
    LaunchedEffect(selectedPostTab) {
        userId?.let { uid ->
            when (selectedPostTab) {
                0 -> {
                    // All Posts tab - show loading if posts are empty
                    if (posts.isEmpty()) {
                        isLoadingPosts = true
                        loadPostsFromBackend(postRepository, uid, context)
                    }
                }
                1 -> {
                    // My Posts tab - show loading if myPosts are empty
                    if (myPosts.isEmpty()) {
                        isLoadingMyPosts = true
                        loadPostsFromBackend(postRepository, uid, context)
                    }
                }
            }
        }
    }
    
    // Real-time listener for posts - updates automatically
    LaunchedEffect(userId, selectedPostTab) {
        userId?.let { uid ->
            isLoadingPosts = true
            isLoadingMyPosts = true
            
            // Determine if we're showing all posts or my posts
            val isMyPostsTab = selectedPostTab == 1
            
            // Start real-time listener
            postRepository.getPostsRealtime(userId = if (isMyPostsTab) uid else null)
                .collectLatest { firebasePosts ->
                    // Convert Firebase posts to UI posts (need profile pictures)
                    scope.launch(Dispatchers.IO) {
                        val uiPosts = firebasePosts.map { backendPost ->
                            // Compute isLiked state from likedBy array if uid is available
                            val computedIsLiked = if (uid.isNotEmpty()) {
                                backendPost.likedBy.contains(uid)
                            } else {
                                backendPost.isLiked
                            }
                            // Create a modified backendPost with computed isLiked
                            val modifiedBackendPost = backendPost.copy(isLiked = computedIsLiked)
                            modifiedBackendPost.toUIPost(context)
                        }
                        
                            // Sort all posts by timestamp (most recent first), regardless of edited status
                            val finalSortedPosts = uiPosts.sortedByDescending { it.updatedAt ?: it.timestamp }
                            
                            // Update posts on Main thread
                            withContext(Dispatchers.Main) {
                                // Update posts based on tab
                                if (isMyPostsTab) {
                                    val allMyPosts = finalSortedPosts.map { post ->
                                        post.copy(showComments = false) // Ensure comments are closed in My Posts
                                    }
                                    // Sort all posts by timestamp (most recent first), regardless of edited status
                                    myPosts = allMyPosts.sortedByDescending { it.updatedAt ?: it.timestamp }
                                    isLoadingMyPosts = false
                                } else {
                                    posts = finalSortedPosts
                                    isLoadingPosts = false
                                    
                                    // Also update myPosts for "My Posts" tab
                                    val allMyPosts = finalSortedPosts.filter { it.authorId == uid }
                                        .map { post -> post.copy(showComments = false) }
                                    // Sort all posts by timestamp (most recent first), regardless of edited status
                                    myPosts = allMyPosts.sortedByDescending { it.updatedAt ?: it.timestamp }
                                }
                            
                            // Load comments for each post (optional - can be lazy loaded)
                            posts.forEach { post ->
                                loadCommentsForPost(postRepository, post.id) { comments ->
                                    posts = posts.map { p ->
                                        if (p.id == post.id) p.copy(comments = comments.toMutableList()) else p
                                    }
                                    myPosts = myPosts.map { p ->
                                        if (p.id == post.id) p.copy(comments = comments.toMutableList()) else p
                                    }
                                }
                            }
                        }
                    }
                }
        }
    }
    
    // Scroll to target post when opened from notification
    LaunchedEffect(targetPostId, posts) {
        if (targetPostId != null && posts.isNotEmpty()) {
            // Find the index of the target post
            val postsToShow = if (selectedPostTab == 0) posts else myPosts
            val postIndex = postsToShow.indexOfFirst { it.id == targetPostId }
            if (postIndex != -1) {
                // Set highlight for post
                highlightedPostId = targetPostId
                highlightedCommentId = targetCommentId
                
                // Scroll to the post
                delay(300) // Small delay to ensure UI is ready
                listState.animateScrollToItem(postIndex)
                
                // Open comments if commentId is provided
                if (targetCommentId != null) {
                    delay(500) // Wait for scroll animation
                    // Open comments for the post
                    posts = posts.map { post ->
                        if (post.id == targetPostId) {
                            post.copy(showComments = true)
                        } else post
                    }
                    myPosts = myPosts.map { post ->
                        if (post.id == targetPostId) {
                            post.copy(showComments = true)
                        } else post
                    }
                }
                
                // Keep highlight visible - don't auto-clear
                // Highlight will stay until user navigates away or clicks another notification
            }
        }
    }

    fun refreshPosts() {
        // OPTIONAL manual refresh function (lightweight)
        // Real-time listener is the primary update mechanism (automatic)
        // This provides visual feedback and scrolls to top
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
                Log.e("CommunitySpace", "Refresh error: ${e.message}", e)
            } finally {
                isRefreshing = false
            }
        }
    }

    fun deletePost(postId: String) {
        Log.d("CommunitySpace", "deletePost called - postId: $postId")
        if (userId == null) {
            Log.w("CommunitySpace", "deletePost failed - user not logged in")
            Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
            return
        }

        scope.launch {
            val result = postRepository.deletePost(postId, userId!!)
            when {
                result.isSuccess -> {
                    val success = result.getOrNull() ?: false
                    if (success) {
                        // Remove post from both lists
                        posts = posts.filter { it.id != postId }
                        myPosts = myPosts.filter { it.id != postId }
                        Toast.makeText(context, "Post deleted successfully", Toast.LENGTH_SHORT)
                            .show()
                    } else {
                        Toast.makeText(context, "Failed to delete post", Toast.LENGTH_SHORT).show()
                    }
                }

                result.isFailure -> {
                    val exception = result.exceptionOrNull()
                    Toast.makeText(
                        context,
                        "Error deleting post: ${exception?.message ?: "Unknown error"}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun editPost(postId: String, newContent: String, newMedia: List<TempMedia>) {
        Log.d("CommunitySpace", "=".repeat(70))
        Log.d("CommunitySpace", "📝 EDIT POST REQUEST - USER SIDE")
        Log.d("CommunitySpace", "=".repeat(70))
        Log.d("CommunitySpace", "Post ID: $postId")
        Log.d("CommunitySpace", "Content length: ${newContent.length}")
        Log.d("CommunitySpace", "Media count: ${newMedia.size}")
        Log.d("CommunitySpace", "User ID: $userId")
        Log.d("CommunitySpace", "User Email: $userEmail")
        
        if (userId == null) {
            Log.e("CommunitySpace", "❌ Edit post failed - user not logged in")
            Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
            return
        }

        scope.launch {
            try {
                Log.d("CommunitySpace", "🔄 Processing media files...")
                // Convert media to base64/URI strings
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
                                Log.d("CommunitySpace", "✅ Preserved existing image URI (base64/network)")
                            } else {
                                // New image - convert to base64
                                val result = postRepository.convertImageToBase64(context, media.uri)
                                when {
                                    result.isSuccess -> {
                                        val dataUri = result.getOrNull()
                                        if (dataUri != null) {
                                            imageUrls.add(dataUri)
                                        } else {
                                            Toast.makeText(
                                                context,
                                                "Failed to process image",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                            return@launch
                                        }
                                    }

                                    result.isFailure -> {
                                        val exception = result.exceptionOrNull()
                                        Toast.makeText(
                                            context,
                                            "Failed to process image: ${exception?.message ?: "Unknown error"}",
                                            Toast.LENGTH_SHORT
                                        ).show()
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
                                        android.util.Log.w(
                                            "CommunitySpace",
                                            "Failed to generate video thumbnail: ${thumbnailResult.exceptionOrNull()?.message}"
                                        )
                                    }
                                }
                                Log.d("CommunitySpace", "✅ Preserved existing video URI")
                            } else {
                                // New video - copy to cache and process
                                val copyResult = postRepository.copyVideoToCache(context, media.uri)
                                val videoUriToUse: Uri = copyResult.getOrElse {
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

                                // Convert video thumbnail to base64
                                val thumbnailResult =
                                    postRepository.convertVideoToBase64(context, videoUriToUse)
                                when {
                                    thumbnailResult.isSuccess -> {
                                        val thumbnailDataUri = thumbnailResult.getOrNull()
                                        if (thumbnailDataUri != null) {
                                            videoThumbnailUrls.add(thumbnailDataUri)
                                        }
                                    }

                                    thumbnailResult.isFailure -> {
                                        // Continue even if thumbnail generation fails
                                        android.util.Log.w(
                                            "CommunitySpace",
                                            "Failed to generate video thumbnail: ${thumbnailResult.exceptionOrNull()?.message}"
                                        )
                                    }
                                }
                                videoUrls.add(postRepository.getVideoUriAsString(videoUriToUse))
                            }
                        }
                    }
                }

                Log.d("CommunitySpace", "✅ Media processing complete")
                Log.d("CommunitySpace", "   Image URLs: ${imageUrls.size}")
                Log.d("CommunitySpace", "   Video URLs: ${videoUrls.size}")
                Log.d("CommunitySpace", "   Video Thumbnail URLs: ${videoThumbnailUrls.size}")
                Log.d("CommunitySpace", "🔄 Calling editPost API...")
                
                // Edit post via API
                val result = postRepository.editPost(
                    postId = postId,
                    userId = userId!!,
                    authorEmail = userEmail,
                    content = newContent,
                    imageUrls = imageUrls,
                    videoUrls = videoUrls,
                    videoThumbnailUrls = videoThumbnailUrls
                )

                when {
                    result.isSuccess -> {
                        val response = result.getOrNull()
                        Log.d("CommunitySpace", "✅ API call successful")
                        Log.d("CommunitySpace", "   Response success: ${response?.success}")
                        Log.d("CommunitySpace", "   Response status: ${response?.status}")
                        Log.d("CommunitySpace", "   Response message: ${response?.message}")
                        
                        if (response != null && response.success) {
                            // Close dialog only after AI moderation is complete
                            isEditingPost = false
                            showEditPostDialog = false
                            editingPost = null
                            editingPostMedia = emptyList()

                            // Reload posts to get updated status
                            refreshPosts()

                            Log.d("CommunitySpace", "✅ Post edit completed successfully")
                            Log.d("CommunitySpace", "   Status: ${response.status}")

                            when (response.status) {
                                "approved" -> Toast.makeText(
                                    context,
                                    "Post updated and approved!",
                                    Toast.LENGTH_SHORT
                                ).show()

                                "pending" -> Toast.makeText(
                                    context,
                                    "Post updated and flagged for review",
                                    Toast.LENGTH_SHORT
                                ).show()

                                "rejected" -> Toast.makeText(
                                    context,
                                    "Post updated but rejected: ${response.message}",
                                    Toast.LENGTH_SHORT
                                ).show()

                                else -> Toast.makeText(
                                    context,
                                    response.message ?: "Post updated",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        } else {
                            isEditingPost = false
                            val errorMsg = response?.message ?: "Failed to update post"
                            Log.e("CommunitySpace", "❌ Post edit failed: $errorMsg")
                            Toast.makeText(
                                context,
                                errorMsg,
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }

                    result.isFailure -> {
                        isEditingPost = false
                        val exception = result.exceptionOrNull()
                        val errorMsg = exception?.message ?: "Unknown error"
                        Log.e("CommunitySpace", "=".repeat(70))
                        Log.e("CommunitySpace", "❌ ERROR EDITING POST - USER SIDE")
                        Log.e("CommunitySpace", "=".repeat(70))
                        Log.e("CommunitySpace", "Post ID: $postId")
                        Log.e("CommunitySpace", "Error: $errorMsg")
                        Log.e("CommunitySpace", "Exception: ${exception?.javaClass?.simpleName}")
                        exception?.printStackTrace()
                        Log.e("CommunitySpace", "=".repeat(70))
                        Toast.makeText(
                            context,
                            "Error updating post: $errorMsg",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            } catch (e: Exception) {
                isEditingPost = false
                Log.e("CommunitySpace", "=".repeat(70))
                Log.e("CommunitySpace", "❌ EXCEPTION IN EDIT POST - USER SIDE")
                Log.e("CommunitySpace", "=".repeat(70))
                Log.e("CommunitySpace", "Post ID: $postId")
                Log.e("CommunitySpace", "Error: ${e.message}")
                Log.e("CommunitySpace", "Exception: ${e.javaClass.simpleName}")
                e.printStackTrace()
                Log.e("CommunitySpace", "=".repeat(70))
                Toast.makeText(context, "Error processing media: ${e.message}", Toast.LENGTH_SHORT)
                    .show()
            }
        }
    }

    fun deleteComment(postId: String, commentId: String) {
        Log.d("CommunitySpace", "deleteComment called - postId: $postId, commentId: $commentId")
        if (userId == null) {
            Log.w("CommunitySpace", "deleteComment failed - user not logged in")
            Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
            return
        }

        scope.launch {
            val result = postRepository.deleteComment(commentId, postId, userId!!)
            when {
                result.isSuccess -> {
                    val success = result.getOrNull() ?: false
                    if (success) {
                        // Remove comment from both lists
                        posts = posts.map { post ->
                            if (post.id == postId) {
                                post.copy(comments = post.comments.filter { it.id != commentId }
                                    .toMutableList())
                            } else {
                                post
                            }
                        }
                        myPosts = myPosts.map { post ->
                            if (post.id == postId) {
                                post.copy(comments = post.comments.filter { it.id != commentId }
                                    .toMutableList())
                            } else {
                                post
                            }
                        }
                        Toast.makeText(context, "Comment deleted successfully", Toast.LENGTH_SHORT)
                            .show()
                    } else {
                        Toast.makeText(context, "Failed to delete comment", Toast.LENGTH_SHORT)
                            .show()
                    }
                }

                result.isFailure -> {
                    val exception = result.exceptionOrNull()
                    Toast.makeText(
                        context,
                        "Error deleting comment: ${exception?.message ?: "Unknown error"}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun editComment(postId: String, commentId: String, newMessage: String) {
        Log.d("CommunitySpace", "editComment called - postId: $postId, commentId: $commentId, message length: ${newMessage.length}")
        if (userId == null) {
            Log.w("CommunitySpace", "editComment failed - user not logged in")
            Toast.makeText(context, "User not logged in", Toast.LENGTH_SHORT).show()
            return
        }

        scope.launch {
            val result = postRepository.editComment(
                commentId = commentId,
                postId = postId,
                userId = userId!!,
                userEmail = userEmail,
                message = newMessage
            )

            when {
                result.isSuccess -> {
                    val response = result.getOrNull()
                    if (response != null && response.success && response.comment != null) {
                        // Close dialog only after AI moderation is complete
                        isEditingComment = false
                        showEditCommentDialog = false
                        editingCommentPair = null

                        // Update comment in both lists - need to convert PostComment to UI Comment
                        // IMPORTANT: Only update the comment, NOT the post card (timestamp, edited status, etc.)
                        val updatedComment = response.comment!!.toUIComment()
                        val updatePost = { post: Post ->
                            if (post.id == postId) {
                                val updatedComments = post.comments.map { comment ->
                                    if (comment.id == commentId) {
                                        updatedComment
                                    } else {
                                        comment
                                    }
                                }.toMutableList()
                                // Only update comments list - preserve all post properties (timestamp, edited, updatedAt, etc.)
                                post.copy(comments = updatedComments)
                            } else {
                                post
                            }
                        }
                        posts = posts.map(updatePost)
                        myPosts = myPosts.map(updatePost)

                        when (response.comment!!.status) {
                            "approved" -> Toast.makeText(
                                context,
                                "Comment updated successfully",
                                Toast.LENGTH_SHORT
                            ).show()

                            "deleted" -> Toast.makeText(
                                context,
                                "Comment updated but deleted: ${response.comment!!.moderationReason}",
                                Toast.LENGTH_SHORT
                            ).show()

                            "rejected" -> Toast.makeText(
                                context,
                                "Comment updated but rejected: ${response.comment!!.moderationReason}",
                                Toast.LENGTH_SHORT
                            ).show()

                            else -> Toast.makeText(
                                context,
                                response.message ?: "Comment updated",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    } else {
                        isEditingComment = false
                        Toast.makeText(
                            context,
                            response?.message ?: "Failed to update comment",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

                result.isFailure -> {
                    isEditingComment = false
                    val exception = result.exceptionOrNull()
                    Toast.makeText(
                        context,
                        "Error updating comment: ${exception?.message ?: "Unknown error"}",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun removeTempMedia(it: TempMedia, tempMedia: SnapshotStateList<TempMedia>) {
        tempMedia.remove(it)
    }

    // ================================================================================================
    // MEDIA DISPLAY - IMAGES AND VIDEOS ARE ALWAYS VIEWABLE AND PLAYABLE INSIDE THE APP
    // ================================================================================================
    // This function ensures that all images and videos in Community Space can be viewed/played
    // inside the app, supporting:
    // - Base64 encoded images (data:image)
    // - Network images (http://, https://)
    // - Local images (file://, content://)
    // - Video thumbnails (base64 or generated from video URI)
    // - All video types via ExoPlayer in VideoPreviewDialog
    // ================================================================================================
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
                                Icons.Default.VideoLibrary,
                                contentDescription = "Video",
                                tint = Color.White,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                    }
                    // Play icon overlay with circular black background (EXACTLY like Learn section)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.3f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .background(Color.Black.copy(alpha = 0.7f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.PlayArrow,
                                contentDescription = "Play Video",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun PostMediaItem(
        uri: Uri,
        isImage: Boolean,
        modifier: Modifier = Modifier,
        thumbnailUrl: String? = null,
        onImageClick: (Uri) -> Unit,
        onVideoClick: (Uri) -> Unit
    ) {
        Box(
            modifier = modifier.clickable { if (isImage) onImageClick(uri) else onVideoClick(uri) },
            contentAlignment = Alignment.Center
        ) {
            MediaContent(uri, isImage, thumbnailUrl)
        }
    }

    @Composable
    fun VideoPreviewThumbnail(uri: Uri) {
        val context = LocalContext.current
        val uriString = uri.toString()
        val isNetworkUri = uriString.startsWith("http://") || uriString.startsWith("https://")
        
        // Try to generate thumbnail from video URI (works for local videos)
        val thumbnail = remember(uri) { 
            if (!isNetworkUri) {
                getVideoThumbnail(uri, context)
            } else {
                null // Network videos - use placeholder
            }
        }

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
                // Fallback: show black background with video icon
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.VideoLibrary,
                        contentDescription = "Video",
                        tint = Color.White,
                        modifier = Modifier.size(48.dp)
                    )
                }
            }

            // Play icon overlay
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(Color.Black.copy(alpha = 0.7f), shape = CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Play Video",
                        tint = Color.White,
                        modifier = Modifier.size(32.dp)
                    )
                }
            }
        }
    }

    @Composable
    fun CommentItem(
        comment: Comment,
        currentUser: String,
        subtitleColor: Color,
        isHighlighted: Boolean,
        onEditComment: (Comment) -> Unit,
        onDeleteComment: (Comment) -> Unit,
        currentUserId: String? = null // User ID for checking ownership
    ) {
        // Highlight effect for comments - similar to tutorial card "mark as unread"
        // Show highlight immediately when isHighlighted is true - STAYS HIGHLIGHTED (no fade out)
        val commentHighlightColor = if (isHighlighted) {
            // Highlight color matching unread notification color (same as tutorial card unread)
            Color(0xFFFFF4C2)
        } else {
            Color.Transparent
        }
        
        // Check if current user owns this comment (use userId for reliable comparison)
        val isOwnComment = currentUserId != null && comment.userId.isNotEmpty() && comment.userId == currentUserId
        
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
            if (isOwnComment) {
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
        onLikeComment: (Comment) -> Unit = {},
        onReplyComment: (Comment, String) -> Unit = { _, _ -> },
        onReportPost: (() -> Unit)? = null,
        isLiking: Boolean = false,
        isLikingComment: String? = null, // commentId being liked
        isReplyingComment: String? = null, // commentId being replied to
        isAddingComment: Boolean = false,
        isHighlighted: Boolean = false, // For notification navigation highlight
        highlightedCommentId: String? = null // For highlighting specific comment
    ) {
        var newComment by remember { mutableStateOf("") }
        var expanded by remember { mutableStateOf(false) }
        var replyingToComment by remember { mutableStateOf<Comment?>(null) }
        var replyText by remember { mutableStateOf("") }
        var expandedReplies by remember { mutableStateOf<Set<String>>(emptySet()) } // Track which comments have expanded replies

        // Update time display every minute
        var currentTime by remember { mutableStateOf(System.currentTimeMillis()) }
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(60000) // Update every minute
                currentTime = System.currentTimeMillis()
            }
        }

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
                        // Use CommunityAvatar component (profile pic > first letter > default)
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
                            IconButton(
                                onClick = {
                                    Log.d("CommunitySpace", "Edit post: ${post.id}")
                                    onEditPost(post)
                                }
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "Edit Post",
                                    tint = Color.Black
                                )
                            }
                            IconButton(
                                onClick = {
                                    Log.d("CommunitySpace", "Delete post: ${post.id}")
                                    onDeletePost(post)
                                }
                            ) {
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
                            PostMediaItem(
                                uri,
                                isImage,
                                Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                                thumbnailUrl = thumbnail,
                                onImageClick = onImageClick,
                                onVideoClick = onVideoClick
                            )
                        }

                        mediaItems.size == 2 -> {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                mediaItems.forEach { (uri, isImage, thumbnail) ->
                                    PostMediaItem(
                                        uri,
                                        isImage,
                                        Modifier
                                            .weight(1f)
                                            .height(180.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                        thumbnailUrl = thumbnail,
                                        onImageClick = onImageClick,
                                        onVideoClick = onVideoClick
                                    )
                                }
                            }
                        }

                        else -> {
                            val remainingMedia = mediaItems.size - 2
                            val scrollState = rememberLazyListState()

                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                state = scrollState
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
                        onClick = {
                            Log.d("CommunitySpace", "Like/Unlike post: ${post.id}, current state: ${post.isLiked}")
                            onLikeToggle()
                        },
                        enabled = !isLiking
                    ) {
                        if (isLiking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = Color.Black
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
                    IconButton(
                        onClick = {
                            Log.d("CommunitySpace", "Toggle comments for post: ${post.id}, current state: ${post.showComments}")
                            onCommentToggle()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                    ) {
                        Icon(
                            Icons.Default.ModeComment,
                            contentDescription = "Comment",
                            modifier = Modifier.size(20.dp),
                            tint = Color.Black // Always black, does not turn yellow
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
                        // Filter out deleted comments for comment authors (only show approved/rejected to them)
                        val filteredComments = post.comments.filter { comment ->
                            if (comment.status == "deleted" && comment.userId == userId) {
                                false // Don't show deleted comments to the comment author
                            } else {
                                true // Show all other comments (approved, rejected, or deleted to others)
                            }
                        }
                        filteredComments.forEach { comment ->
                            CommentItem(
                                comment = comment,
                                currentUser = currentUser,
                                subtitleColor = subtitleColor,
                                isHighlighted = highlightedCommentId == comment.id,
                                onEditComment = onEditComment,
                                onDeleteComment = onDeleteComment,
                                currentUserId = userId // Pass userId for reliable ownership check
                            )
                        }
                        
                        // Simple comment input at bottom - original design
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
    
    val PREVIEW_ROW_HEIGHT = 180.dp
    val PREVIEW_ITEM_SPACING = 8.dp
    val PREVIEW_ITEM_HEIGHT = 180.dp

    @Composable
    fun MediaVerticalScrollbar(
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
        isModerating: Boolean,
        onTextChange: (String) -> Unit,
        onDismiss: () -> Unit,
        onPost: () -> Unit,
        onPickImage: () -> Unit,
        onPickVideo: () -> Unit,
        onRemoveMedia: (TempMedia) -> Unit
    ) {
        var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
        var selectedImageUri by remember { mutableStateOf<Uri?>(null) }
        
        val isPostEnabled by remember(newPostText, tempMedia, isModerating) {
            derivedStateOf { (newPostText.isNotBlank() || tempMedia.isNotEmpty()) && !isModerating }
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
                        "Create Post",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = InterFontFamily,
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    OutlinedTextField(
                        value = newPostText,
                        onValueChange = onTextChange,
                        label = { Text("What's on your mind?", color = Color(0xFF666666)) },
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
                                                when (media) {
                                                    is TempMedia.Image -> {
                                                        Box(
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .clickable { selectedImageUri = media.uri }
                                                        ) {
                                                            AsyncImage(
                                                                model = media.uri,
                                                                contentDescription = "Image Preview",
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize()
                                                            )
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
                                                        is TempMedia.Image -> AsyncImage(
                                                            model = media.uri,
                                                            contentDescription = "Image Preview",
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )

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
                                enabled = !isModerating,
                                colors = ButtonDefaults.textButtonColors(contentColor = Color.Gray)
                            ) {
                                Text("Cancel", color = Color(0xFF666666))
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    onPost()
                                },
                                enabled = isPostEnabled,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isPostEnabled) Color(0xFFFACC15) else Color(
                                        0xFFEEEEEE
                                    ), contentColor = Color.Black
                                )
                            ) {
                                if (isModerating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.Black
                                    )
                                } else {
                                Text("Post")
                                }
                            }
                        }
                    }
                }
            }
        }
        
        // Video preview dialog
        selectedVideoUri?.let { videoUri: Uri ->
            @OptIn(UnstableApi::class)
            val context = LocalContext.current
            var player: ExoPlayer? by remember { mutableStateOf(null) }
            val uriString = videoUri.toString()
            val isNetworkUri = uriString.startsWith("http://") || uriString.startsWith("https://")
            var aspectRatio by remember { mutableStateOf(16f / 9f) }
            var hasError by remember { mutableStateOf(false) }

            DisposableEffect(videoUri) {
                android.util.Log.d("VideoPreviewDialog", "Initializing ExoPlayer with URI: $videoUri")
                var exoPlayer: ExoPlayer? = null
                try {
                    exoPlayer = ExoPlayer.Builder(context).build().apply {
                        addListener(object : androidx.media3.common.Player.Listener {
                            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                                android.util.Log.e("VideoPreviewDialog", "ExoPlayer error: ${error.message}", error)
                                hasError = true
                            }
                        })
                        setMediaItem(MediaItem.fromUri(videoUri))
                        prepare()
                        playWhenReady = true
                    }
                    player = exoPlayer
                    hasError = false
                } catch (e: Exception) {
                    android.util.Log.e("VideoPreviewDialog", "Error initializing ExoPlayer: ${e.message}", e)
                    hasError = true
                }

                onDispose {
                    exoPlayer?.release()
                    player = null
                }
            }

            LaunchedEffect(videoUri) {
                if (isNetworkUri) {
                    aspectRatio = 16f / 9f
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, videoUri)
                        val videoWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt() ?: 16
                        val videoHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt() ?: 9
                        aspectRatio = videoWidth.toFloat() / videoHeight.toFloat()
                    } catch (e: Exception) {
                        aspectRatio = 16f / 9f
                    } finally {
                        try {
                            retriever.release()
                        } catch (e: Exception) { }
                    }
                }
            }

            Dialog(onDismissRequest = { selectedVideoUri = null }) {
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
                        }, 
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        
        // Image preview dialog
        selectedImageUri?.let { uri ->
            Dialog(onDismissRequest = { selectedImageUri = null }) {
                Box(
                    modifier = Modifier.fillMaxSize(),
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
                                null
                            }
                        }

                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Preview Image",
                                modifier = Modifier
                                    .fillMaxWidth(0.9f)
                                    .wrapContentHeight()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedImageUri = null },
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            AsyncImage(
                                model = uriString,
                                contentDescription = "Preview Image",
                                modifier = Modifier
                                    .fillMaxWidth(0.9f)
                                    .wrapContentHeight()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedImageUri = null },
                                contentScale = ContentScale.Fit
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
                                .fillMaxWidth(0.9f)
                                .wrapContentHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedImageUri = null },
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun EditPostDialog(
        initialPost: Post,
        initialMedia: List<TempMedia>,
        isModerating: Boolean,
        onDismiss: () -> Unit,
        onSave: (String, List<TempMedia>) -> Unit,
        onPickImage: (Uri) -> Unit = {},
        onPickVideo: (Uri) -> Unit = {},
        onRemoveMedia: (TempMedia) -> Unit = {}
    ) {
        var updatedText by remember { mutableStateOf(initialPost.content) }
        val updatedMedia = remember { mutableStateListOf<TempMedia>().apply { addAll(initialMedia) } }
        var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
        var selectedImageUri by remember { mutableStateOf<Uri?>(null) }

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

        val isSaveEnabled by remember(updatedText, updatedMedia, isModerating) {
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
                (updatedText.isNotBlank() || updatedMedia.isNotEmpty()) && (textChanged || mediaChanged) && !isModerating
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
                        label = { Text("What's on your mind?", color = Color(0xFF666666)) },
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
                                                        val isBase64Image = uriString.startsWith("data:image")
                                                        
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
                                                                    modifier = Modifier.fillMaxSize()
                                                                )
                                                            }
                                                        } else {
                                                            // Handle both local and network URIs
                                                            val imageModel = if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
                                                                uriString // Coil works better with string URLs for network images
                                                            } else {
                                                                media.uri // Local URIs work fine as Uri objects
                                                            }
                                                            AsyncImage(
                                                                model = imageModel,
                                                                contentDescription = "Image",
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize()
                                                            )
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
                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .clickable { selectedImageUri = media.uri }
                                                            ) {
                                                                val uriString = media.uri.toString()
                                                                val isBase64Image = uriString.startsWith("data:image")
                                                                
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
                                                                            modifier = Modifier.fillMaxSize()
                                                                        )
                                                                    }
                                                                } else {
                                                                    // Handle both local and network URIs
                                                                    val imageModel = if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
                                                                        uriString // Coil works better with string URLs for network images
                                                                    } else {
                                                                        media.uri // Local URIs work fine as Uri objects
                                                                    }
                                                                    AsyncImage(
                                                                        model = imageModel,
                                                                        contentDescription = "Image",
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
                                enabled = !isModerating,
                                colors = ButtonDefaults.textButtonColors(contentColor = Color.Gray)
                            ) {
                                Text("Cancel", color = Color(0xFF666666))
                            }
                            Spacer(Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    onSave(updatedText, updatedMedia.toList())
                                },
                                enabled = isSaveEnabled,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isSaveEnabled && !isModerating) Color(0xFFFACC15) else Color(
                                        0xFFEEEEEE
                                    ), contentColor = Color.Black
                                )
                            ) {
                                if (isModerating) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = Color.Black
                                    )
                                } else {
                                Text("Save")
                                }
                            }
                        }
                    }
                }
            }
        }
        
        // Video preview dialog - inline implementation
        selectedVideoUri?.let { videoUri: Uri ->
            @OptIn(UnstableApi::class)
            val context = LocalContext.current
            var player: ExoPlayer? by remember { mutableStateOf(null) }
            val uriString = videoUri.toString()
            val isNetworkUri = uriString.startsWith("http://") || uriString.startsWith("https://")
            var aspectRatio by remember { mutableStateOf(16f / 9f) }
            var hasError by remember { mutableStateOf(false) }

            DisposableEffect(videoUri) {
                android.util.Log.d("VideoPreviewDialog", "Initializing ExoPlayer with URI: $videoUri")
                var exoPlayer: ExoPlayer? = null
                try {
                    exoPlayer = ExoPlayer.Builder(context).build().apply {
                        addListener(object : androidx.media3.common.Player.Listener {
                            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                                android.util.Log.e("VideoPreviewDialog", "ExoPlayer error: ${error.message}", error)
                                hasError = true
                            }
                        })
                        setMediaItem(MediaItem.fromUri(videoUri))
                        prepare()
                        playWhenReady = true
                    }
                    player = exoPlayer
                    hasError = false
                } catch (e: Exception) {
                    android.util.Log.e("VideoPreviewDialog", "Error initializing ExoPlayer: ${e.message}", e)
                    hasError = true
                }

                onDispose {
                    exoPlayer?.release()
                    player = null
                }
            }

            LaunchedEffect(videoUri) {
                if (isNetworkUri) {
                    aspectRatio = 16f / 9f
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, videoUri)
                        val videoWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt() ?: 16
                        val videoHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt() ?: 9
                        aspectRatio = videoWidth.toFloat() / videoHeight.toFloat()
                    } catch (e: Exception) {
                        aspectRatio = 16f / 9f
                    } finally {
                        try {
                            retriever.release()
                        } catch (e: Exception) { }
                    }
                }
            }

            Dialog(onDismissRequest = { selectedVideoUri = null }) {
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
                        }, 
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        
        // Image preview dialog
        selectedImageUri?.let { uri ->
            Dialog(onDismissRequest = { selectedImageUri = null }) {
                Box(
                    modifier = Modifier
                        .fillMaxSize(),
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
                                null
                            }
                        }

                        if (bitmap != null) {
                            Image(
                                bitmap = bitmap.asImageBitmap(),
                                contentDescription = "Preview Image",
                                modifier = Modifier
                                    .fillMaxWidth(0.9f)
                                    .wrapContentHeight()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedImageUri = null },
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            AsyncImage(
                                model = uriString,
                                contentDescription = "Preview Image",
                                modifier = Modifier
                                    .fillMaxWidth(0.9f)
                                    .wrapContentHeight()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { selectedImageUri = null },
                                contentScale = ContentScale.Fit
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
                                .fillMaxWidth(0.9f)
                                .wrapContentHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedImageUri = null },
                            contentScale = ContentScale.Fit
                        )
                    }
                }
            }
        }
    }

    @Composable
    fun EditCommentDialogStyled(
        initialMessage: String,
        isModerating: Boolean,
        onDismiss: () -> Unit,
        onSave: (String) -> Unit
    ) {
        var text by remember { mutableStateOf(initialMessage) }

        val isSaveEnabled = text.isNotBlank() && text != initialMessage && !isModerating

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
                            enabled = !isModerating,
                            colors = ButtonDefaults.textButtonColors(contentColor = Color.Gray)
                        ) {
                            Text("Cancel", color = Color(0xFF666666))
                        }

                        Spacer(Modifier.width(8.dp))

                        Button(
                            onClick = {
                                onSave(text)
                            },
                            enabled = isSaveEnabled && !isModerating,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSaveEnabled && !isModerating) Color(0xFFFACC15) else Color(
                                    0xFFEEEEEE
                                ), contentColor = if (isSaveEnabled && !isModerating) Color.Black else Color.Gray
                            )
                        ) {
                            if (isModerating) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.Black
                                )
                            } else {
                            Text("Save")
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun ConfirmDeleteDialogStyled(
        title: String, message: String, onDismiss: () -> Unit, onConfirm: () -> Unit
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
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
                                containerColor = Color.Red, contentColor = Color.White
                            )
                        ) {
                            Text("Delete")
                        }
                    }
                }
            }
        }
    }

    // ================================================================================================
    // VIDEO PREVIEW DIALOG - VIDEOS ARE ALWAYS PLAYABLE INSIDE THE APP
    // ================================================================================================
    // This dialog ensures that all videos in Community Space can be played inside the app using
    // ExoPlayer, supporting:
    // - Network videos (http://, https://)
    // - Local videos (file://, content://)
    // - Base64 encoded videos (if converted to URI)
    // - Automatic aspect ratio detection
    // - Full playback controls (play, pause, seek, volume)
    // Same implementation as Learn section for consistency
    // ================================================================================================
    @OptIn(UnstableApi::class)
    @Composable
    fun VideoPreviewDialog(videoUri: Uri, onDismiss: () -> Unit) {
        val context = LocalContext.current
        var player: ExoPlayer? by remember { mutableStateOf(null) }
        val uriString = videoUri.toString()
        val isNetworkUri = uriString.startsWith("http://") || uriString.startsWith("https://")
        var aspectRatio by remember { mutableStateOf(16f / 9f) }
        var hasError by remember { mutableStateOf(false) }

        DisposableEffect(videoUri) {
            android.util.Log.d("VideoPreviewDialog", "Initializing ExoPlayer with URI: $videoUri")
            var exoPlayer: ExoPlayer? = null
            try {
                exoPlayer = ExoPlayer.Builder(context).build().apply {
                    addListener(object : androidx.media3.common.Player.Listener {
                        override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                            android.util.Log.e("VideoPreviewDialog", "ExoPlayer error: ${error.message}", error)
                            hasError = true
                        }
                    })
                    // Support network videos (TikTok, YouTube direct links, etc.)
                    // ExoPlayer can play any network video URL that points to a direct video file
                    setMediaItem(MediaItem.fromUri(videoUri))
                    prepare()
                    playWhenReady = true
                }
                player = exoPlayer
                hasError = false
            } catch (e: Exception) {
                android.util.Log.e("VideoPreviewDialog", "Error initializing ExoPlayer: ${e.message}", e)
                hasError = true
            }

            onDispose {
                exoPlayer?.release()
                player = null
            }
        }

        LaunchedEffect(videoUri) {
            if (isNetworkUri) {
                // For network URIs (TikTok, YouTube, etc.), use default aspect ratio
                // ExoPlayer will handle the video dimensions automatically
                aspectRatio = 16f / 9f
            } else {
                // For local URIs, try to get aspect ratio from MediaMetadataRetriever
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, videoUri)
                    val videoWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt() ?: 16
                    val videoHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt() ?: 9
                    aspectRatio = videoWidth.toFloat() / videoHeight.toFloat()
                } catch (e: Exception) {
                    android.util.Log.w("VideoPreviewDialog", "Could not get video dimensions, using default: ${e.message}")
                    aspectRatio = 16f / 9f
                } finally {
                    try {
                        retriever.release()
                    } catch (e: Exception) {
                        // Ignore
                    }
                }
            }
        }

        Dialog(onDismissRequest = onDismiss) {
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
                    }, 
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    // Main UI - Scaffold must be inside CommunitySpaceScreen
    Scaffold(topBar = {
        Column {
            TopNav(notificationCount = notificationCount, onProfileClick = {
                context.startActivity(Intent(context, SettingsActivity::class.java))
            }, onTranslateClick = { { /* already in community space */ } }, onNotificationClick = {
                context.startActivity(Intent(context, NotificationActivity::class.java))
            })

            // Always set selectedTab to 0 for Community screen
            val selectedTab = 0
            TopTabNav2(
                selectedTab = selectedTab,
                onTabSelected = { /* Tab selection handled by navigation */ })

            // Internal tab switcher for All Posts / My Posts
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
                        .background(if (selectedPostTab == 0) Color(0xFFFACC15) else Color.White)
                        .clickable { 
                            selectedPostTab = 0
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
                        .background(if (selectedPostTab == 1) Color(0xFFFACC15) else Color.White)
                        .clickable { 
                            selectedPostTab = 1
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
        BottomNav(onLearnClick = {
            context.startActivity(
                Intent(
                    context, LearnActivity::class.java
                )
            )
        }, onCameraClick = {
            context.startActivity(
                Intent(
                    context, TranslationActivity::class.java
                )
            )
        }, onQuizClick = { context.startActivity(Intent(context, QuizActivity::class.java)) })
    }, floatingActionButton = {
        // Only show FAB on "All Posts" tab, hide on "My Posts" tab
        if (selectedPostTab == 0) {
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
            Icon(Icons.Default.Add, contentDescription = "Add Post")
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
        LaunchedEffect(selectedPostTab) {
            fabOffsetX = 0f
            fabOffsetY = 0f
        }
        
        // Show loading spinner on initial load (no swipe refresh)
        val postsToShow = if (selectedPostTab == 0) posts else myPosts
        val isLoading = when (selectedPostTab) {
            0 -> isLoadingPosts
            1 -> isLoadingMyPosts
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
                // Get posts based on selected tab
                val postsToShow = if (selectedPostTab == 0) posts else myPosts
                
                // Search functionality: All Posts tab searches by content OR author, My Posts tab searches by content only
                val filteredPosts = if (searchQuery.isBlank()) postsToShow else postsToShow.filter {
                    if (selectedPostTab == 0) {
                        // All Posts: search by content or author
                        it.content.contains(searchQuery, ignoreCase = true) || it.author.contains(
                            searchQuery, ignoreCase = true
                        )
                    } else {
                        // My Posts: search by content only (all posts are by same user)
                        it.content.contains(searchQuery, ignoreCase = true)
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
                    if (filteredPosts.isEmpty() && !isLoadingPosts) {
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
                                        if (selectedPostTab == 0) {
                                            "No posts found yet."
                                        } else {
                                            "You haven't posted anything yet."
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

                    itemsIndexed(
                        items = filteredPosts,
                        key = { _: Int, post: Post -> post.id }
                    ) { _: Int, post: Post ->
                        PostCard(
                            post = post,
                            subtitleColor = subtitleColor,
                            currentUser = currentUserName,
                            userId = userId,
                            isLiking = isLikingPost == post.id,
                            isLikingComment = isLikingComment?.let { (pId, cId) -> if (pId == post.id) cId else null },
                            isReplyingComment = isReplyingComment?.let { (pId, cId) -> if (pId == post.id) cId else null },
                            // Only highlight post card if there's no specific comment to highlight
                            // If commentId exists, only highlight that specific comment row, not the post card
                            isHighlighted = highlightedPostId == post.id && highlightedCommentId == null,
                            // Always pass commentId if it exists (for comment-specific highlighting)
                            highlightedCommentId = highlightedCommentId,
                            onLikeToggle = {
                                userId?.let { uid ->
                                    scope.launch {
                                        // Validate firstname and lastname before allowing like
                                        val hasName = hasFirstNameLastName(uid)
                                        if (!hasName) {
                                            Toast.makeText(
                                                context,
                                                "Please set your first name and last name in Settings before liking posts",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            return@launch
                                        }
                                        
                                        // Get fresh user name (firstname + lastname) from Firestore for notification
                                        val likerName = getUserNameFromId(uid)
                                        
                                        isLikingPost = post.id
                                        val likeResult =
                                            postRepository.likePost(post.id, uid, userEmail, likerName)
                                        when {
                                            likeResult.isSuccess -> {
                                                val isLiked = likeResult.getOrNull() ?: false
                                                val updatePost = { p: Post ->
                                                    if (p.id == post.id) {
                                                        p.copy(
                                                            isLiked = isLiked,
                                                            likes = if (isLiked) p.likes + 1 else maxOf(
                                                                0,
                                                                p.likes - 1
                                                            )
                                                        )
                                                    } else p
                                                }
                                                posts = posts.map(updatePost)
                                                myPosts = myPosts.map(updatePost)
                                            }

                                            likeResult.isFailure -> {
                                                val exception = likeResult.exceptionOrNull()
                                                Toast.makeText(
                                                    context,
                                                    "Failed to like post: ${exception?.message ?: "Unknown error"}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                        isLikingPost = null
                                    }
                                }
                            },
                            onCommentToggle = {
                                val updatePost = { p: Post ->
                                    if (p.id == post.id) {
                                        val showComments = !p.showComments
                                        if (showComments && p.comments.isEmpty()) {
                                            // Load comments when opening
                                            loadCommentsForPost(
                                                postRepository,
                                                post.id
                                            ) { comments: List<Comment> ->
                                                posts = posts.map { p2 ->
                                                    if (p2.id == post.id) p2.copy(
                                                        comments = comments.toMutableList(),
                                                        showComments = true
                                                    ) else p2
                                                }
                                                myPosts = myPosts.map { p2 ->
                                                    if (p2.id == post.id) p2.copy(
                                                        comments = comments.toMutableList(),
                                                        showComments = true
                                                    ) else p2
                                                }
                                            }
                                        }
                                        p.copy(showComments = showComments)
                                    } else p
                                }
                                posts = posts.map(updatePost)
                                myPosts = myPosts.map(updatePost)
                            },
                            onAddComment = { message: String ->
                                Log.d("CommunitySpace", "Add comment clicked - postId: ${post.id}, message length: ${message.length}")
                                userId?.let { uid: String ->
                                    scope.launch {
                                        // Validate firstname and lastname before allowing comment
                                        val hasName = hasFirstNameLastName(uid)
                                        if (!hasName) {
                                            Log.w("CommunitySpace", "Add comment failed - no firstname/lastname")
                                            Toast.makeText(
                                                context,
                                                "Please set your first name and last name in Settings before commenting",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            return@launch
                                        }
                                        
                                        // Get fresh user name (firstname + lastname) from Firestore for notification
                                        val commenterName = getUserNameFromId(uid)
                                        
                                        isAddingComment = post.id
                                        val result = postRepository.addComment(
                                            post.id,
                                            uid,
                                            userEmail,
                                            commenterName,
                                            message
                                        )
                                        when {
                                            result.isSuccess -> {
                                                val comment = result.getOrNull()
                                                if (comment != null) {
                                                    // Convert comment with profile picture (suspend function)
                                                    val newC = comment.toUIComment()
                                                    val updatePost = { p: Post ->
                                                        if (p.id == post.id) {
                                                            p.copy(comments = (p.comments + newC).toMutableList())
                                                        } else p
                                                    }
                                                    posts = posts.map(updatePost)
                                                    myPosts = myPosts.map(updatePost)
                                                    Toast.makeText(
                                                        context,
                                                        "Comment posted",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }

                                            result.isFailure -> {
                                                val exception = result.exceptionOrNull()
                                                Toast.makeText(
                                                    context,
                                                    "Failed to post comment: ${exception?.message ?: "Unknown error"}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                        isAddingComment = null
                                    }
                                }
                            },
                            onImageClick = { uri: Uri -> previewImageUri = uri },
                            onVideoClick = { uri: Uri -> previewVideoUri = uri },

                            onEditPost = { p: Post ->
                                editingPost = p

                                val combined = mutableListOf<TempMedia>()
                                p.imageUris.forEach { uri: Uri -> combined.add(TempMedia.Image(uri)) }
                                p.videoUris.forEach { uri: Uri -> combined.add(TempMedia.Video(uri)) }
                                editingPostMedia = combined
                                showEditPostDialog = true
                            },
                            onDeletePost = { p: Post -> showDeletePostId = p.id },
                            onEditComment = { comment: Comment ->
                                editingCommentPair = post to comment
                                showEditCommentDialog = true
                            },
                            onDeleteComment = { comment: Comment ->
                                showDeleteCommentPair = post.id to comment.id
                            },
                            onLikeComment = { comment: Comment ->
                                Log.d("CommunitySpace", "Like comment clicked - postId: ${post.id}, commentId: ${comment.id}")
                                userId?.let { uid ->
                                    scope.launch {
                                        // Validate firstname and lastname before allowing like comment
                                        val hasName = hasFirstNameLastName(uid)
                                        if (!hasName) {
                                            Log.w("CommunitySpace", "Like comment failed - no firstname/lastname")
                                            Toast.makeText(
                                                context,
                                                "Please set your first name and last name in Settings before liking comments",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            return@launch
                                        }
                                        
                                        // Get fresh user name (firstname + lastname) from Firestore for notification
                                        val likerName = getUserNameFromId(uid)
                                        
                                        isLikingComment = post.id to comment.id
                                        val result = postRepository.likeComment(comment.id, post.id, uid, userEmail, likerName)
                                        when {
                                            result.isSuccess -> {
                                                val success = result.getOrNull() ?: false
                                                if (success) {
                                                    // Update comment like status in both lists
                                                    val updatePost = { p: Post ->
                                                        if (p.id == post.id) {
                                                            val updatedComments = p.comments.map { c ->
                                                                if (c.id == comment.id) {
                                                                    c.copy(
                                                                        isLiked = !c.isLiked,
                                                                        likes = if (c.isLiked) maxOf(0, c.likes - 1) else c.likes + 1
                                                                    )
                                                                } else c
                                                            }.toMutableList()
                                                            p.copy(comments = updatedComments)
                                                        } else p
                                                    }
                                                    posts = posts.map(updatePost)
                                                    myPosts = myPosts.map(updatePost)
                                                }
                                            }
                                            result.isFailure -> {
                                                val exception = result.exceptionOrNull()
                                                Toast.makeText(
                                                    context,
                                                    "Failed to like comment: ${exception?.message ?: "Unknown error"}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                        isLikingComment = null
                                    }
                                }
                            },
                            onReplyComment = { comment: Comment, replyMessage: String ->
                                Log.d("CommunitySpace", "Reply comment clicked - postId: ${post.id}, commentId: ${comment.id}, message length: ${replyMessage.length}")
                                userId?.let { uid ->
                                    scope.launch {
                                        // Validate firstname and lastname before allowing reply
                                        val hasName = hasFirstNameLastName(uid)
                                        if (!hasName) {
                                            Log.w("CommunitySpace", "Reply comment failed - no firstname/lastname")
                                            Toast.makeText(
                                                context,
                                                "Please set your first name and last name in Settings before replying",
                                                Toast.LENGTH_LONG
                                            ).show()
                                            return@launch
                                        }
                                        
                                        // Get fresh user name (firstname + lastname) from Firestore for notification
                                        val replierName = getUserNameFromId(uid)
                                        
                                        isReplyingComment = post.id to comment.id
                                        val result = postRepository.replyToComment(
                                            comment.id,
                                            post.id,
                                            uid,
                                            userEmail,
                                            replierName,
                                            replyMessage
                                        )
                                        when {
                                            result.isSuccess -> {
                                                val reply = result.getOrNull()
                                                if (reply != null) {
                                                    // Convert reply with profile picture
                                                    val newReply = reply.toUIComment()
                                                    // Add reply to parent comment in both lists
                                                    val updatePost = { p: Post ->
                                                        if (p.id == post.id) {
                                                            val updatedComments = p.comments.map { c ->
                                                                if (c.id == comment.id) {
                                                                    val updatedReplies = c.replies.toMutableList()
                                                                    updatedReplies.add(newReply)
                                                                    c.copy(replies = updatedReplies)
                                                                } else c
                                                            }.toMutableList()
                                                            p.copy(comments = updatedComments)
                                                        } else p
                                                    }
                                                    posts = posts.map(updatePost)
                                                    myPosts = myPosts.map(updatePost)
                                                    Toast.makeText(
                                                        context,
                                                        "Reply posted",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                            result.isFailure -> {
                                                val exception = result.exceptionOrNull()
                                                Toast.makeText(
                                                    context,
                                                    "Failed to post reply: ${exception?.message ?: "Unknown error"}",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                        isReplyingComment = null
                                    }
                                }
                            },
                            onReportPost = {
                                showReportDialog = post.id
                            }
                        )
                    }
                }
            }
            }
        }

        // Dialogs
        if (showCreateDialog) {
            CreatePostDialog(
                newPostText = newPostText,
                tempMedia = tempMedia,
                isModerating = isCreatingPost,
                onTextChange = { newText: String -> newPostText = newText },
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
                        return@CreatePostDialog
                    }

                    // Validate firstname and lastname before allowing post
                    scope.launch {
                        val hasName = hasFirstNameLastName(userId!!)
                        if (!hasName) {
                            Toast.makeText(
                                context,
                                "Please set your first name and last name in Settings before posting",
                                Toast.LENGTH_LONG
                            ).show()
                            return@launch
                        }

                        if (newPostText.isNotBlank() || tempMedia.isNotEmpty()) {
                            try {
                                // Upload media files
                                val imageUrls = mutableListOf<String>()
                                val videoUrls = mutableListOf<String>()
                                val videoThumbnailUrls = mutableListOf<String>()

                                for (media in tempMedia) {
                                    when (media) {
                                        is TempMedia.Image -> {
                                            val imageResult = postRepository.convertImageToBase64(
                                                context,
                                                media.uri
                                            )
                                            when {
                                                imageResult.isSuccess -> {
                                                    val dataUri = imageResult.getOrNull()
                                                    if (dataUri != null) {
                                                        imageUrls.add(dataUri)
                                                    } else {
                                                        Toast.makeText(
                                                            context,
                                                            "Failed to process image",
                                                            Toast.LENGTH_SHORT
                                                        ).show()
                                                        return@launch
                                                    }
                                                }

                                                imageResult.isFailure -> {
                                                    val exception = imageResult.exceptionOrNull()
                                                    Toast.makeText(
                                                        context,
                                                        "Failed to process image: ${exception?.message ?: "Unknown error"}",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                    return@launch
                                                }
                                            }
                                        }

                                        is TempMedia.Video -> {
                                            // Always copy video to cache to ensure it's accessible (like Learn screen)
                                            // This works for both device videos and external app videos (TikTok, etc.)
                                            android.util.Log.d(
                                                "CommunitySpace",
                                                "Copying video to cache: ${media.uri}"
                                            )
                                            val videoUriToUse: Uri =
                                                postRepository.copyVideoToCache(context, media.uri)
                                                    .getOrElse {
                                                        android.util.Log.w(
                                                            "CommunitySpace",
                                                            "Failed to copy video to cache, trying persistable permission"
                                                        )
                                                        // Fallback: try to take persistable URI permission
                                                        try {
                                                            context.contentResolver.takePersistableUriPermission(
                                                                media.uri,
                                                                Intent.FLAG_GRANT_READ_URI_PERMISSION
                                                            )
                                                            android.util.Log.d(
                                                                "CommunitySpace",
                                                                "Took persistable URI permission"
                                                            )
                                                            media.uri
                                                        } catch (e: Exception) {
                                                            android.util.Log.e(
                                                                "CommunitySpace",
                                                                "Could not take persistable URI permission: ${e.message}"
                                                            )
                                                            media.uri // Last resort: use original URI
                                                        }
                                                    }

                                            // Convert video thumbnail to base64
                                            val thumbnailResult =
                                                postRepository.convertVideoToBase64(
                                                    context,
                                                    videoUriToUse
                                                )
                                            when {
                                                thumbnailResult.isSuccess -> {
                                                    val thumbnailDataUri =
                                                        thumbnailResult.getOrNull()
                                                    if (thumbnailDataUri != null) {
                                                        videoThumbnailUrls.add(thumbnailDataUri)
                                                    }
                                                }

                                                thumbnailResult.isFailure -> {
                                                    // Continue even if thumbnail generation fails
                                                    android.util.Log.w(
                                                        "CommunitySpace",
                                                        "Failed to generate video thumbnail: ${thumbnailResult.exceptionOrNull()?.message}"
                                                    )
                                                }
                                            }
                                            // Store video URI as string (like learning management)
                                            videoUrls.add(
                                                postRepository.getVideoUriAsString(
                                                    videoUriToUse
                                                )
                                            )
                                        }
                                    }
                                }

                                // Create post via API
                                val request = CreatePostRequest(
                                    authorId = userId!!,
                                    authorEmail = userEmail,
                                    authorName = currentUserName,
                                    content = newPostText,
                                    imageUrls = imageUrls,
                                    videoUrls = videoUrls,
                                    videoThumbnailUrls = videoThumbnailUrls
                                )

                                val createPostResult = postRepository.createPost(request)
                                when {
                                    createPostResult.isSuccess -> {
                                        val response = createPostResult.getOrNull()
                                        if (response != null && response.success) {
                                            // Close dialog only after AI moderation is complete
                                            isCreatingPost = false
                                            newPostText = ""
                                            tempMedia.clear()
                                            showCreateDialog = false

                                            when (response.status) {
                                                "approved" -> Toast.makeText(
                                                    context,
                                                    "Post created and approved!",
                                                    Toast.LENGTH_SHORT
                                                ).show()

                                                "pending" -> Toast.makeText(
                                                    context,
                                                    "Post created and flagged for review",
                                                    Toast.LENGTH_SHORT
                                                ).show()

                                                "rejected" -> Toast.makeText(
                                                    context,
                                                    "Post rejected: ${response.message}",
                                                    Toast.LENGTH_SHORT
                                                ).show()

                                                else -> Toast.makeText(
                                                    context,
                                                    response.message ?: "Post created",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }

                                            // Reload posts
                                            refreshPosts()
                                        } else {
                                            isCreatingPost = false
                                            Toast.makeText(
                                                context,
                                                response?.message ?: "Failed to create post",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }

                                    createPostResult.isFailure -> {
                                        isCreatingPost = false
                                        val exception = createPostResult.exceptionOrNull()
                                        Toast.makeText(
                                            context,
                                            "Error: ${exception?.message ?: "Unknown error"}",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            } catch (e: Exception) {
                                isCreatingPost = false
                                Toast.makeText(context, "Error: ${e.message}", Toast.LENGTH_SHORT)
                                    .show()
                            }
                        } else {
                            Toast.makeText(
                                context,
                                "Post must have content, image, or video",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                },
                onPickImage = { imagePicker.launch("image/*") },
                onPickVideo = { videoPicker.launch("video/*") },
                onRemoveMedia = { media: TempMedia -> removeTempMedia(media, tempMedia) })
        }

        if (showEditPostDialog && editingPost != null) {
            EditPostDialog(
                initialPost = editingPost!!,
                initialMedia = editingPostMedia,
                isModerating = isEditingPost,
                onDismiss = {
                    if (!isEditingPost) { // Don't allow dismiss while editing post
                    editingPost = null
                    editingPostMedia = emptyList()
                    showEditPostDialog = false
                    }
                },
                onSave = { newText: String, newMedia: List<TempMedia> ->
                    val pid = editingPost!!.id
                    isEditingPost = true
                    editPost(pid, newText, newMedia)
                    // Dialog will be closed after editPost completes
                },
                onPickImage = { uri: Uri ->
                    editingPostMedia = editingPostMedia + TempMedia.Image(uri)
                },
                onPickVideo = { uri: Uri ->
                    editingPostMedia = editingPostMedia + TempMedia.Video(uri)
                },
                onRemoveMedia = { item: TempMedia ->
                    editingPostMedia = editingPostMedia.filter { it != item }
                })
        }

        if (showEditCommentDialog && editingCommentPair != null) {
            val (post, comment) = editingCommentPair!!
            EditCommentDialogStyled(
                initialMessage = comment.message,
                isModerating = isEditingComment,
                onDismiss = {
                    if (!isEditingComment) { // Don't allow dismiss while editing comment
                showEditCommentDialog = false
                editingCommentPair = null
                    }
                },
                onSave = { newMsg: String ->
                    isEditingComment = true
                editComment(post.id, comment.id, newMsg)
                    // Dialog will be closed after editComment completes
                }
            )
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

        previewVideoUri?.let { uri: Uri ->
            VideoPreviewDialog(videoUri = uri, onDismiss = { previewVideoUri = null })
        }
    }
}

@Preview(showBackground = true)
@Composable
fun PreviewCommunitySpaceScreen() {
    CommunitySpaceScreen()
}