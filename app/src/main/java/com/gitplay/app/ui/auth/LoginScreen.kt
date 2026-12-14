@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.gitplay.app.ui.auth

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.style.TextDecoration
import com.gitplay.app.data.WEB_BASE_URL
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.buildAnnotatedString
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
import com.gitplay.app.data.Account
import com.gitplay.app.ui.components.Avatar
import kotlinx.coroutines.flow.StateFlow
import com.gitplay.app.ui.AuthUiState
import com.gitplay.app.ui.AuthViewModel
import com.gitplay.app.ui.components.Ic
import com.gitplay.app.ui.components.copyText
import com.gitplay.app.ui.components.glass
import com.gitplay.app.ui.components.glassRim
import com.gitplay.app.ui.components.liquidGlass
import com.gitplay.app.ui.components.rememberAmbient


/**
 * Sign-in. Brand and promise sit in the upper half; everything you tap sits in the lower half, within thumb reach.
 * Same neutral light field as the rest of the app.
 */
@Composable
fun LoginScreen(
    vm: AuthViewModel,
    accounts: StateFlow<List<Account>>,
    onUseAccount: (String) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val colors = MaterialTheme.colorScheme
    val ambient = rememberAmbient()

    Box(Modifier.fillMaxSize().drawBehind { ambient(Offset.Zero) }) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.8f))
            Box(
                Modifier.size(76.dp).glass(RoundedCornerShape(24.dp), tint = 0.35f),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(Ic.Logo), null, Modifier.size(42.dp), tint = colors.onSurface)
            }
            Spacer(Modifier.height(14.dp))
            Text("GitPlay", style = MaterialTheme.typography.displaySmall)
            val expired by (context.applicationContext as com.gitplay.app.GitPlayApp).container.tokenStore.sessionExpired.collectAsStateWithLifecycle()
            if (expired) {
                Spacer(Modifier.height(12.dp))
                Text(
                    "GitHub ended your last session, so you were signed out. Sign in again to carry on.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.error,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
            Spacer(Modifier.height(8.dp))
            val tagline = "Your code in your pocket.\nBrowse code, review work, stay in flow."
            Text(
                tagline,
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
                    PrimaryButton("Copy code and open GitHub", Ic.GitHub) {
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
                    val saved by accounts.collectAsStateWithLifecycle()
                    val others by (context.applicationContext as com.gitplay.app.GitPlayApp).container.providers.accounts.collectAsStateWithLifecycle()
                    if (saved.isEmpty() && others.isEmpty()) {
                        Column(
                            Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(28.dp), 28.dp, ambient).padding(vertical = 6.dp, horizontal = 18.dp),
                        ) {
                            FeatureLine(Ic.Book, "Your repositories", "Browse code, branches and READMEs")
                            FeatureLine(Ic.Pull, "Issues & pull requests", "Review diffs, comment and follow up")
                            FeatureLine(Ic.Explore, "Explore", "Search repositories, people and code")
                        }
                    } else {
                        // Other accounts are already signed in on this device: one tap and you are back.
                        Column(
                            Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(28.dp), 28.dp, ambient).padding(vertical = 10.dp, horizontal = 18.dp),
                        ) {
                            Text("Continue as", style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                            saved.take(3).forEach { account ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onUseAccount(account.login) }.padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    Avatar(account.avatarUrl, 40.dp, openable = false)
                                    Column(Modifier.weight(1f)) {
                                        Text(account.name ?: account.login, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                        Text("@${account.login}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                            }
                            ProviderAccountRows()
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    if (s is AuthUiState.Error) {
                        Text(s.message, color = colors.error, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                    }
                    PrimaryButton("Sign in with GitHub", Ic.GitHub, 50.dp) { vm.startBrowserLogin()?.let(uriHandler::openUri) }
                    Spacer(Modifier.height(10.dp))
                    ProviderSignInButtons()
                    TextButton(onClick = vm::signIn) { Text("Use a GitHub code instead") }
                }
            }

            Spacer(Modifier.height(12.dp))
            val link = TextLinkStyles(SpanStyle(color = colors.primary, textDecoration = TextDecoration.Underline))
            Text(
                buildAnnotatedString {
                    append("By signing in, you agree to the ")
                    withLink(LinkAnnotation.Url("$WEB_BASE_URL/terms", link)) { append("Terms of Use") }
                    append(" and acknowledge the ")
                    withLink(LinkAnnotation.Url("$WEB_BASE_URL/privacy", link)) { append("Privacy Policy") }
                    append(".")
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text("v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.labelMedium, color = colors.outline)
            Spacer(Modifier.height(12.dp))
        }
        }
    }
}

/** Solid accent pill: the one loud thing on the screen. */
@Composable
internal fun PrimaryButton(label: String, icon: Int? = null, height: androidx.compose.ui.unit.Dp = 58.dp, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(height)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .border(1.dp, glassRim(), CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (icon != null) Icon(painterResource(icon), null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onPrimary)
            Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
private fun FeatureLine(icon: Int, title: String, subtitle: String) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, Modifier.size(19.dp), tint = MaterialTheme.colorScheme.onSurface)
        }
        Column {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
