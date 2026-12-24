package ai.antigem.ui.updater

import ai.antigem.data.updater.AppUpdateInfo
import ai.antigem.data.updater.AppUpdateManager
import ai.antigem.data.updater.DownloadState
import ai.antigem.data.updater.FastDownloader
import ai.antigem.ui.components.RedoAiStarburst
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch

/**
 * Premium, modern Redo AI update dialog with:
 * - Force Update lock mode (non-dismissible when isCritical == true)
 * - Optional Update mode (Later + Skip this version)
 * - High-speed 8-stream parallel in-app APK downloader with live MB/s speed and ETA
 * - Instant 1-tap / automatic Android installer launch
 */
@Composable
fun AppUpdateDialog(
    updateInfo: AppUpdateInfo,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val manager = remember { AppUpdateManager(context) }

    var downloadState by remember { mutableStateOf<DownloadState>(DownloadState.Idle) }
    val isDownloading = downloadState is DownloadState.Downloading
    val canDismiss = !updateInfo.isCritical && !isDownloading

    val terracotta = Color(0xFFD97757)
    val amber = Color(0xFFE8A26C)
    val crimson = Color(0xFFE05B5B)
    val emerald = Color(0xFF4F9B6E)
    val accent = if (updateInfo.isCritical) crimson else terracotta

    val cardBg = MaterialTheme.colorScheme.surfaceContainer
    val surfaceDeep = MaterialTheme.colorScheme.background
    val ink = MaterialTheme.colorScheme.onSurface
    val secondary = MaterialTheme.colorScheme.onSurfaceVariant

    fun startFastDownload() {
        downloadState = DownloadState.Downloading(0f, 0L, 0L, "Connecting…", "", 8)
        scope.launch {
            val result = manager.downloadApkFast(updateInfo.downloadUrl) { p ->
                downloadState = DownloadState.Downloading(
                    progress = p.fraction,
                    downloadedBytes = p.bytesDownloaded,
                    totalBytes = p.totalBytes,
                    speedText = p.speedText,
                    etaText = p.etaText,
                    streams = p.parallelStreams
                )
            }
            result.onSuccess { file ->
                downloadState = DownloadState.Completed(file)
                manager.installApk(file)
            }.onFailure { err ->
                downloadState = DownloadState.Error(err.message ?: "Download failed. Check your connection.")
            }
        }
    }

    Dialog(
        onDismissRequest = { if (canDismiss) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = canDismiss,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = cardBg,
            tonalElevation = 10.dp,
            shadowElevation = 24.dp,
            border = BorderStroke(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        accent.copy(alpha = 0.45f),
                        ink.copy(alpha = 0.08f),
                        amber.copy(alpha = 0.25f)
                    )
                )
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Hero header banner with soft radial glow
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    accent.copy(alpha = 0.20f),
                                    accent.copy(alpha = 0.04f),
                                    Color.Transparent
                                )
                            )
                        )
                        .padding(start = 22.dp, end = 22.dp, top = 24.dp, bottom = 14.dp)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Color(0xFF1A1614))
                                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            RedoAiStarburst(Modifier.size(40.dp))
                        }

                        Spacer(Modifier.height(14.dp))

                        // Force / Optional badge pill
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(0.8.dp, accent.copy(alpha = 0.4f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    if (updateInfo.isCritical) Icons.Rounded.Lock else Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = if (updateInfo.isCritical) "REQUIRED UPDATE" else "UPDATE AVAILABLE",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp,
                                    color = accent
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Text(
                            text = if (updateInfo.isCritical) "Update Required to Continue" else "Redo AI v${updateInfo.versionName} is Ready",
                            fontFamily = FontFamily.Serif,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Normal,
                            color = ink,
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(8.dp))

                        // Version pill: v1.0.0 -> v1.1.0
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = surfaceDeep.copy(alpha = 0.65f),
                            border = BorderStroke(0.8.dp, ink.copy(alpha = 0.08f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "v${updateInfo.currentVersionName}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = secondary,
                                    fontFamily = FontFamily.Monospace
                                )
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "to",
                                    tint = accent,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "v${updateInfo.versionName}",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accent,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 22.dp, bottom = 22.dp)
                ) {
                    // Changelog card
                    Text(
                        text = "WHAT'S NEW",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp,
                        color = secondary
                    )
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = surfaceDeep.copy(alpha = 0.55f),
                        border = BorderStroke(0.8.dp, ink.copy(alpha = 0.07f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .verticalScroll(rememberScrollState())
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            updateInfo.changelog.forEach { line ->
                                Row(verticalAlignment = Alignment.Top) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 7.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(accent)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = line,
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        color = ink.copy(alpha = 0.9f)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // Live download progress / completed / error state card
                    when (val s = downloadState) {
                        is DownloadState.Downloading -> {
                            val animatedProgress by animateFloatAsState(
                                targetValue = s.progress.coerceIn(0.02f, 1f),
                                animationSpec = tween(180),
                                label = "dlProgress"
                            )
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = accent.copy(alpha = 0.10f),
                                border = BorderStroke(0.8.dp, accent.copy(alpha = 0.30f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(14.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Rounded.Bolt,
                                                contentDescription = null,
                                                tint = accent,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                text = "Downloading · ${(animatedProgress * 100).toInt()}%",
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = ink
                                            )
                                        }
                                        Text(
                                            text = if (s.streams > 1) "${s.streams}x FAST" else "STREAM",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp,
                                            color = accent
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(ink.copy(alpha = 0.10f))
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxHeight()
                                                .fillMaxWidth(animatedProgress)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(
                                                    Brush.horizontalGradient(listOf(accent, amber))
                                                )
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${FastDownloader.formatBytes(s.downloadedBytes)} / ${if (s.totalBytes > 0) FastDownloader.formatBytes(s.totalBytes) else "…"}",
                                            fontSize = 11.5.sp,
                                            color = secondary,
                                            fontFamily = FontFamily.Monospace
                                        )
                                        Text(
                                            text = listOf(s.speedText, s.etaText).filter { it.isNotBlank() }.joinToString(" · "),
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = accent
                                        )
                                    }
                                }
                            }
                        }

                        is DownloadState.Completed -> {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = emerald.copy(alpha = 0.14f),
                                border = BorderStroke(0.8.dp, emerald.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Icon(Icons.Rounded.CheckCircle, null, tint = emerald, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        text = "Download complete! Tap Install Now to finish.",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ink
                                    )
                                }
                            }
                        }

                        is DownloadState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = crimson.copy(alpha = 0.12f),
                                border = BorderStroke(0.8.dp, crimson.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Icon(Icons.Rounded.ErrorOutline, null, tint = crimson, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(text = s.message, fontSize = 12.5.sp, color = crimson)
                                }
                            }
                        }

                        is DownloadState.Idle -> Unit
                    }

                    if (downloadState !is DownloadState.Idle) {
                        Spacer(Modifier.height(14.dp))
                    }

                    // Action buttons
                    when (val s = downloadState) {
                        is DownloadState.Completed -> {
                            Button(
                                onClick = { manager.installApk(s.file) },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = emerald, contentColor = Color.White),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                Icon(Icons.Rounded.InstallMobile, null, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Install Now", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }

                        is DownloadState.Downloading -> {
                            Button(
                                onClick = {},
                                enabled = false,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    disabledContainerColor = accent.copy(alpha = 0.25f),
                                    disabledContentColor = ink.copy(alpha = 0.6f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(17.dp),
                                    strokeWidth = 2.dp,
                                    color = accent
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("Downloading update…", fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
                            }
                        }

                        else -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (!updateInfo.isCritical) {
                                    OutlinedButton(
                                        onClick = onDismiss,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, ink.copy(alpha = 0.16f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                    ) {
                                        Text("Later", fontSize = 14.5.sp, fontWeight = FontWeight.Medium, color = ink)
                                    }
                                }
                                Button(
                                    onClick = { startFastDownload() },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color.White),
                                    modifier = Modifier
                                        .weight(if (updateInfo.isCritical) 1f else 1.4f)
                                        .height(50.dp)
                                ) {
                                    Icon(Icons.Rounded.Download, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(7.dp))
                                    Text(
                                        if (s is DownloadState.Error) "Retry Download" else "Update Now",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }

                            if (!updateInfo.isCritical) {
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(onClick = {
                                        manager.skipVersion(updateInfo.versionCode)
                                        onDismiss()
                                    }) {
                                        Text("Skip this version", fontSize = 12.sp, color = secondary)
                                    }
                                    TextButton(onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdateManager.RELEASES_URL)))
                                        }
                                    }) {
                                        Text("Release notes", fontSize = 12.sp, color = accent)
                                    }
                                }
                            } else {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "This critical update is required to keep using Redo AI.",
                                    fontSize = 11.5.sp,
                                    color = secondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BetaOffNoticeDialog(onDismiss: () -> Unit) {
    LaunchedEffect(Unit) { onDismiss() }
}
