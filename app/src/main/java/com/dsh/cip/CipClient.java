package com.dsh.cip;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * Small, dependency-free EtherNet/IP CIP client for reading tags over TCP/44818.
 *
 * It uses unconnected explicit messaging:
 *   RegisterSession (0x65) -> SendRRData (0x6F, CPF 0x00B2) -> CIP Read Tag (0x4C).
 *
 * Addresses such as A1[0] are encoded as a symbolic segment ("A1") followed by an
 * array-index segment. Reads are split into chunks so a 500-element tag does not
 * exceed the device's explicit-message size limit.
 */
public final class CipClient implements Closeable {

    private static final int CMD_REGISTER_SESSION = 0x0065;
    private static final int CMD_UNREGISTER_SESSION = 0x0066;
    private static final int CMD_SEND_RR_DATA = 0x006F;
    private static final int CMD_SEND_UNIT_DATA = 0x0070;

    private static final int ITEM_NULL_ADDRESS = 0x0000;
    private static final int ITEM_UNCONNECTED_DATA = 0x00B2;
    private static final int ITEM_CONNECTED_ADDRESS = 0x00A1;
    private static final int ITEM_CONNECTED_DATA = 0x00B1;

    private static final int SERVICE_READ_TAG = 0x4C;
    private static final int SERVICE_READ_TAG_REPLY = 0xCC;
    private static final int SERVICE_WRITE_TAG = 0x4D;
    private static final int SERVICE_WRITE_TAG_REPLY = 0xCD;
    private static final int SERVICE_FORWARD_OPEN = 0x54;
    private static final int SERVICE_LARGE_FORWARD_OPEN = 0x5B;

    private static final int MAX_ENCAPSULATION_LENGTH = 1024 * 1024;

    private final String host;
    private final int port;
    private final int timeoutMs;
    private final boolean connectedMode;

    private Socket socket;
    private DataInputStream in;
    private OutputStream out;
    private long sessionHandle;
    private long contextCounter;
    private boolean connected;
    private boolean connectionOpen;
    private long targetConnectionId;
    private int sequence;

    public CipClient(String host, int port, int timeoutMs) {
        this(host, port, timeoutMs, false);
    }

    public CipClient(String host, int port, int timeoutMs, boolean connectedMode) {
        this.host = host;
        this.port = port;
        this.timeoutMs = timeoutMs;
        this.connectedMode = connectedMode;
    }

    public synchronized boolean isConnected() {
        return connected && socket != null && socket.isConnected() && !socket.isClosed();
    }

    public boolean matches(String otherHost, int otherPort, boolean otherConnectedMode) {
        return host.equals(otherHost) && port == otherPort
                && connectedMode == otherConnectedMode;
    }

    public synchronized void connect() throws IOException {
        close();
        Socket s = new Socket();
        try {
            s.setTcpNoDelay(true);
            s.setKeepAlive(true);
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            s.setSoTimeout(timeoutMs);
            socket = s;
            in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
            out = new BufferedOutputStream(s.getOutputStream());
            registerSession();
            if (connectedMode) {
                try {
                    forwardOpen(true);
                } catch (CipException largeError) {
                    try {
                        forwardOpen(false);
                    } catch (CipException standardError) {
                        throw new CipException("连接型 Forward Open 失败："
                                + largeError.getMessage() + "；标准 Forward Open："
                                + standardError.getMessage());
                    }
                }
            }
            connected = true;
        } catch (IOException | RuntimeException e) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
            socket = null;
            in = null;
            out = null;
            sessionHandle = 0;
            connected = false;
            connectionOpen = false;
            targetConnectionId = 0;
            throw e;
        }
    }

    /**
     * Reads {@code count} consecutive elements starting at {@code index}.
     */
    public synchronized byte[] readTagPathRawRaw(byte[] cip) throws IOException {
        return exchange(cip, "读取");
    }

    public synchronized byte[] readTagPathRaw(byte[] path, int count) throws IOException {
        ByteArrayOutputStream cip = new ByteArrayOutputStream(4 + path.length + 2);
        cip.write(SERVICE_READ_TAG);
        cip.write(path.length / 2);
        cip.write(path, 0, path.length);
        cip.write(count & 0xFF);
        cip.write((count >>> 8) & 0xFF);
        return exchange(cip.toByteArray(), "读取");
    }

    public synchronized TagChunk readTag(String tag, int index, int count, ValueType requested)
            throws IOException {
        if (!isConnected()) {
            throw new CipException("尚未连接 PLC");
        }
        if (count <= 0 || count > 65535) {
            throw new CipException("读取数量超出范围: " + count);
        }
        if (index < 0 || index > 0xFFFF) {
            throw new CipException("数组索引超出范围: " + index);
        }

        byte[] path = buildTagPath(tag, index);
        ByteArrayOutputStream cip = new ByteArrayOutputStream(4 + path.length + 2);
        cip.write(SERVICE_READ_TAG);
        cip.write(path.length / 2);           // path size in 16-bit words
        cip.write(path, 0, path.length);
        cip.write(count & 0xFF);              // element count, little endian
        cip.write((count >>> 8) & 0xFF);

        byte[] reply = exchange(cip.toByteArray(), "读取");

        if (reply.length < 4) {
            throw new CipException("PLC 返回的 CIP 报文过短");
        }
        int service = reply[0] & 0xFF;
        if (service != SERVICE_READ_TAG_REPLY) {
            throw new CipException(String.format(Locale.US,
                    "CIP 服务响应异常：0x%02X（期望 0xCC）", service));
        }
        int general = reply[2] & 0xFF;
        int addSize = reply[3] & 0xFF;
        if (general != 0) {
            String extra = "";
            if (addSize >= 2 && reply.length >= 4 + addSize) {
                int add = (reply[4] & 0xFF) | ((reply[5] & 0xFF) << 8);
                extra = String.format(Locale.US, "（扩展状态 0x%04X）", add);
            }
            throw new CipException("读取 " + tag + "[" + index + "] 失败："
                    + statusText(general) + extra, general);
        }
        int dataStart = 4 + addSize;
        if (dataStart + 2 > reply.length) {
            throw new CipException("PLC 返回的 Read Tag 数据不完整");
        }
        int typeCode = u16(reply, dataStart);
        int dataLen = reply.length - dataStart - 2;
        TypeMeta actual = typeMeta(typeCode);

        int width;
        boolean floating;
        boolean unsigned;
        String typeName;
        if (requested == ValueType.AUTO) {
            if (actual == null) {
                throw new CipException(String.format(Locale.US,
                        "PLC 返回未知数据类型 0x%04X，请手动选择数据类型", typeCode));
            }
            width = actual.width;
            floating = actual.floating;
            unsigned = actual.unsigned;
            typeName = ValueType.typeName(typeCode);
        } else {
            width = requested.width;
            floating = requested.floating;
            unsigned = requested.unsigned;
            typeName = requested.label;
            if (actual != null && actual.width != width) {
                throw new CipException("PLC 返回的数据类型是 " + ValueType.typeName(typeCode)
                        + "（" + actual.width + " 字节），与所选 " + requested.label
                        + "（" + width + " 字节）不一致；建议选择「自动识别」");
            }
        }

        int expected = count * width;
        if (dataLen < expected) {
            throw new CipException("返回数据长度不足：需要 " + expected + " 字节，实际 "
                    + dataLen + " 字节");
        }
        byte[] raw = Arrays.copyOfRange(reply, dataStart + 2, dataStart + 2 + expected);

        List<Object> values = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int off = i * width;
            if (floating) {
                if (width == 4) {
                    values.add(Float.intBitsToFloat((int) le32(reply, dataStart + 2 + off)));
                } else if (width == 8) {
                    values.add(Double.longBitsToDouble(le64(reply, dataStart + 2 + off)));
                } else {
                    throw new CipException("不支持的浮点宽度: " + width);
                }
            } else {
                switch (width) {
                    case 1:
                        values.add(unsigned
                                ? (long) (reply[dataStart + 2 + off] & 0xFF)
                                : (long) reply[dataStart + 2 + off]);
                        break;
                    case 2:
                        values.add(unsigned
                                ? (long) u16(reply, dataStart + 2 + off)
                                : (long) (short) u16(reply, dataStart + 2 + off));
                        break;
                    case 4:
                        values.add(unsigned
                                ? le32(reply, dataStart + 2 + off)
                                : (long) (int) le32(reply, dataStart + 2 + off));
                        break;
                    case 8:
                        values.add(le64(reply, dataStart + 2 + off));
                        break;
                    default:
                        throw new CipException("不支持的数据宽度: " + width);
                }
            }
        }
        if (requested == ValueType.AUTO && actual != null && width == 4) {
            if (!plausible(values, floating)) {
                ValueType[] alternatives = floating
                        ? new ValueType[]{ValueType.DINT, ValueType.UDINT}
                        : new ValueType[]{ValueType.REAL, ValueType.DINT, ValueType.UDINT};
                for (ValueType alt : alternatives) {
                    List<Object> altValues = decode4(raw, alt, count);
                    if (plausible(altValues, alt.floating)) {
                        values = altValues;
                        typeCode = alt.cipCode();
                        typeName = alt.label;
                        floating = alt.floating;
                        unsigned = alt.unsigned;
                        break;
                    }
                }
            }
        }
        return new TagChunk(index, typeCode, typeName, floating, unsigned, width, values, raw);
    }

    private static List<Object> decode4(byte[] raw, ValueType type, int count) {
        List<Object> out = new java.util.ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int off = i * 4;
            if (off + 4 > raw.length) break;
            long bits = le32(raw, off);
            if (type.floating) {
                out.add(Float.intBitsToFloat((int) bits));
            } else if (type.unsigned) {
                out.add(bits);
            } else {
                out.add((long) (int) bits);
            }
        }
        return out;
    }

    private static boolean plausible(List<Object> values, boolean floating) {
        for (Object v : values) {
            double d = ((Number) v).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) return false;
            if (floating) {
                if (Math.abs(d) > 1e9) return false;
                if (d != 0.0 && Math.abs(d) < 1e-30) return false;
            } else {
                if (Math.abs(d) > 1e9) return false;
            }
        }
        return true;
    }

    /**
     * Writes one or more consecutive elements using the selected CIP type.
     * The catalog's default write type is REAL (0x00CA).
     */
    public synchronized void writeTag(String tag, int index, ValueType type, double[] values)
            throws IOException {
        if (!isConnected()) {
            throw new CipException("尚未连接 PLC");
        }
        if (type == null || type == ValueType.AUTO) {
            type = ValueType.REAL;
        }
        if (values == null || values.length == 0 || values.length > 65535) {
            throw new CipException("写入数量无效");
        }
        if (index < 0 || index > 0xFFFF) {
            throw new CipException("数组索引超出范围: " + index);
        }
        int width = type.width;
        int count = values.length;
        if (width <= 0) {
            throw new CipException("不支持的写入类型: " + type);
        }
        if (count * width > 500) {
            throw new CipException("一次写入数据不能超过 500 字节");
        }

        byte[] path = buildTagPath(tag, index);
        ByteArrayOutputStream cip = new ByteArrayOutputStream(8 + path.length + count * width);
        cip.write(SERVICE_WRITE_TAG);
        cip.write(path.length / 2);
        cip.write(path, 0, path.length);
        writeLe16(cip, type.cipCode());
        writeLe16(cip, count);
        for (double value : values) {
            encodeValue(cip, type, value);
        }

        byte[] reply = exchange(cip.toByteArray(), "写入");
        if (reply.length < 4) {
            throw new CipException("PLC 返回的写入响应过短");
        }
        int service = reply[0] & 0xFF;
        if (service != SERVICE_WRITE_TAG_REPLY) {
            throw new CipException(String.format(Locale.US,
                    "CIP 写入响应异常：0x%02X（期望 0xCD）", service));
        }
        int general = reply[2] & 0xFF;
        int addSize = reply[3] & 0xFF;
        if (general != 0) {
            String extra = "";
            if (addSize >= 2 && reply.length >= 4 + addSize) {
                int add = (reply[4] & 0xFF) | ((reply[5] & 0xFF) << 8);
                extra = String.format(Locale.US, "（扩展状态 0x%04X）", add);
            }
            throw new CipException("写入 " + tag + "[" + index + "] 失败："
                    + statusText(general) + extra, general);
        }
    }

    public synchronized byte[] rawExchange(byte[] cip) throws IOException {
        return exchange(cip, "探测");
    }

    private byte[] exchange(byte[] cip, String action) throws IOException {
        try {
            return connectedMode ? sendUnitData(cip) : sendRRData(cip);
        } catch (CipException e) {
            throw e;
        } catch (EOFException e) {
            connected = false;
            throw new CipException("PLC 关闭了连接，请检查 IP、端口和设备会话数", e);
        } catch (IOException e) {
            connected = false;
            throw new CipException(action + "超时或网络中断：" + safeMessage(e), e);
        }
    }

    private static void encodeValue(ByteArrayOutputStream out, ValueType type, double value)
            throws CipException {
        long bits = 0;
        if (type.floating) {
            if (type.width == 4) {
                bits = Float.floatToIntBits((float) value) & 0xFFFFFFFFL;
            } else if (type.width == 8) {
                bits = Double.doubleToLongBits(value);
            } else {
                throw new CipException("不支持的浮点写入宽度: " + type.width);
            }
        } else if (type == ValueType.BOOL) {
            if (value != 0.0d && value != 1.0d) {
                throw new CipException("BOOL 只能写入 0 或 1");
            }
            bits = value != 0.0d ? 1 : 0;
        } else {
            if (value != Math.floor(value)) {
                throw new CipException("整数类型不能写入小数: " + value);
            }
            long v = (long) value;
            if (type.unsigned) {
                if (v < 0) throw new CipException("无符号类型不能写入负数");
                if (type.width < 8) {
                    long max = (1L << (type.width * 8)) - 1;
                    if (v > max) throw new CipException("数值超出类型范围: " + value);
                }
            } else if (type.width < 8) {
                long min = -(1L << (type.width * 8 - 1));
                long max = (1L << (type.width * 8 - 1)) - 1;
                if (v < min || v > max) throw new CipException("数值超出类型范围: " + value);
            }
            bits = v;
        }
        for (int i = 0; i < type.width; i++) {
            out.write((int) ((bits >>> (8 * i)) & 0xFF));
        }
    }

    private void registerSession() throws IOException {
        byte[] payload = new byte[]{1, 0, 0, 0};
        EncapResponse response = sendCommand(CMD_REGISTER_SESSION, payload, 0);
        sessionHandle = response.session;
        if (sessionHandle == 0) {
            throw new CipException("PLC 未分配 CIP 会话（RegisterSession 返回 0）");
        }
    }

    private byte[] sendRRData(byte[] cip) throws IOException {
        ByteArrayOutputStream payload = new ByteArrayOutputStream(16 + cip.length);
        writeLe32(payload, 0);                 // interface handle
        writeLe16(payload, 0);                 // timeout
        writeLe16(payload, 2);                 // item count
        writeLe16(payload, ITEM_NULL_ADDRESS); // null address item
        writeLe16(payload, 0);
        writeLe16(payload, ITEM_UNCONNECTED_DATA);
        writeLe16(payload, cip.length);
        payload.write(cip);
        if ((cip.length & 1) == 1) payload.write(0); // word alignment

        EncapResponse response = sendCommand(CMD_SEND_RR_DATA, payload.toByteArray(), sessionHandle);
        return extractCpfItem(response.payload, ITEM_UNCONNECTED_DATA, "SendRRData");
    }

    private byte[] sendUnitData(byte[] cip) throws IOException {
        if (!connectionOpen || targetConnectionId == 0) {
            throw new CipException("CIP 连接尚未建立");
        }
        int seq = sequence++ & 0xFFFF;
        ByteArrayOutputStream payload = new ByteArrayOutputStream(24 + cip.length);
        writeLe32(payload, 0);                 // interface handle
        writeLe16(payload, 0);                 // timeout
        writeLe16(payload, 2);                 // item count
        writeLe16(payload, ITEM_CONNECTED_ADDRESS);
        writeLe16(payload, 4);
        writeLe32(payload, targetConnectionId); // target's O->T connection ID
        writeLe16(payload, ITEM_CONNECTED_DATA);
        writeLe16(payload, 2 + cip.length);
        writeLe16(payload, seq);
        payload.write(cip);
        if (((2 + cip.length) & 1) == 1) payload.write(0);

        EncapResponse response = sendCommand(CMD_SEND_UNIT_DATA, payload.toByteArray(), sessionHandle);
        byte[] data = extractCpfItem(response.payload, ITEM_CONNECTED_DATA, "SendUnitData");
        if (data.length < 2) {
            throw new CipException("SendUnitData 响应过短");
        }
        return Arrays.copyOfRange(data, 2, data.length);
    }

    /**
     * Opens a class-3 explicit-messaging connection. Large Forward Open is tried first,
     * then the standard 16-bit variant for older devices.
     */
    private void forwardOpen(boolean large) throws IOException {
        byte[] request = buildForwardOpen(large);
        byte[] reply = sendRRData(request);
        if (reply.length < 4) {
            throw new CipException("Forward Open 响应过短");
        }
        int service = reply[0] & 0xFF;
        if (service != 0xD4 && service != 0xDB) {
            throw new CipException(String.format(Locale.US,
                    "Forward Open 响应服务异常：0x%02X", service));
        }
        int general = reply[2] & 0xFF;
        int addSize = reply[3] & 0xFF;
        if (general != 0) {
            String extra = "";
            if (addSize >= 2 && reply.length >= 4 + addSize) {
                int add = (reply[4] & 0xFF) | ((reply[5] & 0xFF) << 8);
                extra = String.format(Locale.US, "（扩展状态 0x%04X）", add);
            }
            throw new CipException("Forward Open 失败：" + statusText(general) + extra, general);
        }
        int dataStart = 4 + addSize;
        if (dataStart + 4 > reply.length) {
            throw new CipException("Forward Open 响应缺少连接 ID");
        }
        targetConnectionId = le32(reply, dataStart);
        if (targetConnectionId == 0) {
            throw new CipException("Forward Open 成功但 PLC 返回的连接 ID 为 0");
        }
        connectionOpen = true;
        sequence = 0;
    }

    private byte[] buildForwardOpen(boolean large) {
        ByteArrayOutputStream req = new ByteArrayOutputStream(64);
        req.write(large ? SERVICE_LARGE_FORWARD_OPEN : SERVICE_FORWARD_OPEN);
        req.write(0x02); // path size in words
        req.write(0x20); // class 0x06 (Connection Manager)
        req.write(0x06);
        req.write(0x24); // instance 0x01
        req.write(0x01);

        req.write(0x0A); // priority
        req.write(0x05); // timeout ticks
        writeLe32(req, 0);           // O->T connection ID (assigned by target)
        writeLe32(req, 0x00000001L); // T->O connection ID (assigned by us)
        writeLe16(req, 0x0001);      // connection serial number
        writeLe16(req, 0x1234);      // originator vendor ID
        writeLe32(req, 0x00000001L); // originator serial number
        req.write(0x07);             // timeout multiplier
        req.write(0);
        req.write(0);
        req.write(0);

        byte[] rpi = new byte[]{0x40, 0x42, 0x0F, 0x00}; // 1,000,000 us
        req.write(rpi, 0, rpi.length);
        if (large) {
            writeLe32(req, 0x42000000L | 500); // 500-byte connection
        } else {
            writeLe16(req, 0x4200 | 500);
        }
        req.write(rpi, 0, rpi.length);
        if (large) {
            writeLe32(req, 0x42000000L | 500);
        } else {
            writeLe16(req, 0x4200 | 500);
        }
        req.write(0xA3); // class 3, explicit messaging
        // Connection path: Message Router, class 0x06 instance 0x01.
        req.write(0x02); // path size in words
        req.write(0x20);
        req.write(0x06);
        req.write(0x24);
        req.write(0x01);
        return req.toByteArray();
    }

    private byte[] extractCpfItem(byte[] payload, int wantedType, String name)
            throws CipException {
        if (payload.length < 8) {
            throw new CipException(name + " 响应过短");
        }
        int itemCount = u16(payload, 6);
        int off = 8;
        for (int i = 0; i < itemCount; i++) {
            if (off + 4 > payload.length) {
                throw new CipException(name + " 的 CPF 项目不完整");
            }
            int type = u16(payload, off);
            int len = u16(payload, off + 2);
            off += 4;
            if (off + len > payload.length) {
                throw new CipException(name + " 的 CPF 数据长度越界");
            }
            if (type == wantedType) {
                return Arrays.copyOfRange(payload, off, off + len);
            }
            off += len;
            if ((len & 1) == 1) off++; // item padding
        }
        throw new CipException(name + " 响应中没有所需的数据项");
    }

    private EncapResponse sendCommand(int command, byte[] payload, long session) throws IOException {
        if (out == null || in == null) {
            throw new CipException("TCP 连接未建立");
        }
        contextCounter++;
        byte[] header = new byte[24];
        putLe16(header, 0, command);
        putLe16(header, 2, payload.length);
        putLe32(header, 4, session);
        putLe32(header, 8, 0);
        for (int i = 0; i < 8; i++) {
            header[12 + i] = (byte) (contextCounter >>> (8 * i));
        }
        putLe32(header, 20, 0);

        out.write(header);
        out.write(payload);
        out.flush();

        byte[] replyHeader = new byte[24];
        in.readFully(replyHeader);
        int replyCommand = u16(replyHeader, 0);
        int length = u16(replyHeader, 2);
        if (length > MAX_ENCAPSULATION_LENGTH) {
            throw new CipException("PLC 返回报文过大: " + length);
        }
        byte[] replyPayload = new byte[length];
        in.readFully(replyPayload);

        int status = (int) le32(replyHeader, 8);
        if (replyCommand != command) {
            throw new CipException(String.format(Locale.US,
                    "封装协议响应异常：命令 0x%04X（期望 0x%04X）", replyCommand, command));
        }
        if (status != 0) {
            throw new CipException("EtherNet/IP 封装错误：" + encapStatusText(status)
                    + String.format(Locale.US, "（0x%X）", status));
        }
        long replySession = le32(replyHeader, 4);
        return new EncapResponse(replySession, replyPayload);
    }

    private static byte[] buildTagPath(String tag, int index) throws CipException {
        String base = tag == null ? "" : tag.trim();
        int bracket = base.indexOf('[');
        if (bracket >= 0) {
            if (!base.endsWith("]")) {
                throw new CipException("标签格式错误，应类似 A1 或 A1[0]");
            }
            base = base.substring(0, bracket);
        }
        if (base.isEmpty()) {
            throw new CipException("标签名不能为空");
        }
        byte[] name = base.getBytes(StandardCharsets.UTF_8);
        if (name.length > 255) {
            throw new CipException("标签名过长（最多 255 字节）");
        }
        ByteArrayOutputStream path = new ByteArrayOutputStream(name.length + 8);
        path.write(0x91);          // symbolic segment
        path.write(name.length);
        path.write(name, 0, name.length);
        if ((name.length & 1) == 1) path.write(0);

        if (index <= 0xFFFF) {
            // 本设备（激光控制器）的数组索引段不是标准 CIP 布局：
            // 0x29 后先跟一个 0x00 填充字节，再跟 16 位小端索引。
            path.write(0x29);
            path.write(0x00);
            path.write(index & 0xFF);
            path.write((index >>> 8) & 0xFF);
        } else {
            path.write(0x2A);
            path.write(0x00);
            path.write(index & 0xFF);
            path.write((index >>> 8) & 0xFF);
            path.write((index >>> 16) & 0xFF);
            path.write((index >>> 24) & 0xFF);
        }
        return path.toByteArray();
    }

    private static TypeMeta typeMeta(int code) {
        switch (code) {
            case 0x00C1: return new TypeMeta(1, false, true);  // BOOL (byte per element)
            case 0x00C2: return new TypeMeta(1, false, false); // SINT
            case 0x00C3: return new TypeMeta(2, false, false); // INT
            case 0x00C4: return new TypeMeta(4, false, false); // DINT
            case 0x00C5: return new TypeMeta(8, false, false); // LINT
            case 0x00C6: return new TypeMeta(1, false, true);  // USINT
            case 0x00C7: return new TypeMeta(2, false, true);  // UINT
            case 0x00C8: return new TypeMeta(4, false, true);  // UDINT
            case 0x00C9: return new TypeMeta(8, false, true);  // ULINT
            case 0x00CA: return new TypeMeta(4, true, false);  // REAL
            case 0x00CB: return new TypeMeta(8, true, false);  // LREAL
            case 0x00D1: return new TypeMeta(1, false, true);  // BYTE
            case 0x00D2: return new TypeMeta(2, false, true);  // WORD
            case 0x00D3: return new TypeMeta(4, false, true);  // DWORD
            case 0x00D4: return new TypeMeta(8, false, true);  // LWORD
            default: return null;
        }
    }

    private static String statusText(int status) {
        switch (status) {
            case 0x01: return "连接失败";
            case 0x02: return "资源不足";
            case 0x03: return "参数值无效";
            case 0x04: return "路径段错误（地址/标签名不正确）";
            case 0x05: return "路径目标未知（PLC 中找不到该标签）";
            case 0x06: return "路径长度不匹配";
            case 0x07: return "路径语法错误";
            case 0x08: return "设备不支持该服务";
            case 0x09: return "属性值无效";
            case 0x0A: return "状态冲突";
            case 0x0B: return "对象已存在";
            case 0x0C: return "对象不存在";
            case 0x0D: return "权限不足";
            case 0x0E: return "设备状态冲突";
            case 0x0F: return "响应数据过大";
            case 0x10: return "设备不支持";
            case 0x11: return "存储空间不足";
            case 0x13: return "数据不足";
            case 0x14: return "不支持该属性";
            case 0x15: return "数值超出范围";
            case 0x16: return "对象状态冲突";
            case 0x1E: return "嵌入式服务错误";
            case 0x1F: return "连接丢失";
            case 0xFF: return "一般错误";
            default: return String.format(Locale.US, "CIP 错误 0x%02X", status);
        }
    }

    private static String encapStatusText(int status) {
        switch (status) {
            case 0x01: return "无效命令";
            case 0x02: return "内存不足";
            case 0x03: return "数据格式错误";
            case 0x64: return "会话无效或已超时";
            case 0x65: return "报文长度无效";
            case 0x69: return "协议版本不支持";
            default: return "未知状态";
        }
    }

    private static String safeMessage(Throwable e) {
        String m = e.getMessage();
        if (m == null || m.trim().isEmpty()) return e.getClass().getSimpleName();
        return m;
    }

    @Override
    public synchronized void close() {
        if (socket != null && sessionHandle != 0 && out != null) {
            try {
                byte[] header = new byte[24];
                putLe16(header, 0, CMD_UNREGISTER_SESSION);
                putLe16(header, 2, 0);
                putLe32(header, 4, sessionHandle);
                out.write(header);
                out.flush();
            } catch (IOException ignored) {
            }
        }
        if (socket != null) {
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
        socket = null;
        in = null;
        out = null;
        sessionHandle = 0;
        connected = false;
        connectionOpen = false;
        targetConnectionId = 0;
        sequence = 0;
    }

    private static void writeLe16(ByteArrayOutputStream out, int v) {
        out.write(v & 0xFF);
        out.write((v >>> 8) & 0xFF);
    }

    private static void writeLe32(ByteArrayOutputStream out, long v) {
        out.write((int) (v & 0xFF));
        out.write((int) ((v >>> 8) & 0xFF));
        out.write((int) ((v >>> 16) & 0xFF));
        out.write((int) ((v >>> 24) & 0xFF));
    }

    private static void putLe16(byte[] b, int off, int v) {
        b[off] = (byte) (v & 0xFF);
        b[off + 1] = (byte) ((v >>> 8) & 0xFF);
    }

    private static void putLe32(byte[] b, int off, long v) {
        b[off] = (byte) (v & 0xFF);
        b[off + 1] = (byte) ((v >>> 8) & 0xFF);
        b[off + 2] = (byte) ((v >>> 16) & 0xFF);
        b[off + 3] = (byte) ((v >>> 24) & 0xFF);
    }

    private static int u16(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static long le32(byte[] b, int off) {
        return ((long) (b[off] & 0xFF))
                | ((long) (b[off + 1] & 0xFF) << 8)
                | ((long) (b[off + 2] & 0xFF) << 16)
                | ((long) (b[off + 3] & 0xFF) << 24);
    }

    private static long le64(byte[] b, int off) {
        return le32(b, off) | (le32(b, off + 4) << 32);
    }

    private static final class EncapResponse {
        final long session;
        final byte[] payload;

        EncapResponse(long session, byte[] payload) {
            this.session = session;
            this.payload = payload;
        }
    }

    private static final class TypeMeta {
        final int width;
        final boolean floating;
        final boolean unsigned;

        TypeMeta(int width, boolean floating, boolean unsigned) {
            this.width = width;
            this.floating = floating;
            this.unsigned = unsigned;
        }
    }
}
