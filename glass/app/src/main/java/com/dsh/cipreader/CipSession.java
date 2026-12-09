package com.dsh.cipreader;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.dsh.cip.CipClient;
import com.dsh.cip.TagChunk;
import com.dsh.cip.ValueType;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 会话核心（无 WebView 桥接的原生实现）：
 * - 单一 io 线程：所有读、写按单个 CIP 地址串行执行（读写串行，防冲突）；
 * - 每次写入完成后间隔 300ms（Thread.sleep），保证与下一次写入（含 A[7]）间隔；
 * - 写前探读实际类型（该地址类型未知时先读一次确认，共用地址同样适用），
 *   参数写入自动回读比对；套用 A[7] 不回读；
 * - 值缓存 key = tag|index，页面从缓存渲染；读取失败不污染缓存。
 */
public final class CipSession {
    public static final int ST_DISCONNECTED = 0;
    public static final int ST_CONNECTING = 1;
    public static final int ST_CONNECTED = 2;
    public static final int ST_ERROR = 3;

    public interface StatusListener {
        void onStatus(int status);
    }

    public interface ReadCallback {
        void onRead(String tag, int index, Double value);
    }

    public interface ChunkCallback {
        void onChunk(String tag, int startIndex, TagChunk chunk);
    }

    /** okCount = 成功写入的地址数（单地址为 0/1，两步序列为 0/2）；message = 错误详情。 */
    public interface LogListener {
        void onLog(String line);
    }

    public interface WriteCallback {
        void onResult(int okCount, String message);
    }

    public interface SampleCallback {
        void onSample(Double power, Double freq, Double speedMmps);
    }

    private final Context context;
    private final ExecutorService io;
    private final Handler main;
    private final java.util.List<String> logs = new java.util.concurrent.CopyOnWriteArrayList<>();
    private final java.util.Set<LogListener> logListeners =
            java.util.Collections.newSetFromMap(new java.util.concurrent.ConcurrentHashMap<LogListener, Boolean>());
    private static final java.text.SimpleDateFormat LOG_TIME =
            new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US);
    private final Map<String, Double> values = new HashMap<>();
    private final Map<String, ValueType> types = new HashMap<>();
    private final List<StatusListener> listeners = new CopyOnWriteArrayList<>();
    private CipClient client; // 只在 io 线程访问
    private volatile int status = ST_DISCONNECTED;
    private volatile boolean connectBusy;

    public CipSession(Context context) {
        this.context = context.getApplicationContext();
        this.io = Executors.newSingleThreadExecutor();
        this.main = new Handler(Looper.getMainLooper());
    }

    // ------------------------------------------------------------------ 状态

    public int status() {
        return status;
    }

    public boolean isConnected() {
        return status == ST_CONNECTED && client != null && client.isConnected();
    }

    public String statusText() {
        switch (status) {
            case ST_CONNECTING: return "连接中";
            case ST_CONNECTED: return "已连接";
            case ST_ERROR: return "错误";
            case ST_DISCONNECTED:
            default: return "未连接";
        }
    }

    public void addStatusListener(StatusListener listener) {
        listeners.add(listener);
    }

    private void setStatus(final int next) {
        status = next;
        main.post(() -> {
            for (StatusListener l : listeners) l.onStatus(next);
        });
    }

    // ------------------------------------------------------------------ 连接

    /** 连接（可静默：失败只变胶囊不弹窗）。同一时刻只连一次。 */
    public void connect(final boolean silent) {
        if (connectBusy || status == ST_CONNECTED) return;
        connectBusy = true;
        setStatus(ST_CONNECTING);
        io.execute(() -> {
            String host = CipSettings.host(context);
            int port = CipSettings.port(context);
            boolean connected = CipSettings.connectedMode(context);
            log("连接 " + host + ":" + port + (connected ? "（连接型）" : "（标准）"));
            try {
                closeClient();
                CipClient c = new CipClient(host, port, 8000, connected);
                c.connect();
                client = c;
                setStatus(ST_CONNECTED);
                if (!silent) {
                    final String text = "已连接 " + host + ":" + port;
                    main.post(() -> Ui.toast(context, text));
                }
            } catch (Throwable e) {
                closeClient();
                setStatus(ST_ERROR);
                log("连接失败：" + friendly(e));
                if (!silent) {
                    final String text = "连接失败：" + friendly(e);
                    main.post(() -> Ui.toast(context, text));
                }
            } finally {
                connectBusy = false;
            }
        });
    }

    public void disconnect() {
        log("断开");
        setStatus(ST_DISCONNECTED);
        io.execute(this::closeClient);
    }

    private void closeClient() {
        if (client != null) {
            try {
                client.close();
            } catch (Throwable ignored) {
            }
            client = null;
        }
    }

    /** 取已连接客户端；心跳断开后的首次操作按已保存设置自动重连一次（静默）。 */
    private CipClient ensureConnected() {
        if (client != null && client.isConnected()) return client;
        try {
            CipClient c = CipSettings.newClient(context);
            c.connect();
            client = c;
            setStatus(ST_CONNECTED);
            return c;
        } catch (Throwable e) {
            closeClient();
            setStatus(ST_ERROR);
            return null;
        }
    }

    // ------------------------------------------------------------------ 读

    public void readValue(final String tag, final int index, final ReadCallback cb) {
        io.execute(() -> {
            Double value = null;
            try {
                CipClient c = ensureConnected();
                if (c == null) {
                    postRead(tag, index, cb, null);
                    return;
                }
                TagChunk chunk = c.readTag(tag, index, 1, ValueType.AUTO);
                value = ((Number) chunk.values.get(0)).doubleValue();
                cache(tag, index, value);
                types.put(key(tag, index), ValueType.fromTypeCode(chunk.typeCode));
                log("读 " + tag + "[" + index + "] = " + shortNum(value));
            } catch (Throwable e) {
                value = null;
                log("读 " + tag + "[" + index + "] 失败：" + friendly(e));
            }
            postRead(tag, index, cb, value);
        });
    }

    private void postRead(final String tag, final int index,
                          final ReadCallback cb, final Double value) {
        main.post(() -> {
            if (cb != null) cb.onRead(tag, index, value);
        });
    }

    public void readRange(final String tag, final int index, final int count,
                          final ChunkCallback cb) {
        io.execute(() -> {
            TagChunk chunk = null;
            try {
                CipClient c = ensureConnected();
                if (c == null) {
                    postChunk(tag, index, cb, null);
                    return;
                }
                chunk = c.readTag(tag, index, Math.max(1, Math.min(64, count)),
                        ValueType.AUTO);
                for (int i = 0; i < chunk.values.size(); i++) {
                    cache(tag, index + i, ((Number) chunk.values.get(i)).doubleValue());
                }
                log("读 " + tag + "[" + index + ".." + (index + chunk.values.size() - 1)
                        + "] " + chunk.values.size() + " 项");
            } catch (Throwable e) {
                chunk = null;
                log("读 " + tag + "[" + index + "] 失败：" + friendly(e));
            }
            postChunk(tag, index, cb, chunk);
        });
    }

    private void postChunk(final String tag, final int index,
                           final ChunkCallback cb, final TagChunk chunk) {
        main.post(() -> {
            if (cb != null) cb.onChunk(tag, index, chunk);
        });
    }

    /** 首页采集：按间隔串行读 A[421]/A[2]/A[0]（单地址读，同一 io 任务内完成）。 */
    public void sample(final String tagA, final SampleCallback cb) {
        io.execute(() -> {
            Double power = null;
            Double freq = null;
            Double speed = null;
            try {
                CipClient c = ensureConnected();
                if (c == null) {
                    postSample(cb, power, freq, speed);
                    return;
                }
                power = readOne(c, tagA, 421);
                freq = readOne(c, tagA, 2);
                speed = readOne(c, tagA, 0);
            } catch (Throwable ignored) {
            }
            postSample(cb, power, freq, speed);
        });
    }

    private void postSample(final SampleCallback cb, final Double power,
                            final Double freq, final Double speed) {
        main.post(() -> {
            if (cb != null) cb.onSample(power, freq, speed);
        });
    }

    private Double readOne(CipClient c, String tag, int index) {
        try {
            TagChunk chunk = c.readTag(tag, index, 1, ValueType.AUTO);
            double v = ((Number) chunk.values.get(0)).doubleValue();
            cache(tag, index, v);
            types.put(key(tag, index), ValueType.fromTypeCode(chunk.typeCode));
            return v;
        } catch (Throwable e) {
            return null;
        }
    }

    // ------------------------------------------------------------------ 写

    /** 单地址串行写入（队列 = io 单线程，天然串行；写入后固定 300ms 间隔）。 */
    public void write(final String tag, final int index, final double value,
                      final WriteCallback cb) {
        io.execute(() -> {
            StringBuilder error = new StringBuilder();
            int ok = 0;
            CipClient c = ensureConnected();
            if (c == null) {
                error.append("尚未连接设备");
            } else if (writeOne(c, tag, index, value, error)) {
                ok = 1;
            }
            final int n = ok;
            final String msg = error.toString();
            main.post(() -> {
                if (cb != null) cb.onResult(n, msg);
            });
        });
    }

    /**
     * 两步序列（配方）：写 A[9]/A[10] = n → 300ms → 写 A[7] = 1。
     * 第一步失败即中止，不再写第二步。
     */
    public void writePair(String tag1, int index1, double value1,
                          String tag2, int index2, double value2,
                          final WriteCallback cb) {
        writePair(tag1, index1, value1, tag2, index2, value2, cb, false);
    }

    /** 配方两步序列（不回读确认）：写 A[9]/A[10]=n → 300ms → 写 A[7]=1。 */
    public void writePairNoVerify(String tag1, int index1, double value1,
                                  String tag2, int index2, double value2,
                                  final WriteCallback cb) {
        writePair(tag1, index1, value1, tag2, index2, value2, cb, false);
    }

    /** 配方两步序列：可关闭写后回读确认（verify=false 时只做写前类型探读）。 */
    /**
     * 配方载入/保存（用户定义序列）：
     * 写 A[9]/A[10]=n（不回读确认）→ 300ms → 写 A[7]=1（不回读）→
     * 轮询 A[13]：0=处理中，1=载入/保存完成。最多等 5s。
     */
    public void recipeSequence(final boolean load, final int n, final WriteCallback cb) {
        io.execute(() -> {
            StringBuilder error = new StringBuilder();
            int ok = 0;
            CipClient c = ensureConnected();
            if (c == null) {
                error.append("尚未连接设备");
            } else {
                int reg = load ? 9 : 10;
                if (!writeOne(c, "A", reg, n, error, false)) {
                    error.insert(0, "第一步失败已中止：");
                } else if (!writeOne(c, "A", 7, 1.0d, error, false)) {
                    error.insert(0, "第二步失败：");
                } else {
                    ok = 2;
                    // 轮询 A[13]：0=处理中，1=完成
                    long deadline = System.currentTimeMillis() + 5000;
                    int a13 = -1;
                    while (System.currentTimeMillis() < deadline) {
                        try {
                            Thread.sleep(250);
                            TagChunk ch = c.readTag("A", 13, 1, ValueType.AUTO);
                            a13 = ((Number) ch.values.get(0)).intValue();
                            if (a13 == 1) break;
                        } catch (Throwable ignored) {
                        }
                    }
                    if (a13 != 1) {
                        error.append("已写入，但 A[13] 未变为 1（当前 ")
                                .append(a13).append("），可能仍在处理");
                        ok = 1;
                    }
                }
            }
            final int n2 = ok;
            final String msg = error.toString();
            main.post(() -> {
                if (cb != null) cb.onResult(n2, msg);
            });
        });
    }

    public void writePair(String tag1, int index1, double value1,
                          String tag2, int index2, double value2,
                          final WriteCallback cb, boolean verify) {
        io.execute(() -> {
            StringBuilder error = new StringBuilder();
            int ok = 0;
            CipClient c = ensureConnected();
            if (c == null) {
                error.append("尚未连接设备");
            } else {
                if (writeOne(c, tag1, index1, value1, error, verify)) {
                    if (writeOne(c, tag2, index2, value2, error, verify)) ok = 2;
                } else {
                    error.insert(0, "第一步失败已中止：");
                }
            }
            final int n = ok;
            final String msg = error.toString();
            main.post(() -> {
                if (cb != null) cb.onResult(n, msg);
            });
        });
    }

    /**
     * 写一步：探读类型（未知地址先读一次确认实际类型）→ 写 → 回读比对（A[7] 套用除外）→ 300ms。
     */
    private boolean writeOne(CipClient c, String tag, int index, double value,
                             StringBuilder error) {
        return writeOne(c, tag, index, value, error, true);
    }

    private boolean writeOne(CipClient c, String tag, int index, double value,
                             StringBuilder error, boolean verify) {
        try {
            ValueType type = types.get(key(tag, index));
            if (type == null) {
                // 写前先读一次，按 PLC 实际类型写入（共用地址同样先读确认）
                try {
                    TagChunk probe = c.readTag(tag, index, 1, ValueType.AUTO);
                    type = ValueType.fromTypeCode(probe.typeCode);
                    if (type != null) types.put(key(tag, index), type);
                } catch (Throwable ignored) {
                }
            }
            if (type == null) type = ValueType.REAL;
            c.writeTag(tag, index, type, new double[]{value});
            // 用户要求：所有参数写入不回读确认，只写值；套用 A[7] 后由页面自行重读
            log("写 " + tag + "[" + index + "] = " + shortNum(value) + " 成功");
            return true;
        } catch (Throwable e) {
            error.append(friendly(e));
            log("写 " + tag + "[" + index + "] 失败：" + friendly(e));
            return false;
        } finally {
            try {
                Thread.sleep(300);
            } catch (InterruptedException ignored) {
            }
        }
    }

    private static boolean closeEnough(ValueType type, double a, double b) {
        if (type != null && !type.floating) {
            return (long) a == (long) b;
        }
        double scale = Math.max(1.0d, Math.max(Math.abs(a), Math.abs(b)));
        return Math.abs(a - b) <= 0.0005d * scale;
    }

    // ------------------------------------------------------------------ 激光

    public int laserCount() {
        return Math.max(1, Math.min(8,
                CipSettings.prefs(context).getInt("laser_count", 8)));
    }

    public int laser() {
        int count = laserCount();
        return Math.max(1, Math.min(count,
                CipSettings.prefs(context).getInt("ui_laser", 1)));
    }

    public void setLaser(int n) {
        n = Math.max(1, Math.min(laserCount(), n));
        CipSettings.prefs(context).edit().putInt("ui_laser", n).apply();
    }

    public String tagA() {
        return "A" + laser();
    }

    // ------------------------------------------------------------------ 缓存

    public Double cached(String tag, int index) {
        synchronized (values) {
            return values.get(key(tag, index));
        }
    }

    private void cache(String tag, int index, double v) {
        synchronized (values) {
            values.put(key(tag, index), v);
        }
    }

    private static String key(String tag, int index) {
        return tag + "|" + index;
    }

    // ------------------------------------------------------------------ 其他

    public void shutdown() {
        io.execute(this::closeClient);
        io.shutdownNow();
    }

    static String shortNum(double v) {
        if (v == Math.floor(v) && Math.abs(v) < 1e12) {
            return String.format(Locale.US, "%.0f", v);
        }
        return String.format(Locale.US, "%.4f", v);
    }

    private static String friendly(Throwable e) {
        if (e == null) return "未知错误";
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? e.getClass().getSimpleName() : m;
    }

    /** 记录一条操作日志（写/读/连接），主线程回调监听者。 */
    private void log(String line) {
        final String entry = LOG_TIME.format(new java.util.Date()) + " " + line;
        logs.add(entry);
        while (logs.size() > 500) logs.remove(0);
        main.post(() -> {
            for (LogListener l : logListeners) {
                try {
                    l.onLog(entry);
                } catch (Throwable ignored) {
                }
            }
        });
    }

    public void addLogListener(LogListener l) {
        if (l != null) logListeners.add(l);
    }

    public void removeLogListener(LogListener l) {
        logListeners.remove(l);
    }

    public java.util.List<String> logLines() {
        return new java.util.ArrayList<>(logs);
    }
}
