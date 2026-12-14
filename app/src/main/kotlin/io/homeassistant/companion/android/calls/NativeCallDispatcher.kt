package io.homeassistant.companion.android.calls

import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import io.homeassistant.companion.android.common.data.call.NativeCallInvitation
import io.homeassistant.companion.android.common.data.call.NativeCallRepository
import io.homeassistant.companion.android.common.data.servers.ServerManager
import io.homeassistant.companion.android.common.notifications.NotificationData
import io.homeassistant.companion.android.common.util.SdkVersion
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import timber.log.Timber

/** Resolve the explicit webhook before any call notification can reach Android Telecom. */
@Singleton
class NativeCallDispatcher @Inject internal constructor(
    @ApplicationContext private val context: Context,
    private val serverManager: ServerManager,
    private val repository: NativeCallRepository,
    private val state: NativeCallStateRepository,
) {
    private val dispatch = Mutex()

    /** Process only this protocol's trusted commands. Never fall back to the currently selected server. */
    suspend fun receive(data: Map<String, String>) {
        val webhook = data[NotificationData.WEBHOOK_ID]?.takeIf { it.isNotBlank() } ?: return
        try {
            val server = serverManager.getServer(webhookId = webhook) ?: return
            val invitation = NativeCallInvitation.parse(server.id, data) ?: return
            dispatch.withLock {
                when (data["call_action"]) {
                    "cancel" -> state.find(invitation)?.end?.complete(CallEnd.Remote)
                    "ring" -> if (serverManager.integrationRepository(server.id).acceptsNativeCalls()) {
                        ring(invitation)
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Call validation must not cancel the shared notification scope.
            Timber.w("Incoming call unavailable (%s)", error.javaClass.simpleName)
        }
    }

    private suspend fun ring(invitation: NativeCallInvitation) {
        if (state.find(invitation) != null || !SdkVersion.isAtLeast(Build.VERSION_CODES.O)) return
        val description = repository.request(invitation)
        if (!description.ringable) return
        val call = NativeCallState(invitation, description)
        if (!context.canReceiveNativeCalls() || !state.reserve(call)) {
            if (state.find(invitation) == null) repository.request(invitation, "decline")
            return
        }
        try {
            NativeCallService.start(context, invitation)
        } catch (error: RuntimeException) {
            state.finish(call)
            Timber.w("Android could not start the incoming call (%s)", error.javaClass.simpleName)
            repository.request(invitation, "decline")
        }
    }

    companion object {
        const val COMMAND = "command_call"
    }
}
