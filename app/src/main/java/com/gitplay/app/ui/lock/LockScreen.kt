package com.gitplay.app.ui.lock

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.gitplay.app.data.UserPrefs
import com.gitplay.app.ui.components.Ic

/**
 * Covers the whole app until the person proves it is them. The screens underneath stay alive (so you come back to
 * exactly where you were) but cannot be seen, touched or read by TalkBack.
 */
@Composable
fun LockScreen(prefs: UserPrefs, lock: AppLock) {
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    var message by remember { mutableStateOf<String?>(null) }
    // Plain holder, not state: these only steer when the system prompt may be opened, they never draw anything.
    val gate = remember { object { var prompting = false; var tried = false } }

    fun attempt() {
        if (gate.prompting || activity == null) return
        when (Biometrics.availability(context)) {
            Biometrics.Availability.READY -> Unit
            Biometrics.Availability.NOT_SET_UP -> {
                // The phone's screen lock was removed: nothing is left to check, and keeping the lock would shut the owner out for good.
                prefs.setAppLockEnabled(false)
                lock.unlock()
                Toast.makeText(context, "App lock turned off: this phone no longer has a screen lock", Toast.LENGTH_LONG).show()
                return
            }
            Biometrics.Availability.UNAVAILABLE -> {
                message = "Fingerprint and face unlock aren’t available right now. Try again in a moment."
                return
            }
        }
        gate.prompting = true
        Biometrics.prompt(activity, "Unlock GitPlay", "Confirm it’s you to open your repositories") { result ->
            gate.prompting = false
            when (result) {
                Biometrics.Result.Success -> { message = null; lock.unlock() }
                Biometrics.Result.Cancelled -> message = null
                is Biometrics.Result.Failed -> message = result.message
            }
        }
    }

    // One automatic prompt per time the app is opened. Backing out of it leaves the Unlock button instead of asking again and again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (!gate.tried) { gate.tried = true; attempt() }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (!gate.prompting) gate.tried = false
    }
    BackHandler { activity?.moveTaskToBack(true) }

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {} // swallow every touch so nothing underneath can be tapped
            .systemBarsPadding(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(painterResource(Ic.Logo), null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(20.dp))
            Text("GitPlay is locked", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(6.dp))
            Text(
                message ?: "Your repositories stay hidden until you unlock.",
                style = MaterialTheme.typography.bodyMedium,
                color = if (message != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            Button(onClick = { attempt() }) {
                Icon(painterResource(Ic.Lock), null, Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text("Unlock")
            }
        }
    }
}
