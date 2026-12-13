package com.omb9.glucosehero.crisis

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.omb9.glucosehero.R
import com.omb9.glucosehero.data.local.datastore.SettingsDataStore
import com.omb9.glucosehero.domain.model.GlucoseUnit
import com.omb9.glucosehero.util.Formatters
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

@Singleton
class HypoSosNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsDataStore: SettingsDataStore,
) {

    fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_hypo_sos_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = context.getString(R.string.notif_hypo_sos_channel_description)
            enableVibration(true)
            setBypassDnd(true)
        }
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    suspend fun promptNotification(pending: HypoSosPending): Notification {
        val unit = settingsDataStore.settings.first().unit
        return promptNotification(pending, unit)
    }

    fun promptNotification(pending: HypoSosPending, unit: GlucoseUnit): Notification {
        val fullScreen = PendingIntent.getActivity(
            context,
            REQUEST_PROMPT,
            Intent(context, HypoSosPromptActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismiss = PendingIntent.getBroadcast(
            context,
            REQUEST_DISMISS,
            Intent(context, HypoSosAlarmReceiver::class.java).apply {
                action = HypoSosManager.ACTION_DISMISS
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = context.getString(
            R.string.notif_hypo_sos_prompt_body,
            Formatters.glucoseWithUnit(pending.glucoseMgdl, unit),
            pending.trendLabel,
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_glucosehero)
            .setContentTitle(context.getString(R.string.notif_hypo_sos_prompt_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(fullScreen)
            .addAction(
                0,
                context.getString(R.string.notif_hypo_sos_im_ok),
                dismiss,
            )
        // API 34+: USE_FULL_SCREEN_INTENT is special app access that Play only
        // grants by default to alarm and calling apps. Without it, skip the
        // full-screen intent; the IMPORTANCE_HIGH channel and PRIORITY_MAX
        // keep the prompt as a heads-up notification.
        if (canUseFullScreenIntent()) {
            builder.setFullScreenIntent(fullScreen, true)
        }
        return builder.build()
    }

    /**
     * False on API 34+ when the user (or Play policy) has not allowed
     * full-screen intents for this app. Always true below API 34.
     */
    fun canUseFullScreenIntent(): Boolean {
        val allowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            context.getSystemService(NotificationManager::class.java)
                ?.canUseFullScreenIntent() ?: false
        } else {
            true
        }
        return HypoSosPolicy.shouldSetFullScreenIntent(Build.VERSION.SDK_INT, allowed)
    }

    @SuppressLint("MissingPermission")
    suspend fun notifyPrompt(pending: HypoSosPending) {
        if (!canNotify()) return
        NotificationManagerCompat.from(context).notify(PROMPT_ID, promptNotification(pending))
    }

    fun cancelPrompt() {
        NotificationManagerCompat.from(context).cancel(PROMPT_ID)
    }

    @SuppressLint("MissingPermission")
    fun notifyDispatchResult(results: List<RecipientSmsResult>) {
        if (!canNotify()) return
        val body = if (results.isEmpty()) {
            context.getString(R.string.notif_hypo_sos_failed_body)
        } else {
            results.joinToString("\n") { result ->
                when (result.status) {
                    SmsSendStatus.SENT ->
                        context.getString(R.string.notif_hypo_sos_sent_ok, result.label)
                    SmsSendStatus.NO_SERVICE ->
                        context.getString(R.string.notif_hypo_sos_no_service, result.label)
                    SmsSendStatus.RADIO_OFF ->
                        context.getString(R.string.notif_hypo_sos_radio_off, result.label)
                    SmsSendStatus.FAILED ->
                        context.getString(R.string.notif_hypo_sos_failed_recipient, result.label)
                }
            }
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_glucosehero)
            .setContentTitle(context.getString(R.string.notif_hypo_sos_sent_title))
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(RESULT_ID, notification)
    }

    /**
     * [SmsDispatchMode.COMPOSER] result: a high priority notification whose
     * tap opens the system SMS composer with every caregiver in [smstoUri]
     * and [body] prefilled. Nothing is sent until someone presses send there.
     *
     * [composerAlreadyOpen] is true when [HypoSosManager] could also start the
     * composer directly because the app was visible and unlocked.
     */
    @SuppressLint("MissingPermission")
    fun notifyComposeSms(
        smstoUri: String,
        body: String,
        recipientLabels: List<String>,
        composerAlreadyOpen: Boolean,
    ) {
        if (!canNotify()) return
        val openComposer = PendingIntent.getActivity(
            context,
            REQUEST_COMPOSE,
            HypoSosSmsSender.composerIntent(smstoUri, body),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val recipients = recipientLabels.joinToString(", ")
        val text = if (composerAlreadyOpen) {
            context.getString(R.string.notif_hypo_sos_compose_opened_body, recipients)
        } else {
            context.getString(R.string.notif_hypo_sos_compose_body, recipients)
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_glucosehero)
            .setContentTitle(context.getString(R.string.notif_hypo_sos_compose_title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(openComposer)
            .addAction(
                0,
                context.getString(R.string.notif_hypo_sos_compose_action),
                openComposer,
            )
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(RESULT_ID, notification)
    }

    private fun canNotify(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ActivityCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    companion object {
        const val CHANNEL_ID = "hypo_sos"
        const val PROMPT_ID = 4310
        private const val RESULT_ID = 4311
        private const val REQUEST_PROMPT = 4312
        private const val REQUEST_DISMISS = 4313
        private const val REQUEST_COMPOSE = 4314
    }
}
