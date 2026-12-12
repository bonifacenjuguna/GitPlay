package com.gitplay.app.ui.feedback

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.gitplay.app.data.FeedbackCategory
import java.io.ByteArrayOutputStream

/** Same table as MAX_SHOTS on the server. */
val FeedbackCategory.maxShots: Int
    get() = when (this) {
        FeedbackCategory.BUG, FeedbackCategory.ERROR, FeedbackCategory.DESIGN -> 3
        FeedbackCategory.PRAISE -> 0
        else -> 2
    }

private const val MAX_EDGE = 1600
private const val MAX_BYTES = 600 * 1024

/** Resizes and re-encodes as JPEG, which also drops location and other metadata. */
fun shrinkScreenshot(resolver: ContentResolver, uri: Uri): ByteArray? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > MAX_EDGE) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return@runCatching null
    listOf(85, 70, 50).firstNotNullOfOrNull { quality ->
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)
        out.toByteArray().takeIf { it.size <= MAX_BYTES }
    }
}.getOrNull()

@Composable
fun ScreenshotPicker(vm: FeedbackViewModel, category: FeedbackCategory) {
    val max = category.maxShots
    if (max == 0) return
    val shots by vm.shots.collectAsState()
    val resolver = LocalContext.current.contentResolver
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.addShot(resolver, uri)
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Screenshots (optional) ${shots.size}/$max", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            shots.forEachIndexed { index, bytes ->
                val image = remember(bytes) { BitmapFactory.decodeByteArray(bytes, 0, bytes.size).asImageBitmap() }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(image, "Screenshot ${index + 1}", Modifier.size(84.dp, 140.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)
                    TextButton(onClick = { vm.removeShot(index) }) { Text("Remove") }
                }
            }
            if (shots.size < max) {
                OutlinedButton(
                    onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.size(84.dp, 140.dp), shape = RoundedCornerShape(12.dp), contentPadding = PaddingValues(0.dp),
                ) { Text("+ Add") }
            }
        }
        Text("These become public. Check for private code, names or tokens.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
