package com.voiceconnect.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import com.voiceconnect.app.AppContainer
import com.voiceconnect.app.VoiceConnectApp

@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as VoiceConnectApp).container

/** Creates a ViewModel scoped to the current navigation entry, built from the app container. */
@Composable
inline fun <reified VM : ViewModel> vcViewModel(key: String? = null, crossinline create: (AppContainer) -> VM): VM {
    val container = appContainer()
    return viewModel(key = key) { create(container) }
}
