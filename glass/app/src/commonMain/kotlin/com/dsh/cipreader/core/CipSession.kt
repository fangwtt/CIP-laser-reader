package com.dsh.cipreader.core

import com.dsh.cipreader.core.cip.CipClient
import com.dsh.cipreader.core.cip.TagChunk
import com.dsh.cipreader.core.cip.ValueType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile
import kotlin.math.abs
import kotlin.math.floor

/**
 * 会话核心（CipSession.java 的 Kotlin 跨平台移植，语义逐条对齐）：
 * - 单一 io 线程（单线程 dispatcher）：所有读、写按单个 CIP 地址串行执行（读写串行，防冲突）；
 * - 每次写入完成后间隔 300ms（delay），保证与下一次写入（含 A[7]）间隔；
 * - 写前探读实际类型（该地址类型未知时先读一次确认，共用地址同样适用）；
 * - 所有参数写入不回读确认（只写值）；套用 A[7] 后由页面自行重读；
 * - 值缓存 key = tag|index，页面从缓存渲染；读取失败不污染缓存。
 *
 * 线程模型：io 线程跑协议/网络；所有回调经 MainScope（Dispatchers.Main）
 * 投递到主线程，Android Handler/Looper 完全移除。
 */
class CipSession {

    companion object {
        const val ST_DISCONNECTED = 0
        const val ST_CONNECTING = 1
        const val ST_CONNECTED = 2
        const val ST_ERROR = 3
    }

    fun interface StatusListener {
        fun onStatus(status: Int)
    }

    fun interface ReadCallback {
        fun onRead(tag: String, index: Int, value: Double?)
    }

    fun interface ChunkCallback {
        fun onChunk(tag: String, startIndex: Int, chunk: TagChunk?)
    }

    fun interface LogListener {
        fun onLog(line: String)
    }

    /** okCount = 成功写入的地址数（单地址为 0/1，两步序列为 0/2）；message = 错误详情。 */
    fun interface WriteCallback {
        fun onResult(okCount: Int, message: String)
    }

    fun interface SampleCallback {
        fun onSample(power: Double?, freq: Double?, speedMmps: Double?)
    }

    /** 连接结果通知（替代 Java 版 Ui.toast）；由 AppState 接到 notice。主线程调用。 */
    var toastHook: ((String) -> Unit)? = null

    private val mainScope = MainScope()
    private val ioDispatcher = createCipIoDispatcher()
    private val io = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val logs = mutableListOf<String>()
    private val logsLock = Any()
    private val logListeners = mutableSetOf<LogListener>() // 仅主线程访问
    private val values = mutableMapOf<String, Double>()
    private val valuesLock = Any()
    private val types = mutableMapOf<String, ValueType>() // 仅 io 线程访问
    private val statusListeners = mutableSetOf<StatusListener>() // 仅主线程访问

    @Volatile
    private var client: CipClient? = null // 仅 io 线程写
    @Volatile
    private var status = ST_DISCONNECTED
    @Volatile
    private var connectBusy = false

    // ------------------------------------------------------------------ 状态

    fun status(): Int = status

    fun isConnected(): Boolean =
        status == ST_CONNECTED && client?.isConnected() == true

    fun statusText(): String = when (status) {
        ST_CONNECTING -> "连接中"
        ST_CONNECTED -> "已连接"
        ST_ERROR -> "错误"
        else -> "未连接"
    }

    fun addStatusListener(listener: StatusListener) {
        statusListeners.add(listener)
    }

    private fun setStatus(next: Int) {
        status = next
        mainScope.launch {
            statusListeners.forEach { l ->
                try {
                    l.onStatus(next)
                } catch (_: Throwable) {
                }
            }
        }
    }

    // ------------------------------------------------------------------ 连接

    /** 连接（可静默：失败只变胶囊不弹窗）。同一时刻只连一次。 */
    fun connect(silent: Boolean) {
        if (connectBusy || status == ST_CONNECTED) return
        connectBusy = true
        setStatus(ST_CONNECTING)
        io.launch {
            val host = CipSettings.host()
            val port = CipSettings.port()
            val connected = CipSettings.connectedMode()
            log("连接 $host:$port" + if (connected) "（连接型）" else "（标准）")
            try {
                closeClient()
                val c = CipClient(host, port, 8000, connected)
                c.connect()
                client = c
                setStatus(ST_CONNECTED)
                if (!silent) {
                    val text = "已连接 $host:$port"
                    mainScope.launch { toastHook?.invoke(text) }
                }
            } catch (e: Throwable) {
                closeClient()
                setStatus(ST_ERROR)
                log("连接失败：" + friendly(e))
                if (!silent) {
                    val text = "连接失败：" + friendly(e)
                    mainScope.launch { toastHook?.invoke(text) }
                }
            } finally {
                connectBusy = false
            }
        }
    }

    fun disconnect() {
        log("断开")
        setStatus(ST_DISCONNECTED)
        io.launch { closeClient() }
    }

    private fun closeClient() {
        val c = client
        if (c != null) {
            try {
                c.close()
            } catch (_: Throwable) {
            }
            client = null
        }
    }

    /** 取已连接客户端；心跳断开后的首次操作按已保存设置自动重连一次（静默）。io 线程。 */
    private fun ensureConnected(): CipClient? {
        val c = client
        if (c != null && c.isConnected()) return c
        return try {
            val n = CipSettings.newClient()
            n.connect()
            client = n
            setStatus(ST_CONNECTED)
            n
        } catch (e: Throwable) {
            closeClient()
            setStatus(ST_ERROR)
            null
        }
    }

    // ------------------------------------------------------------------ 读

    fun readValue(tag: String, index: Int, cb: ReadCallback?) {
        io.launch {
            var value: Double? = null
            try {
                val c = ensureConnected()
                if (c == null) {
                    postRead(tag, index, cb, null)
                    return@launch
                }
                val chunk = c.readTag(tag, index, 1, ValueType.AUTO)
                value = (chunk.values[0] as Number).toDouble()
                cache(tag, index, value)
                ValueType.fromTypeCode(chunk.typeCode)?.let { types[key(tag, index)] = it }
                log("读 $tag[$index] = " + shortNum(value))
            } catch (e: Throwable) {
                value = null
                log("读 $tag[$index] 失败：" + friendly(e))
            }
            postRead(tag, index, cb, value)
        }
    }

    private fun postRead(tag: String, index: Int, cb: ReadCallback?, value: Double?) {
        mainScope.launch { cb?.onRead(tag, index, value) }
    }

    fun readRange(tag: String, index: Int, count: Int, cb: ChunkCallback?) {
        io.launch {
            var chunk: TagChunk? = null
            try {
                val c = ensureConnected()
                if (c == null) {
                    postChunk(tag, index, cb, null)
                    return@launch
                }
                chunk = c.readTag(tag, index, count.coerceIn(1, 64), ValueType.AUTO)
                val ch = chunk
                for (i in ch.values.indices) {
                    cache(tag, index + i, (ch.values[i] as Number).toDouble())
                }
                log(
                    "读 $tag[$index..${index + ch.values.size - 1}] " +
                        "${ch.values.size} 项"
                )
            } catch (e: Throwable) {
                chunk = null
                log("读 $tag[$index] 失败：" + friendly(e))
            }
            postChunk(tag, index, cb, chunk)
        }
    }

    private fun postChunk(tag: String, index: Int, cb: ChunkCallback?, chunk: TagChunk?) {
        mainScope.launch { cb?.onChunk(tag, index, chunk) }
    }

    /** 首页采集：按间隔串行读 A[421]/A[2]/A[0]（单地址读，同一 io 任务内完成）。 */
    fun sample(tagA: String, cb: SampleCallback?) {
        io.launch {
            var power: Double? = null
            var freq: Double? = null
            var speed: Double? = null
            try {
                val c = ensureConnected()
                if (c == null) {
                    postSample(cb, power, freq, speed)
                    return@launch
                }
                // 首页采集：功率 A[n][448]、频率 A[n][449]、速度 A[n][451]（mm/s → m/min = ×60/1000）
                power = readOne(c, tagA, 448)
                freq = readOne(c, tagA, 449)
                val mmPerSec = readOne(c, tagA, 451)
                speed = mmPerSec?.let { it * 60.0 / 1000.0 }
            } catch (_: Throwable) {
            }
            postSample(cb, power, freq, speed)
        }
    }

    private fun postSample(cb: SampleCallback?, power: Double?, freq: Double?, speed: Double?) {
        mainScope.launch { cb?.onSample(power, freq, speed) }
    }

    private fun readOne(c: CipClient, tag: String, index: Int): Double? {
        return try {
            val chunk = c.readTag(tag, index, 1, ValueType.AUTO)
            val v = (chunk.values[0] as Number).toDouble()
            cache(tag, index, v)
            ValueType.fromTypeCode(chunk.typeCode)?.let { types[key(tag, index)] = it }
            v
        } catch (_: Throwable) {
            null
        }
    }

    // ------------------------------------------------------------------ 写

    /** 单地址串行写入（队列 = io 单线程，天然串行；写入后固定 300ms 间隔）。 */
    fun write(tag: String, index: Int, value: Double, cb: WriteCallback?) {
        io.launch {
            val error = StringBuilder()
            var ok = 0
            val c = ensureConnected()
            if (c == null) {
                error.append("尚未连接设备")
            } else if (writeOne(c, tag, index, value, error)) {
                ok = 1
            }
            val n = ok
            val msg = error.toString()
            mainScope.launch { cb?.onResult(n, msg) }
        }
    }

    /**
     * 两步序列（配方）：写 A[9]/A[10] = n → 300ms → 写 A[7] = 1。
     * 第一步失败即中止，不再写第二步。
     */
    fun writePair(
        tag1: String, index1: Int, value1: Double,
        tag2: String, index2: Int, value2: Double,
        cb: WriteCallback?
    ) {
        writePair(tag1, index1, value1, tag2, index2, value2, cb, false)
    }

    /** 配方两步序列（不回读确认）：写 A[9]/A[10]=n → 300ms → 写 A[7]=1。 */
    fun writePairNoVerify(
        tag1: String, index1: Int, value1: Double,
        tag2: String, index2: Int, value2: Double,
        cb: WriteCallback?
    ) {
        writePair(tag1, index1, value1, tag2, index2, value2, cb, false)
    }

    /** 配方两步序列：verify 保留参数位（与 Java 版一致，当前所有写入均不回读）。 */
    fun writePair(
        tag1: String, index1: Int, value1: Double,
        tag2: String, index2: Int, value2: Double,
        cb: WriteCallback?, verify: Boolean
    ) {
        io.launch {
            val error = StringBuilder()
            var ok = 0
            val c = ensureConnected()
            if (c == null) {
                error.append("尚未连接设备")
            } else {
                if (writeOne(c, tag1, index1, value1, error, verify)) {
                    if (writeOne(c, tag2, index2, value2, error, verify)) ok = 2
                } else {
                    val original = error.toString()
                    error.clear()
                    error.append("第一步失败已中止：").append(original)
                }
            }
            val n = ok
            val msg = error.toString()
            mainScope.launch { cb?.onResult(n, msg) }
        }
    }

    /**
     * 配方载入/保存（用户定义序列）：
     * 写 A[9]/A[10]=n（不回读确认）→ 300ms → 写 A[7]=1（不回读）→
     * 轮询 A[13]：0=处理中，1=载入/保存完成。最多等 5s（20 × 250ms）。
     */
    fun recipeSequence(load: Boolean, n: Int, cb: WriteCallback?) {
        io.launch {
            val error = StringBuilder()
            var ok = 0
            val c = ensureConnected()
            if (c == null) {
                error.append("尚未连接设备")
            } else {
                val reg = if (load) 9 else 10
                if (!writeOne(c, "A", reg, n.toDouble(), error, false)) {
                    val original = error.toString()
                    error.clear()
                    error.append("第一步失败已中止：").append(original)
                } else if (!writeOne(c, "A", 7, 1.0, error, false)) {
                    val original = error.toString()
                    error.clear()
                    error.append("第二步失败：").append(original)
                } else {
                    ok = 2
                    // 轮询 A[13]：0=处理中，1=完成
                    var a13 = -1
                    var attempts = 0
                    while (attempts < 20) {
                        attempts++
                        delay(250)
                        try {
                            val ch = c.readTag("A", 13, 1, ValueType.AUTO)
                            a13 = (ch.values[0] as Number).toInt()
                            if (a13 == 1) break
                        } catch (_: Throwable) {
                        }
                    }
                    if (a13 != 1) {
                        error.append("已写入，但 A[13] 未变为 1（当前 $a13），可能仍在处理")
                        ok = 1
                    }
                }
            }
            val n2 = ok
            val msg = error.toString()
            mainScope.launch { cb?.onResult(n2, msg) }
        }
    }

    /**
     * 写一步：探读类型（未知地址先读一次确认实际类型）→ 写 → 300ms。
     * verify 与 Java 版一致保留参数但当前恒为不回读（所有参数写入不回读确认）。
     */
    private suspend fun writeOne(
        c: CipClient, tag: String, index: Int, value: Double,
        error: StringBuilder
    ): Boolean = writeOne(c, tag, index, value, error, true)

    private suspend fun writeOne(
        c: CipClient, tag: String, index: Int, value: Double,
        error: StringBuilder, verify: Boolean
    ): Boolean {
        try {
            var type = types[key(tag, index)]
            if (type == null) {
                // 写前先读一次，按 PLC 实际类型写入（共用地址同样先读确认）
                try {
                    val probe = c.readTag(tag, index, 1, ValueType.AUTO)
                    type = ValueType.fromTypeCode(probe.typeCode)
                    if (type != null) types[key(tag, index)] = type
                } catch (_: Throwable) {
                }
            }
            if (type == null) type = ValueType.REAL
            c.writeTag(tag, index, type, doubleArrayOf(value))
            // 用户要求：所有参数写入不回读确认，只写值；套用 A[7] 后由页面自行重读
            log("写 $tag[$index] = " + shortNum(value) + " 成功")
            return true
        } catch (e: Throwable) {
            error.append(friendly(e))
            log("写 $tag[$index] 失败：" + friendly(e))
            return false
        } finally {
            delay(300)
        }
    }

    // ------------------------------------------------------------------ 激光

    fun laserCount(): Int = maxOf(1, minOf(8, settingsGetInt("laser_count", 8)))

    fun laser(): Int = maxOf(1, minOf(laserCount(), settingsGetInt("ui_laser", 1)))

    fun setLaser(n: Int) {
        settingsPutInt("ui_laser", n.coerceIn(1, laserCount()))
    }

    fun tagA(): String = "A" + laser()

    // ------------------------------------------------------------------ 缓存

    fun cached(tag: String, index: Int): Double? =
        cipLock(valuesLock) { values[key(tag, index)] }

    private fun cache(tag: String, index: Int, v: Double) {
        cipLock(valuesLock) { values[key(tag, index)] = v }
    }

    private fun key(tag: String, index: Int): String = "$tag|$index"

    // ------------------------------------------------------------------ 其他

    fun shutdown() {
        mainScope.cancel()
        io.cancel()
        closeCipIoDispatcher(ioDispatcher)
        try {
            closeClient()
        } catch (_: Throwable) {
        }
    }

    internal fun shortNum(v: Double): String =
        if (v == floor(v) && abs(v) < 1e12) v.toLong().toString()
        else Num.fmt(v, 4)

    private fun friendly(e: Throwable?): String {
        if (e == null) return "未知错误"
        val m = e.message
        return if (m.isNullOrBlank()) e::class.simpleName ?: "未知错误" else m
    }

    /** 记录一条操作日志（写/读/连接），主线程回调监听者。 */
    private fun log(line: String) {
        val entry = logTime() + " " + line
        cipLock(logsLock) {
            logs.add(entry)
            while (logs.size > 500) logs.removeAt(0)
        }
        mainScope.launch {
            logListeners.forEach { l ->
                try {
                    l.onLog(entry)
                } catch (_: Throwable) {
                }
            }
        }
    }

    fun addLogListener(l: LogListener?) {
        if (l != null) logListeners.add(l)
    }

    fun removeLogListener(l: LogListener) {
        logListeners.remove(l)
    }

    fun logLines(): List<String> =
        cipLock(logsLock) { logs.toList() }
}
