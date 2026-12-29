package com.omniflow.android.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal fun rememberSheetSaveState(key: Any?): SheetSaveState {
    val scope = rememberCoroutineScope()
    return remember(key) { SheetSaveState(scope) }
}

internal class SheetSaveState(private val scope: CoroutineScope) {
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun submit(save: suspend () -> Result<Unit>, onSuccess: () -> Unit) {
        if (saving) return
        saving = true
        error = null
        scope.launch {
            try {
                save().onSuccess { onSuccess() }.onFailure { error = it.message ?: "保存失败" }
            } finally {
                saving = false
            }
        }
    }
}
