package com.voiceconnect.app

import android.content.Context
import com.voiceconnect.app.call.CallEngine
import com.voiceconnect.app.call.AgoraCallEngine
import com.voiceconnect.app.data.Backend
import com.voiceconnect.app.data.remote.RemoteBackend
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient

/** Prod flavour: HTTPS backend and Agora voice (audio-less fallback when the server has no Agora app ID). */
internal object FlavorModule {
    fun backend(context: Context, accessToken: () -> String?, okHttp: OkHttpClient, onUnauthorized: () -> Unit): Backend =
        RemoteBackend(context, accessToken, okHttp, onUnauthorized)

    @Suppress("UNUSED_PARAMETER")
    fun callEngine(context: Context, scope: CoroutineScope): CallEngine = AgoraCallEngine(context)
}
