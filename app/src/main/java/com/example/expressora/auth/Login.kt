package com.example.expressora.auth

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.expressora.R
import com.example.expressora.backend.AuthRepository
import com.example.expressora.dashboard.admin.communityspacemanagement.CommunitySpaceManagementActivity
import com.example.expressora.dashboard.user.community_space.CommunitySpaceActivity
import com.example.expressora.ui.theme.ExpressoraTheme
import com.example.expressora.ui.theme.InterFontFamily
import com.google.android.gms.auth.api.signin.*
import com.google.android.gms.common.api.ApiException
import com.google.firebase.auth.*
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class LoginActivity : ComponentActivity() {

    private lateinit var googleSignInClient: GoogleSignInClient
    private val GOOGLE_SIGN_IN_REQUEST = 1002
    private val firebaseAuth = FirebaseAuth.getInstance()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Initialize Google Sign-In
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(getString(R.string.default_web_client_id))
            .requestEmail()
            .build()

        googleSignInClient = GoogleSignIn.getClient(this, gso)

        checkUserAndRedirect()
    }

    // ---------------------------------------
    // CHECK SESSION
    // ---------------------------------------
    private fun checkUserAndRedirect() {
        val current = FirebaseAuth.getInstance().currentUser
        if (current != null) {
            redirectToDashboard(current.uid)
        } else {
            checkSavedSession()
        }
    }

    private fun checkSavedSession() {
        val sharedPref = getSharedPreferences("user_session", MODE_PRIVATE)
        val email = sharedPref.getString("user_email", null)
        val role = sharedPref.getString("user_role", null)

        if (email != null && role != null) {
            val intent = when (role) {
                "admin" -> Intent(this, CommunitySpaceManagementActivity::class.java)
                else -> Intent(this, CommunitySpaceActivity::class.java)
            }
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            startActivity(intent)
            finish()
        } else {
            setContent {
                ExpressoraTheme {
                    LoginScreen(onGoogleSignInClick = { signInWithGoogle() })
                }
            }
        }
    }

    // ---------------------------------------
    // GOOGLE SIGN IN
    // ---------------------------------------
    private fun signInWithGoogle() {
        googleSignInClient.signOut().addOnCompleteListener {
            startActivityForResult(googleSignInClient.signInIntent, GOOGLE_SIGN_IN_REQUEST)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)

        if (req == GOOGLE_SIGN_IN_REQUEST) {
            if (res == RESULT_CANCELED) return

            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            try {
                val account = task.getResult(ApiException::class.java)
                val idToken = account?.idToken ?: return

                val credential = GoogleAuthProvider.getCredential(idToken, null)
                firebaseAuth.signInWithCredential(credential)
                    .addOnSuccessListener { authRes ->
                        authRes.user?.let { handlePostGoogleSignIn(it) }
                    }
                    .addOnFailureListener {
                        Toast.makeText(this, "Google Sign-In Failed", Toast.LENGTH_LONG).show()
                    }

            } catch (e: ApiException) {
                if (e.statusCode != 12501)
                    Toast.makeText(this, "Google Sign-In Error", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun handlePostGoogleSignIn(user: FirebaseUser) {
        val email = user.email ?: return
        val firestore = FirebaseFirestore.getInstance()

        firestore.collection("users")
            .whereEqualTo("email", email)
            .get()
            .addOnSuccessListener { snap ->
                if (snap.isEmpty) {
                    Toast.makeText(this, "Account not found. Please sign up.", Toast.LENGTH_LONG).show()
                    firebaseAuth.signOut()
                } else {
                    val doc = snap.documents[0]
                    val role = doc.getString("role") ?: "user"

                    saveSession(email, role)

                    val intent = when (role) {
                        "admin" -> Intent(this, CommunitySpaceManagementActivity::class.java)
                        else -> Intent(this, CommunitySpaceActivity::class.java)
                    }

                    intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                    startActivity(intent)
                    finish()
                }
            }
    }

    // ---------------------------------------
    // REDIRECT AFTER LOGIN
    // ---------------------------------------
    private fun redirectToDashboard(uid: String) {
        val firestore = FirebaseFirestore.getInstance()
        firestore.collection("users").document(uid).get()
            .addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    FirebaseAuth.getInstance().signOut()
                    setContent {
                        ExpressoraTheme { LoginScreen(onGoogleSignInClick = { signInWithGoogle() }) }
                    }
                    return@addOnSuccessListener
                }

                val role = doc.getString("role") ?: "user"
                val intent = when (role) {
                    "admin" -> Intent(this, CommunitySpaceManagementActivity::class.java)
                    else -> Intent(this, CommunitySpaceActivity::class.java)
                }

                intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                startActivity(intent)
                finish()
            }
            .addOnFailureListener {
                Toast.makeText(this, "Failed fetching user info", Toast.LENGTH_LONG).show()
            }
    }

    private fun saveSession(email: String, role: String) {
        val sp = getSharedPreferences("user_session", MODE_PRIVATE)
        with(sp.edit()) {
            putString("user_email", email)
            putString("user_role", role)
            apply()
        }
    }
}

// ====================================================================
// COMPOSABLE UI (Unified + Improved + Clean)
// ====================================================================
@Composable
fun LoginScreen(onGoogleSignInClick: () -> Unit = {}) {

    val context = LocalContext.current
    val repo = remember { AuthRepository() }
    val scope = rememberCoroutineScope()

    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }

    val textColor = Color.Black
    val gradient = Brush.verticalGradient(
        listOf(Color(0xFFFACC15), Color(0xFFF8F8F8)), 0f, 1000f
    )

    val selectionColors = TextSelectionColors(
        handleColor = Color(0xFFFACC15),
        backgroundColor = Color(0x33FACC15)
    )

    CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(gradient)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
            ) {

                // ---------- HEADER ----------
                Text("WELCOME TO",
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                    fontFamily = InterFontFamily,
                    color = textColor)

                Spacer(Modifier.height(8.dp))

                Image(
                    painter = painterResource(id = R.drawable.expressora_logo),
                    modifier = Modifier.size(100.dp),
                    contentDescription = null
                )

                Spacer(Modifier.height(8.dp))

                Text("EXPRESSORA",
                    fontWeight = FontWeight.Bold,
                    fontSize = 28.sp,
                    fontFamily = InterFontFamily,
                    color = textColor)

                Spacer(Modifier.height(32.dp))

                // ---------- EMAIL ----------
                TextField(
                    value = email,
                    onValueChange = { email = it },
                    placeholder = { Text("Email", color = textColor) },
                    textStyle = TextStyle(color = textColor, fontFamily = InterFontFamily),
                    modifier = Modifier.width(300.dp),
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedIndicatorColor = textColor,
                        unfocusedIndicatorColor = textColor,
                        cursorColor = textColor,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    )
                )

                Spacer(Modifier.height(16.dp))

                // ---------- PASSWORD ----------
                TextField(
                    value = password,
                    onValueChange = { password = it },
                    placeholder = { Text("Password", color = textColor) },
                    textStyle = TextStyle(color = textColor, fontFamily = InterFontFamily),
                    singleLine = true,
                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { visible = !visible }) {
                            Icon(
                                if (visible) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
                                contentDescription = null,
                                tint = textColor
                            )
                        }
                    },
                    modifier = Modifier.width(300.dp),
                    colors = TextFieldDefaults.colors(
                        focusedTextColor = textColor,
                        unfocusedTextColor = textColor,
                        focusedIndicatorColor = textColor,
                        unfocusedIndicatorColor = textColor,
                        cursorColor = textColor,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent
                    )
                )

                Spacer(Modifier.height(24.dp))

                // ---------- LOGIN BUTTON ----------
                Button(
                    onClick = {
                        when {
                            email.isBlank() || password.isBlank() ->
                                Toast.makeText(context, "Enter email & password", Toast.LENGTH_SHORT).show()

                            !Patterns.EMAIL_ADDRESS.matcher(email).matches() ->
                                Toast.makeText(context, "Invalid email format", Toast.LENGTH_SHORT).show()

                            else -> {
                                scope.launch {
                                    loading = true
                                    val (ok, role, err) = repo.loginUser(email.trim(), password.trim())
                                    loading = false

                                    if (ok) {
                                        Toast.makeText(context, "Login successful", Toast.LENGTH_SHORT).show()
                                        val sp = context.getSharedPreferences("user_session", Context.MODE_PRIVATE)
                                        with(sp.edit()) {
                                            putString("user_email", email.trim())
                                            putString("user_role", role)
                                            apply()
                                        }

                                        val intent = when (role) {
                                            "admin" -> Intent(context, CommunitySpaceManagementActivity::class.java)
                                            else -> Intent(context, CommunitySpaceActivity::class.java)
                                        }
                                        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                                        context.startActivity(intent)

                                    } else {
                                        val msg = when (err) {
                                            "INVALID_PASSWORD" -> "Incorrect password"
                                            "USER_NOT_FOUND" -> "Account not found"
                                            else -> "Login failed"
                                        }
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .width(150.dp)
                        .height(40.dp),
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFACC15),
                        contentColor = textColor
                    )
                ) {
                    if (loading)
                        CircularProgressIndicator(
                            color = textColor,
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    else Text("Log In", fontFamily = InterFontFamily)
                }

                Spacer(Modifier.height(24.dp))

                // ---------- GOOGLE SIGN IN ----------
                Text("Or sign in with", fontSize = 14.sp, color = textColor)
                Spacer(Modifier.height(8.dp))

                Surface(
                    modifier = Modifier.size(50.dp).clip(CircleShape).clickable { onGoogleSignInClick() },
                    color = Color(0xFF0F172A),
                    shape = CircleShape,
                    shadowElevation = 4.dp
                ) {
                    Box(Modifier.fillMaxSize(), Alignment.Center) {
                        Image(
                            painter = painterResource(id = R.drawable.google_logo),
                            contentDescription = "Google Login",
                            modifier = Modifier.size(35.dp)
                        )
                    }
                }

                Spacer(Modifier.height(24.dp))

                // ---------- REGISTER ----------
                val register = buildAnnotatedString {
                    append("Don’t have an account?\n")
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Register Now") }
                }
                ClickableText(register, style = TextStyle(color = textColor), onClick = {
                    context.startActivity(Intent(context, RegisterActivity::class.java))
                })

                Spacer(Modifier.height(24.dp))

                // ---------- RESET PASSWORD ----------
                val reset = buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Forgot Password") }
                }
                ClickableText(reset, style = TextStyle(color = textColor), onClick = {
                    context.startActivity(Intent(context, ResetPasswordActivity::class.java))
                })
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
fun LoginPreview() {
    ExpressoraTheme { LoginScreen() }
}
