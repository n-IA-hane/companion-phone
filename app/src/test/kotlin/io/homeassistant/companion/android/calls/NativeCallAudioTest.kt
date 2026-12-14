package io.homeassistant.companion.android.calls

import io.homeassistant.companion.android.common.data.call.NativeCallDescription
import io.homeassistant.companion.android.common.data.call.NativeCallInvitation
import io.homeassistant.companion.android.common.data.call.NativeCallRepository
import io.homeassistant.companion.android.webrtc.core.AudioSender
import io.homeassistant.companion.android.webrtc.core.ConnectionState
import io.homeassistant.companion.android.webrtc.core.MediaOptions
import io.homeassistant.companion.android.webrtc.core.WebRtcSession
import io.homeassistant.companion.android.webrtc.core.WebRtcSessionFactory
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NativeCallAudioTest {
    private val invitation = NativeCallInvitation(1, "call")
    private val repository = mockk<NativeCallRepository>()
    private val connection = MutableStateFlow<ConnectionState>(ConnectionState.Connecting)
    private val muted = MutableStateFlow(false)
    private val sender = mockk<AudioSender>(relaxUnitFun = true)
    private val session = mockk<WebRtcSession>(relaxUnitFun = true) {
        every { audioOut } returns sender
        every { state } returns connection
        every { observeStats(any()) } returns flow { awaitCancellation() }
    }
    private val factory = mockk<WebRtcSessionFactory> {
        coEvery { create(any(), MediaOptions(videoIn = false, audioIn = true, audioOut = true)) } returns session
    }
    private val audio = NativeCallAudio(factory, repository)

    @Test
    fun `Given a cancellation during negotiation then release without telling the provider audio is ready`() = runTest {
        val job = launch { audio.run(invitation, muted) { error("Unexpected activation") } }
        runCurrent()
        job.cancel()
        job.join()
        coVerify(exactly = 1) { session.start() }
        coVerify(exactly = 1) { session.release() }
        coVerify(exactly = 0) { repository.request(any(), any()) }
    }

    @Test
    fun `Given a connected session then confirm readiness once and stop on loss`() = runTest {
        coEvery { repository.request(invitation, "ready") } returns NativeCallDescription("call", "active")
        var count = 0
        val job = launch { audio.run(invitation, muted) { count++ } }
        runCurrent()
        assertEquals(0, count)
        connection.value = ConnectionState.Connected
        runCurrent()
        assertEquals(1, count)
        muted.value = true
        runCurrent()
        coVerify { sender.setEnabled(false) }
        connection.value = ConnectionState.Reconnecting
        job.join()
        coVerify(exactly = 1) { repository.request(invitation, "ready") }
        coVerify(exactly = 1) { session.release() }
    }
}
