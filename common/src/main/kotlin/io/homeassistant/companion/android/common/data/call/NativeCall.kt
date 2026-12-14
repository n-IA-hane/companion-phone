package io.homeassistant.companion.android.common.data.call

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl

private val CALL_ID = Regex("[A-Za-z0-9_-]{1,128}")
private const val CALL_PATH = "/api/companion_phone/call/"

/** The provider assigns a different opaque ID to each incoming call generation. */
data class NativeCallInvitation(val serverId: Int, val callId: String) {
    init {
        require(serverId > 0 && CALL_ID.matches(callId)) { "Invalid incoming call identity" }
    }

    /** Build the URL from a registered server and a validated ID, never a push-supplied URL. */
    fun url(base: HttpUrl): HttpUrl = base.newBuilder()
        .encodedPath(CALL_PATH)
        .addPathSegment(callId)
        .query(null)
        .fragment(null)
        .build()

    companion object {
        /** Accept only an explicit invitation whose path agrees with its call identity. */
        fun parse(serverId: Int, data: Map<String, String>): NativeCallInvitation? {
            val id = data["call_id"] ?: return null
            if (serverId <= 0 || !CALL_ID.matches(id) || data["call_path"] != CALL_PATH + id) return null
            return NativeCallInvitation(serverId, id)
        }
    }
}

/** Server-authoritative description. Caller information never comes from notification metadata. */
@Serializable
data class NativeCallDescription(
    @SerialName("call_id") val callId: String,
    val state: String,
    val caller: String = "",
    @SerialName("remaining_ms") val remainingMs: Long? = null,
) {
    val ringable: Boolean
        get() = state == "ringing" && caller.isNotBlank() && (remainingMs ?: 0) > 0
}

@Serializable
internal data class NativeCallAnswer(val type: String, val sdp: String)
