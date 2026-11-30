package com.example.lambda_aaa.view

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/** Converts the app's stored photo data to a model supported by Coil. */
fun imageModel(imageUrl: String?): Any? = if (imageUrl?.startsWith("data:image/") == true) {
    runCatching { Base64.decode(imageUrl.substringAfter(','), Base64.DEFAULT) }.getOrNull()
} else imageUrl?.takeIf { it.isNotBlank() }

/** A device photo picker. Photos are bounded before embedding them in a Firestore document. */
@Composable
fun ImageEditor(imageUrl: String?, onImageChange: (String?) -> Unit, enabled: Boolean = true) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) scope.launch {
            loading = true
            error = null
            try {
                val photo = withContext(Dispatchers.IO) { readPhoto(context, uri) }
                onImageChange(photo)
            } catch (e: Exception) {
                error = e.message ?: "Could not read this photo. Please choose another."
            } finally { loading = false }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!imageUrl.isNullOrBlank()) {
            AsyncImage(model = remember(imageUrl) { imageModel(imageUrl) },
                contentDescription = "Selected photo", modifier = Modifier.fillMaxWidth().height(160.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { picker.launch("image/*") }, enabled = enabled && !loading) {
                Text(if (imageUrl.isNullOrBlank()) "Add photo" else "Change photo")
            }
            if (!imageUrl.isNullOrBlank()) TextButton(onClick = { onImageChange(null) }, enabled = enabled && !loading) {
                Text("Remove photo")
            }
        }
        if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    }
}

internal fun readPhoto(context: Context, uri: Uri): String {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    require(bounds.outWidth > 0 && bounds.outHeight > 0) { "This file is not a readable image." }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 512) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        ?: error("Could not open this photo.")
    val bytes = try {
        ByteArrayOutputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.JPEG, 85, output)) { "Could not prepare this photo." }
            output.toByteArray()
        }
    } finally { bitmap.recycle() }
    require(bytes.size <= 250_000) { "This photo is too large. Please choose a smaller photo." }
    return "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
}
