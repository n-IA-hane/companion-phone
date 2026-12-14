package io.homeassistant.companion.android.calls

import android.content.Context
import android.os.Build
import io.homeassistant.companion.android.common.data.call.NativeCallDescription
import io.homeassistant.companion.android.common.data.call.NativeCallInvitation
import io.homeassistant.companion.android.common.data.call.NativeCallRepository
import io.homeassistant.companion.android.common.data.integration.IntegrationRepository
import io.homeassistant.companion.android.common.data.servers.ServerManager
import io.homeassistant.companion.android.common.util.SdkVersion
import io.homeassistant.companion.android.database.server.Server
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class NativeCallDispatcherTest {
    private val context = mockk<Context>()
    private val manager = mockk<ServerManager>()
    private val provider = mockk<NativeCallRepository>()
    private val registration = mockk<IntegrationRepository>()
    private val state = NativeCallStateRepository()
    private val dispatcher = NativeCallDispatcher(context, manager, provider, state)
    private val invitation = NativeCallInvitation(3, "one")
    private val payload = mapOf(
        "call_action" to "ring",
        "call_id" to "one",
        "call_path" to "/api/companion_phone/call/one",
        "webhook_id" to "registration",
    )

    @BeforeEach
    fun setup() {
        SdkVersion.sdkInt = Build.VERSION_CODES.UPSIDE_DOWN_CAKE
        val server = mockk<Server>()
        every { server.id } returns 3
        coEvery { manager.getServer(webhookId = "registration") } returns server
        coEvery { manager.getServer(webhookId = "unknown") } returns null
        coEvery { manager.integrationRepository(3) } returns registration
    }

    @Test
    fun `Given a missing or unknown webhook when receiving a push then never use the active server`() = runTest {
        dispatcher.receive(payload - "webhook_id")
        dispatcher.receive(payload + ("webhook_id" to "unknown"))
        coVerify(exactly = 0) { manager.integrationRepository(any()) }
        coVerify(exactly = 0) { provider.request(any(), any()) }
    }

    @Test
    fun `Given a disabled registration when ringing then do not contact the call provider`() = runTest {
        coEvery { registration.acceptsNativeCalls() } returns false
        dispatcher.receive(payload)
        coVerify(exactly = 0) { provider.request(any(), any()) }
    }

    @Test
    fun `Given a stale cancel when a different generation is ringing then keep it until addressed`() = runTest {
        val call = NativeCallState(invitation, NativeCallDescription("one", "ringing", "Peer", 60_000))
        state.reserve(call)
        val cancel = payload + ("call_action" to "cancel")
        dispatcher.receive(cancel + mapOf("call_id" to "old", "call_path" to "/api/companion_phone/call/old"))
        assertFalse(call.end.isCompleted)
        dispatcher.receive(cancel)
        assertEquals(CallEnd.Remote, call.end.await())
        coVerify(exactly = 0) { provider.request(any(), any()) }
    }
}
