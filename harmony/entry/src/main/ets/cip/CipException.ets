/**
 * CIP / EtherNet/IP 协议或设备错误（CipException.java / CipException.kt 的 ArkTS 移植）。
 * generalStatus 为 CIP 通用状态码，非 CIP 错误时为 -1。
 */
export class CipException extends Error {
  readonly generalStatus: number;

  constructor(message: string, generalStatus: number = -1) {
    super(message);
    this.name = 'CipException';
    this.generalStatus = generalStatus;
  }
}

/**
 * 传输层错误（CipSocket 抛出的网络/超时错误，
 * 对应 Java 版 CipClient 中 IOException 分支）。
 */
export class CipIoException extends CipException {
  constructor(message: string) {
    super(message);
    this.name = 'CipIoException';
  }
}

/**
 * 远端在读取中途关闭连接（对应 java.io.EOFException 语义）。
 * CipSocket.readFully 在读到长度前遇到 EOF 时抛出本异常。
 */
export class CipEofException extends CipIoException {
  constructor(message: string) {
    super(message);
    this.name = 'CipEofException';
  }
}

/** 从任意异常对象提取可读消息。 */
export function safeMessage(e: Object): string {
  if (e instanceof Error) {
    const msg = e.message;
    if (msg !== undefined && msg !== null && msg.length > 0) {
      return msg;
    }
    return e.name.length > 0 ? e.name : '未知错误';
  }
  const s = String(e);
  return s.length > 0 ? s : '未知错误';
}
