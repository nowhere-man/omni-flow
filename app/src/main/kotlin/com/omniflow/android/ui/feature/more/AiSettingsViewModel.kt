package com.omniflow.android.ui.feature.more

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.omniflow.android.AiProviderProfile
import com.omniflow.android.AiSettings
import com.omniflow.android.OmniFlowApplication

internal class AiSettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val credentials = (application as OmniFlowApplication).aiCredentials
    var settings by mutableStateOf(credentials.load())
        private set

    private fun update(value: AiSettings) {
        credentials.save(value)
        settings = value
    }

    fun reload() {
        settings = credentials.load()
    }

    fun setEnabled(enabled: Boolean) = update(settings.copy(enabled = enabled))

    fun select(id: String) = update(settings.copy(activeProviderId = id))

    fun save(provider: AiProviderProfile) {
        val providers = settings.providers.toMutableList()
        val index = providers.indexOfFirst { it.id == provider.id }
        if (index < 0) providers.add(provider) else providers[index] = provider
        update(settings.copy(providers = providers, activeProviderId = settings.activeProviderId ?: provider.id))
    }

    fun remove(id: String) {
        val remaining = settings.providers.filterNot { it.id == id }
        val active = settings.activeProviderId?.takeUnless { it == id } ?: remaining.firstOrNull()?.id
        update(settings.copy(providers = remaining, activeProviderId = active))
    }
}
