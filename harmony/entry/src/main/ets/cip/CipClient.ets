import { CipSocket } from './CipSocket';
import { CipException, CipIoException, CipEofException, safeMessage } from './CipException';
import { TagChunk } from './TagChunk';
import { ValueType } from './ValueType';

/**
 * CipClient.java 的 ArkTS 逐字节复刻（协议层，勿改任何字节语义）：
 * 无连接显式报文 RegisterSession(0x65) -> SendRRData(0x6F, CPF 0x00B2) -> CIP Read/Write Tag；
 * 连接型另走 Forward Open（大 0x5B 优先，失败退标准 0x54）+ SendUnitData(0x70)。
 *
 * 设备特例（已对设备验证，严禁改动）：
 * buildTagPath 的数组索引段为 0x29 + 0x00 填充 + 16 位小端索引。
 *
 * 线程模型：ArkTS 单线程 + await；仅在 CipSession 的串行队列（io 任务）中访问。
 */

const CMD_REGISTER_SESSION = 0x0065;
const CMD_UNREGISTER_SESSION = 0x0066;
const CMD_SEND_RR_DATA = 0x006F;
const CMD_SEND_UNIT_DATA = 0x0070;

const ITEM_NULL_ADDRESS = 0x0000;
const ITEM_UNCONNECTED_DATA = 0x00B2;
const ITEM_CONNECTED_ADDRESS = 0x00A1;
const ITEM_CONNECTED_DATA = 0x00B1;

const SERVICE_READ_TAG = 0x4C;
const SERVICE_READ_TAG_REPLY = 0xCC;
const SERVICE_WRITE_TAG = 0x4D;
const SERVICE_WRITE_TAG_REPLY = 0xCD;
const SERVICE_FORWARD_OPEN = 0x54;
const SERVICE_LARGE_FORWARD_OPEN = 0x5B;

const MAX_ENCAPSULATION_LENGTH = 1024 * 1024;

/** 可增长的字节缓冲（替代 java.io.ByteArrayOutputStream）。 */
class CipBuf {
  private data: Uint8Array;
  private size: number = 0;

  constructor(initial: number = 32) {
    this.data = new Uint8Array(Math.max(1, initial));
  }

  writeByte(v: number): void {
    this.ensure(1);
    this.data[this.size++] = v & 0xFF;
  }

  writeLe16(v: number): void {
    this.ensure(2);
    this.data[this.size++] = v & 0xFF;
    this.data[this.size++] = (v >>> 8) & 0xFF;
  }

  writeLe32(v: number): void {
    this.ensure(4);
    this.data[this.size++] = v & 0xFF;
    this.data[this.size++] = (v >>> 8) & 0xFF;
    this.data[this.size++] = (v >>> 16) & 0xFF;
    this.data[this.size++] = (v >>> 24) & 0xFF;
  }

  writeF32(v: number): void {
    const ab = new ArrayBuffer(4);
    new DataView(ab).setFloat32(0, v, true);
    this.write(new Uint8Array(ab));
  }

  writeF64(v: number): void {
    const ab = new ArrayBuffer(8);
    new DataView(ab).setFloat64(0, v, true);
    this.write(new Uint8Array(ab));
  }

  write(bytes: Uint8Array): void {
    this.ensure(bytes.length);
    this.data.set(bytes, this.size);
    this.size += bytes.length;
  }

  toByteArray(): Uint8Array {
    return this.data.slice(0, this.size);
  }

  private ensure(n: number): void {
    if (this.size + n > this.data.length) {
      let cap = this.data.length * 2;
      while (cap < this.size + n) {
        cap *= 2;
      }
      const next = new Uint8Array(cap);
      next.set(this.data.subarray(0, this.size), 0);
      this.data = next;
    }
  }
}

class EncapResponse {
  readonly session: number;
  readonly payload: Uint8Array;

  constructor(session: number, payload: Uint8Array) {
    this.session = session;
    this.payload = payload;
  }
}

class TypeMeta {
  readonly width: number;
  readonly floating: boolean;
  readonly unsigned: boolean;

  constructor(width: number, floating: boolean, unsigned: boolean) {
    this.width = width;
    this.floating = floating;
    this.unsigned = unsigned;
  }
}

export class CipClient {
  private readonly host: string;
  private readonly port: number;
  private readonly timeoutMs: number;
  private readonly connectedMode: boolean;

  private socket: CipSocket | null = null;
  private sessionHandle: number = 0;
  private contextCounter: number = 0;
  private connected: boolean = false;
  private connectionOpen: boolean = false;
  private targetConnectionId: number = 0;
  private sequence: number = 0;

  constructor(host: string, port: number, timeoutMs: number, connectedMode: boolean) {
    this.host = host;
    this.port = port;
    this.timeoutMs = timeoutMs;
    this.connectedMode = connectedMode;
  }

  isConnected(): boolean {
    return this.connected &&
      this.socket !== null &&
      this.socket.isConnected() &&
      !this.socket.isClosed();
  }

  matches(otherHost: string, otherPort: number, otherConnectedMode: boolean): boolean {
    return this.host === otherHost && this.port === otherPort && this.connectedMode === otherConnectedMode;
  }

  async connect(): Promise<void> {
    this.close();
    const s = new CipSocket(this.host, this.port);
    try {
      await s.connect(this.timeoutMs);
      this.socket = s;
      await this.registerSession();
      if (this.connectedMode) {
        try {
          await this.forwardOpen(true);
        } catch (largeError) {
          try {
            await this.forwardOpen(false);
          } catch (standardError) {
            throw new CipException(
              '连接型 Forward Open 失败：' + safeMessage(largeError) +
              '；标准 Forward Open：' + safeMessage(standardError)
            );
          }
        }
      }
      this.connected = true;
    } catch (e) {
      try {
        s.close();
      } catch (e2) {
        // 忽略
      }
      this.socket = null;
      this.sessionHandle = 0;
      this.connected = false;
      this.connectionOpen = false;
      this.targetConnectionId = 0;
      throw e;
    }
  }

  /** 直接交换原始 CIP 报文（读取用）。 */
  async readTagPathRawRaw(cip: Uint8Array): Promise<Uint8Array> {
    return this.exchange(cip, '读取');
  }

  async readTagPathRaw(path: Uint8Array, count: number): Promise<Uint8Array> {
    const cip = new CipBuf(4 + path.length + 2);
    cip.writeByte(SERVICE_READ_TAG);
    cip.writeByte(path.length / 2);
    cip.write(path);
    cip.writeByte(count & 0xFF);
    cip.writeByte((count >>> 8) & 0xFF);
    return this.exchange(cip.toByteArray(), '读取');
  }

  /** 从 index 起读 count 个连续元素。 */
  async readTag(tag: string, index: number, count: number, requested: ValueType | null): Promise<TagChunk> {
    if (!this.isConnected()) {
      throw new CipException('尚未连接 PLC');
    }
    if (count <= 0 || count > 65535) {
      throw new CipException('读取数量超出范围: ' + count);
    }
    if (index < 0 || index > 0xFFFF) {
      throw new CipException('数组索引超出范围: ' + index);
    }

    const path = buildTagPath(tag, index);
    const cip = new CipBuf(4 + path.length + 2);
    cip.writeByte(SERVICE_READ_TAG);
    cip.writeByte(path.length / 2); // 路径长度按 16 位字计
    cip.write(path);
    cip.writeByte(count & 0xFF); // 元素个数，小端
    cip.writeByte((count >>> 8) & 0xFF);

    const reply = await this.exchange(cip.toByteArray(), '读取');

    if (reply.length < 4) {
      throw new CipException('PLC 返回的 CIP 报文过短');
    }
    const service = reply[0] & 0xFF;
    if (service !== SERVICE_READ_TAG_REPLY) {
      throw new CipException('CIP 服务响应异常：0x' + hex2(service) + '（期望 0xCC）');
    }
    const general = reply[2] & 0xFF;
    const addSize = reply[3] & 0xFF;
    if (general !== 0) {
      let extra = '';
      if (addSize >= 2 && reply.length >= 4 + addSize) {
        const add = (reply[4] & 0xFF) | ((reply[5] & 0xFF) << 8);
        extra = '（扩展状态 0x' + hex4(add) + '）';
      }
      throw new CipException(
        '读取 ' + tag + '[' + index + '] 失败：' + statusText(general) + extra, general
      );
    }
    const dataStart = 4 + addSize;
    if (dataStart + 2 > reply.length) {
      throw new CipException('PLC 返回的 Read Tag 数据不完整');
    }
    let typeCode = u16(reply, dataStart);
    const dataLen = reply.length - dataStart - 2;
    const actual = typeMeta(typeCode);

    let width: number;
    let floating: boolean;
    let unsigned: boolean;
    let typeName: string;
    if (requested === null || requested === ValueType.AUTO) {
      if (actual === null) {
        throw new CipException(
          'PLC 返回未知数据类型 0x' + hex4(typeCode) + '，请手动选择数据类型'
        );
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
      if (actual !== null && actual.width !== width) {
        throw new CipException(
          'PLC 返回的数据类型是 ' + ValueType.typeName(typeCode) +
          '（' + actual.width + ' 字节），与所选 ' + requested.label +
          '（' + width + ' 字节）不一致；建议选择「自动识别」'
        );
      }
    }

    const expected = count * width;
    if (dataLen < expected) {
      throw new CipException(
        '返回数据长度不足：需要 ' + expected + ' 字节，实际 ' + dataLen + ' 字节'
      );
    }
    const raw = reply.slice(dataStart + 2, dataStart + 2 + expected);

    const values: number[] = [];
    for (let i = 0; i < count; i++) {
      const off = i * width;
      if (floating) {
        if (width === 4) {
          values.push(f32At(reply, dataStart + 2 + off));
        } else if (width === 8) {
          values.push(f64At(reply, dataStart + 2 + off));
        } else {
          throw new CipException('不支持的浮点宽度: ' + width);
        }
      } else {
        if (width === 1) {
          values.push(unsigned ? (reply[dataStart + 2 + off] & 0xFF) : signed8(reply[dataStart + 2 + off]));
        } else if (width === 2) {
          const v = u16(reply, dataStart + 2 + off);
          values.push(unsigned ? v : signed16(v));
        } else if (width === 4) {
          const v = le32(reply, dataStart + 2 + off);
          values.push(unsigned ? v : signed32(v));
        } else if (width === 8) {
          values.push(le64(reply, dataStart + 2 + off));
        } else {
          throw new CipException('不支持的数据宽度: ' + width);
        }
      }
    }
    if (requested === ValueType.AUTO && actual !== null && width === 4) {
      if (!plausible(values, floating)) {
        const alternatives: ValueType[] = floating
          ? [ValueType.DINT, ValueType.UDINT]
          : [ValueType.REAL, ValueType.DINT, ValueType.UDINT];
        for (const alt of alternatives) {
          const altValues = decode4(raw, alt, count);
          if (plausible(altValues, alt.floating)) {
            values.splice(0, values.length);
            for (const av of altValues) {
              values.push(av);
            }
            typeCode = alt.code;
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

  /**
   * 用选定 CIP 类型写入一个或多个连续元素（目录默认写类型 REAL，0x00CA）。
   */
  async writeTag(tag: string, index: number, typeIn: ValueType | null, valuesIn: number[] | null): Promise<void> {
    if (!this.isConnected()) {
      throw new CipException('尚未连接 PLC');
    }
    let type = typeIn;
    if (type === null || type === ValueType.AUTO) {
      type = ValueType.REAL;
    }
    const values = valuesIn;
    if (values === null || values.length === 0 || values.length > 65535) {
      throw new CipException('写入数量无效');
    }
    if (index < 0 || index > 0xFFFF) {
      throw new CipException('数组索引超出范围: ' + index);
    }
    const width = type.width;
    const count = values.length;
    if (width <= 0) {
      throw new CipException('不支持的写入类型: ' + type.label);
    }
    if (count * width > 500) {
      throw new CipException('一次写入数据不能超过 500 字节');
    }

    const path = buildTagPath(tag, index);
    const cip = new CipBuf(8 + path.length + count * width);
    cip.writeByte(SERVICE_WRITE_TAG);
    cip.writeByte(path.length / 2);
    cip.write(path);
    cip.writeLe16(type.code);
    cip.writeLe16(count);
    for (const value of values) {
      encodeValue(cip, type, value);
    }

    const reply = await this.exchange(cip.toByteArray(), '写入');
    if (reply.length < 4) {
      throw new CipException('PLC 返回的写入响应过短');
    }
    const service = reply[0] & 0xFF;
    if (service !== SERVICE_WRITE_TAG_REPLY) {
      throw new CipException('CIP 写入响应异常：0x' + hex2(service) + '（期望 0xCD）');
    }
    const general = reply[2] & 0xFF;
    const addSize = reply[3] & 0xFF;
    if (general !== 0) {
      let extra = '';
      if (addSize >= 2 && reply.length >= 4 + addSize) {
        const add = (reply[4] & 0xFF) | ((reply[5] & 0xFF) << 8);
        extra = '（扩展状态 0x' + hex4(add) + '）';
      }
      throw new CipException(
        '写入 ' + tag + '[' + index + '] 失败：' + statusText(general) + extra, general
      );
    }
  }

  async rawExchange(cip: Uint8Array): Promise<Uint8Array> {
    return this.exchange(cip, '探测');
  }

  // ------------------------------------------------------------------ 内部

  private async exchange(cip: Uint8Array, action: string): Promise<Uint8Array> {
    try {
      return this.connectedMode ? await this.sendUnitData(cip) : await this.sendRRData(cip);
    } catch (e) {
      if (e instanceof CipIoException) {
        this.connected = false;
        if (e instanceof CipEofException) {
          throw new CipException('PLC 关闭了连接，请检查 IP、端口和设备会话数');
        }
        throw new CipException(action + ' 超时或网络中断：' + safeMessage(e));
      }
      throw e;
    }
  }

  private async registerSession(): Promise<void> {
    const payload = Uint8Array.from([1, 0, 0, 0]);
    const response = await this.sendCommand(CMD_REGISTER_SESSION, payload, 0);
    this.sessionHandle = response.session;
    if (this.sessionHandle === 0) {
      throw new CipException('PLC 未分配 CIP 会话（RegisterSession 返回 0）');
    }
  }

  private async sendRRData(cip: Uint8Array): Promise<Uint8Array> {
    const payload = new CipBuf(16 + cip.length);
    payload.writeLe32(0); // interface handle
    payload.writeLe16(0); // timeout
    payload.writeLe16(2); // item count
    payload.writeLe16(ITEM_NULL_ADDRESS); // null address item
    payload.writeLe16(0);
    payload.writeLe16(ITEM_UNCONNECTED_DATA);
    payload.writeLe16(cip.length);
    payload.write(cip);
    if ((cip.length & 1) === 1) {
      payload.writeByte(0); // 字对齐
    }

    const response = await this.sendCommand(CMD_SEND_RR_DATA, payload.toByteArray(), this.sessionHandle);
    return extractCpfItem(response.payload, ITEM_UNCONNECTED_DATA, 'SendRRData');
  }

  private async sendUnitData(cip: Uint8Array): Promise<Uint8Array> {
    if (!this.connectionOpen || this.targetConnectionId === 0) {
      throw new CipException('CIP 连接尚未建立');
    }
    const seq = this.sequence++ & 0xFFFF;
    const payload = new CipBuf(24 + cip.length);
    payload.writeLe32(0); // interface handle
    payload.writeLe16(0); // timeout
    payload.writeLe16(2); // item count
    payload.writeLe16(ITEM_CONNECTED_ADDRESS);
    payload.writeLe16(4);
    payload.writeLe32(this.targetConnectionId); // 目标 O->T 连接 ID
    payload.writeLe16(ITEM_CONNECTED_DATA);
    payload.writeLe16(2 + cip.length);
    payload.writeLe16(seq);
    payload.write(cip);
    if (((2 + cip.length) & 1) === 1) {
      payload.writeByte(0);
    }

    const response = await this.sendCommand(CMD_SEND_UNIT_DATA, payload.toByteArray(), this.sessionHandle);
    const data = extractCpfItem(response.payload, ITEM_CONNECTED_DATA, 'SendUnitData');
    if (data.length < 2) {
      throw new CipException('SendUnitData 响应过短');
    }
    return data.slice(2);
  }

  /** 打开 class-3 显式报文连接。先试 Large Forward Open，老设备退标准 16 位变体。 */
  private async forwardOpen(large: boolean): Promise<void> {
    const request = buildForwardOpen(large);
    const reply = await this.sendRRData(request);
    if (reply.length < 4) {
      throw new CipException('Forward Open 响应过短');
    }
    const service = reply[0] & 0xFF;
    if (service !== 0xD4 && service !== 0xDB) {
      throw new CipException('Forward Open 响应服务异常：0x' + hex2(service));
    }
    const general = reply[2] & 0xFF;
    const addSize = reply[3] & 0xFF;
    if (general !== 0) {
      let extra = '';
      if (addSize >= 2 && reply.length >= 4 + addSize) {
        const add = (reply[4] & 0xFF) | ((reply[5] & 0xFF) << 8);
        extra = '（扩展状态 0x' + hex4(add) + '）';
      }
      throw new CipException('Forward Open 失败：' + statusText(general) + extra, general);
    }
    const dataStart = 4 + addSize;
    if (dataStart + 4 > reply.length) {
      throw new CipException('Forward Open 响应缺少连接 ID');
    }
    this.targetConnectionId = le32(reply, dataStart);
    if (this.targetConnectionId === 0) {
      throw new CipException('Forward Open 成功但 PLC 返回的连接 ID 为 0');
    }
    this.connectionOpen = true;
    this.sequence = 0;
  }

  private async sendCommand(command: number, payload: Uint8Array, session: number): Promise<EncapResponse> {
    const s = this.socket;
    if (s === null) {
      throw new CipException('TCP 连接未建立');
    }
    this.contextCounter++;
    const header = new Uint8Array(24);
    putLe16(header, 0, command);
    putLe16(header, 2, payload.length);
    putLe32(header, 4, session);
    putLe32(header, 8, 0);
    for (let i = 0; i < 8; i++) {
      header[12 + i] = Math.floor(this.contextCounter / Math.pow(2, 8 * i)) & 0xFF;
    }
    putLe32(header, 20, 0);

    await s.write(header);
    await s.write(payload);
    s.flush();

    const replyHeader = new Uint8Array(24);
    await s.readFully(replyHeader, 0, 24);
    const replyCommand = u16(replyHeader, 0);
    const length = u16(replyHeader, 2);
    if (length > MAX_ENCAPSULATION_LENGTH) {
      throw new CipException('PLC 返回报文过大: ' + length);
    }
    const replyPayload = new Uint8Array(length);
    await s.readFully(replyPayload, 0, length);

    const status = signed32(le32(replyHeader, 8));
    if (replyCommand !== command) {
      throw new CipException(
        '封装协议响应异常：命令 0x' + hex4(replyCommand) + '（期望 0x' + hex4(command) + '）'
      );
    }
    if (status !== 0) {
      throw new CipException(
        'EtherNet/IP 封装错误：' + encapStatusText(status) +
        '（0x' + status.toString(16).toUpperCase() + '）'
      );
    }
    const replySession = le32(replyHeader, 4);
    return new EncapResponse(replySession, replyPayload);
  }

  close(): void {
    const s = this.socket;
    if (s !== null && this.sessionHandle !== 0) {
      try {
        const header = new Uint8Array(24);
        putLe16(header, 0, CMD_UNREGISTER_SESSION);
        putLe16(header, 2, 0);
        putLe32(header, 4, this.sessionHandle);
        s.write(header).catch((): void => {
        });
        s.flush();
      } catch (e) {
        // 忽略
      }
    }
    if (s !== null) {
      s.close();
    }
    this.socket = null;
    this.sessionHandle = 0;
    this.connected = false;
    this.connectionOpen = false;
    this.targetConnectionId = 0;
    this.sequence = 0;
  }
}

// ------------------------------------------------------------------ 顶层工具函数

/**
 * 构建标签路径。
 * 设备特例：0x91 符号段后，数组索引段为 0x29 + 0x00 填充 + 16 位小端索引
 * （标准 CIP 布局是 0x28 + 16 位；本设备需要 0x29 + 00，已对设备验证，勿改）。
 */
function buildTagPath(tagIn: string, index: number): Uint8Array {
  let base = tagIn.trim();
  const bracket = base.indexOf('[');
  if (bracket >= 0) {
    if (!base.endsWith(']')) {
      throw new CipException('标签格式错误，应类似 A1 或 A1[0]');
    }
    base = base.substring(0, bracket);
  }
  if (base.length === 0) {
    throw new CipException('标签名不能为空');
  }
  const name = strToUtf8(base);
  if (name.length > 255) {
    throw new CipException('标签名过长（最多 255 字节）');
  }
  const path = new CipBuf(name.length + 8);
  path.writeByte(0x91); // 符号段
  path.writeByte(name.length);
  path.write(name);
  if ((name.length & 1) === 1) {
    path.writeByte(0);
  }

  if (index <= 0xFFFF) {
    // 本设备（激光控制器）的数组索引段不是标准 CIP 布局：
    // 0x29 后先跟一个 0x00 填充字节，再跟 16 位小端索引。
    path.writeByte(0x29);
    path.writeByte(0x00);
    path.writeByte(index & 0xFF);
    path.writeByte((index >>> 8) & 0xFF);
  } else {
    path.writeByte(0x2A);
    path.writeByte(0x00);
    path.writeByte(index & 0xFF);
    path.writeByte((index >>> 8) & 0xFF);
    path.writeByte((index >>> 16) & 0xFF);
    path.writeByte((index >>> 24) & 0xFF);
  }
  return path.toByteArray();
}

function encodeValue(out: CipBuf, type: ValueType, value: number): void {
  let bits: number = 0;
  if (type.floating) {
    if (type.width === 4) {
      out.writeF32(value);
      return;
    } else if (type.width === 8) {
      out.writeF64(value);
      return;
    } else {
      throw new CipException('不支持的浮点写入宽度: ' + type.width);
    }
  }
  if (type === ValueType.BOOL) {
    if (value !== 0.0 && value !== 1.0) {
      throw new CipException('BOOL 只能写入 0 或 1');
    }
    bits = value !== 0.0 ? 1 : 0;
  } else {
    if (value !== Math.floor(value)) {
      throw new CipException('整数类型不能写入小数: ' + value);
    }
    const v = value;
    if (type.unsigned) {
      if (v < 0) {
        throw new CipException('无符号类型不能写入负数');
      }
      if (type.width < 8) {
        const max = Math.pow(2, type.width * 8) - 1;
        if (v > max) {
          throw new CipException('数值超出类型范围: ' + value);
        }
      }
    } else if (type.width < 8) {
      const min = -Math.pow(2, type.width * 8 - 1);
      const max = Math.pow(2, type.width * 8 - 1) - 1;
      if (v < min || v > max) {
        throw new CipException('数值超出类型范围: ' + value);
      }
    }
    bits = v;
  }
  for (let i = 0; i < type.width; i++) {
    out.writeByte(Math.floor(bits / Math.pow(2, 8 * i)) & 0xFF);
  }
}

function extractCpfItem(payload: Uint8Array, wantedType: number, name: string): Uint8Array {
  if (payload.length < 8) {
    throw new CipException(name + ' 响应过短');
  }
  const itemCount = u16(payload, 6);
  let off = 8;
  for (let i = 0; i < itemCount; i++) {
    if (off + 4 > payload.length) {
      throw new CipException(name + ' 的 CPF 项目不完整');
    }
    const type = u16(payload, off);
    const len = u16(payload, off + 2);
    off += 4;
    if (off + len > payload.length) {
      throw new CipException(name + ' 的 CPF 数据长度越界');
    }
    if (type === wantedType) {
      return payload.slice(off, off + len);
    }
    off += len;
    if ((len & 1) === 1) {
      off++; // 项目填充
    }
  }
  throw new CipException(name + ' 响应中没有所需的数据项');
}

function buildForwardOpen(large: boolean): Uint8Array {
  const req = new CipBuf(64);
  req.writeByte(large ? SERVICE_LARGE_FORWARD_OPEN : SERVICE_FORWARD_OPEN);
  req.writeByte(0x02); // 路径长度（字）
  req.writeByte(0x20); // class 0x06（Connection Manager）
  req.writeByte(0x06);
  req.writeByte(0x24); // instance 0x01
  req.writeByte(0x01);

  req.writeByte(0x0A); // priority
  req.writeByte(0x05); // timeout ticks
  req.writeLe32(0); // O->T 连接 ID（由目标分配）
  req.writeLe32(0x00000001); // T->O 连接 ID（本端分配）
  req.writeLe16(0x0001); // 连接序列号
  req.writeLe16(0x1234); // 发起方 vendor ID
  req.writeLe32(0x00000001); // 发起方序列号
  req.writeByte(0x07); // timeout multiplier
  req.writeByte(0);
  req.writeByte(0);
  req.writeByte(0);

  const rpi = Uint8Array.from([0x40, 0x42, 0x0F, 0x00]); // 1,000,000 us
  req.write(rpi);
  if (large) {
    req.writeLe32(0x42000000 | 500); // 500 字节连接
  } else {
    req.writeLe16(0x4200 | 500);
  }
  req.write(rpi);
  if (large) {
    req.writeLe32(0x42000000 | 500);
  } else {
    req.writeLe16(0x4200 | 500);
  }
  req.writeByte(0xA3); // class 3，显式报文
  // 连接路径：Message Router，class 0x06 instance 0x01。
  req.writeByte(0x02); // 路径长度（字）
  req.writeByte(0x20);
  req.writeByte(0x06);
  req.writeByte(0x24);
  req.writeByte(0x01);
  return req.toByteArray();
}

function typeMeta(code: number): TypeMeta | null {
  switch (code) {
    case 0x00C1:
      return new TypeMeta(1, false, true); // BOOL（每元素一字节）
    case 0x00C2:
      return new TypeMeta(1, false, false); // SINT
    case 0x00C3:
      return new TypeMeta(2, false, false); // INT
    case 0x00C4:
      return new TypeMeta(4, false, false); // DINT
    case 0x00C5:
      return new TypeMeta(8, false, false); // LINT
    case 0x00C6:
      return new TypeMeta(1, false, true); // USINT
    case 0x00C7:
      return new TypeMeta(2, false, true); // UINT
    case 0x00C8:
      return new TypeMeta(4, false, true); // UDINT
    case 0x00C9:
      return new TypeMeta(8, false, true); // ULINT
    case 0x00CA:
      return new TypeMeta(4, true, false); // REAL
    case 0x00CB:
      return new TypeMeta(8, true, false); // LREAL
    case 0x00D1:
      return new TypeMeta(1, false, true); // BYTE
    case 0x00D2:
      return new TypeMeta(2, false, true); // WORD
    case 0x00D3:
      return new TypeMeta(4, false, true); // DWORD
    case 0x00D4:
      return new TypeMeta(8, false, true); // LWORD
    default:
      return null;
  }
}

function statusText(status: number): string {
  switch (status) {
    case 0x01:
      return '连接失败';
    case 0x02:
      return '资源不足';
    case 0x03:
      return '参数值无效';
    case 0x04:
      return '路径段错误（地址/标签名不正确）';
    case 0x05:
      return '路径目标未知（PLC 中找不到该标签）';
    case 0x06:
      return '路径长度不匹配';
    case 0x07:
      return '路径语法错误';
    case 0x08:
      return '设备不支持该服务';
    case 0x09:
      return '属性值无效';
    case 0x0A:
      return '状态冲突';
    case 0x0B:
      return '对象已存在';
    case 0x0C:
      return '对象不存在';
    case 0x0D:
      return '权限不足';
    case 0x0E:
      return '设备状态冲突';
    case 0x0F:
      return '响应数据过大';
    case 0x10:
      return '设备不支持';
    case 0x11:
      return '存储空间不足';
    case 0x13:
      return '数据不足';
    case 0x14:
      return '不支持该属性';
    case 0x15:
      return '数值超出范围';
    case 0x16:
      return '对象状态冲突';
    case 0x1E:
      return '嵌入式服务错误';
    case 0x1F:
      return '连接丢失';
    case 0xFF:
      return '一般错误';
    default:
      return 'CIP 错误 0x' + hex2(status);
  }
}

function encapStatusText(status: number): string {
  switch (status) {
    case 0x01:
      return '无效命令';
    case 0x02:
      return '内存不足';
    case 0x03:
      return '数据格式错误';
    case 0x64:
      return '会话无效或已超时';
    case 0x65:
      return '报文长度无效';
    case 0x69:
      return '协议版本不支持';
    default:
      return '未知状态';
  }
}

/** 4 字节宽度按另一种 CIP 类型重解释（plausible 自动纠型用）。 */
function decode4(raw: Uint8Array, type: ValueType, count: number): number[] {
  const out: number[] = [];
  for (let i = 0; i < count; i++) {
    const off = i * 4;
    if (off + 4 > raw.length) {
      break;
    }
    const bits = le32(raw, off);
    if (type.floating) {
      out.push(f32At(raw, off));
    } else if (type.unsigned) {
      out.push(bits);
    } else {
      out.push(signed32(bits));
    }
  }
  return out;
}

function plausible(values: number[], floating: boolean): boolean {
  for (const v of values) {
    const d = v;
    if (Number.isNaN(d) || !Number.isFinite(d)) {
      return false;
    }
    if (Math.abs(d) > 1e9) {
      return false;
    }
    if (floating) {
      if (d !== 0.0 && Math.abs(d) < 1e-30) {
        return false;
      }
    }
  }
  return true;
}

function hex2(v: number): string {
  let s = v.toString(16).toUpperCase();
  if (s.length < 2) {
    s = '0' + s;
  }
  return s;
}

function hex4(v: number): string {
  let s = v.toString(16).toUpperCase();
  while (s.length < 4) {
    s = '0' + s;
  }
  return s;
}

function u16(b: Uint8Array, off: number): number {
  return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
}

function le32(b: Uint8Array, off: number): number {
  return ((b[off] & 0xFF) |
    ((b[off + 1] & 0xFF) << 8) |
    ((b[off + 2] & 0xFF) << 16) |
    ((b[off + 3] & 0xFF) << 24)) >>> 0;
}

function le64(b: Uint8Array, off: number): number {
  return le32(b, off) + le32(b, off + 4) * 0x100000000;
}

function putLe16(b: Uint8Array, off: number, v: number): void {
  b[off] = v & 0xFF;
  b[off + 1] = (v >>> 8) & 0xFF;
}

function putLe32(b: Uint8Array, off: number, v: number): void {
  b[off] = v & 0xFF;
  b[off + 1] = (v >>> 8) & 0xFF;
  b[off + 2] = (v >>> 16) & 0xFF;
  b[off + 3] = (v >>> 24) & 0xFF;
}

function signed8(v: number): number {
  return v > 0x7F ? v - 0x100 : v;
}

function signed16(v: number): number {
  return v >= 0x8000 ? v - 0x10000 : v;
}

function signed32(v: number): number {
  return v >= 0x80000000 ? v - 0x100000000 : v;
}

function f32At(b: Uint8Array, off: number): number {
  const dv = new DataView(b.buffer, b.byteOffset + off, 4);
  return dv.getFloat32(0, true);
}

function f64At(b: Uint8Array, off: number): number {
  const dv = new DataView(b.buffer, b.byteOffset + off, 8);
  return dv.getFloat64(0, true);
}

function strToUtf8(s: string): Uint8Array {
  const esc = unescape(encodeURIComponent(s));
  const out = new Uint8Array(esc.length);
  for (let i = 0; i < esc.length; i++) {
    out[i] = esc.charCodeAt(i) & 0xFF;
  }
  return out;
}
