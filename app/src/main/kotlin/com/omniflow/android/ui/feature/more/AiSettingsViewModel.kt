package com.omniflow.android.ui.feature.more

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.omniflow.android.AiProviderProfile
import com.omniflow.android.AiSettings
import com.omniflow.android.OmniFlowApplication

internal class AiSettingsViewModel(application: Application) : AndroidViewModel(application) {
    private val credentials = (application as OmniFlowApplication).aiCredentials
    val settings = credentials.settings

    suspend fun setEnabled(enabled: Boolean, expected: AiSettings) = credentials.update(expected) { it.copy(enabled = enabled) }

    suspend fun select(id: String, expected: AiSettings) = credentials.update(expected) { it.copy(activeProviderId = id) }

    suspend fun save(provider: AiProviderProfile, expected: AiSettings) = credentials.update(expected) { latest ->
        val providers = latest.providers.toMutableList()
        val index = providers.indexOfFirst { it.id == provider.id }
        if (index < 0) providers.add(provider) else providers[index] = provider
        latest.copy(providers = providers, activeProviderId = latest.activeProviderId ?: provider.id)
    }

    suspend fun remove(id: String, expected: AiSettings) = credentials.update(expected) { latest ->
        val remaining = latest.providers.filterNot { it.id == id }
        val active = latest.activeProviderId?.takeUnless { it == id } ?: remaining.firstOrNull()?.id
        latest.copy(providers = remaining, activeProviderId = active)
    }
}
