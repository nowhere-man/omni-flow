package com.omniflow.android

import android.app.Application
import com.omniflow.core.SharedApp
import com.omniflow.core.createAndroidSharedApp

class OmniFlowApplication : Application() {
    internal val aiCredentials: AiCredentials by lazy { AiCredentials.open(this) }

    val sharedApp: SharedApp by lazy {
        createAndroidSharedApp(
            this,
            WebDavSyncAdapter(this),
            AiCategoryAdapter(this),
            aiCredentials,
        )
    }
}
