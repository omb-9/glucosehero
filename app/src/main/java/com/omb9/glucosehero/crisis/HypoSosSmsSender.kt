package com.omb9.glucosehero.crisis

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.telephony.SmsManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Sends caregiver SOS texts and waits for the radio sentIntent instead of
 * treating a non-throwing [SmsManager.sendTextMessage] as success.
 *
 * Radio sending only runs in builds made with `glucosehero.smsSos=true`
 * (see [SmsDispatchMode.AUTO_SEND]) and with SEND_SMS granted. Otherwise
 * [HypoSosManager] opens the system SMS composer through [composerIntent]:
 * the message is handed to the user's messaging app, not confirmed on the
 * radio.
 */
@Singleton
class HypoSosSmsSender @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val requestCodes = AtomicInteger(REQUEST_SMS_SENT_BASE)

    /**
     * Sends [body] to [phone] over the radio. Callers must hold SEND_SMS;
     * [HypoSosManager] only calls this in [SmsDispatchMode.AUTO_SEND].
     */
    suspend fun dispatch(phone: String, body: String): SmsSendStatus {
        val normalized = HypoSosPolicy.normalizePhone(phone)
        if (normalized.isBlank()) return SmsSendStatus.FAILED
        return sendViaRadio(normalized, body)
    }

    /**
     * Opens the system SMS composer directly. Only call this while the app is
     * visible: Android blocks background activity starts, and a blocked start
     * does not throw. Returns false when no messaging app could be started.
     */
    fun openComposer(smstoUri: String, body: String): Boolean =
        runCatching {
            context.startActivity(composerIntent(smstoUri, body))
            true
        }.getOrDefault(false)

    // SEND_SMS is only declared when the smsSos manifest overlay is merged, and
    // HypoSosManager only reaches this in AUTO_SEND (flag on and granted).
    @SuppressLint("MissingPermission")
    private suspend fun sendViaRadio(phone: String, body: String): SmsSendStatus {
        val smsManager = smsManager() ?: return SmsSendStatus.FAILED
        return try {
            val parts = smsManager.divideMessage(body)
            if (parts.size > 1) {
                sendMultipart(smsManager, phone, parts)
            } else {
                awaitSent(phone) { sentIntent ->
                    smsManager.sendTextMessage(phone, null, body, sentIntent, null)
                }
            }
        } catch (_: Exception) {
            SmsSendStatus.FAILED
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun sendMultipart(
        smsManager: SmsManager,
        phone: String,
        parts: ArrayList<String>,
    ): SmsSendStatus {
        val tokens = parts.map { UUID.randomUUID().toString() }
        val deferreds = tokens.map { HypoSosSmsSentBroker.register(it) }
        val sentIntents = ArrayList(
            tokens.map { token -> sentPendingIntent(token, phone) },
        )
        return try {
            smsManager.sendMultipartTextMessage(phone, null, parts, sentIntents, null)
            val codes = withTimeoutOrNull(SENT_TIMEOUT_MS) {
                deferreds.map { it.await() }
            }
            if (codes == null) SmsSendStatus.FAILED else HypoSosSmsResult.combinePartCodes(codes)
        } catch (_: Exception) {
            SmsSendStatus.FAILED
        } finally {
            tokens.forEach { HypoSosSmsSentBroker.forget(it) }
        }
    }

    private suspend fun awaitSent(
        phone: String,
        send: (PendingIntent) -> Unit,
    ): SmsSendStatus {
        val token = UUID.randomUUID().toString()
        val deferred = HypoSosSmsSentBroker.register(token)
        return try {
            send(sentPendingIntent(token, phone))
            val code = withTimeoutOrNull(SENT_TIMEOUT_MS) { deferred.await() }
            HypoSosSmsResult.fromSentCode(code)
        } catch (_: Exception) {
            SmsSendStatus.FAILED
        } finally {
            HypoSosSmsSentBroker.forget(token)
        }
    }

    private fun sentPendingIntent(token: String, phone: String): PendingIntent {
        val intent = Intent(context, HypoSosSmsSentReceiver::class.java).apply {
            action = ACTION_SMS_SENT
            data = Uri.parse("glucosehero-sms://sent/$token")
            putExtra(EXTRA_TOKEN, token)
            putExtra(EXTRA_PHONE, phone)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCodes.getAndIncrement(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or mutableFlag(),
        )
    }

    private fun smsManager(): SmsManager? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            @Suppress("DEPRECATION")
            SmsManager.getDefault()
        }
    } catch (_: Exception) {
        null
    }

    private fun mutableFlag(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE
        } else {
            0
        }

    companion object {
        const val ACTION_SMS_SENT = "com.omb9.glucosehero.action.HYPO_SOS_SMS_SENT"
        const val EXTRA_TOKEN = "sms_sent_token"
        const val EXTRA_PHONE = "sms_sent_phone"
        const val SENT_TIMEOUT_MS: Long = 20_000L
        private const val REQUEST_SMS_SENT_BASE = 4400
        private const val EXTRA_SMS_BODY = "sms_body"

        /**
         * [Intent.ACTION_SENDTO] for the system SMS composer, with every
         * recipient in [smstoUri] (see [HypoSosPolicy.smsComposerUri]) and
         * [body] prefilled. Needs no SMS permission.
         */
        fun composerIntent(smstoUri: String, body: String): Intent =
            Intent(Intent.ACTION_SENDTO, Uri.parse(smstoUri)).apply {
                putExtra(EXTRA_SMS_BODY, body)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
    }
}
