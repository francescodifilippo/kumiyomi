package kumiyomi.readerplugin.settings

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kumiyomi.readerplugin.api.ApiVersion
import kumiyomi.readerplugin.host.InstalledReaderPlugin
import kumiyomi.readerplugin.host.ReaderPluginRegistry
import kotlin.time.Duration.Companion.seconds

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class ReaderPluginsViewModel(
    private val registry: ReaderPluginRegistry,
) : ViewModel() {

    private val loaded = MutableStateFlow(false)
    private val trustRequest = MutableStateFlow<TrustRequest?>(null)

    val state: StateFlow<ReaderPluginsScreenState> = combine(
        registry.plugins,
        loaded,
        trustRequest,
    ) { plugins, loaded, trustRequest ->
        if (loaded) {
            ReaderPluginsScreenState.Success(plugins, registry.hostApi, trustRequest)
        } else {
            ReaderPluginsScreenState.Loading
        }
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), ReaderPluginsScreenState.Loading)

    /** Rescans installed plugins, since the user installs them outside the app. */
    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            registry.refresh()
            loaded.value = true
        }
    }

    fun requestTrust(plugin: InstalledReaderPlugin, signingKey: String) {
        trustRequest.value = TrustRequest(plugin, signingKey)
    }

    fun dismissTrustRequest() {
        trustRequest.value = null
    }

    fun trust(request: TrustRequest) {
        trustRequest.value = null
        viewModelScope.launch(Dispatchers.IO) {
            registry.trust(request.plugin.packageName, request.signingKey)
        }
    }

    fun setEnabled(plugin: InstalledReaderPlugin, enabled: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            registry.setEnabled(plugin.packageName, enabled)
        }
    }
}

sealed interface ReaderPluginsScreenState {

    @Immutable
    data object Loading : ReaderPluginsScreenState

    @Immutable
    data class Success(
        val plugins: List<InstalledReaderPlugin>,
        val hostApi: ApiVersion,
        val trustRequest: TrustRequest?,
    ) : ReaderPluginsScreenState
}

/** Asks to trust [signingKey], the key shown to the user, for [plugin]. */
data class TrustRequest(val plugin: InstalledReaderPlugin, val signingKey: String)
