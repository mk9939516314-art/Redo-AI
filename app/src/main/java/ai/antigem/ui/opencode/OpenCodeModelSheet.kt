package ai.antigem.ui.opencode

import ai.antigem.data.agent.opencode.OpenCodeChatBackend
import ai.antigem.domain.model.AgentKind
import ai.antigem.i18n.L
import ai.antigem.ui.components.OpenCodeAccent
import ai.antigem.ui.models.ModelPickerPanel
import ai.antigem.ui.models.ModelResults
import ai.antigem.ui.models.NoModelMatches
import ai.antigem.ui.models.selectedModelRow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Redo AI's clean, focused 4-model picker (Rewa 4.1 default, Mira 3.6, Ron V1.1 Super, Ky4.1). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpenCodeModelPicker(backend: OpenCodeChatBackend, onDismiss: () -> Unit) {
    val confirmChoice = ai.antigem.ui.components.rememberChatConfirmation()
    val models by backend.availableModels.collectAsState()
    val selected by backend.selectedModelId.collectAsState()
    val isRunning by backend.isCurrentChatActivelyRunning.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    val refreshing by backend.isRefreshingModels.collectAsState()
    val error by backend.modelsError.collectAsState()
    val search = rememberTextFieldState()
    val query = search.text.toString()
    LaunchedEffect(Unit) { backend.refreshModels() }

    ModelPickerPanel(
        agent = AgentKind.OPENCODE,
        search = search,
        detail = if (models.isNotEmpty()) "${models.size} models" else "Setting up…",
        hint = "Search models",
        refreshing = refreshing,
        onRefresh = { backend.refreshModels() }
    ) {
        val shown = models.filter {
            query.isBlank() || it.displayName.contains(query, true) || it.description.contains(query, true)
        }
        val selectedRow = shown.indexOfFirst { it.id == selected }
        val notice = error != null && models.isEmpty()
        ModelResults(
            if (selectedRow >= 0 && notice) selectedRow + 1 else selectedRow,
            query,
            "",
            null
        ) {
            if (notice) item {
                error?.let {
                    Text(
                        it,
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                    )
                }
            }
            if (query.isNotBlank() && shown.isEmpty()) item { NoModelMatches() }
            items(shown, key = { it.id }) { m ->
                val isOn = m.id == selected
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isOn) OpenCodeAccent.copy(alpha = .12f) else Color.Transparent,
                    border = if (isOn) BorderStroke(1.dp, OpenCodeAccent.copy(alpha = .34f)) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .selectable(selected = isOn, role = Role.RadioButton) {
                            if (isRunning) {
                                android.widget.Toast.makeText(
                                    context,
                                    L.models.modelSelectorBottom.waitForReply,
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                backend.selectModel(m.id)
                                confirmChoice()
                                onDismiss()
                            }
                        }
                ) {
                    Row(
                        Modifier
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                m.displayName,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                m.description,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (isOn) {
                            Icon(
                                Icons.Outlined.Check,
                                null,
                                tint = OpenCodeAccent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
