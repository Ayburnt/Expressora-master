package com.example.expressora.backend

import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.Date

class AnalyticsRepository {
    private val firestore = FirebaseFirestore.getInstance()
    private val lessonsCollection = firestore.collection("lessons")
    private val quizzesCollection = firestore.collection("quizzes")
    private val usersCollection = firestore.collection("users")
    private val lessonViewsCollection = firestore.collection("lesson_views")
    private val lessonCompletionsCollection = firestore.collection("lesson_completions")
    private val quizAttemptsCollection = firestore.collection("quiz_attempts")
    private val translationUsagesCollection = firestore.collection("translation_usages")
    private val tutorialVideoViewsCollection = firestore.collection("tutorial_video_views")
    private val practiceSessionsCollection = firestore.collection("practice_sessions")

    // Track lesson view (when user opens lesson detail) - AUTOMATIC
    suspend fun trackLessonView(lessonId: String, lessonTitle: String, userId: String, userEmail: String): Result<Unit> {
        return try {
            val viewData = hashMapOf<String, Any>(
                "lessonId" to lessonId,
                "lessonTitle" to lessonTitle,
                "userId" to userId,
                "userEmail" to userEmail,
                "viewedAt" to Date()
            )
            lessonViewsCollection.add(viewData).await()
            Result.success(Unit)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to track lesson view: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Track lesson completion (when user clicks "Try It Out" - enters detection screen) - AUTOMATIC
    suspend fun trackLessonCompletion(lessonId: String, lessonTitle: String, userId: String, userEmail: String): Result<Unit> {
        return try {
            // Check if already completed by this user (avoid duplicates)
            val existing = lessonCompletionsCollection
                .whereEqualTo("lessonId", lessonId)
                .whereEqualTo("userId", userId)
                .get()
                .await()
            
            if (existing.size() == 0) {
                val completionData = hashMapOf<String, Any>(
                    "lessonId" to lessonId,
                    "lessonTitle" to lessonTitle,
                    "userId" to userId,
                    "userEmail" to userEmail,
                    "completedAt" to Date()
                )
                lessonCompletionsCollection.add(completionData).await()
            }
            Result.success(Unit)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to track lesson completion: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Track translation usage (when user starts recognition)
    suspend fun trackTranslationUsage(userId: String, userEmail: String): Result<Unit> {
        return try {
            val usageData = hashMapOf<String, Any>(
                "userId" to userId,
                "userEmail" to userEmail,
                "usedAt" to Date()
            )
            translationUsagesCollection.add(usageData).await()
            Result.success(Unit)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to track translation usage: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Track tutorial video view (when user clicks to watch a video)
    suspend fun trackTutorialVideoView(videoId: String, videoTitle: String, userId: String, userEmail: String): Result<Unit> {
        return try {
            val viewData = hashMapOf<String, Any>(
                "videoId" to videoId,
                "videoTitle" to videoTitle,
                "userId" to userId,
                "userEmail" to userEmail,
                "viewedAt" to Date()
            )
            tutorialVideoViewsCollection.add(viewData).await()
            Result.success(Unit)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to track tutorial video view: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Track practice session (when user enters DetectionScreen)
    suspend fun trackPracticeSession(lessonId: String, lessonTitle: String, userId: String, userEmail: String): Result<Unit> {
        return try {
            val sessionData = hashMapOf<String, Any>(
                "lessonId" to lessonId,
                "lessonTitle" to lessonTitle,
                "userId" to userId,
                "userEmail" to userEmail,
                "startedAt" to Date()
            )
            practiceSessionsCollection.add(sessionData).await()
            Result.success(Unit)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to track practice session: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Get total number of lessons
    suspend fun getTotalLessons(): Result<Int> {
        return try {
            val snapshot = lessonsCollection.get().await()
            Result.success(snapshot.size())
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to get total lessons: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Get total number of quizzes (counts all questions across all difficulty levels)
    suspend fun getTotalQuizzes(): Result<Int> {
        return try {
            // Get all quizzes from all difficulty levels (Easy, Medium, Difficult, Pro)
            val snapshot = quizzesCollection.get().await()
            var totalQuestions = 0
            
            // Count all questions from all quiz documents
            snapshot.documents.forEach { doc ->
                val questionsData = doc.get("questions") as? List<Map<String, Any>> ?: emptyList()
                totalQuestions += questionsData.size
            }
            
            Result.success(totalQuestions)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to get total quizzes: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Get total number of learners (users with role "user")
    suspend fun getTotalLearners(): Result<Int> {
        return try {
            val snapshot = usersCollection
                .whereEqualTo("role", "user")
                .get()
                .await()
            Result.success(snapshot.size())
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to get total learners: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Get lesson views grouped by lesson title (for most/least viewed)
    suspend fun getLessonViews(): Result<List<Pair<String, Int>>> {
        return try {
            val snapshot = lessonViewsCollection.get().await()
            val viewsMap = mutableMapOf<String, Int>()
            
            snapshot.documents.forEach { doc ->
                val title = doc.getString("lessonTitle") ?: ""
                if (title.isNotEmpty()) {
                    viewsMap[title] = viewsMap.getOrDefault(title, 0) + 1
                }
            }
            
            val sortedViews = viewsMap.toList().sortedByDescending { it.second }
            Result.success(sortedViews)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to get lesson views: ${e.message}", e)
            Result.failure(e)
        }
    }

    // Get most viewed lesson with count
    suspend fun getMostViewedLesson(): Result<Pair<String, Int>> {
        return try {
            val viewsResult = getLessonViews()
            if (viewsResult.isFailure) {
                return Result.success("No views yet" to 0)
            }
            val views = viewsResult.getOrNull() ?: emptyList()
            val mostViewed = views.firstOrNull()
            Result.success(mostViewed ?: ("No views yet" to 0))
        } catch (e: Exception) {
            Result.success("No views yet" to 0)
        }
    }

    // Get least viewed lesson with count (minimum 1 click, exclude zero views)
    suspend fun getLeastViewedLesson(): Result<Pair<String, Int>> {
        return try {
            val viewsResult = getLessonViews()
            if (viewsResult.isFailure) {
                return Result.success("No views yet" to 0)
            }
            val views = viewsResult.getOrNull() ?: emptyList()
            // Filter out lessons with 0 views, get the one with minimum views (but at least 1)
            val filteredViews = views.filter { it.second > 0 }
            if (filteredViews.isEmpty()) {
                return Result.success("No views yet" to 0)
            }
            val leastViewed = filteredViews.lastOrNull() // Last in descending order = minimum
            Result.success(leastViewed ?: ("No views yet" to 0))
        } catch (e: Exception) {
            Result.success("No views yet" to 0)
        }
    }

    // Calculate completion rate: percentage of users who completed ALL lessons
    // A user completes a lesson when they click "Try It Out" (enter detection screen)
    suspend fun getCompletionRate(): Result<Float> {
        return try {
            // Get total number of lessons
            val totalLessonsResult = getTotalLessons()
            if (totalLessonsResult.isFailure) {
                return Result.success(0f)
            }
            val totalLessons = totalLessonsResult.getOrNull() ?: 0
            
            // Edge case: no lessons = 0% completion
            if (totalLessons == 0) {
                return Result.success(0f)
            }

            // Get total learners
            val learnersResult = getTotalLearners()
            if (learnersResult.isFailure) {
                return Result.success(0f)
            }
            val totalLearners = learnersResult.getOrNull() ?: 0
            
            // Edge case: no learners = 0% completion
            if (totalLearners == 0) {
                return Result.success(0f)
            }

            // Get all lesson completions
            val completionsSnapshot = lessonCompletionsCollection.get().await()
            
            // Group completions by userId to count how many lessons each user completed
            val userCompletionsMap = mutableMapOf<String, MutableSet<String>>()
            completionsSnapshot.documents.forEach { doc ->
                val userId = doc.getString("userId") ?: ""
                val lessonId = doc.getString("lessonId") ?: ""
                if (userId.isNotEmpty() && lessonId.isNotEmpty()) {
                    if (!userCompletionsMap.containsKey(userId)) {
                        userCompletionsMap[userId] = mutableSetOf()
                    }
                    userCompletionsMap[userId]?.add(lessonId)
                }
            }

            // Count users who completed ALL lessons
            val usersCompletedAll = userCompletionsMap.values.count { completedLessons ->
                completedLessons.size >= totalLessons
            }

            // Calculate percentage: (users who completed all / total learners) * 100
            val rate = (usersCompletedAll.toFloat() / totalLearners.toFloat()) * 100f
            Result.success(rate.coerceIn(0f, 100f))
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to get completion rate: ${e.message}", e)
            Result.success(0f)
        }
    }

    // Get quiz statistics
    suspend fun getQuizCorrectCount(): Result<Int> {
        return try {
            val snapshot = quizAttemptsCollection.get().await()
            var totalCorrect = 0
            snapshot.documents.forEach { doc ->
                val answers = doc.get("answers") as? List<Map<String, Any>> ?: emptyList()
                val correctCount = answers.count { it["isCorrect"] == true }
                totalCorrect += correctCount
            }
            Result.success(totalCorrect)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to get quiz correct count: ${e.message}", e)
            Result.success(0)
        }
    }

    suspend fun getQuizWrongCount(): Result<Int> {
        return try {
            val snapshot = quizAttemptsCollection.get().await()
            var totalWrong = 0
            snapshot.documents.forEach { doc ->
                val answers = doc.get("answers") as? List<Map<String, Any>> ?: emptyList()
                val wrongCount = answers.count { it["isCorrect"] == false }
                totalWrong += wrongCount
            }
            Result.success(totalWrong)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to get quiz wrong count: ${e.message}", e)
            Result.success(0)
        }
    }

    // Get most attempted quiz level (based on quiz completions per difficulty)
    suspend fun getMostAttemptedQuiz(): Result<String> {
        return try {
            val snapshot = quizAttemptsCollection.get().await()
            
            // Edge case: no attempts
            if (snapshot.size() == 0) {
                return Result.success("No attempts yet")
            }
            
            val difficultyCounts = mutableMapOf<String, Int>()
            
            snapshot.documents.forEach { doc ->
                val difficulty = doc.getString("difficulty") ?: ""
                if (difficulty.isNotEmpty()) {
                    val displayName = when (difficulty.uppercase()) {
                        "EASY" -> "Easy"
                        "MEDIUM" -> "Medium"
                        "DIFFICULT" -> "Difficult"
                        "PRO" -> "Pro"
                        else -> difficulty
                    }
                    difficultyCounts[displayName] = difficultyCounts.getOrDefault(displayName, 0) + 1
                }
            }
            
            // Edge case: no valid difficulties found
            if (difficultyCounts.size == 0) {
                return Result.success("No attempts yet")
            }
            
            val mostAttempted = difficultyCounts.maxByOrNull { it.value }?.key ?: "No attempts yet"
            Result.success(mostAttempted)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to get most attempted quiz: ${e.message}", e)
            Result.success("No attempts yet")
        }
    }

    // Get difficulty distribution (all levels, even if 0%)
    suspend fun getDifficultyDistribution(): Result<Map<String, Int>> {
        return try {
            val snapshot = quizAttemptsCollection.get().await()
            val difficultyCounts = mutableMapOf<String, Int>(
                "Easy" to 0,
                "Medium" to 0,
                "Difficult" to 0,
                "Pro" to 0
            )
            
            snapshot.documents.forEach { doc ->
                val difficulty = doc.getString("difficulty") ?: ""
                val displayName = when (difficulty.uppercase()) {
                    "EASY" -> "Easy"
                    "MEDIUM" -> "Medium"
                    "DIFFICULT" -> "Difficult"
                    "PRO" -> "Pro"
                    else -> return@forEach
                }
                if (displayName in difficultyCounts) {
                    difficultyCounts[displayName] = difficultyCounts.getOrDefault(displayName, 0) + 1
                }
            }
            
            // Calculate percentages
            val total = difficultyCounts.values.sum()
            val percentages = if (total > 0) {
                difficultyCounts.mapValues { (it.value.toFloat() / total * 100).toInt() }
            } else {
                // Edge case: all zeros
                difficultyCounts.mapValues { 0 }
            }
            
            Result.success(percentages)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to get difficulty distribution: ${e.message}", e)
            Result.success(mapOf("Easy" to 0, "Medium" to 0, "Difficult" to 0, "Pro" to 0))
        }
    }

    // Get correct answers per difficulty
    suspend fun getPerDifficultyCorrect(): Result<Map<String, Int>> {
        return try {
            val snapshot = quizAttemptsCollection.get().await()
            val correctCounts = mutableMapOf<String, Int>(
                "Easy" to 0,
                "Medium" to 0,
                "Difficult" to 0,
                "Pro" to 0
            )
            
            snapshot.documents.forEach { doc ->
                val difficulty = doc.getString("difficulty") ?: ""
                val displayName = when (difficulty.uppercase()) {
                    "EASY" -> "Easy"
                    "MEDIUM" -> "Medium"
                    "DIFFICULT" -> "Difficult"
                    "PRO" -> "Pro"
                    else -> return@forEach
                }
                
                val answers = doc.get("answers") as? List<Map<String, Any>> ?: emptyList()
                val correctCount = answers.count { it["isCorrect"] == true }
                correctCounts[displayName] = correctCounts.getOrDefault(displayName, 0) + correctCount
            }
            
            Result.success(correctCounts)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to get per difficulty correct: ${e.message}", e)
            Result.success(mapOf("Easy" to 0, "Medium" to 0, "Difficult" to 0, "Pro" to 0))
        }
    }

    // Get wrong answers per difficulty
    suspend fun getPerDifficultyWrong(): Result<Map<String, Int>> {
        return try {
            val snapshot = quizAttemptsCollection.get().await()
            val wrongCounts = mutableMapOf<String, Int>(
                "Easy" to 0,
                "Medium" to 0,
                "Difficult" to 0,
                "Pro" to 0
            )
            
            snapshot.documents.forEach { doc ->
                val difficulty = doc.getString("difficulty") ?: ""
                val displayName = when (difficulty.uppercase()) {
                    "EASY" -> "Easy"
                    "MEDIUM" -> "Medium"
                    "DIFFICULT" -> "Difficult"
                    "PRO" -> "Pro"
                    else -> return@forEach
                }
                
                val answers = doc.get("answers") as? List<Map<String, Any>> ?: emptyList()
                val wrongCount = answers.count { it["isCorrect"] == false }
                wrongCounts[displayName] = wrongCounts.getOrDefault(displayName, 0) + wrongCount
            }
            
            Result.success(wrongCounts)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to get per difficulty wrong: ${e.message}", e)
            Result.success(mapOf("Easy" to 0, "Medium" to 0, "Difficult" to 0, "Pro" to 0))
        }
    }

    // Get all dashboard data at once
    suspend fun getDashboardData(): Result<com.example.expressora.dashboard.admin.analytics.DashboardData> {
        return try {
            val lessonsResult = getTotalLessons()
            val quizzesResult = getTotalQuizzes()
            val learnersResult = getTotalLearners()
            val viewsResult = getLessonViews()
            val completionRateResult = getCompletionRate()
            val mostViewedResult = getMostViewedLesson()
            val leastViewedResult = getLeastViewedLesson()
            val quizCorrectResult = getQuizCorrectCount()
            val quizWrongResult = getQuizWrongCount()
            val mostAttemptedResult = getMostAttemptedQuiz()
            val difficultyDistResult = getDifficultyDistribution()
            val perDifficultyCorrectResult = getPerDifficultyCorrect()
            val perDifficultyWrongResult = getPerDifficultyWrong()

            val mostViewed = mostViewedResult.getOrNull() ?: ("No views yet" to 0)
            val leastViewed = leastViewedResult.getOrNull() ?: ("No views yet" to 0)
            
            val data = com.example.expressora.dashboard.admin.analytics.DashboardData(
                lessons = lessonsResult.getOrNull() ?: 0,
                quizzes = quizzesResult.getOrNull() ?: 0,
                learners = learnersResult.getOrNull() ?: 0,
                lessonViews = viewsResult.getOrNull() ?: emptyList(),
                completionRate = completionRateResult.getOrNull() ?: 0f,
                mostViewedLesson = truncateText(mostViewed.first, 20),
                mostViewedCount = mostViewed.second,
                leastViewedLesson = truncateText(leastViewed.first, 20),
                leastViewedCount = leastViewed.second,
                quizCorrect = quizCorrectResult.getOrNull() ?: 0,
                quizWrong = quizWrongResult.getOrNull() ?: 0,
                mostAttemptedQuiz = mostAttemptedResult.getOrNull() ?: "No attempts yet",
                difficultyDistribution = difficultyDistResult.getOrNull() ?: mapOf(
                    "Easy" to 0, "Medium" to 0, "Difficult" to 0, "Pro" to 0
                ),
                perDifficultyCorrect = perDifficultyCorrectResult.getOrNull() ?: mapOf(
                    "Easy" to 0, "Medium" to 0, "Difficult" to 0, "Pro" to 0
                ),
                perDifficultyWrong = perDifficultyWrongResult.getOrNull() ?: mapOf(
                    "Easy" to 0, "Medium" to 0, "Difficult" to 0, "Pro" to 0
                )
            )
            
            Result.success(data)
        } catch (e: Exception) {
            android.util.Log.e("AnalyticsRepository", "Failed to get dashboard data: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun truncateText(text: String, maxLength: Int): String {
        return if (text.length > maxLength) {
            text.take(maxLength) + "..."
        } else {
            text
        }
    }
}
