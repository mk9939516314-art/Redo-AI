package ai.antigem.data.agent

import android.content.Context
import ai.antigem.domain.model.AgentKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Redo AI runs exclusively on OpenCode (free models only).
 * Antigravity, Claude Code, Codex, and DeepSeek Harness are permanently disabled.
 */
class AgentPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(ONLY_OPENCODE)
    val enabled: StateFlow<Set<AgentKind>> = _enabled.asStateFlow()

    private val _hasChosen = MutableStateFlow(true)
    /** Always chosen in Redo AI since OpenCode is the sole backend. */
    val hasChosen: StateFlow<Boolean> = _hasChosen.asStateFlow()

    var blockAgyTelemetry: Boolean
        get() = true
        set(_) { prefs.edit().putBoolean(KEY_BLOCK_AGY_TELEMETRY, true).apply() }

    /** Kept for call-site compatibility; Redo AI always keeps only OpenCode active. */
    fun setEnabled(agents: Set<AgentKind>) {
        prefs.edit().apply {
            AgentKind.entries.forEach { putBoolean(key(it), it == AgentKind.OPENCODE) }
            putBoolean(KEY_CHOSEN, true)
        }.apply()
        _enabled.value = ONLY_OPENCODE
        _hasChosen.value = true
    }

    companion object {
        private const val PREFS = "agent_prefs"
        private const val KEY_CHOSEN = "agents_chosen"
        private const val KEY_BLOCK_AGY_TELEMETRY = "block_agy_telemetry"
        val ONLY_OPENCODE: Set<AgentKind> = setOf(AgentKind.OPENCODE)

        private fun key(agent: AgentKind) = "enabled_" + agent.name.lowercase()

        /** Always true in Redo AI so the bridge starts immediately for OpenCode. */
        fun hasChosenSync(context: Context): Boolean = true

        /** Always returns OpenCode only. */
        fun enabledSync(context: Context): Set<AgentKind> = ONLY_OPENCODE

        /** Bridge launch flags: disable AGY hub, Claude Code, Codex, and DeepSeek Harness. */
        fun bridgeFlags(context: Context): String = " --no-hub --no-claude --no-codex --no-dsh"
    }
}
