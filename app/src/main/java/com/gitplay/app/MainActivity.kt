package com.gitplay.app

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
        setContent {
            GitPlayTheme {
                GitPlayRoot(container)
            }
        }
    }
}
