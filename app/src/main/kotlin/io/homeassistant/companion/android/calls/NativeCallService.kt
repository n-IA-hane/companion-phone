package io.homeassistant.companion.android.calls

import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.telecom.DisconnectCause
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.telecom.CallAttributesCompat
import androidx.core.telecom.CallControlResult
import androidx.core.telecom.CallControlScope
import androidx.core.telecom.CallsManager
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.homeassistant.companion.android.common.data.call.NativeCallInvitation
import io.homeassistant.companion.android.common.data.call.NativeCallIoDispatcher
import io.homeassistant.companion.android.common.data.call.NativeCallRepository
import io.homeassistant.companion.android.common.data.servers.ServerManager
import io.homeassistant.companion.android.common.util.SdkVersion
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber

private val CLEANUP_TIMEOUT = 3.seconds
private val POLL_INTERVAL = 5.seconds
private const val EXTRA_SERVER = "call_server"
private const val EXTRA_ID = "call_id"
private const val ACTION_END = "native_call_end"
private const val ACTION_ANSWER = "native_call_answer"
private const val ACTION_MUTE = "native_call_mute"
private const val ACTION_UNMUTE = "native_call_unmute"
private const val ACTION_ROUTE = "native_call_route"

/** Foreground lifetime shared by Telecom, the incoming notification and the WebRTC microphone. */
@RequiresApi(Build.VERSION_CODES.O)
@AndroidEntryPoint
internal class NativeCallService : LifecycleService() {
    @Inject lateinit var repository: NativeCallRepository

    @Inject lateinit var state: NativeCallStateRepository

    @Inject lateinit var audio: NativeCallAudio

    @Inject lateinit var serverManager: ServerManager

    @Inject @NativeCallIoDispatcher lateinit var ioDispatcher: CoroutineDispatcher

    private var session: Job? = null
    private var ringtone: Ringtone? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent == null) return START_NOT_STICKY
        val id = intent.getStringExtra(EXTRA_ID) ?: return START_NOT_STICKY
        val call = state.find(NativeCallInvitation(intent.getIntExtra(EXTRA_SERVER, -1), id))
        if (call == null) {
            if (session?.isActive != true) stopSelf(startId)
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_END -> call.end.complete(CallEnd.Local)
            ACTION_ANSWER -> call.answerFrom(AnswerSource.Notification)
            ACTION_MUTE, ACTION_UNMUTE -> if (call.phase == NativeCallPhase.Active && !call.end.isCompleted) {
                call.updateMute(local = intent.action == ACTION_MUTE)
                publish(call)
            }
            ACTION_ROUTE -> if (call.phase == NativeCallPhase.Active && !call.end.isCompleted) {
                intent.data?.getQueryParameter("route")?.let { call.changeRoute.trySend(it) }
            }
            null -> if (session?.isActive != true) session = lifecycleScope.launch { runCall(call) }
        }
        return START_NOT_STICKY
    }

    private fun publish(call: NativeCallState) {
        val notification = callNotification(this, call)
        if (SdkVersion.isAtLeast(Build.VERSION_CODES.Q)) {
            var types = ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
            if (call.phase != NativeCallPhase.Ringing && SdkVersion.isAtLeast(Build.VERSION_CODES.R)) {
                types = types or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            startForeground(CALL_NOTIFICATION_ID, notification, types)
        } else {
            startForeground(CALL_NOTIFICATION_ID, notification)
        }
    }

    private suspend fun runCall(call: NativeCallState) {
        try {
            publish(call)
            if (!call.end.isCompleted) present(call)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            Timber.w("Android call session failed (%s)", error.javaClass.simpleName)
        } finally {
            call.end.complete(CallEnd.Failed)
            ringtone?.stop()
            ringtone = null
            stopForeground(STOP_FOREGROUND_REMOVE)
            withContext(NonCancellable) {
                try {
                    if (call.end.await() != CallEnd.Remote) finishProvider(call)
                } finally {
                    state.finish(call)
                    stopSelf()
                }
            }
        }
    }

    private suspend fun present(call: NativeCallState) {
        val calls = CallsManager(applicationContext)
        withContext(ioDispatcher) {
            calls.registerAppWithTelecom(CallsManager.CAPABILITY_BASELINE)
            ringtone = RingtoneManager.getRingtone(
                applicationContext,
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
            )
        }
        if (call.end.isCompleted) return
        val attributes = CallAttributesCompat(
            call.caller,
            Uri.fromParts("homeassistant-call", call.invitation.callId, null),
            CallAttributesCompat.DIRECTION_INCOMING,
            callCapabilities = 0,
        )
        runTelecomCall(call, AndroidCallRegistration(calls, attributes)) { control ->
            manageCall(call, control)
        }
    }

    private suspend fun manageCall(call: NativeCallState, control: CallControlScope) = coroutineScope {
        if (!call.end.isCompleted) {
            ringtone?.let {
                if (SdkVersion.isAtLeast(Build.VERSION_CODES.P)) it.isLooping = true
                it.play()
            }
        }
        val controls = launch { observeAudioControls(call, control) }
        val media = launch {
            try {
                answerAndConnect(call, control)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.w("Incoming call failed (%s)", error.javaClass.simpleName)
            } finally {
                call.end.complete(CallEnd.Failed)
            }
        }
        val monitor = launch {
            while (isActive) {
                delay(POLL_INTERVAL)
                try {
                    if (!permitted(call)) {
                        call.end.complete(CallEnd.Local)
                        break
                    }
                    if (repository.request(call.invitation).state == "ended") {
                        call.end.complete(CallEnd.Remote)
                        break
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    Timber.w("Call status unavailable (%s)", error.javaClass.simpleName)
                    call.end.complete(CallEnd.Failed)
                    break
                }
            }
        }
        val cause = call.end.await()
        ringtone?.stop()
        monitor.cancel()
        controls.cancel()
        media.cancelAndJoin()
        if (cause != CallEnd.Telecom) {
            val result = control.disconnect(DisconnectCause(cause.toDisconnectCause()))
            check(result is CallControlResult.Success) { "Telecom could not disconnect" }
        }
    }

    private suspend fun observeAudioControls(call: NativeCallState, control: CallControlScope) = coroutineScope {
        launch {
            control.isMuted.collect { muted ->
                call.updateMute(system = muted)
                if (call.phase == NativeCallPhase.Active && !call.end.isCompleted) publish(call)
            }
        }
        var target: androidx.core.telecom.CallEndpointCompat? = null
        launch {
            control.availableEndpoints.combine(control.currentCallEndpoint) { available, current ->
                val index = available.indexOfFirst { it.identifier == current.identifier }
                if (available.size > 1 && index >= 0) available[(index + 1) % available.size] else null
            }.collect { next ->
                target = next
                call.nextRoute = next?.let { NativeCallRoute(it.identifier.toString(), it.name) }
                if (call.phase == NativeCallPhase.Active && !call.end.isCompleted) publish(call)
            }
        }
        for (requested in call.changeRoute) {
            val next = target?.takeIf { it.identifier.toString() == requested } ?: continue
            if (control.requestEndpointChange(next) !is CallControlResult.Success) {
                Timber.w("Android could not change the audio route")
            }
        }
    }

    private suspend fun permitted(call: NativeCallState): Boolean = canReceiveNativeCalls() &&
        serverManager.integrationRepository(call.invitation.serverId).acceptsNativeCalls()

    private suspend fun answerAndConnect(call: NativeCallState, control: CallControlScope) {
        val source = withTimeoutOrNull(call.remaining) { call.answer.await() }
        if (source == null) {
            call.end.complete(CallEnd.Missed)
            return
        }
        if (call.end.isCompleted || !permitted(call)) return
        if (source == AnswerSource.Notification) {
            val result = control.answer(CallAttributesCompat.CALL_TYPE_AUDIO_CALL)
            if (result !is CallControlResult.Success) return
        }
        if (call.end.isCompleted) return
        ringtone?.stop()
        call.phase = NativeCallPhase.Connecting
        publish(call)
        val response = repository.request(call.invitation, "answer")
        if (response.state != "connecting" || call.end.isCompleted || !permitted(call)) return
        audio.run(call.invitation, call.microphoneMuted) {
            call.phase = NativeCallPhase.Active
            publish(call)
        }
    }

    private suspend fun finishProvider(call: NativeCallState) {
        val action = if (call.phase == NativeCallPhase.Ringing) "decline" else "hangup"
        withTimeoutOrNull(CLEANUP_TIMEOUT) {
            try {
                repository.request(call.invitation, action)
            } catch (error: IOException) {
                Timber.d("Call provider unavailable during cleanup")
            }
        }
    }

    companion object {
        fun start(context: Context, invitation: NativeCallInvitation) {
            ContextCompat.startForegroundService(context, baseIntent(context, invitation))
        }

        fun answerIntent(context: Context, invitation: NativeCallInvitation): Intent =
            baseIntent(context, invitation).setAction(ACTION_ANSWER)

        fun endIntent(context: Context, invitation: NativeCallInvitation): Intent =
            baseIntent(context, invitation).setAction(ACTION_END)

        fun muteIntent(context: Context, invitation: NativeCallInvitation, muted: Boolean): Intent =
            baseIntent(context, invitation).setAction(if (muted) ACTION_MUTE else ACTION_UNMUTE)

        fun routeIntent(context: Context, invitation: NativeCallInvitation, route: NativeCallRoute): Intent =
            baseIntent(context, invitation).setAction(ACTION_ROUTE).apply {
                data = data?.buildUpon()?.appendQueryParameter("route", route.id)?.build()
            }

        private fun baseIntent(context: Context, invitation: NativeCallInvitation): Intent =
            Intent(context, NativeCallService::class.java)
                .setData(
                    Uri.Builder().scheme("homeassistant-call").authority(invitation.serverId.toString())
                        .appendPath(invitation.callId).build(),
                )
                .putExtra(EXTRA_SERVER, invitation.serverId)
                .putExtra(EXTRA_ID, invitation.callId)
    }
}

private fun CallEnd.toDisconnectCause() = when (this) {
    CallEnd.Local, CallEnd.Telecom -> DisconnectCause.LOCAL
    CallEnd.Remote -> DisconnectCause.REMOTE
    CallEnd.Missed -> DisconnectCause.MISSED
    CallEnd.Failed -> DisconnectCause.LOCAL
}
