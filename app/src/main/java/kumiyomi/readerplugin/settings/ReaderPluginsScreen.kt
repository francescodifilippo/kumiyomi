package kumiyomi.readerplugin.settings

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.components.AppBar
import kumiyomi.readerplugin.api.ApiVersion
import kumiyomi.readerplugin.host.InstalledReaderPlugin
import kumiyomi.readerplugin.host.ReaderPluginStatus
import mihon.core.navigation.LocalNavigator
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import tachiyomi.presentation.core.screens.EmptyScreen
import tachiyomi.presentation.core.screens.LoadingScreen

@Composable
fun ReaderPluginsScreen() {
    val navigator = LocalNavigator.current
    val viewModel = metroViewModel<ReaderPluginsViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()

    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }

    Scaffold(
        topBar = { scrollBehavior ->
            AppBar(
                navigateUp = navigator::pop,
                title = stringResource(MR.strings.readerPlugins_title),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { paddingValues ->
        when (val current = state) {
            ReaderPluginsScreenState.Loading -> LoadingScreen(Modifier.padding(paddingValues))
            is ReaderPluginsScreenState.Success -> {
                if (current.plugins.isEmpty()) {
                    EmptyScreen(MR.strings.readerPlugins_empty, modifier = Modifier.padding(paddingValues))
                } else {
                    LazyColumn(contentPadding = paddingValues) {
                        items(current.plugins, key = { it.packageName }) { plugin ->
                            ReaderPluginItem(
                                plugin = plugin,
                                hostApi = current.hostApi,
                                onTrust = { viewModel.requestTrust(plugin, it) },
                                onEnabledChange = { viewModel.setEnabled(plugin, it) },
                            )
                        }
                    }
                }
                current.trustRequest?.let { request ->
                    TrustDialog(
                        signingKey = request.signingKey,
                        onConfirm = { viewModel.trust(request) },
                        onDismissRequest = viewModel::dismissTrustRequest,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderPluginItem(
    plugin: InstalledReaderPlugin,
    hostApi: ApiVersion,
    onTrust: (signingKey: String) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
) {
    val status = plugin.status
    ListItem(
        headlineContent = { Text(plugin.name) },
        supportingContent = {
            val detail = when (status) {
                ReaderPluginStatus.Malformed -> stringResource(MR.strings.readerPlugins_status_malformed)
                is ReaderPluginStatus.Incompatible -> stringResource(
                    MR.strings.readerPlugins_status_incompatible,
                    status.minApi.toString(),
                    status.maxApi.toString(),
                    hostApi.toString(),
                )
                ReaderPluginStatus.Unsigned -> stringResource(MR.strings.readerPlugins_status_unsigned)
                is ReaderPluginStatus.Untrusted -> stringResource(MR.strings.readerPlugins_status_untrusted)
                is ReaderPluginStatus.Malfunctioning ->
                    stringResource(MR.strings.readerPlugins_status_malfunctioning, status.message)
                ReaderPluginStatus.Disabled, is ReaderPluginStatus.Enabled -> null
            }
            Text(listOfNotNull(plugin.versionName.takeIf { it.isNotEmpty() }, detail).joinToString(" · "))
        },
        trailingContent = {
            when (status) {
                is ReaderPluginStatus.Untrusted -> TextButton(onClick = { onTrust(status.signingKey) }) {
                    Text(stringResource(MR.strings.ext_trust))
                }
                ReaderPluginStatus.Disabled, is ReaderPluginStatus.Enabled, is ReaderPluginStatus.Malfunctioning ->
                    Switch(
                        checked = status !is ReaderPluginStatus.Disabled,
                        onCheckedChange = onEnabledChange,
                    )
                else -> {}
            }
        },
    )
}

@Composable
private fun TrustDialog(
    signingKey: String,
    onConfirm: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    AlertDialog(
        title = { Text(stringResource(MR.strings.readerPlugins_trustDialog_title)) },
        text = { Text(stringResource(MR.strings.readerPlugins_trustDialog_message, signingKey)) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(MR.strings.ext_trust))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismissRequest) {
                Text(stringResource(MR.strings.action_cancel))
            }
        },
        onDismissRequest = onDismissRequest,
    )
}
