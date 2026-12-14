import socket from '@ohos.net.socket';
import { BusinessError } from '@ohos.base';
import { CipIoException, CipEofException, safeMessage } from './CipException';

/**
 * 同步阻塞语义的 TCP 通道（CipSocket.android.kt 的 ArkTS 移植，
 * 底层用 @ohos.net.socket 的 TCPSocket）：
 * - connect(timeoutMs)：bind + connect（连接超时 timeoutMs），读超时同为 timeoutMs；
 * - readFully：用 on('message') 事件累积接收缓冲，按需 await 到恰好 length 字节；
 * - 读到长度前对端关闭连接抛 CipEofException（对应 java.io.EOFException 语义）；
 * - 读写超时/网络错误抛 CipIoException。
 *
 * 线程模型：ArkTS 主线程单线程 + 异步 await；CipClient 严格请求/响应串行，
 * 因此同一时刻至多一个 readFully 等待者（waiter）。
 */
export class CipSocket {
  private readonly host: string;
  private readonly port: number;
  private tcp: socket.TCPSocket;
  private readTimeoutMs: number = 8000;
  private recv: Uint8Array = new Uint8Array(0);
  private waiter: (() => void) | null = null;
  private closedFlag: boolean = true;
  private connectedFlag: boolean = false;

  constructor(host: string, port: number) {
    this.host = host;
    this.port = port;
    this.tcp = socket.constructTCPSocketInstance();
  }

  /** 建立连接；连接与后续读写的超时均为 timeoutMs 毫秒（调用方固定传 8000/4000）。 */
  async connect(timeoutMs: number): Promise<void> {
    this.closeInner();
    const tcp = socket.constructTCPSocketInstance();
    this.tcp = tcp;
    this.recv = new Uint8Array(0);
    this.waiter = null;
    this.closedFlag = false;
    this.connectedFlag = false;
    tcp.on('message', (info: socket.SocketMessageInfo) => {
      this.onMessage(info);
    });
    tcp.on('close', () => {
      this.closedFlag = true;
      this.connectedFlag = false;
      this.wakeWaiter();
    });
    tcp.on('error', (err: BusinessError) => {
      this.wakeWaiter();
    });
    try {
      await tcp.bind({ address: '0.0.0.0', family: 1 });
      await tcp.connect({
        address: { address: this.host, port: this.port, family: 1 },
        timeout: timeoutMs
      });
      this.readTimeoutMs = timeoutMs;
      this.closedFlag = false;
      this.connectedFlag = true;
    } catch (e) {
      this.closedFlag = true;
      this.connectedFlag = false;
      try {
        await tcp.close();
      } catch (e2) {
        // 忽略关闭失败
      }
      throw new CipIoException('连接失败：' + safeMessage(e));
    }
  }

  /** 阻塞读取恰好 length 字节写入 buffer[offset..offset+length)。 */
  async readFully(buffer: Uint8Array, offset: number, length: number): Promise<void> {
    const deadline = Date.now() + this.readTimeoutMs;
    while (this.recv.length < length) {
      if (this.closedFlag) {
        throw new CipEofException('PLC 关闭了连接');
      }
      const remain = deadline - Date.now();
      if (remain <= 0) {
        throw new CipIoException('读取超时（' + length + ' 字节未收全）');
      }
      await this.waitData(remain);
    }
    buffer.set(this.recv.subarray(0, length), offset);
    this.recv = this.recv.subarray(length);
  }

  /** 阻塞写出全部字节。 */
  async write(bytes: Uint8Array): Promise<void> {
    if (this.closedFlag || !this.connectedFlag) {
      throw new CipIoException('TCP 连接未建立');
    }
    // send 需要独立的 ArrayBuffer（避免视图偏移问题）
    const ab = new ArrayBuffer(bytes.length);
    new Uint8Array(ab).set(bytes);
    try {
      await this.tcp.send({ data: ab });
    } catch (e) {
      throw new CipIoException('写入失败：' + safeMessage(e));
    }
  }

  /** 冲刷输出缓冲（HarmonyOS TCPSocket 无用户态缓冲，send 即发送，保留语义占位）。 */
  flush(): void {
  }

  /** 关闭连接（幂等）。 */
  close(): void {
    this.closedFlag = true;
    this.connectedFlag = false;
    this.wakeWaiter();
    try {
      this.tcp.off('message');
    } catch (e) {
      // 忽略
    }
    try {
      this.tcp.close().catch((): void => {
      });
    } catch (e) {
      // 忽略
    }
  }

  /** 底层通道是否处于已连接状态。 */
  isConnected(): boolean {
    if (this.closedFlag || !this.connectedFlag) {
      return false;
    }
    try {
      return !this.tcp.getState().isClose;
    } catch (e) {
      return false;
    }
  }

  /** 底层通道是否已关闭。 */
  isClosed(): boolean {
    if (this.closedFlag) {
      return true;
    }
    try {
      return this.tcp.getState().isClose;
    } catch (e) {
      return true;
    }
  }

  // ------------------------------------------------------------------ 内部

  private closeInner(): void {
    this.closedFlag = true;
    this.connectedFlag = false;
    this.wakeWaiter();
    try {
      this.tcp.off('message');
    } catch (e) {
      // 忽略
    }
    try {
      this.tcp.close().catch((): void => {
      });
    } catch (e) {
      // 忽略
    }
  }

  private onMessage(info: socket.SocketMessageInfo): void {
    if (this.closedFlag) {
      return;
    }
    const incoming = new Uint8Array(info.message);
    if (incoming.length === 0) {
      return;
    }
    const merged = new Uint8Array(this.recv.length + incoming.length);
    merged.set(this.recv, 0);
    merged.set(incoming, this.recv.length);
    this.recv = merged;
    this.wakeWaiter();
  }

  private wakeWaiter(): void {
    const w = this.waiter;
    if (w !== null) {
      this.waiter = null;
      w();
    }
  }

  private waitData(timeoutMs: number): Promise<void> {
    return new Promise<void>((resolve: () => void) => {
      let done = false;
      const finish = (): void => {
        if (!done) {
          done = true;
          resolve();
        }
      };
      if (this.waiter === null) {
        this.waiter = finish;
        setTimeout(() => {
          if (this.waiter === finish) {
            this.waiter = null;
          }
          finish();
        }, timeoutMs);
      } else {
        // 同一 socket 不会并发读；防御性处理
        finish();
      }
    });
  }
}

/** 构造一个面向 CIP 设备的 TCP 通道。 */
export function newCipSocket(host: string, port: number): CipSocket {
  return new CipSocket(host, port);
}
