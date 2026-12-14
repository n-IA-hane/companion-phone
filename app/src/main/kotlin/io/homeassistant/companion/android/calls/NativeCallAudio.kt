package io.homeassistant.companion.android.calls

import io.homeassistant.companion.android.common.data.call.NativeCallInvitation
import io.homeassistant.companion.android.common.data.call.NativeCallRepository
import io.homeassistant.companion.android.webrtc.core.ConnectionState
import io.homeassistant.companion.android.webrtc.core.MediaOptions
import io.homeassistant.companion.android.webrtc.core.WebRtcSessionFactory
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import timber.log.Timber

private val CONNECT_TIMEOUT = 15.seconds

/** One bounded, audio-only WebRTC negotiation after the provider reserves the call. */
internal class NativeCallAudio @Inject constructor(
    private val factory: WebRtcSessionFactory,
    private val repository: NativeCallRepository,
) {
    suspend fun run(invitation: NativeCallInvitation, muted: Flow<Boolean>, onActive: () -> Unit) {
        val session = factory.create(
            NativeCallSignalingClient(invitation, repository),
            MediaOptions(videoIn = false, audioIn = true, audioOut = true),
        )
        try {
            coroutineScope {
                val microphone = checkNotNull(session.audioOut)
                val muteObserver = launch(start = CoroutineStart.UNDISPATCHED) {
                    muted.collect { microphone.setEnabled(!it) }
                }
                withTimeout(CONNECT_TIMEOUT) {
                    session.start()
                    val state = session.state.first {
                        it is ConnectionState.Connected || it is ConnectionState.Failed || it is ConnectionState.Reconnecting
                    }
                    check(state == ConnectionState.Connected) { "WebRTC connection failed" }
                    check(repository.request(invitation, "ready").state == "active") { "Call was not accepted" }
                }
                check(session.state.value == ConnectionState.Connected) { "WebRTC connection ended" }
                onActive()
                val stats = launch {
                    session.observeStats().first { (it.inboundAudio?.bytes ?: 0) > 0 && (it.outboundAudio?.bytes ?: 0) > 0 }
                    Timber.d("Native call WebRTC audio flowing in both directions")
                }
                session.state.first { it != ConnectionState.Connected }
                stats.cancel()
                muteObserver.cancel()
            }
        } finally {
            withContext(NonCancellable) { session.release() }
        }
    }
}
