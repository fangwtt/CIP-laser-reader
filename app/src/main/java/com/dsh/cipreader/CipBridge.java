package com.dsh.cipreader;

import android.content.Context;
import android.webkit.JavascriptInterface;

import com.dsh.cip.CipClient;
import com.dsh.cip.CipException;
import com.dsh.cip.TagChunk;
import com.dsh.cip.ValueType;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** JS 桥：Web UI 通过 window.CipNative 调用 CIP 读写（同步阻塞式，最长 8s）。 */
public final class CipBridge {
    private final Context context;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Map<String, ValueType> knownTypes = new HashMap<>();
    private CipClient client;
    private volatile String lastError = "";

    public CipBridge(Context context) {
        this.context = context.getApplicationContext();
    }

    @JavascriptInterface
    public String connect(String host, String port, String mode) {
        return run(() -> {
            closeQuiet();
            int p;
            try {
                p = Integer.parseInt(port.trim());
            } catch (NumberFormatException e) {
                return "err:端口无效";
            }
            boolean connected = "connected".equals(mode);
            try {
                client = new CipClient(host.trim(), p, 8000, connected);
                client.connect();
                CipSettings.save(context, host.trim(), p, connected);
                return "ok";
            } catch (Throwable e) {
                closeQuiet();
                return "err:" + friendly(e);
            }
        });
    }

    @JavascriptInterface
    public String disconnect() {
        return run(() -> {
            closeQuiet();
            return "ok";
        });
    }

    @JavascriptInterface
    public String readTag(String tag, int index, int count) {
        return run(() -> {
            CipClient c = ensure();
            if (c == null) return errJson("未连接设备");
            try {
                TagChunk chunk = c.readTag(tag, index, Math.max(1, Math.min(64, count)),
                        ValueType.AUTO);
                JSONObject out = new JSONObject();
                out.put("ok", true);
                out.put("typeCode", chunk.typeCode);
                out.put("typeName", chunk.typeName);
                JSONArray values = new JSONArray();
                for (Object v : chunk.values) {
                    values.put(((Number) v).doubleValue());
                }
                out.put("values", values);
                knownTypes.put(tag + "#" + index, ValueType.fromTypeCode(chunk.typeCode));
                return out.toString();
            } catch (Throwable e) {
                return errJson(friendly(e));
            }
        });
    }

    @JavascriptInterface
    public String writeTag(String tag, int index, String valuesJson) {
        return run(() -> {
            CipClient c = ensure();
            if (c == null) return errJson("未连接设备");
            try {
                JSONArray arr = new JSONArray(valuesJson);
                if (arr.length() == 0) return errJson("写入值为空");
                double[] values = new double[arr.length()];
                for (int i = 0; i < arr.length(); i++) values[i] = arr.getDouble(i);
                ValueType type = knownTypes.get(tag + "#" + index);
                if (type == null) {
                    // 写入前先读一次，按 PLC 实际类型写入
                    try {
                        TagChunk probe = c.readTag(tag, index, 1, ValueType.AUTO);
                        type = ValueType.fromTypeCode(probe.typeCode);
                        if (type != null) knownTypes.put(tag + "#" + index, type);
                    } catch (Throwable ignored) {
                    }
                }
                if (type == null) type = ValueType.REAL;
                c.writeTag(tag, index, type, values);
                return "ok";
            } catch (Throwable e) {
                return errJson(friendly(e));
            }
        });
    }

    @JavascriptInterface
    public String getCatalog() {
        return run(() -> {
            try {
                Catalog catalog = Catalog.get(context);
                JSONObject out = new JSONObject();
                JSONArray entries = new JSONArray();
                int laser = laserCount() > 0 ? 1 : 1;
                for (CatalogEntry entry : catalog.entries) {
                    JSONObject o = new JSONObject();
                    o.put("id", entry.id);
                    o.put("name", entry.name);
                    o.put("section", entry.section);
                    o.put("index", entry.index);
                    o.put("unit", entry.unit == null ? "" : entry.unit);
                    o.put("group", entry.group == null ? "" : entry.group);
                    o.put("subgroup", entry.subgroup);
                    o.put("slot", entry.slot);
                    o.put("tagBase", entry.tag(laser));
                    o.put("laserScoped", entry.isLaserScoped());
                    o.put("defined", entry.defined);
                    entries.put(o);
                }
                out.put("entries", entries);
                return out.toString();
            } catch (Throwable e) {
                return errJson(friendly(e));
            }
        });
    }

    @JavascriptInterface
    public String getSettings() {
        return run(() -> {
            try {
                JSONObject o = new JSONObject();
                o.put("host", CipSettings.host(context));
                o.put("port", CipSettings.port(context));
                o.put("mode", CipSettings.connectedMode(context) ? "connected" : "standard");
                o.put("laserCount", laserCount());
                o.put("laser", laser());
                return o.toString();
            } catch (Throwable e) {
                return errJson(friendly(e));
            }
        });
    }

    @JavascriptInterface
    public String saveSettings(String json) {
        return run(() -> {
            try {
                JSONObject o = new JSONObject(json);
                String host = o.optString("host", CipSettings.host(context));
                int port = o.optInt("port", CipSettings.port(context));
                boolean mode = "connected".equals(o.optString("mode",
                        CipSettings.connectedMode(context) ? "connected" : "standard"));
                CipSettings.save(context, host, port, mode);
                int count = o.optInt("laserCount", laserCount());
                count = Math.max(1, Math.min(8, count));
                CipSettings.prefs(context).edit().putInt("laser_count", count).apply();
                int laser = o.optInt("laser", laser());
                laser = Math.max(1, Math.min(count, laser));
                CipSettings.prefs(context).edit().putInt("ui_laser", laser).apply();
                return "ok";
            } catch (Throwable e) {
                return errJson(friendly(e));
            }
        });
    }

    @JavascriptInterface
    public void log(String message) {
        android.util.Log.i("CipBridge", message == null ? "" : message);
    }

    private int laserCount() {
        return Math.max(1, Math.min(8,
                CipSettings.prefs(context).getInt("laser_count", 8)));
    }

    private int laser() {
        int count = laserCount();
        return Math.max(1, Math.min(count,
                CipSettings.prefs(context).getInt("ui_laser", 1)));
    }

    private CipClient ensure() {
        if (client != null && client.isConnected()) return client;
        // 未连接时按保存的设置自动建连一次
        try {
            client = CipSettings.newClient(context);
            client.connect();
            return client;
        } catch (Throwable e) {
            closeQuiet();
            lastError = friendly(e);
            return null;
        }
    }

    public void shutdown() {
        closeQuiet();
        io.shutdownNow();
    }

    private void closeQuiet() {
        if (client != null) {
            try {
                client.close();
            } catch (Throwable ignored) {
            }
            client = null;
        }
    }

    private String run(final BridgeCall call) {
        final String[] result = new String[1];
        final CountDownLatch latch = new CountDownLatch(1);
        io.execute(() -> {
            try {
                result[0] = call.invoke();
            } catch (Throwable e) {
                result[0] = errJson(friendly(e));
            } finally {
                latch.countDown();
            }
        });
        try {
            if (!latch.await(8, TimeUnit.SECONDS)) {
                return errJson("操作超时");
            }
        } catch (InterruptedException e) {
            return errJson("操作被中断");
        }
        return result[0] == null ? errJson("无响应") : result[0];
    }

    private interface BridgeCall {
        String invoke() throws Exception;
    }

    private static String errJson(String message) {
        try {
            JSONObject o = new JSONObject();
            o.put("ok", false);
            o.put("error", message == null ? "未知错误" : message);
            return o.toString();
        } catch (JSONException e) {
            return "{\"ok\":false,\"error\":\"错误\"}";
        }
    }

    private static String friendly(Throwable e) {
        if (e == null) return "未知错误";
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? e.getClass().getSimpleName() : m;
    }
}
