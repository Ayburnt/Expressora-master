package com.example.expressora.dashboard.user.progress

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.expressora.components.top_nav.TopNav
import com.example.expressora.components.top_nav.rememberNotificationCount
import com.example.expressora.components.user_bottom_nav.BottomNav
import com.example.expressora.dashboard.user.community_space.CommunitySpaceActivity
import com.example.expressora.dashboard.user.learn.LearnActivity
import com.example.expressora.dashboard.user.translation.TranslationActivity
import com.example.expressora.utils.RoleValidationUtil

class AssessmentActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        
        // Validate role before showing screen - redirect to login if not user role
        RoleValidationUtil.validateRoleAndRedirect(this, "user") { isValid ->
            if (!isValid) {
                return@validateRoleAndRedirect // Will redirect to login
            }
            
            // Show screen only if role is valid
            setContent {
                AssessmentApp()
            }
        }
    }
}

@Composable
fun AssessmentApp() {
    val context = LocalContext.current
    val sharedPref = remember { context.getSharedPreferences("user_session", Context.MODE_PRIVATE) }
    val userEmail = remember { sharedPref.getString("user_email", "") ?: "" }
    val userRole = remember { sharedPref.getString("user_role", "user") ?: "user" }
    val notificationCount = rememberNotificationCount(userEmail, userRole)

    Scaffold(
        topBar = {
            TopNav(
                notificationCount = notificationCount,
                onProfileClick = {
                    context.startActivity(Intent(context, com.example.expressora.dashboard.user.settings.SettingsActivity::class.java))
                },
                onTranslateClick = {
                    context.startActivity(Intent(context, CommunitySpaceActivity::class.java))
                },
                onNotificationClick = {
                    context.startActivity(Intent(context, com.example.expressora.dashboard.user.notification.NotificationActivity::class.java))
                }
            )
        },
        bottomBar = {
            BottomNav(
                onLearnClick = {
                    context.startActivity(Intent(context, LearnActivity::class.java))
                },
                onCameraClick = {
                    context.startActivity(Intent(context, TranslationActivity::class.java))
                },
                onQuizClick = {
                    context.startActivity(Intent(context, com.example.expressora.dashboard.user.quiz.QuizActivity::class.java))
                }
            )
        },
        containerColor = Color(0xFFF8F8F8)
    ) { paddingValues ->
        AssessmentScreen(
            modifier = Modifier.padding(paddingValues),
            userEmail = userEmail,
            userRole = userRole
        )
    }
}
