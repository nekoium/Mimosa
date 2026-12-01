package dev.nekoium.mimosa

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import java.io.File
import kotlin.math.min

private val Ink = Color(0xFF202C38)
private val Slate = Color(0xFF305C75)
private val Paper = Color(0xFFF7F8FA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = android.graphics.Color.rgb(247,248,250)
        window.navigationBarColor = android.graphics.Color.rgb(247,248,250)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(
                primary = Slate, onPrimary = Color.White, surface = Paper,
                onSurface = Ink, background = Paper, outlineVariant = Color(0xFFDDE2E8)
            )) { Editor() }
        }
    }
    @Composable
    private fun Editor(session: Session = viewModel()) {
        val project = session.project
        val busy = session.stage.isNotEmpty()
        val focus = LocalFocusManager.current
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) session.importVideo(uri)
        }
        val modelPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) session.importModel(uri)
        }
        val player = remember { ExoPlayer.Builder(this).build() }
        LaunchedEffect(project?.source) {
            player.pause()
            project?.let { player.setMediaItem(MediaItem.fromUri(android.net.Uri.fromFile(File(it.source)))); player.prepare() }
        }
        DisposableEffect(player) {
            val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) player.pause() }
            lifecycle.addObserver(observer)
            onDispose { lifecycle.removeObserver(observer); player.release() }
        }
        Surface(Modifier.fillMaxSize(), color = Paper) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Mimosa", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    if (project != null && session.modelReady) {
                        TextButton(onClick = { player.pause(); focus.clearFocus(); picker.launch(arrayOf("video/*")) }, enabled = !busy) { Text("Change video") }
                        Button(onClick = { player.pause(); focus.clearFocus(); session.export() }, enabled = !busy && project.segments.isNotEmpty(), contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp)) { Text("Export video") }
                    }
                }
                if (project == null || !session.modelReady) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (session.modelReady) {
                                Button(onClick = { picker.launch(arrayOf("video/*")) }, enabled = !busy,
                                    modifier = Modifier.width(220.dp).height(56.dp)) { Text("Import video", fontSize = 17.sp) }
                            } else {
                                Button(onClick = { modelPicker.launch(arrayOf("*/*")) }, enabled = !busy,
                                    modifier = Modifier.width(220.dp).height(56.dp)) { Text("Import model", fontSize = 17.sp) }
                                if (busy) {
                                    Spacer(Modifier.height(20.dp))
                                    Text(session.stage, fontSize = 14.sp, color = Color(0xFF64717E))
                                    Spacer(Modifier.height(10.dp))
                                    LinearProgressIndicator(progress = { session.progress }, modifier = Modifier.width(220.dp))
                                } else TextButton(onClick = {
                                    try { startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(ModelImport.DOWNLOAD_URL))) }
                                    catch (_: android.content.ActivityNotFoundException) { session.report("No browser found") }
                                }) { Text("Download speech model") }
                            }
                            session.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp)) }
                        }
                    }
                } else {
                    val keyboard = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                    val windowSize = LocalWindowInfo.current.containerSize
                    val windowHeight = with(LocalDensity.current) { windowSize.height.toDp() }
                    val previewHeight = if (keyboard) 140.dp else (windowHeight * .42f).coerceAtMost(390.dp)
                    BoxWithConstraints(Modifier.fillMaxWidth().height(previewHeight).background(Color(0xFFE9EDF2)), contentAlignment = Alignment.Center) {
                        val videoWidth = min(maxWidth.value - 24, (maxHeight.value - 16) * session.aspectRatio).dp
                        val videoHeight = (videoWidth.value / session.aspectRatio).dp
                        AndroidView(factory = { VideoPreview(it, player) },
                            update = { it.update(project.segments) },
                            modifier = Modifier.size(videoWidth, videoHeight).clip(RoundedCornerShape(8.dp)))
                    }
                    if (busy) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(session.stage, fontSize = 14.sp)
                                if (session.progress > 0) Text("${(session.progress * 100).toInt()}%", fontSize = 14.sp)
                            }
                            Spacer(Modifier.height(10.dp))
                            if (session.progress > 0) LinearProgressIndicator(progress = { session.progress }, modifier = Modifier.fillMaxWidth())
                            else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                    session.output?.let { output ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Video saved", modifier = Modifier.weight(1f), fontSize = 14.sp)
                            TextButton(onClick = {
                                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(output, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                            }) { Text("Open") }
                            TextButton(onClick = {
                                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("video/mp4")
                                    .putExtra(Intent.EXTRA_STREAM, output).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null))
                            }) { Text("Share") }
                        }
                    }
                    session.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)) }
                    Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp).height(52.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Transcript", fontSize = 18.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        if (project.segments.isEmpty() && !busy) TextButton(onClick = { session.recognize() }) { Text("Transcribe") }
                    }
                    key(project.source) {
                        LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 32.dp)) {
                            itemsIndexed(project.segments) { index, segment ->
                                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 24.dp)) {
                                    TextButton(onClick = { focus.clearFocus(); player.seekTo((segment.start * 1000).toLong()); player.play() },
                                        modifier = Modifier.width(66.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
                                        Text("%02d:%02d".format(segment.start.toInt() / 60, segment.start.toInt() % 60), fontSize = 12.sp, color = Color(0xFF64717E))
                                    }
                                    Column(Modifier.weight(1f)) {
                                        BasicTextField(value = segment.text, onValueChange = { session.edit(index,it) }, enabled = !busy,
                                            textStyle = MaterialTheme.typography.bodyLarge.copy(color = Ink, fontSize = 17.sp, lineHeight = 28.sp),
                                            cursorBrush = SolidColor(Slate),
                                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 20.dp).semantics { contentDescription = "Transcript segment ${index + 1}" })
                                        HorizontalDivider(color = Color(0xFFDDE2E8))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
