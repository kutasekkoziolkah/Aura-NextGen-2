package com.example.gemini.ui.octomind

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.gemini.data.agent.octomind.OctomindBridgeClient
import com.example.gemini.data.agent.octomind.OctomindCliJob
import com.example.gemini.data.agent.octomind.OctomindModel
import com.example.gemini.data.agent.octomind.OctomindPreferences
import com.example.gemini.data.agent.octomind.OctomindStatus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Settings → Agents → Octomind. The bridge installs the binary from a signed GitHub release; the phone only chooses
 * which `provider:model` id to pass with `--model` (empty = Octomind's own auto selection).
 */
@Composable
fun OctomindSettingsScreen(cardBg: androidx.compose.ui.graphics.Color) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val client = remember { OctomindBridgeClient() }
    val prefs = remember { OctomindPreferences(context) }
    val selected by prefs.model.collectAsState()
    var status by remember { mutableStateOf<OctomindStatus?>(null) }
    var job by remember { mutableStateOf<OctomindCliJob?>(null) }
    var models by remember { mutableStateOf<List<OctomindModel>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    suspend fun refresh() {
        client.status().onSuccess { status = it }.onFailure { message = it.message }
        client.models().onSuccess { models = it }
        client.cliJob().onSuccess { if (it != null) job = it }
    }

    LaunchedEffect(Unit) {
        refresh()
        while (job?.running == true) {
            delay(1_500)
            client.cliJob().onSuccess {
                job = it
                if (it != null && !it.running) refresh()
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Octomind", fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "An open-source coding agent harness. The app runs it on the bridge with guardrails from .agents/guardrails.toml. " +
                "Model access is configured in Octomind's own config on the server (or its hub sign-in).",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cardBg).padding(16.dp)) {
            val st = status
            val bridgeBlocked = message?.let {
                it.contains("turned off", ignoreCase = true) || it.contains("no Octomind support", ignoreCase = true)
            } == true
            val label = when {
                bridgeBlocked -> "Restart the server first"
                st?.installed == true -> "Installed" + (st.version?.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")
                job?.running == true -> "Installing…"
                st?.installable == true -> "Not installed"
                else -> st?.error ?: "Checking the server…"
            }
            Text(label, fontWeight = FontWeight.Medium)
            if (bridgeBlocked) {
                Text(
                    "The running bridge was started without Octomind endpoints. Restart the local server (or the remote bridge) and reopen this page.",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }
            st?.binary?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            if (!bridgeBlocked) message?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.error) }
            job?.log?.takeIf { it.isNotBlank() }?.let { Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    enabled = !busy && job?.running != true && !bridgeBlocked,
                    onClick = {
                        busy = true
                        scope.launch {
                            val action = if (st?.installed == true) "update" else "install"
                            client.startCliJob(action)
                                .onSuccess {
                                    job = it
                                    message = "Started $action"
                                    while (it.running) {
                                        delay(1_500)
                                        client.cliJob().onSuccess { latest ->
                                            job = latest
                                            if (latest != null && !latest.running) {
                                                refresh()
                                                message = if (latest.exit_code == 0) "$action finished" else latest.log.takeLast(300)
                                            }
                                        }
                                        if (job?.running != true) break
                                    }
                                }
                                .onFailure { message = it.message }
                            busy = false
                        }
                    }
                ) {
                    Text(if (st?.installed == true) "Update Octomind" else "Install Octomind")
                }
                if (busy || job?.running == true) CircularProgressIndicator(modifier = Modifier.height(20.dp))
                Button(onClick = { scope.launch { refresh() } }) { Text("Refresh") }
            }
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cardBg).padding(16.dp)) {
            Text("Model", fontWeight = FontWeight.Medium)
            Text("Auto lets Octomind pick a model per job. Any provider:model id from its config also works.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            val options = listOf(OctomindModel("auto", "Auto (recommended)")) + models.filterNot { it.id == "auto" }
            options.forEach { m ->
                val isSelected = (if (selected.isBlank()) "auto" else selected) == m.id
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { prefs.setModel(if (m.id == "auto") "" else m.id) }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        if (isSelected) "● ${m.display_name.ifBlank { m.id }}" else "○ ${m.display_name.ifBlank { m.id }}",
                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}
