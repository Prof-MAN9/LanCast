package com.example.webrtc

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R

/**
 * Handles Allow / Deny action taps from incoming cloud connection notifications
 * even while LanCast is in the background during screen mirroring.
 */
class CloudApprovalReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val requestId = intent?.getStringExtra(CloudApprovalNotifications.EXTRA_REQUEST_ID) ?: return
        when (intent.action) {
            CloudApprovalNotifications.ACTION_ALLOW -> {
                CloudApprovalNotifications.cancel(context, requestId)
                CloudApprovalNotifications.actionHandler?.invoke(requestId, true)
            }
            CloudApprovalNotifications.ACTION_DENY -> {
                CloudApprovalNotifications.cancel(context, requestId)
                CloudApprovalNotifications.actionHandler?.invoke(requestId, false)
            }
        }
    }
}

object CloudApprovalNotifications {
    const val CHANNEL_ID = "lancast_cloud_approval"
    const val ACTION_ALLOW = "com.example.action.CLOUD_ALLOW_DEVICE"
    const val ACTION_DENY = "com.example.action.CLOUD_DENY_DEVICE"
    const val EXTRA_REQUEST_ID = "extra_cloud_approval_request_id"

    @Volatile
    var actionHandler: ((requestId: String, allow: Boolean) -> Unit)? = null

    private fun notificationIdFor(requestId: String): Int = 5200 + (requestId.hashCode() and 0x0FFF)

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Device Connection Requests",
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Prompts to Allow or Deny devices connecting over the cloud code"
                    enableVibration(true)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun show(context: Context, request: PendingDeviceApprovalUi) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        ensureChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            context,
            request.requestId.hashCode(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val allowIntent = Intent(context, CloudApprovalReceiver::class.java).apply {
            action = ACTION_ALLOW
            putExtra(EXTRA_REQUEST_ID, request.requestId)
        }
        val allowPending = PendingIntent.getBroadcast(
            context,
            (request.requestId + ":allow").hashCode(),
            allowIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val denyIntent = Intent(context, CloudApprovalReceiver::class.java).apply {
            action = ACTION_DENY
            putExtra(EXTRA_REQUEST_ID, request.requestId)
        }
        val denyPending = PendingIntent.getBroadcast(
            context,
            (request.requestId + ":deny").hashCode(),
            denyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val body = if (request.deviceId == null) {
            "${request.deviceLabel} wants to view your screen. This device didn't share a device ID."
        } else {
            "${request.deviceLabel} wants to view your screen."
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_screen_share)
            .setContentTitle("Allow this device?")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setAutoCancel(false)
            .setOngoing(true)
            .setTimeoutAfter(DeviceApprovalManager.APPROVAL_TIMEOUT_MS)
            .setContentIntent(openPending)
            .addAction(0, "Allow", allowPending)
            .addAction(0, "Deny", denyPending)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationIdFor(request.requestId), notification)
        }
    }

    fun cancel(context: Context, requestId: String) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationIdFor(requestId))
        }
    }
}
