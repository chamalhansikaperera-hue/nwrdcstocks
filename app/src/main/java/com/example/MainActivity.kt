package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.auth.AuthScreen
import com.example.auth.authStateFlow
import com.example.data.ThemePreferences
import com.example.ui.MainShellScreen
import com.example.ui.theme.BulkHandlingTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BulkHandlingApp()
        }
    }
}

@Composable
fun BulkHandlingApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val themePreferences = remember(context) { ThemePreferences(context.applicationContext) }
    val isDarkTheme by themePreferences.isDarkMode.collectAsStateWithLifecycle(initialValue = false)

    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val onToggleTheme: () -> Unit = {
        scope.launch {
            themePreferences.setDarkMode(!isDarkTheme)
        }
    }

    BulkHandlingTheme(darkTheme = isDarkTheme) {
        val user = currentUser
        if (user == null) {
            AuthScreen(
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                onAuthSuccess = { /* AuthStateListener reactively transitions to MainShellScreen */ }
            )
        } else {
            key(user.uid) {
                MainShellScreen(
                    currentUserId = user.uid,
                    currentUserName = user.displayName ?: user.email?.substringBefore("@") ?: "Admin",
                    currentUserEmail = user.email,
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = onToggleTheme
                )
            }
        }
    }
}
