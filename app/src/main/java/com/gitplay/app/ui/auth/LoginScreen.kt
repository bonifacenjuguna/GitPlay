@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.gitplay.app.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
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
import com.gitplay.app.ui.components.glass
import com.gitplay.app.ui.components.glassRim
import com.gitplay.app.ui.components.liquidGlass
import com.gitplay.app.ui.components.rememberAmbient

private val Aqua = Color(0xFF7CF5E4)
private val Blue = Color(0xFF2F6BFF)
private val Violet = Color(0xFF8B5CF6)

/**
 * Sign-in. Brand and promise sit in the upper half; everything you tap sits in the lower half, within thumb reach.
 * The page is the same aurora as the rest of the app, so the glass has colour to bend.
 */
@Composable
fun LoginScreen(vm: AuthViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    val ambient = rememberAmbient()

    Box(Modifier.fillMaxSize().drawBehind { ambient(Offset.Zero) }) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.8f))
            Box(
                Modifier.size(96.dp).glass(RoundedCornerShape(30.dp), tint = 0.35f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(Ic.LogoColor), null, Modifier.size(60.dp), tint = Color.Unspecified)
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
            Spacer(Modifier.weight(1f))

            when (val s = state) {
                AuthUiState.Starting -> LoadingIndicator()

                AuthUiState.Browser -> {
                    LoadingIndicator(Modifier.size(48.dp))
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Finish signing in in your browser. You’ll return here automatically.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = vm::cancel) { Text("Cancel") }
                }

                is AuthUiState.Waiting -> {
                    Column(
                        Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(28.dp), 28.dp, ambient).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Your code", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                        Text(s.userCode, fontFamily = FontFamily.Monospace, fontSize = 36.sp, fontWeight = FontWeight.Bold, color = colors.primary)
                        Text(
                            "Copy the code, then enter it on GitHub to authorize GitPlay.",
                            style = MaterialTheme.typography.bodyMedium,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    PrimaryButton("Copy code and open GitHub") {
                        copyText(context, "GitHub code", s.userCode)
                        uriHandler.openUri(s.verificationUri)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LoadingIndicator(Modifier.size(28.dp))
                        Text("Waiting for authorization…", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    TextButton(onClick = vm::cancel) { Text("Cancel") }
                }

                else -> {
                    Column(
                        Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(28.dp), 28.dp, ambient).padding(vertical = 6.dp, horizontal = 18.dp),
                    ) {
                        FeatureLine(Ic.Book, "Your repositories", "Browse code, branches and READMEs", Blue)
                        FeatureLine(Ic.Pull, "Issues & pull requests", "Review diffs, comment and follow up", Violet)
                        FeatureLine(Ic.Explore, "Explore GitHub", "Search repositories, people and code", Aqua)
                    }
                    Spacer(Modifier.height(20.dp))
                    if (s is AuthUiState.Error) {
                        Text(s.message, color = colors.error, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                    }
                    PrimaryButton("Sign in with GitHub") { vm.startBrowserLogin()?.let(uriHandler::openUri) }
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = vm::signIn) { Text("Use a code instead") }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, color = colors.outline)
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** Gradient pill with a glass rim: the one loud thing on the screen. */
@Composable
private fun PrimaryButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(58.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(Blue, Violet)))
            .background(Brush.verticalGradient(0f to Color(0x33FFFFFF), 0.5f to Color.Transparent))
            .border(1.dp, glassRim(), CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.titleMedium, color = Color.White) }
}

@Composable
private fun FeatureLine(icon: Int, title: String, subtitle: String, accent: Color) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(22.dp), tint = accent)
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
