// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.joynix28.dialer.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as PixelCanvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import io.github.joynix28.dialer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max

/** Side of the square pictures kept by the address book. */
private const val PHOTO_PX = 720

/** Camera, gallery or no picture at all; then the part of it to keep. [onPhoto] receives a square JPEG, or null to remove.
 * @param clear for a logo: a PNG that keeps what is transparent, and may be made smaller than the square. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoSheet(hasPhoto: Boolean, onDismiss: () -> Unit, clear: Boolean = false, onPhoto: (ByteArray?) -> Unit) {
    val ctx = LocalContext.current
    var shot by rememberSaveable { mutableStateOf<String?>(null) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { u -> if (u != null) picked = u.toString() }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) picked = shot }
    val source = picked
    if (source != null) {
        CropDialog(Uri.parse(source), clear, { picked = null; onDismiss() }) { picked = null; onDismiss(); onPhoto(it) }
        return
    }
    ModalBottomSheet(modifier = Modifier.taps(), onDismissRequest = onDismiss) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            NavRow(stringResource(R.string.photo_camera), null, R.drawable.ic_camera, chevron = false) {
                val f = File(ctx.cacheDir, "camera").apply { mkdirs() }.resolve("contact.jpg")
                val u = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                shot = u.toString()
                runCatching { camera.launch(u) }
            }
            NavRow(stringResource(R.string.photo_gallery), null, R.drawable.ic_image, chevron = false) {
                runCatching { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            }
            if (hasPhoto) NavRow(stringResource(R.string.remove_photo), null, R.drawable.ic_delete, danger = true, chevron = false) { onDismiss(); onPhoto(null) }
        }
    }
}

/** Two fingers to zoom, one to move; what is inside the circle is kept. */
@Composable
private fun CropDialog(uri: Uri, clear: Boolean, onDismiss: () -> Unit, onSave: (ByteArray) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var bitmap by remember(uri) { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(uri) { bitmap = withContext(Dispatchers.IO) { decode(ctx, uri) }; if (bitmap == null) onDismiss() }
    var zoom by remember { mutableFloatStateOf(1f) }
    var move by remember { mutableStateOf(Offset.Zero) }
    var side by remember { mutableFloatStateOf(1f) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(stringResource(R.string.photo_crop), color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                val b = bitmap
                if (b == null) CircularProgressIndicator(color = Color.White) else Box(
                    Modifier.fillMaxWidth().aspectRatio(1f, matchHeightConstraintsFirst = false).clipToBounds().onSizeChanged { side = it.width.toFloat() }.pointerInput(b) {
                        detectTransformGestures { _, pan, z, _ ->
                            zoom = (zoom * z).coerceIn(if (clear) 0.4f else 1f, 6f)
                            // The picture always covers the square, or stays inside it when it is smaller.
                            val k = max(size.width / b.width.toFloat(), size.width / b.height.toFloat()) * zoom
                            val mx = kotlin.math.abs(b.width * k - size.width) / 2
                            val my = kotlin.math.abs(b.height * k - size.width) / 2
                            move = Offset((move.x + pan.x).coerceIn(-mx, mx), (move.y + pan.y).coerceIn(-my, my))
                        }
                    },
                ) {
                    val image = remember(b) { b.asImageBitmap() }
                    Canvas(Modifier.matchParentSize()) {
                        val k = max(size.width / b.width, size.height / b.height) * zoom
                        withTransform({ translate(size.width / 2 + move.x, size.height / 2 + move.y); scale(k, k, Offset.Zero) }) {
                            drawImage(image, Offset(-b.width / 2f, -b.height / 2f))
                        }
                    }
                    // Darkens the corners, which round pictures will not show.
                    Canvas(Modifier.matchParentSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                        drawRect(Color.Black.copy(alpha = 0.6f))
                        drawCircle(Color.Black, blendMode = BlendMode.Clear)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = Color.White) }
                Button(enabled = bitmap != null, onClick = { bitmap?.let { src -> scope.launch { onSave(withContext(Dispatchers.Default) { cut(src, side, zoom, move, clear) }) } } }) { Text(stringResource(R.string.save)) }
            }
        }
    }
}

private fun decode(ctx: Context, uri: Uri): Bitmap? = runCatching {
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, uri)) { d, info, _ ->
        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        val k = minOf(1f, 2048f / max(info.size.width, info.size.height))
        d.setTargetSize((info.size.width * k).toInt().coerceAtLeast(1), (info.size.height * k).toInt().coerceAtLeast(1))
    }
}.getOrNull()

/** Same picture as on screen, at the size the address book keeps. */
private fun cut(src: Bitmap, side: Float, zoom: Float, move: Offset, clear: Boolean): ByteArray {
    val out = Bitmap.createBitmap(PHOTO_PX, PHOTO_PX, Bitmap.Config.ARGB_8888)
    val k = max(side / src.width, side / src.height) * zoom
    val m = Matrix().apply {
        postTranslate(-src.width / 2f, -src.height / 2f)
        postScale(k, k)
        postTranslate(side / 2 + move.x, side / 2 + move.y)
        postScale(PHOTO_PX / side, PHOTO_PX / side)
    }
    PixelCanvas(out).drawBitmap(src, m, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
    return ByteArrayOutputStream().also { out.compress(if (clear) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, 92, it) }.toByteArray()
}
