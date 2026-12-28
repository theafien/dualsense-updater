package dev.dualsense.update.usb

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.core.content.ContextCompat

/** Pede ao Android o acesso ao controle e avisa quando o usuário responde. */
internal class UsbPermissionRequester(private val context: Context, private val usb: UsbManager) {
    private val action = "${context.packageName}.USB_PERMISSION"

    fun register(onAnswer: () -> Unit): AutoCloseable {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = onAnswer()
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        return AutoCloseable { context.unregisterReceiver(receiver) }
    }

    fun hasPermission(device: UsbDevice): Boolean = usb.hasPermission(device)

    fun request(device: UsbDevice) {
        // Mutável porque o sistema acrescenta a resposta; restrito a este app pelo pacote.
        val intent = Intent(action).setPackage(context.packageName)
        usb.requestPermission(device, PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_MUTABLE))
    }
}
