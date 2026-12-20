package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.View
import me.rerere.hugeicons.stroke.ViewOff
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.a2a.A2aAgentConfig
import me.rerere.rikkahub.data.ai.a2a.A2aClient
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.theme.CustomColors
import org.koin.androidx.compose.koinViewModel

@Composable
fun SettingA2aPage(vm: SettingVM = koinViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val discoverError = stringResource(R.string.setting_a2a_page_discover_error)
    var editing by remember { mutableStateOf<A2aAgentConfig?>(null) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.setting_a2a_page_title)) },
                navigationIcon = { BackButton() },
                actions = {
                    IconButton(onClick = { editing = A2aAgentConfig() }) {
                        Icon(HugeIcons.Add01, contentDescription = stringResource(R.string.setting_a2a_page_add))
                    }
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        if (settings.a2aAgents.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(innerPadding).padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(stringResource(R.string.setting_a2a_page_no_agents))
                TextButton(onClick = { editing = A2aAgentConfig() }) {
                    Text(stringResource(R.string.setting_a2a_page_add))
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(settings.a2aAgents, key = { it.id }) { agent ->
                    CardGroup(title = { Text(agent.name, style = MaterialTheme.typography.titleSmallEmphasized) }) {
                        item(
                            onClick = { editing = agent },
                            supportingContent = { Text(stringResource(R.string.setting_a2a_page_agent_card_url)) },
                            headlineContent = { Text(agent.agentCardUrl) },
                        )
                        item(
                            onClick = {
                                vm.updateSettings { latest ->
                                    latest.copy(a2aAgents = latest.a2aAgents.map {
                                        if (it.id == agent.id) it.copy(enabled = !it.enabled) else it
                                    })
                                }
                            },
                            trailingContent = {
                                Switch(
                                    checked = agent.enabled,
                                    onCheckedChange = { enabled ->
                                        vm.updateSettings { latest ->
                                            latest.copy(a2aAgents = latest.a2aAgents.map {
                                                if (it.id == agent.id) it.copy(enabled = enabled) else it
                                            })
                                        }
                                    },
                                )
                            },
                            headlineContent = { Text(stringResource(R.string.setting_a2a_page_enabled)) },
                        )
                        item(
                            onClick = { editing = agent },
                            headlineContent = {
                                Text(stringResource(R.string.setting_a2a_page_skills, agent.skills.size))
                            },
                        )
                        item(
                            onClick = {
                                vm.updateSettings { latest ->
                                    latest.copy(a2aAgents = latest.a2aAgents.filterNot { it.id == agent.id })
                                }
                            },
                            headlineContent = { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) },
                        )
                    }
                }
            }
        }
    }

    editing?.let { initial ->
        var url by remember(initial.id) { mutableStateOf(initial.agentCardUrl) }
        var token by remember(initial.id) { mutableStateOf(initial.bearerToken) }
        var tokenVisible by remember(initial.id) { mutableStateOf(false) }
        var config by remember(initial.id) { mutableStateOf(initial) }
        var loading by remember(initial.id) { mutableStateOf(false) }
        var error by remember(initial.id) { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { if (!loading) editing = null },
            title = { Text(initial.name.ifBlank { stringResource(R.string.setting_a2a_page_add) }) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it; error = null },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.setting_a2a_page_agent_card_url)) },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.setting_a2a_page_bearer_token)) },
                        visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { tokenVisible = !tokenVisible }) {
                                Icon(
                                    imageVector = if (tokenVisible) HugeIcons.ViewOff else HugeIcons.View,
                                    contentDescription = null,
                                )
                            }
                        },
                        singleLine = true,
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                loading = true
                                error = null
                                try {
                                    val card = A2aClient.createSecure(
                                        headers = config.headers,
                                        bearerToken = token.takeIf { it.isNotBlank() },
                                    ).discover(url.trim(), url.trim())
                                    config = config.copy(
                                        name = card.name,
                                        agentCardUrl = url.trim(),
                                        rpcUrl = card.url,
                                        skills = card.skills,
                                        description = card.description,
                                        version = card.version,
                                        streaming = card.capabilities.streaming,
                                        bearerToken = token,
                                    )
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    error = discoverError
                                } finally {
                                    loading = false
                                }
                            }
                        },
                        enabled = !loading && url.trim().startsWith("https://", ignoreCase = true),
                    ) {
                        if (loading) CircularProgressIndicator()
                        else Text(
                            stringResource(
                                if (config.agentCardUrl == url.trim() && config.skills.isNotEmpty())
                                    R.string.setting_a2a_page_refresh
                                else R.string.setting_a2a_page_discover,
                            ),
                        )
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    if (config.agentCardUrl == url.trim() && config.skills.isNotEmpty()) {
                        Text(
                            stringResource(R.string.setting_a2a_page_skills, config.skills.size),
                            style = MaterialTheme.typography.titleSmallEmphasized,
                        )
                        config.skills.forEach { skill ->
                            Column {
                                Text(skill.name, style = MaterialTheme.typography.bodyMedium)
                                if (skill.description.isNotBlank()) {
                                    Text(skill.description, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val candidate = config.copy(agentCardUrl = url.trim(), bearerToken = token)
                        runCatching { candidate.validate() }
                            .onSuccess {
                                vm.updateSettings { latest ->
                                    val exists = latest.a2aAgents.any { it.id == candidate.id }
                                    latest.copy(
                                        a2aAgents = if (exists) {
                                            latest.a2aAgents.map { if (it.id == candidate.id) candidate else it }
                                        } else {
                                            latest.a2aAgents + candidate
                                        },
                                    )
                                }
                                editing = null
                            }
                            .onFailure { error = it.message ?: "Invalid A2A configuration" }
                    },
                    enabled = !loading && config.agentCardUrl == url.trim() && config.skills.isNotEmpty(),
                ) {
                    Text(stringResource(R.string.setting_a2a_page_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { if (!loading) editing = null }, enabled = !loading) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
}
