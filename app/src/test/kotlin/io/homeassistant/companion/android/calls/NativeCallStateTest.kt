package io.homeassistant.companion.android.calls

import io.homeassistant.companion.android.common.data.call.NativeCallDescription
import io.homeassistant.companion.android.common.data.call.NativeCallInvitation
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NativeCallStateTest {
    private val invitation = NativeCallInvitation(1, "generation")
    private val description = NativeCallDescription("generation", "ringing", "Peer", 60_000)
    private val call = NativeCallState(invitation, description)

    @Test
    fun `Given a notification and a headset answer when both reach the call then only one wins`() = runTest {
        assertTrue(call.answerFrom(AnswerSource.Notification))
        assertFalse(call.answerFrom(AnswerSource.Telecom))
        assertEquals(AnswerSource.Notification, call.answer.await())
    }

    @Test
    fun `Given a cancelled or expired call when an answer arrives then ignore it`() = runTest {
        assertTrue(call.end.complete(CallEnd.Remote))
        assertFalse(call.end.complete(CallEnd.Local))
        assertFalse(call.answerFrom(AnswerSource.Telecom))
        assertEquals(CallEnd.Remote, call.end.await())
        val expired = NativeCallState(invitation, description.copy(remainingMs = 0))
        assertFalse(expired.answerFrom(AnswerSource.Notification))
    }

    @Test
    fun `Given a system mute when toggling local mute then never override the system`() {
        assertFalse(call.microphoneMuted.value)
        call.updateMute(system = true)
        call.updateMute(local = true)
        call.updateMute(local = false)
        assertTrue(call.microphoneMuted.value)
        call.updateMute(local = true)
        call.updateMute(system = false)
        assertTrue(call.microphoneMuted.value)
        call.updateMute(local = false)
        assertFalse(call.microphoneMuted.value)
    }

    @Test
    fun `Given a replacement call when a stale event arrives then retain the new owner`() {
        val owner = NativeCallStateRepository()
        val second = NativeCallState(invitation.copy(serverId = 2), description)
        assertTrue(owner.reserve(call))
        assertFalse(owner.reserve(second))
        owner.finish(call)
        assertTrue(owner.reserve(second))
        owner.finish(call)
        assertNull(owner.find(invitation))
        assertSame(second, owner.find(second.invitation))
    }
}
