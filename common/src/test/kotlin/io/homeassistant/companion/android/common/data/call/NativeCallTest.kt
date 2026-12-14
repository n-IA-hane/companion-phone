package io.homeassistant.companion.android.common.data.call

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NativeCallTest {
    private val invitation = mapOf("call_id" to "a-B_7", "call_path" to "/api/companion_phone/call/a-B_7")

    @Test
    fun `Given a matching invitation when building its URL then use only the registered server`() {
        val token = requireNotNull(NativeCallInvitation.parse(3, invitation))
        assertEquals(3, token.serverId)
        assertEquals(
            "https://ha.example:8123/api/companion_phone/call/a-B_7",
            token.url("https://ha.example:8123/home?query=ignored".toHttpUrl()).toString(),
        )
    }

    @Test
    fun `Given an unaddressed or malformed invitation when parsing it then reject it`() {
        assertNull(NativeCallInvitation.parse(-1, invitation))
        assertNull(NativeCallInvitation.parse(0, invitation))
        assertNull(NativeCallInvitation.parse(1, invitation - "call_id"))
        assertNull(NativeCallInvitation.parse(1, invitation - "call_path"))
        listOf("", "..", "a/b", "a%2fb", "a&b", "x".repeat(129)).forEach { id ->
            val data = mapOf("call_id" to id, "call_path" to "/api/companion_phone/call/$id")
            assertNull(NativeCallInvitation.parse(1, data))
        }
        listOf("//other.example/secret", "/api/config", "/api/companion_phone/call/wrong").forEach { path ->
            assertNull(NativeCallInvitation.parse(1, invitation + ("call_path" to path)))
        }
    }

    @Test
    fun `Given a description when checking eligibility then require an unexpired ringing call`() {
        val call = NativeCallDescription("call", "ringing", "Peer", 1000)
        assertTrue(call.ringable)
        assertFalse(call.copy(caller = "").ringable)
        assertFalse(call.copy(remainingMs = null).ringable)
        assertFalse(call.copy(remainingMs = 0).ringable)
        assertFalse(call.copy(state = "connecting").ringable)
        assertFalse(call.copy(state = "active").ringable)
        assertFalse(call.copy(state = "ended").ringable)
    }
}
