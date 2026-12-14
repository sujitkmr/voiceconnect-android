package com.voiceconnect.app

import android.content.Context
import com.voiceconnect.app.call.CallEngine
import com.voiceconnect.app.call.DemoCallEngine
import com.voiceconnect.app.data.Backend
import com.voiceconnect.app.data.demo.DemoBackend
import kotlinx.coroutines.CoroutineScope
import okhttp3.OkHttpClient

/** Demo flavour: in-memory backend and a simulated call. This code is not part of the prod build. */
internal object FlavorModule {
    @Suppress("UNUSED_PARAMETER")
    fun backend(context: Context, accessToken: () -> String?, okHttp: OkHttpClient, onUnauthorized: () -> Unit): Backend = DemoBackend(onUnauthorized)

    fun callEngine(context: Context, scope: CoroutineScope): CallEngine = DemoCallEngine(scope)
}
