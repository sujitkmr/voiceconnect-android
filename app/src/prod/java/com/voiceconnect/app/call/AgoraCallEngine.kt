package com.voiceconnect.app.call

import android.content.Context
import android.util.Log
import com.voiceconnect.app.data.CallTicket
import io.agora.rtc2.ChannelMediaOptions
import io.agora.rtc2.Constants
import io.agora.rtc2.IRtcEngineEventHandler
import io.agora.rtc2.RtcEngine
import io.agora.rtc2.RtcEngineConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Voice over Agora. One channel per call (named by the server's call ID); the server issues a
 * short-lived token for each side. When the server sends no Agora app ID, the call runs without audio.
 */
class AgoraCallEngine(private val context: Context) : CallEngine {
    private val _state = MutableStateFlow(MediaState.IDLE)
    override val state: StateFlow<MediaState> = _state
    private var engine: RtcEngine? = null
    @Volatile private var remoteUid: Int? = null

    private val handler = object : IRtcEngineEventHandler() {
        override fun onJoinChannelSuccess(channel: String?, uid: Int, elapsed: Int) {
            if (remoteUid == null) _state.value = MediaState.RINGING
        }

        override fun onUserJoined(uid: Int, elapsed: Int) {
            remoteUid = uid
            _state.value = MediaState.CONNECTED
        }

        override fun onUserOffline(uid: Int, reason: Int) {
            if (uid == remoteUid) _state.value = MediaState.ENDED
        }

        override fun onConnectionStateChanged(state: Int, reason: Int) {
            when (state) {
                Constants.CONNECTION_STATE_RECONNECTING -> if (remoteUid != null) _state.value = MediaState.RECONNECTING
                Constants.CONNECTION_STATE_CONNECTED -> if (remoteUid != null) _state.value = MediaState.CONNECTED
                Constants.CONNECTION_STATE_FAILED -> _state.value = MediaState.FAILED
            }
        }

        override fun onError(err: Int) {
            Log.w(TAG, "Agora error $err")
        }
    }

    override fun join(ticket: CallTicket) {
        remoteUid = null
        if (ticket.rtcAppId.isBlank()) {
            // No voice provider on the server yet: ring and connect through the server only.
            _state.value = MediaState.RINGING
            return
        }
        _state.value = MediaState.CONNECTING
        try {
            val e = engine ?: RtcEngine.create(
                RtcEngineConfig().apply {
                    mContext = context.applicationContext
                    mAppId = ticket.rtcAppId
                    mEventHandler = handler
                    mChannelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                },
            ).also { engine = it }
            e.enableAudio()
            e.disableVideo()
            e.setDefaultAudioRoutetoSpeakerphone(false)
            val options = ChannelMediaOptions().apply {
                channelProfile = Constants.CHANNEL_PROFILE_COMMUNICATION
                clientRoleType = Constants.CLIENT_ROLE_BROADCASTER
                publishMicrophoneTrack = true
                autoSubscribeAudio = true
            }
            val rc = e.joinChannel(ticket.rtcToken, ticket.rtcChannel.ifBlank { ticket.callId }, ticket.rtcUid, options)
            if (rc < 0) _state.value = MediaState.FAILED
        } catch (t: Throwable) {
            Log.w(TAG, "Couldn't start voice", t)
            _state.value = MediaState.FAILED
        }
    }

    override fun setMuted(muted: Boolean) { engine?.muteLocalAudioStream(muted) }
    override fun setSpeaker(on: Boolean) { engine?.setEnableSpeakerphone(on) }

    override fun setHold(onHold: Boolean) {
        engine?.muteLocalAudioStream(onHold)
        engine?.muteAllRemoteAudioStreams(onHold)
    }

    override fun leave() {
        if (engine != null) {
            engine?.leaveChannel()
            engine = null
            RtcEngine.destroy()
        }
        remoteUid = null
        _state.value = MediaState.ENDED
    }

    private companion object { const val TAG = "AgoraCallEngine" }
}
