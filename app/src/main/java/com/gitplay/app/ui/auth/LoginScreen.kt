@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.gitplay.app.ui.auth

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gitplay.app.BuildConfig
import com.gitplay.app.ui.AuthUiState
import com.gitplay.app.ui.AuthViewModel
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.copyText
import com.gitplay.app.ui.theme.brandBrush

@Composable
fun LoginScreen(vm: AuthViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val top = if (dark) Color(0xFF123A8C) else colors.primaryContainer
    val backdrop = Brush.verticalGradient(0f to top, 0.6f to colors.background, 1f to colors.background)

    Box(Modifier.fillMaxSize().background(backdrop)) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(72.dp))
            Box(
                Modifier.size(96.dp).clip(RoundedCornerShape(32.dp)).background(brandBrush(dark)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(Ic.Logo), null, Modifier.size(52.dp), tint = Color.White)
            }
            Spacer(Modifier.height(24.dp))
            Text("GitPlay", style = MaterialTheme.typography.displaySmall)
            Spacer(Modifier.height(8.dp))
            Text(
                "GitHub in your pocket.\nBrowse code, review work, stay in flow.",
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(36.dp))

            when (val s = state) {
                AuthUiState.Starting -> LoadingIndicator()

                AuthUiState.Browser -> {
                    LoadingIndicator(Modifier.size(48.dp))
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Finish signing in in your browser, then you’ll return here automatically.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = vm::cancel) { Text("Cancel") }
                }

                is AuthUiState.Waiting -> {
                    Card(
                        Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceContainerHigh),
                    ) {
                        Column(
                            Modifier.padding(24.dp).fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text("Your code", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                            Text(
                                s.userCode,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.primary,
                            )
                            Text(
                                "Copy the code, then enter it on GitHub to authorize GitPlay.",
                                style = MaterialTheme.typography.bodyMedium,
                                textAlign = TextAlign.Center,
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
                    ) { Text("Copy code and open GitHub") }
                    Spacer(Modifier.height(16.dp))
                    LoadingIndicator(Modifier.size(40.dp))
                    Text("Waiting for authorization…", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    TextButton(onClick = vm::cancel) { Text("Cancel") }
                }

                else -> {
                    FeatureLine(Ic.Book, "Your repositories", "Browse code, branches and READMEs")
                    FeatureLine(Ic.Pull, "Issues & pull requests", "Review diffs, comment and follow up")
                    FeatureLine(Ic.Explore, "Explore GitHub", "Search repositories, people and code")
                    Spacer(Modifier.height(28.dp))
                    if (s is AuthUiState.Error) {
                        Text(
                            s.message,
                            color = colors.error,
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(16.dp))
                    }
                    Button(
                        onClick = { vm.startBrowserLogin()?.let(uriHandler::openUri) },
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                        shape = MaterialTheme.shapes.large,
                    ) { Text("Sign in with GitHub", style = MaterialTheme.typography.titleMedium) }
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = vm::signIn) { Text("Use a code instead") }
                }
            }

            Spacer(Modifier.height(32.dp))
            Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, color = colors.outline)
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun FeatureLine(icon: Int, title: String, subtitle: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(
            Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), null, Modifier.size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
