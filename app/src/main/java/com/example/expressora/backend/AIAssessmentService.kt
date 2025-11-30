package com.example.expressora.backend

import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class AssessmentAnalysis(
    val summary: String,
    val strengths: List<String>,
    val improvements: List<String>,
    val recommendations: List<String>,
    val motivation: String
)

data class AIAssessmentResponse(
    val success: Boolean,
    val analysis: AssessmentAnalysis? = null,
    val message: String? = null
)

class AIAssessmentService {
    private val client = OkHttpClient.Builder()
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

    suspend fun analyzeAssessment(
        totalAttempts: Int,
        overallAverage: Double,
        bestScore: Double,
        lessonsViewed: Int,
        lessonsCompleted: Int,
        activeDays: Int,
        translationUsages: Int,
        tutorialVideoViews: Int,
        practiceSessions: Int,
        attemptsByDifficulty: Map<String, Int>,
        averageByDifficulty: Map<String, Double>,
        recentAverage: Double? = null,
        performanceTrend: String? = null
    ): Result<AIAssessmentResponse> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().apply {
                put("totalAttempts", totalAttempts)
                put("overallAverage", overallAverage)
                put("bestScore", bestScore)
                put("lessonsViewed", lessonsViewed)
                put("lessonsCompleted", lessonsCompleted)
                put("activeDays", activeDays)
                put("translationUsages", translationUsages)
                put("tutorialVideoViews", tutorialVideoViews)
                put("practiceSessions", practiceSessions)
                put("attemptsByDifficulty", JSONObject(attemptsByDifficulty))
                put("averageByDifficulty", JSONObject(averageByDifficulty.mapValues { it.value }))
                if (recentAverage != null) {
                    put("recentAverage", recentAverage)
                }
                if (performanceTrend != null) {
                    put("performanceTrend", performanceTrend)
                }
                put("attemptsByDifficultyCount", JSONObject(attemptsByDifficulty))
            }

            val body = json.toString().toRequestBody("application/json".toMediaTypeOrNull())
            val request = Request.Builder()
                .url("${getBaseUrl()}/analyze-assessment")
                .post(body)
                .addHeader("Content-Type", "application/json")
                .build()

            val response = client.newCall(request).execute()
            val responseBody = response.body?.string() ?: ""

            if (response.isSuccessful) {
                val jsonResponse = JSONObject(responseBody)
                val success = jsonResponse.getBoolean("success")

                if (success) {
                    val analysisObj = jsonResponse.getJSONObject("analysis")
                    val strengthsArray = analysisObj.getJSONArray("strengths")
                    val improvementsArray = analysisObj.getJSONArray("improvements")
                    val recommendationsArray = analysisObj.getJSONArray("recommendations")

                    val strengths = mutableListOf<String>()
                    for (i in 0 until strengthsArray.length()) {
                        strengths.add(strengthsArray.getString(i))
                    }

                    val improvements = mutableListOf<String>()
                    for (i in 0 until improvementsArray.length()) {
                        improvements.add(improvementsArray.getString(i))
                    }

                    val recommendations = mutableListOf<String>()
                    for (i in 0 until recommendationsArray.length()) {
                        recommendations.add(recommendationsArray.getString(i))
                    }

                    val analysis = AssessmentAnalysis(
                        summary = analysisObj.getString("summary"),
                        strengths = strengths,
                        improvements = improvements,
                        recommendations = recommendations,
                        motivation = analysisObj.getString("motivation")
                    )

                    Result.success(AIAssessmentResponse(success = true, analysis = analysis))
                } else {
                    val message = jsonResponse.optString("message", "Failed to analyze assessment")
                    Result.success(AIAssessmentResponse(success = false, message = message))
                }
            } else {
                val errorMessage = try {
                    val errorJson = JSONObject(responseBody)
                    errorJson.optString("message", "Server error: ${response.code}")
                } catch (e: Exception) {
                    "Server error: ${response.code}"
                }
                Result.success(AIAssessmentResponse(success = false, message = errorMessage))
            }
        } catch (e: java.net.SocketTimeoutException) {
            Result.success(AIAssessmentResponse(
                success = false,
                message = "Request timeout. Please try again."
            ))
        } catch (e: java.io.IOException) {
            if (e.message?.contains("timeout", ignoreCase = true) == true ||
                e.message?.contains("timed out", ignoreCase = true) == true) {
                Result.success(AIAssessmentResponse(
                    success = false,
                    message = "Request timeout. Please try again."
                ))
            } else {
                Result.failure(e)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
