package com.example.expressora.dashboard.user.progress

import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Camera
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Quiz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.expressora.backend.AnalyticsRepository
import com.example.expressora.backend.UserQuizRepository
import com.example.expressora.backend.AIAssessmentService
import com.example.expressora.backend.AssessmentAnalysis
import com.example.expressora.dashboard.user.settings.getUserIdFromEmailAndRole
import com.example.expressora.models.QuizAttempt
import com.example.expressora.ui.theme.InterFontFamily
import com.example.expressora.auth.LoginActivity
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AssessmentData(
    val allAttempts: List<QuizAttempt> = emptyList(),
    val totalAttempts: Int = 0,
    val overallAverage: Double = 0.0,
    val bestScore: Double = 0.0,
    val lessonsViewed: Int = 0,
    val lessonsCompleted: Int = 0,
    val activeDays: Int = 0,
    val translationUsages: Int = 0,
    val tutorialVideoViews: Int = 0,
    val practiceSessions: Int = 0,
    val attemptsByDifficulty: Map<String, List<QuizAttempt>> = emptyMap(),
    val averageByDifficulty: Map<String, Double> = emptyMap(),
    val bestByDifficulty: Map<String, QuizAttempt?> = emptyMap()
)

@Composable
fun AssessmentScreen(
    modifier: Modifier = Modifier,
    userEmail: String,
    userRole: String
) {
    val context = LocalContext.current
    val userQuizRepository = remember { UserQuizRepository() }
    val analyticsRepository = remember { AnalyticsRepository() }
    val scope = rememberCoroutineScope()
    
    var isLoading by remember { mutableStateOf(true) }
    var assessmentData by remember { mutableStateOf<AssessmentData?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableStateOf(0) }
    var aiAnalysis by remember { mutableStateOf<AssessmentAnalysis?>(null) }
    var isAnalyzing by remember { mutableStateOf(false) }
    var aiAnalysisError by remember { mutableStateOf<String?>(null) }
    val aiAssessmentService = remember { AIAssessmentService() }

    // Function to load assessment data
    fun loadAssessmentData() {
        if (userEmail.isEmpty()) {
            isLoading = false
            return
        }

        scope.launch(Dispatchers.IO) {
            try {
                val userId = getUserIdFromEmailAndRole(userEmail, userRole)
                if (userId == null) {
                    // Auto logout if userId is not found (user doesn't exist or invalid)
                    withContext(Dispatchers.Main) {
                        // Perform logout
                        FirebaseAuth.getInstance().signOut()
                        val sharedPref = context.getSharedPreferences("user_session", Context.MODE_PRIVATE)
                        with(sharedPref.edit()) {
                            clear()
                            apply()
                        }
                        
                        // Redirect to login
                        val intent = Intent(context, LoginActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        }
                        context.startActivity(intent)
                        if (context is ComponentActivity) {
                            (context as ComponentActivity).finish()
                        }
                    }
                    return@launch
                }

                // Get all quiz attempts
                val allAttemptsResult = userQuizRepository.getAllUserAttempts(userId)
                val allAttempts = allAttemptsResult.getOrNull() ?: emptyList()

                // Calculate overall stats
                val totalAttempts = allAttempts.size
                val overallAverage = if (allAttempts.isNotEmpty()) {
                    allAttempts.map { it.percentage }.average()
                } else 0.0
                val bestScore = allAttempts.maxOfOrNull { it.percentage } ?: 0.0

                // Group attempts by difficulty
                val attemptsByDifficulty = allAttempts.groupBy { 
                    when (it.difficulty.uppercase()) {
                        "EASY" -> "Easy"
                        "MEDIUM" -> "Medium"
                        "DIFFICULT" -> "Difficult"
                        "PRO" -> "Pro"
                        else -> it.difficulty
                    }
                }

                // Calculate averages by difficulty
                val averageByDifficulty = attemptsByDifficulty.mapValues { (_, attempts) ->
                    if (attempts.isNotEmpty()) {
                        attempts.map { it.percentage }.average()
                    } else 0.0
                }

                // Get best scores by difficulty
                val bestByDifficulty = attemptsByDifficulty.mapValues { (_, attempts) ->
                    attempts.maxByOrNull { it.percentage }
                }

                // Get lesson stats
                val firestore = FirebaseFirestore.getInstance()
                val lessonViewsSnapshot = firestore.collection("lesson_views")
                    .whereEqualTo("userId", userId)
                    .get()
                    .await()
                val lessonsViewed = lessonViewsSnapshot.size()

                val lessonCompletionsSnapshot = firestore.collection("lesson_completions")
                    .whereEqualTo("userId", userId)
                    .get()
                    .await()
                val lessonsCompleted = lessonCompletionsSnapshot.size()

                // Calculate active days (days with at least one quiz attempt)
                val activeDays = if (allAttempts.isNotEmpty()) {
                    allAttempts.map { 
                        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                            .format(it.completedAt)
                    }.distinct().size
                } else 0

                // Get translation usages
                val translationUsagesSnapshot = firestore.collection("translation_usages")
                    .whereEqualTo("userId", userId)
                    .get()
                    .await()
                val translationUsages = translationUsagesSnapshot.size()

                // Get tutorial video views
                val tutorialVideoViewsSnapshot = firestore.collection("tutorial_video_views")
                    .whereEqualTo("userId", userId)
                    .get()
                    .await()
                val tutorialVideoViews = tutorialVideoViewsSnapshot.size()

                // Get practice sessions
                val practiceSessionsSnapshot = firestore.collection("practice_sessions")
                    .whereEqualTo("userId", userId)
                    .get()
                    .await()
                val practiceSessions = practiceSessionsSnapshot.size()

                val data = AssessmentData(
                    allAttempts = allAttempts,
                    totalAttempts = totalAttempts,
                    overallAverage = overallAverage,
                    bestScore = bestScore,
                    lessonsViewed = lessonsViewed,
                    lessonsCompleted = lessonsCompleted,
                    activeDays = activeDays,
                    translationUsages = translationUsages,
                    tutorialVideoViews = tutorialVideoViews,
                    practiceSessions = practiceSessions,
                    attemptsByDifficulty = attemptsByDifficulty,
                    averageByDifficulty = averageByDifficulty,
                    bestByDifficulty = bestByDifficulty
                )

                withContext(Dispatchers.Main) {
                    assessmentData = data
                    isLoading = false
                    errorMessage = null
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (assessmentData == null) {
                        errorMessage = e.message ?: "Failed to load assessment data"
                        isLoading = false
                    }
                }
            }
        }
    }

    // Function to analyze assessment with AI
    fun analyzeWithAI(data: AssessmentData) {
        if (isAnalyzing) return

        scope.launch(Dispatchers.IO) {
            try {
                withContext(Dispatchers.Main) {
                    isAnalyzing = true
                    aiAnalysisError = null
                }

                // Calculate recent performance (last 5 attempts)
                val sortedAttempts = data.allAttempts.sortedByDescending { it.completedAt }
                val recentAttempts = sortedAttempts.take(5)
                val recentAverage = if (recentAttempts.isNotEmpty() && recentAttempts.size >= 3) {
                    recentAttempts.map { it.percentage }.average()
                } else null

                // Calculate performance trend
                val performanceTrend = if (recentAverage != null && data.totalAttempts >= 5) {
                    val difference = recentAverage - data.overallAverage
                    when {
                        difference > 5 -> "improving"
                        difference < -5 -> "declining"
                        else -> "stable"
                    }
                } else null

                val attemptsByDifficultyCount = data.attemptsByDifficulty.mapValues { it.value.size }

                val result = aiAssessmentService.analyzeAssessment(
                    totalAttempts = data.totalAttempts,
                    overallAverage = data.overallAverage,
                    bestScore = data.bestScore,
                    lessonsViewed = data.lessonsViewed,
                    lessonsCompleted = data.lessonsCompleted,
                    activeDays = data.activeDays,
                    translationUsages = data.translationUsages,
                    tutorialVideoViews = data.tutorialVideoViews,
                    practiceSessions = data.practiceSessions,
                    attemptsByDifficulty = attemptsByDifficultyCount,
                    averageByDifficulty = data.averageByDifficulty,
                    recentAverage = recentAverage,
                    performanceTrend = performanceTrend
                )

                withContext(Dispatchers.Main) {
                    isAnalyzing = false
                    result.fold(
                        onSuccess = { response ->
                            if (response.success && response.analysis != null) {
                                aiAnalysis = response.analysis
                            } else {
                                aiAnalysisError = response.message ?: "Failed to analyze assessment"
                            }
                        },
                        onFailure = { error ->
                            aiAnalysisError = error.message ?: "An error occurred"
                        }
                    )
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    isAnalyzing = false
                    aiAnalysisError = e.message ?: "An error occurred"
                }
            }
        }
    }

    // Initial load and refresh when trigger changes
    LaunchedEffect(refreshTrigger) {
        if (refreshTrigger == 0) {
            isLoading = true
        }
        loadAssessmentData()
    }

    // Real-time Firebase listeners for automatic updates
    DisposableEffect(userEmail) {
        if (userEmail.isEmpty()) {
            return@DisposableEffect onDispose { }
        }

        val listeners = java.util.Collections.synchronizedList(mutableListOf<ListenerRegistration>())
        val firestore = FirebaseFirestore.getInstance()

        // Get userId and set up listeners asynchronously
        scope.launch(Dispatchers.IO) {
            val userId = getUserIdFromEmailAndRole(userEmail, userRole)
            
            if (userId == null) {
                // Auto logout if userId is not found
                withContext(Dispatchers.Main) {
                    // Perform logout
                    FirebaseAuth.getInstance().signOut()
                    val sharedPref = context.getSharedPreferences("user_session", Context.MODE_PRIVATE)
                    with(sharedPref.edit()) {
                        clear()
                        apply()
                    }
                    
                    // Redirect to login
                    val intent = Intent(context, LoginActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    }
                    context.startActivity(intent)
                    if (context is ComponentActivity) {
                        (context as ComponentActivity).finish()
                    }
                }
                return@launch
            }
            
            // Set up listeners (userId is guaranteed to be non-null at this point)
            // Real-time listener for quiz attempts (user-specific)
            val quizAttemptsListener = firestore.collection("quiz_attempts")
                .whereEqualTo("userId", userId)
                .addSnapshotListener { _, error ->
                    if (error != null) {
                        android.util.Log.e("AssessmentScreen", "Quiz attempts listener error: ${error.message}", error)
                    } else {
                        // Trigger refresh when quiz attempts change
                        refreshTrigger++
                    }
                }
            listeners.add(quizAttemptsListener)

            // Real-time listener for lesson completions (user-specific)
            val lessonCompletionsListener = firestore.collection("lesson_completions")
                .whereEqualTo("userId", userId)
                .addSnapshotListener { _, error ->
                    if (error != null) {
                        android.util.Log.e("AssessmentScreen", "Lesson completions listener error: ${error.message}", error)
                    } else {
                        // Trigger refresh when lesson completions change
                        refreshTrigger++
                    }
                }
            listeners.add(lessonCompletionsListener)

            // Real-time listener for lesson views (user-specific)
            val lessonViewsListener = firestore.collection("lesson_views")
                .whereEqualTo("userId", userId)
                .addSnapshotListener { _, error ->
                    if (error != null) {
                        android.util.Log.e("AssessmentScreen", "Lesson views listener error: ${error.message}", error)
                    } else {
                        // Trigger refresh when lesson views change
                        refreshTrigger++
                    }
                }
            listeners.add(lessonViewsListener)

            // Real-time listener for translation usages
            val translationUsagesListener = firestore.collection("translation_usages")
                .whereEqualTo("userId", userId)
                .addSnapshotListener { _, error ->
                    if (error != null) {
                        android.util.Log.e("AssessmentScreen", "Translation usages listener error: ${error.message}", error)
                    } else {
                        refreshTrigger++
                    }
                }
            listeners.add(translationUsagesListener)

            // Real-time listener for tutorial video views
            val tutorialVideoViewsListener = firestore.collection("tutorial_video_views")
                .whereEqualTo("userId", userId)
                .addSnapshotListener { _, error ->
                    if (error != null) {
                        android.util.Log.e("AssessmentScreen", "Tutorial video views listener error: ${error.message}", error)
                    } else {
                        refreshTrigger++
                    }
                }
            listeners.add(tutorialVideoViewsListener)

            // Real-time listener for practice sessions
            val practiceSessionsListener = firestore.collection("practice_sessions")
                .whereEqualTo("userId", userId)
                .addSnapshotListener { _, error ->
                    if (error != null) {
                        android.util.Log.e("AssessmentScreen", "Practice sessions listener error: ${error.message}", error)
                    } else {
                        refreshTrigger++
                    }
                }
            listeners.add(practiceSessionsListener)
        }

        onDispose {
            // Cleanup all listeners when composable is disposed
            synchronized(listeners) {
                listeners.forEach { it.remove() }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFF8F8F8))
    ) {
        when {
            isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(
                        color = Color.Black,
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp
                    )
                }
            }
            errorMessage != null -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Error: $errorMessage",
                        fontFamily = InterFontFamily,
                        color = Color.Red,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
            assessmentData != null -> {
                AssessmentContent(
                    data = assessmentData!!,
                    aiAnalysis = aiAnalysis,
                    isAnalyzing = isAnalyzing,
                    aiAnalysisError = aiAnalysisError,
                    onAnalyzeClick = { analyzeWithAI(assessmentData!!) }
                )
            }
            else -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No assessment data available",
                        fontFamily = InterFontFamily,
                        color = Color(0xFF555555),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun AssessmentContent(
    data: AssessmentData,
    aiAnalysis: AssessmentAnalysis? = null,
    isAnalyzing: Boolean = false,
    aiAnalysisError: String? = null,
    onAnalyzeClick: () -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header
        Text(
            text = "My Progress",
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = InterFontFamily,
            color = Color(0xFF1E1E1E)
        )
        Text(
            text = "Track your learning journey",
            fontSize = 14.sp,
            fontFamily = InterFontFamily,
            color = Color(0xFF555555)
        )

        // AI Analysis Section
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFFFFF59D), Color(0xFFFFFDE7))
                        )
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.Lightbulb,
                                contentDescription = "AI Analysis",
                                tint = Color(0xFFFACC15),
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = "AI Assessment Analysis",
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = InterFontFamily,
                                color = Color(0xFF1E1E1E)
                            )
                        }

                        if (!isAnalyzing && aiAnalysis != null) {
                            IconButton(
                                onClick = onAnalyzeClick
                            ) {
                                Icon(
                                    Icons.Default.Refresh,
                                    contentDescription = "Refresh Analysis",
                                    tint = Color(0xFFFACC15),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    when {
                        isAnalyzing -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    color = Color(0xFFFACC15),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = "Analyzing your progress...",
                                    fontSize = 14.sp,
                                    fontFamily = InterFontFamily,
                                    color = Color(0xFF666666)
                                )
                            }
                        }
                        aiAnalysisError != null -> {
                            Text(
                                text = "Error: $aiAnalysisError",
                                fontSize = 14.sp,
                                fontFamily = InterFontFamily,
                                color = Color(0xFFF44336)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            TextButton(
                                onClick = onAnalyzeClick,
                                colors = ButtonDefaults.textButtonColors(
                                    contentColor = Color(0xFFFACC15)
                                )
                            ) {
                                Text(
                                    text = "Try Again",
                                    fontSize = 14.sp,
                                    fontFamily = InterFontFamily
                                )
                            }
                        }
                        aiAnalysis != null -> {
                            // Summary
                            Text(
                                text = aiAnalysis.summary,
                                fontSize = 14.sp,
                                fontFamily = InterFontFamily,
                                color = Color(0xFF333333),
                                lineHeight = 20.sp
                            )

                            Spacer(modifier = Modifier.height(16.dp))

                            // Strengths
                            if (aiAnalysis.strengths.isNotEmpty()) {
                                Text(
                                    text = "✨ Strengths:",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = InterFontFamily,
                                    color = Color(0xFF4CAF50)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                aiAnalysis.strengths.forEach { strength ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "•",
                                            fontSize = 14.sp,
                                            fontFamily = InterFontFamily,
                                            color = Color(0xFF4CAF50)
                                        )
                                        Text(
                                            text = strength,
                                            fontSize = 14.sp,
                                            fontFamily = InterFontFamily,
                                            color = Color(0xFF333333),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            // Areas for Improvement
                            if (aiAnalysis.improvements.isNotEmpty()) {
                                Text(
                                    text = "📈 Areas for Improvement:",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = InterFontFamily,
                                    color = Color(0xFFFF9800)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                aiAnalysis.improvements.forEach { improvement ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "•",
                                            fontSize = 14.sp,
                                            fontFamily = InterFontFamily,
                                            color = Color(0xFFFF9800)
                                        )
                                        Text(
                                            text = improvement,
                                            fontSize = 14.sp,
                                            fontFamily = InterFontFamily,
                                            color = Color(0xFF333333),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            // Recommendations
                            if (aiAnalysis.recommendations.isNotEmpty()) {
                                Text(
                                    text = "💡 Recommendations:",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = InterFontFamily,
                                    color = Color(0xFF2196F3)
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                aiAnalysis.recommendations.forEach { recommendation ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "•",
                                            fontSize = 14.sp,
                                            fontFamily = InterFontFamily,
                                            color = Color(0xFF2196F3)
                                        )
                                        Text(
                                            text = recommendation,
                                            fontSize = 14.sp,
                                            fontFamily = InterFontFamily,
                                            color = Color(0xFF333333),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                            }

                            // Motivation
                            if (aiAnalysis.motivation.isNotEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(Color(0xFFE1F5FE), Color(0xFFB3E5FC))
                                            )
                                        )
                                        .padding(16.dp)
                                ) {
                                    Text(
                                        text = aiAnalysis.motivation,
                                        fontSize = 14.sp,
                                        fontFamily = InterFontFamily,
                                        color = Color(0xFF0277BD),
                                        fontStyle = FontStyle.Italic,
                                        lineHeight = 20.sp
                                    )
                                }
                            }
                        }
                        else -> {
                            Text(
                                text = "Get personalized AI analysis of your learning progress!",
                                fontSize = 14.sp,
                                fontFamily = InterFontFamily,
                                color = Color(0xFF666666)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onAnalyzeClick,
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFBA68C8)
                                )
                            ) {
                                Text(
                                    text = "Analyze My Progress",
                                    fontSize = 14.sp,
                                    fontFamily = InterFontFamily,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
        }

        // Overview Stats Cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "Total Attempts",
                value = data.totalAttempts.toString(),
                icon = Icons.Default.Quiz,
                iconColor = Color(0xFF6200EE),
                backgroundColor = Brush.linearGradient(listOf(Color(0xFFE1BEE7), Color(0xFFF3E5F5))),
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Avg Score",
                value = if (data.totalAttempts > 0) {
                    String.format("%.1f%%", data.overallAverage)
                } else "0%",
                icon = Icons.Default.TrendingUp,
                iconColor = Color(0xFF1976D2),
                backgroundColor = Brush.linearGradient(listOf(Color(0xFFBBDEFB), Color(0xFFE3F2FD))),
                modifier = Modifier.weight(1f)
            )
        }
        
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "Best Score",
                value = if (data.totalAttempts > 0) {
                    String.format("%.1f%%", data.bestScore)
                } else "0%",
                icon = Icons.Default.EmojiEvents,
                iconColor = Color(0xFFFACC15),
                backgroundColor = Brush.linearGradient(listOf(Color(0xFFFFF59D), Color(0xFFFFFDE7))),
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Active Days",
                value = data.activeDays.toString(),
                icon = Icons.Default.CalendarToday,
                iconColor = Color(0xFF4CAF50),
                backgroundColor = Brush.linearGradient(listOf(Color(0xFFC8E6C9), Color(0xFFE8F5E9))),
                modifier = Modifier.weight(1f)
            )
        }

        // Learning Progress Section
        Text(
            text = "Learning Progress",
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = InterFontFamily,
            color = Color(0xFF1E1E1E),
            modifier = Modifier.padding(top = 8.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "Viewed Lessons ",
                value = data.lessonsViewed.toString(),
                icon = Icons.Default.Visibility,
                iconColor = Color(0xFF0288D1),
                backgroundColor = Brush.linearGradient(listOf(Color(0xFFB3E5FC), Color(0xFFE1F5FE))),
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Completed Lessons",
                value = data.lessonsCompleted.toString(),
                icon = Icons.Default.CheckCircle,
                iconColor = Color(0xFF388E3C),
                backgroundColor = Brush.linearGradient(listOf(Color(0xFFA5D6A7), Color(0xFFC8E6C9))),
                modifier = Modifier.weight(1f)
            )
        }

        // Activity Usage Section
        Text(
            text = "Activity Usage",
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = InterFontFamily,
            color = Color(0xFF1E1E1E),
            modifier = Modifier.padding(top = 8.dp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MetricCard(
                title = "Translation Usage",
                value = data.translationUsages.toString(),
                icon = Icons.Default.Camera,
                iconColor = Color(0xFF7B1FA2),
                backgroundColor = Brush.linearGradient(listOf(Color(0xFFCE93D8), Color(0xFFF3E5F5))),
                modifier = Modifier.weight(1f)
            )
            MetricCard(
                title = "Viewed Tutorials",
                value = data.tutorialVideoViews.toString(),
                icon = Icons.Default.PlayCircle,
                iconColor = Color(0xFFE91E63),
                backgroundColor = Brush.linearGradient(listOf(Color(0xFFF8BBD0), Color(0xFFFCE4EC))),
                modifier = Modifier.weight(1f)
            )
        }
        
        MetricCard(
            title = "Practice Sessions",
            value = data.practiceSessions.toString(),
            icon = Icons.Default.PanTool,
            iconColor = Color(0xFFF57C00),
            backgroundColor = Brush.linearGradient(listOf(Color(0xFFFFCC80), Color(0xFFFFE0B2))),
            modifier = Modifier.fillMaxWidth()
        )

        // Performance by Difficulty
        Text(
            text = "Performance by Difficulty",
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            fontFamily = InterFontFamily,
            color = Color(0xFF1E1E1E),
            modifier = Modifier.padding(top = 8.dp)
        )

        val difficulties = listOf("Easy", "Medium", "Difficult", "Pro")
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            difficulties.forEach { difficulty ->
                val attempts = data.attemptsByDifficulty[difficulty] ?: emptyList()
                val average = data.averageByDifficulty[difficulty] ?: 0.0
                val best = data.bestByDifficulty[difficulty]

                if (attempts.isNotEmpty() || average > 0) {
                    DifficultyPerformanceCard(
                        difficulty = difficulty,
                        attempts = attempts,
                        average = average,
                        best = best
                    )
                }
            }
        }

        // Recent Quiz History
        if (data.allAttempts.isNotEmpty()) {
            Text(
                text = "Quiz History",
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = InterFontFamily,
                color = Color(0xFF1E1E1E),
                modifier = Modifier.padding(top = 8.dp)
            )

            // Show last 10 attempts
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                data.allAttempts.take(10).forEach { attempt ->
                    QuizHistoryItem(attempt = attempt)
                }
            }

            if (data.allAttempts.size > 10) {
                Text(
                    text = "And ${data.allAttempts.size - 10} more attempts...",
                    fontSize = 14.sp,
                    fontFamily = InterFontFamily,
                    color = Color(0xFF888888),
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No quiz attempts yet. Start taking quizzes to track your progress!",
                    fontSize = 14.sp,
                    fontFamily = InterFontFamily,
                    color = Color(0xFF888888),
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
fun MetricCard(
    title: String,
    value: String,
    icon: ImageVector,
    iconColor: Color = Color.Black,
    backgroundColor: Brush = Brush.linearGradient(listOf(Color.White, Color.White)),
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(120.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(backgroundColor),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = title,
                tint = iconColor,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                value,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 22.sp,
                fontFamily = InterFontFamily,
                color = Color(0xFF111111)
            )
            Text(
                title,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = InterFontFamily,
                color = Color(0xFF555555)
            )
        }
    }
}

@Composable
fun DifficultyPerformanceCard(
    difficulty: String,
    attempts: List<QuizAttempt>,
    average: Double,
    best: QuizAttempt?
) {
    // Different gradient colors for each difficulty
    val cardBackground = when (difficulty.uppercase()) {
        "EASY" -> Brush.linearGradient(listOf(Color(0xFFE8F5E9), Color(0xFFF1F8E9)))
        "MEDIUM" -> Brush.linearGradient(listOf(Color(0xFFFFF9C4), Color(0xFFFFFDE7)))
        "DIFFICULT" -> Brush.linearGradient(listOf(Color(0xFFFFE0B2), Color(0xFFFFF3E0)))
        "PRO" -> Brush.linearGradient(listOf(Color(0xFFFCE4EC), Color(0xFFF3E5F5)))
        else -> Brush.linearGradient(listOf(Color.White, Color(0xFFF5F5F5)))
    }
    
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBackground)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = difficulty,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = InterFontFamily,
                    color = Color(0xFF1E1E1E)
                )
                Text(
                    text = "${attempts.size} attempt${if (attempts.size != 1) "s" else ""}",
                    fontSize = 12.sp,
                    fontFamily = InterFontFamily,
                    color = Color(0xFF888888)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Average",
                        fontSize = 12.sp,
                        fontFamily = InterFontFamily,
                        color = Color(0xFF666666)
                    )
                    Text(
                        text = String.format("%.1f%%", average),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = InterFontFamily,
                        color = Color(0xFF1E1E1E)
                    )
                }
                if (best != null) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "Best",
                            fontSize = 12.sp,
                            fontFamily = InterFontFamily,
                            color = Color(0xFF666666)
                        )
                        Text(
                            text = "${best.score}/${best.totalQuestions} (${String.format("%.1f%%", best.percentage)})",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = InterFontFamily,
                            color = Color(0xFF4CAF50)
                        )
                    }
                }
            }

                // Progress bar
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = (average / 100.0).toFloat().coerceIn(0f, 1f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = when {
                        average >= 80 -> Color(0xFF4CAF50)
                        average >= 60 -> Color(0xFFFFC107)
                        else -> Color(0xFFF44336)
                    },
                    trackColor = Color(0xFFE0E0E0)
                )
            }
        }
    }
}

@Composable
fun QuizHistoryItem(attempt: QuizAttempt) {
    val dateFormat = SimpleDateFormat("MMM dd, yyyy 'at' hh:mm a", Locale.getDefault())
    val formattedDate = dateFormat.format(attempt.completedAt)
    
    // Color based on score percentage
    val cardBackground = when {
        attempt.percentage >= 80 -> Brush.linearGradient(listOf(Color(0xFFE8F5E9), Color(0xFFF1F8E9)))
        attempt.percentage >= 60 -> Brush.linearGradient(listOf(Color(0xFFFFF9C4), Color(0xFFFFFDE7)))
        else -> Brush.linearGradient(listOf(Color(0xFFFFE0B2), Color(0xFFFFF3E0)))
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardBackground)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = when (attempt.difficulty.uppercase()) {
                                "EASY" -> "Easy"
                                "MEDIUM" -> "Medium"
                                "DIFFICULT" -> "Difficult"
                                "PRO" -> "Pro"
                                else -> attempt.difficulty
                            },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = InterFontFamily,
                            color = Color(0xFF1E1E1E)
                        )
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(androidx.compose.foundation.shape.CircleShape)
                                .background(Color(0xFFCCCCCC))
                        )
                        Text(
                            text = formattedDate,
                            fontSize = 12.sp,
                            fontFamily = InterFontFamily,
                            color = Color(0xFF888888)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${attempt.score}/${attempt.totalQuestions} correct",
                        fontSize = 14.sp,
                        fontFamily = InterFontFamily,
                        color = Color(0xFF666666)
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = String.format("%.0f%%", attempt.percentage),
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = InterFontFamily,
                        color = when {
                            attempt.percentage >= 80 -> Color(0xFF4CAF50)
                            attempt.percentage >= 60 -> Color(0xFFFFC107)
                            else -> Color(0xFFF44336)
                        }
                    )
                }
            }
        }
    }
}
