package com.example.expressora.models

import com.google.firebase.firestore.ServerTimestamp
import java.util.Date

enum class ReportReason {
    IRRELEVANT_OR_OFF_TOPIC,
    SPAM_OR_ADVERTISEMENT,
    HARASSMENT_OR_HATE_SPEECH,
    INAPPROPRIATE_NSFW_CONTENT,
    VIOLENCE_OR_DANGEROUS_CONTENT,
    MISINFORMATION_ABOUT_SIGN_LANGUAGE,
    IMPERSONATION_OR_FAKE_IDENTITY,
    HARMFUL_OR_OFFENSIVE_GESTURES,
    COPYRIGHT_VIOLATION,
    OTHER;

    fun getDisplayName(): String {
        return when (this) {
            IRRELEVANT_OR_OFF_TOPIC -> "Irrelevant or off-topic"
            SPAM_OR_ADVERTISEMENT -> "Spam or advertisement"
            HARASSMENT_OR_HATE_SPEECH -> "Harassment or hate speech"
            INAPPROPRIATE_NSFW_CONTENT -> "Inappropriate / NSFW content"
            VIOLENCE_OR_DANGEROUS_CONTENT -> "Violence or dangerous content"
            MISINFORMATION_ABOUT_SIGN_LANGUAGE -> "Misinformation about sign language"
            IMPERSONATION_OR_FAKE_IDENTITY -> "Impersonation or fake identity"
            HARMFUL_OR_OFFENSIVE_GESTURES -> "Harmful or offensive gestures"
            COPYRIGHT_VIOLATION -> "Copyright violation"
            OTHER -> "Other (please specify)"
        }
    }
}

data class PostReport(
    val id: String = "",
    val postId: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val reason: ReportReason = ReportReason.OTHER,
    val otherReason: String = "", // For "Other" reason, user can specify
    @ServerTimestamp
    val createdAt: Date? = null
)