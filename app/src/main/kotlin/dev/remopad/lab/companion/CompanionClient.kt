package dev.remopad.lab.companion

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Base64
import dev.remopad.lab.MicAccess
import dev.remopad.proto.CompanionProtocol
import dev.remopad.proto.FrameBuffer
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

enum class CompanionPhase {
    IDLE,
    CONNECTING,
    UP,
    FAILED,
}

/**
 * Phone side of the Companion link. Classic SPP first, TCP on the same
 * frames when Bluetooth pairing is unavailable. Does not register HID.
 */
@SuppressLint("MissingPermission")
internal class CompanionClient(
    private val context: Context,
    private val onPhase: (CompanionPhase, String?) -> Unit,
    private val onVoiceText: (String) -> Unit,
    private val onVoiceStatus: (String) -> Unit,
) {
    private val ids = AtomicLong(1)
    private val running = AtomicBoolean(false)
    private val micRunning = AtomicBoolean(false)
    private val writeLock = Any()
    private var output: OutputStream? = null
    private var socket: Socket? = null
    private var btSocket: BluetoothSocket? = null
    private var reader: Thread? = null
    private var heart: Thread? = null
    private var mic: Thread? = null
    @Volatile var phase: CompanionPhase = CompanionPhase.IDLE
        private set

    fun connectTcp(host: String, port: Int) {
        close()
        setPhase(CompanionPhase.CONNECTING, "正在通过局域网连接 $host:$port")
        Thread({
            try {
                val tcp = Socket()
                tcp.connect(InetSocketAddress(host, port), 4_000)
                tcp.tcpNoDelay = true
                adopt(tcp.getInputStream(), tcp.getOutputStream(), "局域网 $host:$port")
                socket = tcp
            } catch (error: Exception) {
                setPhase(CompanionPhase.FAILED, "局域网连接失败：${error.message ?: error.javaClass.simpleName}")
            }
        }, "remopad-tcp").start()
    }

    fun connectSpp(address: String) {
        close()
        val radio = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (radio == null || !radio.isEnabled) {
            setPhase(CompanionPhase.FAILED, "蓝牙未打开，无法连接电脑助手")
            return
        }
        val device = radio.getRemoteDevice(address)
        setPhase(CompanionPhase.CONNECTING, "正在通过蓝牙连接 ${device.name ?: address}")
        Thread({
            try {
                val spp = device.createRfcommSocketToServiceRecord(UUID.fromString(CompanionProtocol.SPP_UUID))
                radio.cancelDiscovery()
                spp.connect()
                adopt(spp.inputStream, spp.outputStream, "蓝牙 ${device.name ?: address}")
                btSocket = spp
            } catch (error: Exception) {
                setPhase(
                    CompanionPhase.FAILED,
                    "蓝牙 SPP 连接失败。请确认电脑已配对，且 RemoPad Helper 正在运行。${error.message ?: ""}",
                )
            }
        }, "remopad-spp").start()
    }

    fun close() {
        running.set(false)
        micRunning.set(false)
        output = null
        try {
            socket?.close()
        } catch (_: Exception) {
        }
        try {
            btSocket?.close()
        } catch (_: Exception) {
        }
        socket = null
        btSocket = null
        if (phase != CompanionPhase.IDLE) setPhase(CompanionPhase.IDLE, null)
    }

    fun sendMode(mode: String) {
        send("mode", mapOf("mode" to mode))
    }

    fun sendKey(code: String, action: String, mods: Int) {
        send("key", mapOf("action" to action, "code" to code, "mods" to mods))
    }

    fun sendMouse(action: String, dx: Int, dy: Int, btn: String, wheel: Int) {
        send(
            "mouse",
            mapOf("action" to action, "dx" to dx, "dy" to dy, "btn" to btn, "wheel" to wheel),
        )
    }

    fun startVoice(): Boolean {
        if (phase != CompanionPhase.UP) {
            onVoiceStatus("请先连接电脑助手，再按住说话。语音在电脑上识别。")
            return false
        }
        if (!MicAccess.allowed(context)) {
            onVoiceStatus("没有麦克风权限。打开系统设置 → 应用 → RemoPad → 麦克风，允许后再按住说话。")
            return false
        }
        if (!micRunning.compareAndSet(false, true)) return true
        send("voice", mapOf("phase" to "start", "rate" to 16000, "ch" to 1, "fmt" to "s16le"))
        onVoiceStatus("正在传音…松手后由电脑识别")
        mic = Thread({ captureLoop() }, "remopad-mic").also { it.start() }
        return true
    }

    fun stopVoice() {
        if (!micRunning.compareAndSet(true, false)) return
        try {
            mic?.join(500)
        } catch (_: InterruptedException) {
        }
        send("voice", mapOf("phase" to "stop"))
        onVoiceStatus("电脑识别中…")
    }

    private fun captureLoop() {
        val min = AudioRecord.getMinBufferSize(
            16_000,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (min <= 0) {
            micRunning.set(false)
            onVoiceStatus("这台手机无法以 16 kHz 录音。")
            return
        }
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC,
            16_000,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            maxOf(min, 1280 * 4),
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            micRunning.set(false)
            onVoiceStatus("麦克风打开失败。请确认系统允许 RemoPad 使用麦克风。")
            return
        }
        val chunk = ByteArray(1280)
        try {
            record.startRecording()
            while (micRunning.get()) {
                val n = record.read(chunk, 0, chunk.size)
                if (n <= 0) continue
                val payload = if (n == chunk.size) chunk else chunk.copyOf(n)
                val b64 = Base64.encodeToString(payload, Base64.NO_WRAP)
                send("voice", mapOf("phase" to "pcm", "rate" to 16000, "fmt" to "s16le", "b64" to b64))
            }
        } catch (_: Exception) {
            onVoiceStatus("传音中断。请靠近电脑后再按住说话。")
        } finally {
            try {
                record.stop()
            } catch (_: Exception) {
            }
            record.release()
        }
    }

    private fun adopt(input: InputStream, out: OutputStream, label: String) {
        output = out
        running.set(true)
        send(
            "hello",
            mapOf(
                "role" to "phone",
                "appVer" to "0.1.0",
                "modes" to "remote,keyboard,trackpad",
                "caps" to "key,mouse,voice-pcm",
            ),
        )
        setPhase(CompanionPhase.UP, label)
        reader = Thread({ readLoop(input) }, "remopad-companion-read").also { it.start() }
        heart = Thread({
            while (running.get()) {
                send("hb", emptyMap())
                try {
                    Thread.sleep(1500)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }, "remopad-companion-hb").also { it.start() }
    }

    private fun readLoop(input: InputStream) {
        val buffer = FrameBuffer()
        val chunk = ByteArray(4096)
        try {
            while (running.get()) {
                val n = input.read(chunk)
                if (n < 0) break
                if (n == 0) continue
                buffer.append(chunk.copyOf(n)).forEach { json -> handle(CompanionProtocol.parseFlat(json)) }
            }
        } catch (_: Exception) {
            // Closed or a bad frame.
        }
        if (running.get()) {
            running.set(false)
            setPhase(CompanionPhase.FAILED, "与电脑助手的连接已断开")
        }
    }

    private fun handle(fields: Map<String, String>) {
        when (fields["t"]) {
            "voice" -> if (fields["phase"] == "final") {
                val text = fields["text"].orEmpty()
                if (text.isNotBlank()) onVoiceText(text)
                onVoiceStatus(if (text.isBlank()) "电脑没有识别出文字" else "电脑已输入：$text")
            }
            "err" -> onVoiceStatus(fields["msg"] ?: "电脑助手报错")
            "text" -> {
                val text = fields["text"].orEmpty()
                if (text.isNotBlank()) onVoiceText(text)
            }
        }
    }

    private fun send(type: String, extra: Map<String, Any?>) {
        val out = output ?: return
        val frame = CompanionProtocol.encode(
            CompanionProtocol.message(
                type = type,
                id = ids.getAndIncrement().toString(),
                ts = System.currentTimeMillis(),
                extra = extra,
            ),
        )
        synchronized(writeLock) {
            try {
                out.write(frame)
                out.flush()
            } catch (_: Exception) {
                running.set(false)
                setPhase(CompanionPhase.FAILED, "发送失败，连接已断开")
            }
        }
    }

    private fun setPhase(next: CompanionPhase, detail: String?) {
        phase = next
        onPhase(next, detail)
    }
}
