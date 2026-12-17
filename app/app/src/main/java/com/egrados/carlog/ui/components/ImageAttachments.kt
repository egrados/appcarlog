package com.egrados.carlog.ui.components

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.CloudQueue
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.egrados.carlog.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Vista genérica de una imagen adjunta (documento o mantenimiento), para estos componentes compartidos. */
data class ImageAttachmentUi(val id: String, val localPath: String, val isUploaded: Boolean)

/** Fila de miniaturas con un tile "+" al final (oculto al llegar a [maxImages]), sección 18.3 / 9. */
@Composable
fun ImageAttachmentRow(
    images: List<ImageAttachmentUi>,
    maxImages: Int,
    isAdding: Boolean,
    onAdd: () -> Unit,
    onView: (ImageAttachmentUi) -> Unit,
    onDelete: (ImageAttachmentUi) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        images.forEach { image ->
            ImageAttachmentThumbnail(image = image, onClick = { onView(image) }, onDelete = { onDelete(image) })
        }
        if (images.size < maxImages) {
            AddImageAttachmentTile(isLoading = isAdding, onClick = onAdd)
        }
    }
}

@Composable
private fun ImageAttachmentThumbnail(image: ImageAttachmentUi, onClick: () -> Unit, onDelete: () -> Unit) {
    Box(modifier = Modifier.size(88.dp)) {
        val bitmap by rememberLocalBitmap(image.localPath)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onClick),
        ) {
            bitmap?.let {
                Image(bitmap = it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
        if (!image.isUploaded) {
            Icon(
                Icons.Outlined.CloudQueue,
                contentDescription = stringResource(R.string.sync_item_pending),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(4.dp)
                    .size(16.dp),
            )
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(24.dp)
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.6f), CircleShape),
        ) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_delete), tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(14.dp))
        }
    }
}

@Composable
private fun AddImageAttachmentTile(isLoading: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(88.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(enabled = !isLoading, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.size(24.dp))
        } else {
            Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.document_images_add_action))
        }
    }
}

/** Visor a pantalla completa de una imagen adjunta, sin conexión (sección 18.3). */
@Composable
fun ImageAttachmentViewerDialog(localPath: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.95f))) {
            val bitmap by rememberLocalBitmap(localPath)
            bitmap?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    contentScale = ContentScale.Fit,
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_back), tint = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

/** Decodifica el archivo local en un hilo de IO, sin bloquear la composición. */
@Composable
private fun rememberLocalBitmap(path: String) = produceState<ImageBitmap?>(initialValue = null, path) {
    value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
}

/**
 * Selector nativo de fotos (sin permisos de galería): devuelve una función para lanzarlo;
 * [onPicked] recibe los bytes ya leídos y el tipo MIME, listos para subir.
 */
@Composable
fun rememberImagePickerLauncher(onPicked: (bytes: ByteArray, mimeType: String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val bytes = withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
            if (bytes != null) {
                val mimeType = context.contentResolver.getType(uri) ?: "image/jpeg"
                onPicked(bytes, mimeType)
            }
        }
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}
