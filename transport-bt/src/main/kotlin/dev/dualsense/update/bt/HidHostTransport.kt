package dev.dualsense.update.bt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.util.Log
import dev.dualsense.update.domain.model.ConnectionType
import dev.dualsense.update.protocol.HidException
import dev.dualsense.update.protocol.HidTimeoutException
import dev.dualsense.update.protocol.HidTransport
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Lê reports pelo `BluetoothHidHost.getReport`, que é oculto. O retorno dele só diz se o pedido foi aceito:
 * os dados chegam pelo aviso [ACTION_REPORT].
 *
 * Só lê o report da versão e não envia nada ao controle. Use fora da thread principal, onde os avisos chegam.
 */
@SuppressLint("MissingPermission") // Só é criado depois de conferir BLUETOOTH_CONNECT.
class HidHostTransport(
    private val context: Context,
    private val hidHost: BluetoothProfile,
    private val device: BluetoothDevice,
) : HidTransport, AutoCloseable {
    override val link = ConnectionType.BLUETOOTH

    private sealed interface Reply {
        class Data(val bytes: ByteArray) : Reply
        class Handshake(val status: Int) : Reply
    }

    private val replies = LinkedBlockingQueue<Reply>()

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.sender() != device) return
            when (intent.action) {
                ACTION_REPORT -> intent.getByteArrayExtra(EXTRA_REPORT)?.let { replies += Reply.Data(it) }
                ACTION_HANDSHAKE -> replies += Reply.Handshake(intent.getIntExtra(EXTRA_STATUS, -1))
            }
        }
    }

    init {
        val filter = IntentFilter(ACTION_REPORT).apply { addAction(ACTION_HANDSHAKE) }
        // O aviso vem do processo do Bluetooth, que não é o "system": sem EXPORTED ele não chega.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @SuppressLint("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(receiver, filter)
        }
    }

    override fun setFeature(report: ByteArray): Unit = throw HidException("Por Bluetooth o app não envia feature reports")

    override fun getFeature(reportId: Int, length: Int): ByteArray {
        if (reportId != VERSION_REPORT) throw HidException("Por Bluetooth o app só lê o report 0x20")
        repeat(ATTEMPTS) { attempt ->
            replies.clear()
            log("Pedido ${attempt + 1} de $ATTEMPTS: report 0x%02X, %d bytes".format(reportId, length))
            if (request(reportId, length)) {
                await(reportId)?.let { return checkSize(it, length) }
            } else {
                log("O Android recusou o pedido (getReport devolveu false)")
            }
        }
        throw HidTimeoutException("Nenhuma resposta ao report 0x%02X".format(reportId))
    }

    private fun request(reportId: Int, length: Int): Boolean = try {
        getReport().invoke(hidHost, device, FEATURE, reportId.toByte(), length) as Boolean
    } catch (e: NoSuchMethodException) {
        throw HidException("O Android bloqueou getReport", e)
    } catch (e: InvocationTargetException) {
        throw HidException("getReport falhou: ${e.targetException}", e.targetException)
    }

    /** O próprio Android também lê reports do controle, então a resposta pode ser de outro pedido. */
    private fun await(reportId: Int): ByteArray? {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(TIMEOUT_SECONDS)
        while (true) {
            when (val reply = replies.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS)) {
                null -> {
                    log("Sem resposta em $TIMEOUT_SECONDS s")
                    return null
                }
                is Reply.Handshake -> log("O controle respondeu só com o status ${reply.status}")
                is Reply.Data -> {
                    log("Recebidos ${reply.bytes.size} bytes:\n${reply.bytes.toHex()}")
                    if (reply.bytes.firstOrNull() == reportId.toByte()) return reply.bytes
                    log("Não é o report pedido, continuo esperando")
                }
            }
        }
    }

    private fun checkSize(report: ByteArray, length: Int): ByteArray =
        if (report.size == length) report else throw HidException("Esperava $length bytes, vieram ${report.size}")

    override fun close() = context.unregisterReceiver(receiver)

    private fun Intent.sender(): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION") getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

    private fun ByteArray.toHex() = asList().chunked(16).joinToString("\n") { row ->
        row.joinToString(" ") { "%02X".format(it) }
    }

    companion object {
        /** `BluetoothProfile.HID_HOST`, também oculto. */
        const val HID_HOST_PROFILE = 4

        /** Diz se o Android libera a leitura para este processo. Não exige permissão. */
        fun canRead(): Boolean = isUnlocked(::getReport)

        private fun isUnlocked(method: () -> Method): Boolean = try {
            method()
            true
        } catch (_: ReflectiveOperationException) {
            false
        }

        private fun log(message: String) {
            Log.d("HidHostTransport", message)
        }

        private fun getReport(): Method = hiddenMethod(
            "getReport", BluetoothDevice::class.java, Byte::class.java, Byte::class.java, Int::class.java,
        )

        @SuppressLint("PrivateApi")
        private fun hiddenMethod(name: String, vararg parameters: Class<*>): Method =
            Class.forName("android.bluetooth.BluetoothHidHost").getMethod(name, *parameters)

        private const val VERSION_REPORT = 0x20
        private const val FEATURE: Byte = 3
        private const val ATTEMPTS = 3
        private const val TIMEOUT_SECONDS = 4L
        private const val ACTION_REPORT = "android.bluetooth.input.profile.action.REPORT"
        private const val ACTION_HANDSHAKE = "android.bluetooth.input.profile.action.HANDSHAKE"
        private const val EXTRA_REPORT = "android.bluetooth.BluetoothHidHost.extra.REPORT"
        private const val EXTRA_STATUS = "android.bluetooth.BluetoothHidHost.extra.STATUS"
    }
}
