@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.gitplay.app.ui.auth

import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.BuildConfig
import com.gitplay.app.R
import com.gitplay.app.ui.AuthUiState
import com.gitplay.app.ui.AuthViewModel
import com.gitplay.app.ui.components.Tag
import com.gitplay.app.ui.components.copyText
import com.gitplay.app.ui.theme.MonoFont

@Composable
fun LoginScreen(vm: AuthViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            CommitGraph(Modifier.fillMaxWidth().height(340.dp).align(Alignment.TopCenter))

            Column(
                Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 24.dp),
                verticalArrangement = Arrangement.Bottom,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(painterResource(R.drawable.ic_logo), null, Modifier.size(26.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("GitPlay", style = MaterialTheme.typography.titleLarge)
                    Tag("BETA")
                }
                Spacer(Modifier.height(20.dp))
                Text("GitHub,\nin your pocket.", style = MaterialTheme.typography.displaySmall)
                Spacer(Modifier.height(10.dp))
                Text(
                    "Browse repositories, read code, follow commits, issues and pull requests, wherever you are.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(32.dp))

                when (val s = state) {
                    AuthUiState.Starting -> LoadingIndicator(Modifier.size(40.dp))

                    AuthUiState.Browser -> {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            LoadingIndicator(Modifier.size(40.dp))
                            Text(
                                "Finish signing in in your browser. You’ll return here automatically.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        TextButton(onClick = vm::cancel) { Text("Cancel") }
                    }

                    is AuthUiState.Waiting -> {
                        Surface(
                            Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.large,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("YOUR CODE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    s.userCode,
                                    fontFamily = MonoFont,
                                    fontSize = 34.sp,
                                    letterSpacing = 4.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "Copy the code, then enter it on GitHub to authorize GitPlay.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = {
                                copyText(context, "GitHub code", s.userCode)
                                uriHandler.openUri(s.verificationUri)
                            },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = MaterialTheme.shapes.large,
                        ) { Text("Copy code and open GitHub", style = MaterialTheme.typography.titleMedium) }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LoadingIndicator(Modifier.size(28.dp))
                            Text("Waiting for authorization…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = vm::cancel) { Text("Cancel") }
                        }
                    }

                    else -> {
                        if (s is AuthUiState.Error) {
                            Text(s.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(16.dp))
                        }
                        Button(
                            onClick = { vm.startBrowserLogin()?.let(uriHandler::openUri) },
                            modifier = Modifier.fillMaxWidth().height(56.dp),
                            shape = MaterialTheme.shapes.large,
                        ) { Text("Continue with GitHub", style = MaterialTheme.typography.titleMedium) }
                        TextButton(onClick = vm::signIn) { Text("Use a device code instead") }
                    }
                }

                Spacer(Modifier.height(16.dp))
                Text(
                    "v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = MonoFont,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

/** A quiet commit-graph illustration: a main line, two branches and a merge. */
@Composable
private fun CommitGraph(modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.primary.copy(alpha = 0.30f)
    val dot = MaterialTheme.colorScheme.primary
    val faint = MaterialTheme.colorScheme.outlineVariant
    val bg = MaterialTheme.colorScheme.background

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val main = w * 0.78f
        val side = w * 0.56f
        val far = w * 0.90f
        val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)

        // main line
        drawLine(line, Offset(main, -10f), Offset(main, h), strokeWidth = 3.dp.toPx(), cap = StrokeCap.Round)

        // branch off to the left and merge back
        val branch = Path().apply {
            moveTo(main, h * 0.18f)
            cubicTo(main, h * 0.30f, side, h * 0.26f, side, h * 0.40f)
            lineTo(side, h * 0.62f)
            cubicTo(side, h * 0.76f, main, h * 0.70f, main, h * 0.82f)
        }
        drawPath(branch, line, style = stroke)

        // short branch to the right
        val right = Path().apply {
            moveTo(main, h * 0.46f)
            cubicTo(main, h * 0.52f, far, h * 0.50f, far, h * 0.58f)
            lineTo(far, h * 0.66f)
        }
        drawPath(right, faint, style = stroke)

        fun commit(x: Float, y: Float, filled: Boolean) {
            drawCircle(bg, radius = 9.dp.toPx(), center = Offset(x, y))
            drawCircle(if (filled) dot else line, radius = 6.dp.toPx(), center = Offset(x, y), style = if (filled) androidx.compose.ui.graphics.drawscope.Fill else stroke)
        }
        commit(main, h * 0.10f, true)
        commit(main, h * 0.18f, false)
        commit(side, h * 0.40f, true)
        commit(side, h * 0.62f, false)
        commit(main, h * 0.46f, true)
        commit(far, h * 0.66f, false)
        commit(main, h * 0.82f, true)
        commit(main, h * 0.94f, false)
    }
}
