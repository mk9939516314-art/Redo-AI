package ai.antigem.ui.components

import ai.antigem.data.local.LocalEnvironmentManager
import ai.antigem.data.local.LocalInstallerState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/**
 * Non-blocking, modern floating progress card shown over Chat while Redo AI sets up
 * its Linux sandbox and OpenCode runtime quietly in the background.
 * Never blocks the user from viewing or interacting with the Chat screen.
 */
@Composable
fun BackgroundSetupBanner(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by LocalEnvironmentManager.installerState.collectAsState()
    var dismissed by remember { mutableStateOf(false) }

    LaunchedEffect(state) {
        if (state is LocalInstallerState.Downloading || state is LocalInstallerState.Error) {
            dismissed = false
        }
        if (state is LocalInstallerState.Success) {
            delay(2800)
            dismissed = true
        }
    }

    val visible = !dismissed && state !is LocalInstallerState.Idle && state !is LocalInstallerState.Packages

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        val terracotta = Color(0xFFD97757)
        val amber = Color(0xFFE8A26C)
        val surface = MaterialTheme.colorScheme.surfaceContainer
        val ink = MaterialTheme.colorScheme.onSurface
        val secondary = MaterialTheme.colorScheme.onSurfaceVariant

        val (title, subtitle, fraction, isError, isSuccess) = when (val s = state) {
            is LocalInstallerState.Downloading -> SetupHudData(
                "Preparing Redo AI Sandbox",
                buildString {
                    append("${(s.progressFraction * 100).toInt()}%")
                    if (s.speedText.isNotBlank()) append(" · ${s.speedText}")
                    append(" · Fast 8x download")
                },
                s.progressFraction.coerceIn(0.03f, 0.99f),
                isError = false,
                isSuccess = false
            )
            is LocalInstallerState.Extracting -> SetupHudData(
                "Unpacking workspace runtime…",
                "${(s.progressFraction * 100).toInt()}% complete",
                s.progressFraction.coerceIn(0.05f, 0.99f),
                isError = false,
                isSuccess = false
            )
            is LocalInstallerState.Configuring -> SetupHudData(
                "Configuring coding tools…",
                s.stepDescription.ifBlank { "Almost ready" },
                s.progressFraction.coerceIn(0.75f, 0.98f),
                isError = false,
                isSuccess = false
            )
            is LocalInstallerState.Verifying -> SetupHudData(
                "Finishing setup…",
                "Verifying OpenCode sandbox",
                0.96f,
                isError = false,
                isSuccess = false
            )
            is LocalInstallerState.Success -> SetupHudData(
                "Redo AI Sandbox Ready",
                "OpenCode free models are ready to use",
                1f,
                isError = false,
                isSuccess = true
            )
            is LocalInstallerState.Error -> SetupHudData(
                "Background setup paused",
                s.errorMessage.ifBlank { "Tap retry to continue" },
                0f,
                isError = true,
                isSuccess = false
            )
            else -> return@AnimatedVisibility
        }

        Surface(
            shape = RoundedCornerShape(18.dp),
            color = surface.copy(alpha = 0.97f),
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
            border = BorderStroke(
                1.dp,
                when {
                    isError -> Color(0xFFE05B5B).copy(alpha = 0.45f)
                    isSuccess -> Color(0xFF4F9B6E).copy(alpha = 0.45f)
                    else -> terracotta.copy(alpha = 0.30f)
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 11.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isError -> Color(0xFFE05B5B).copy(alpha = 0.14f)
                                    isSuccess -> Color(0xFF4F9B6E).copy(alpha = 0.14f)
                                    else -> terracotta.copy(alpha = 0.14f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isError -> Icon(Icons.Rounded.ErrorOutline, null, tint = Color(0xFFE05B5B), modifier = Modifier.size(18.dp))
                            isSuccess -> Icon(Icons.Rounded.CheckCircle, null, tint = Color(0xFF4F9B6E), modifier = Modifier.size(18.dp))
                            else -> RedoAiStarburst(Modifier.size(19.dp))
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            title,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            subtitle,
                            fontSize = 11.5.sp,
                            color = secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (isError) {
                        TextButton(
                            onClick = onRetry,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp), tint = terracotta)
                            Spacer(Modifier.width(4.dp))
                            Text("Retry", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = terracotta)
                        }
                    } else {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Hide",
                            tint = secondary,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable { dismissed = true }
                                .padding(5.dp)
                        )
                    }
                }
                if (!isError) {
                    Spacer(Modifier.height(8.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(ink.copy(alpha = 0.08f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(fraction)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (isSuccess) Brush.horizontalGradient(listOf(Color(0xFF4F9B6E), Color(0xFF72BA8E)))
                                    else Brush.horizontalGradient(listOf(terracotta, amber))
                                )
                        )
                    }
                }
            }
        }
    }
}

private data class SetupHudData(
    val title: String,
    val subtitle: String,
    val fraction: Float,
    val isError: Boolean,
    val isSuccess: Boolean
)
