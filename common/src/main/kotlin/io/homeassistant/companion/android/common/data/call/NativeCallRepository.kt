// Modified by n-IA-hane for Companion Phone. See NOTICE.
package io.homeassistant.companion.android.common.data.call

import io.homeassistant.companion.android.common.data.servers.ServerManager
import io.homeassistant.companion.android.common.data.servers.firstUrlOrNull
import io.homeassistant.companion.android.common.data.websocket.impl.entities.WebRtcIceServer
import io.homeassistant.companion.android.common.util.di.SuspendProvider
import io.homeassistant.companion.android.common.util.kotlinJsonMapper
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

private const val MAX_RESPONSE_BYTES = 65_536L
private const val REQUEST_TIMEOUT_SECONDS = 8L

/** Authenticated call control and WebRTC signaling over the registered Home Assistant connection. */
@Singleton
class NativeCallRepository @Inject constructor(
    private val serverManager: ServerManager,
    private val clientProvider: SuspendProvider<OkHttpClient>,
    @NativeCallIoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    /** Resolve fresh TURN credentials on the invitation's server, never the active dashboard. */
    suspend fun iceServers(invitation: NativeCallInvitation): List<WebRtcIceServer> =
        serverManager.webSocketRepository(invitation.serverId).getWebRtcIceServers()

    /** Fetch the current generation or execute a control action on it. */
    suspend fun request(invitation: NativeCallInvitation, action: String? = null): NativeCallDescription {
        val body = action?.let { buildJsonObject { put("action", it) } }
        val call = exchange<NativeCallDescription>(invitation, body)
        if (call.callId != invitation.callId) throw IOException("Call identity changed")
        return call
    }

    /** Submit an audio-only offer and return the provider's SDP including its ICE candidates. */
    suspend fun offer(invitation: NativeCallInvitation, sdp: String): String {
        val answer = exchange<NativeCallAnswer>(
            invitation,
            buildJsonObject {
                put("action", "offer")
                put("sdp", sdp)
            },
        )
        if (answer.type != "answer" || answer.sdp.isBlank()) throw IOException("Invalid call answer")
        return answer.sdp
    }

    /** Send a local ICE candidate for the existing negotiation. */
    suspend fun candidate(invitation: NativeCallInvitation, candidate: String, mid: String?, index: Int?) {
        exchange<JsonObject>(
            invitation,
            buildJsonObject {
                put("action", "candidate")
                put("candidate", candidate)
                mid?.let { put("sdpMid", it) }
                index?.let { put("sdpMLineIndex", it) }
            },
        )
    }

    private suspend inline fun <reified T> exchange(invitation: NativeCallInvitation, body: JsonObject?): T = try {
        val builder = authorizedRequest(invitation)
        if (body != null) {
            builder.post(body.toString().toRequestBody("application/json".toMediaType()))
        }
        val client = clientProvider().newBuilder()
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .callTimeout(REQUEST_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
        client.newCall(builder.build()).awaitResponse().use { response ->
            withContext(ioDispatcher) {
                if (!response.isSuccessful) throw IOException("Call provider returned HTTP ${response.code}")
                val source = response.body.source()
                if (source.request(MAX_RESPONSE_BYTES + 1)) throw IOException("Call response is too large")
                kotlinJsonMapper.decodeFromString<T>(source.readUtf8())
            }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        // Authentication and decoder messages can contain credentials, call metadata or SDP.
        throw IOException("Call request failed (${error.javaClass.simpleName})")
    }

    private suspend fun authorizedRequest(invitation: NativeCallInvitation): Request.Builder {
        val serverId = invitation.serverId
        requireNotNull(serverManager.getServer(serverId)) { "Unknown call server" }
        val connection = serverManager.connectionStateProvider(serverId)
        val base = requireNotNull(connection.urlFlow().firstUrlOrNull()) { "No permitted server URL" }
        val url = invitation.url(base.toString().toHttpUrl())
        require(connection.canSafelySendCredentials(url.toString())) { "Unsafe call connection" }
        val token = serverManager.authenticationRepository(serverId).buildBearerToken()
        return Request.Builder().url(url).header("Authorization", token).header("Cache-Control", "no-store")
    }
}

private suspend fun Call.awaitResponse(): Response = suspendCancellableCoroutine { continuation ->
    continuation.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) {
            if (continuation.isActive) continuation.resumeWithException(e)
        }

        override fun onResponse(call: Call, response: Response) {
            continuation.resume(response) { _, value, _ -> value.close() }
        }
    })
}
