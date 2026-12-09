package com.gitplay.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.gitplay.app.ui.GitPlayRoot
import com.gitplay.app.ui.theme.GitPlayTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as GitPlayApp).container
        handleLoginLink(intent)
        setContent {
            GitPlayTheme {
                GitPlayRoot(container)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleLoginLink(intent)
    }

    /** Receives gitplay://auth?d=... from the browser sign-in and finishes the login. */
    private fun handleLoginLink(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme != "gitplay" || data.host != "auth") return
        intent.data = null // consume it so a rotation doesn't process it twice
        (application as GitPlayApp).container.auth.finishWebLogin(data.getQueryParameter("d"))
    }
}
