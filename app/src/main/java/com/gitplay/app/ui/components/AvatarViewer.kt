package com.gitplay.app.ui.components

import android.Manifest
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Full-screen profile picture with pinch to zoom and download. */
@Composable
fun AvatarViewer(url: String, onViewProfile: (() -> Unit)?, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var saving by remember { mutableStateOf(false) }
    val gestures = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
    fun save() {
        saving = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { saveImage(context.applicationContext, url) } }
            saving = false
            toast(if (result.isSuccess) "Saved to Pictures/GitPlay" else "Couldn’t save the picture")
        }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) save() else toast("Storage permission is needed to save")
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .94f))) {
            AsyncImage(
                model = url,
                contentDescription = "Profile picture",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().transformable(gestures).graphicsLayer {
                    scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y
                },
            )
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onClose) { Text("Close", color = Color.White) }
                if (onViewProfile != null) {
                    TextButton(onClick = { onClose(); onViewProfile() }) { Text("View profile", color = Color.White) }
                }
                Button(
                    enabled = !saving,
                    onClick = {
                        if (Build.VERSION.SDK_INT >= 29 ||
                            context.checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
                        ) save() else ask.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    },
                ) { Text(if (saving) "Saving…" else "Download") }
            }
        }
    }
}

/** Avatars are public, so this deliberately uses a client that never carries the GitHub token. */
private fun saveImage(context: Context, url: String) {
    OkHttpClient().newCall(Request.Builder().url(url).build()).execute().use { response ->
        check(response.isSuccessful)
        val body = checkNotNull(response.body)
        val mime = body.contentType()?.let { "${it.type}/${it.subtype}" } ?: "image/jpeg"
        val ext = if (mime == "image/png") "png" else if (mime == "image/gif") "gif" else "jpg"
        val name = "avatar-${System.currentTimeMillis()}.$ext"
        val bytes = body.bytes()
        if (Build.VERSION.SDK_INT >= 29) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/GitPlay")
            }
            val uri = checkNotNull(context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
            try {
                checkNotNull(context.contentResolver.openOutputStream(uri)).use { it.write(bytes) }
            } catch (e: Exception) {
                context.contentResolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "GitPlay").apply { mkdirs() }
            val file = File(dir, name).apply { writeBytes(bytes) }
            MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf(mime), null)
        }
    }
}
