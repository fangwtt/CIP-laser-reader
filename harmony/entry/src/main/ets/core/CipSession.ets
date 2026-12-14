import { CipClient } from '../cip/CipClient';
import { CipException } from '../cip/CipException';
import { TagChunk } from '../cip/TagChunk';
import { ValueType } from '../cip/ValueType';
import { Settings } from './Settings';
import { Num } from './Num';
import { logTime } from './Ui';

/**
 * 会话核心（CipSession.java 的 Kotlin 移植，语义逐条对齐）：
 * - 单一 io 串行队列（Promise 链）：所有读、写按单个 CIP 地址串行执行（读写串行，防冲突）；
 * - 每次写入完成后间隔 300ms（sleep），保证与下一次写入（含 A[7]）间隔；
 * - 写前探读实际类型（该地址类型未知时先读一次确认，共用地址同样适用）；
 * - 所有参数写入不回读确认（只写值）；套用 A[7] 后由页面自行重读；
 * - 值缓存 key = tag|index，页面从缓存渲染；读取失败不污染缓存。
 *
 * 线程模型：ArkTS 主线程单线程事件循环，所有回调在主线程直接调用
 * （对应 Kotlin 版 MainScope 语义），无需再开 Handler/Looper。
 */

export const ST_DISCONNECTED = 0;
export const ST_CONNECTING = 1;
export const ST_CONNECTED = 2;
export const ST_ERROR = 3;

export type StatusListener = (status: number) => void;
export type ReadCallback = (tag: string, index: number, value: number | null) => void;
export type ChunkCallback = (tag: string, startIndex: number, chunk: TagChunk | null) => void;
export type LogListener = (line: string) => void;
/** okCount = 成功写入的地址数（单地址为 0/1，两步序列为 0/2）；message = 错误详情。 */
export type WriteCallback = (okCount: number, message: string) => void;
export type SampleCallback = (power: number | null, freq: number | null, speed: number | null) => void;

function sleep(ms: number): Promise<void> {
  return new Promise<void>((resolve: () => void) => {
    setTimeout(resolve, ms);
  });
}

/** 单线程串行队列：task 依次执行，前一个完成（含失败）才执行下一个。 */
class SerialQueue {
  private tail: Promise<void> = Promise.resolve();

  run<T>(task: () => Promise<T>): Promise<T> {
    const p = this.tail.then((): Promise<T> => task());
    this.tail = p.then((): void => {
    }, (): void => {
    });
    return p;
  }
}

function friendly(e: Object): string {
  if (e instanceof CipException) {
    const m = e.message;
    if (m.length > 0) {
      return m;
    }
  }
  if (e instanceof Error) {
    const m = e.message;
    if (m.length > 0) {
      return m;
    }
    return e.name;
  }
  return '未知错误';
}

export class CipSession {
  /** 连接结果通知（替代 Java 版 Ui.toast）；由 AppState 接到 notice。主线程调用。 */
  toastHook: ((msg: string) => void) | null = null;

  private readonly io = new SerialQueue();
  private readonly logs: string[] = [];
  private readonly logListeners: LogListener[] = [];
  private readonly values: Map<string, number> = new Map();
  /** 仅 io 串行任务访问。 */
  private readonly types: Map<string, ValueType> = new Map();
  private readonly statusListeners: StatusListener[] = [];

  private client: CipClient | null = null;
  private status: number = ST_DISCONNECTED;
  private connectBusy: boolean = false;

  // ------------------------------------------------------------------ 状态

  statusValue(): number {
    return this.status;
  }

  isConnected(): boolean {
    const c = this.client;
    return this.status === ST_CONNECTED && c !== null && c.isConnected();
  }

  isConnecting(): boolean {
    return this.status === ST_CONNECTING || this.connectBusy;
  }

  statusText(): string {
    switch (this.status) {
      case ST_CONNECTING:
        return '连接中';
      case ST_CONNECTED:
        return '已连接';
      case ST_ERROR:
        return '错误';
      default:
        return '未连接';
    }
  }

  addStatusListener(listener: StatusListener): void {
    this.statusListeners.push(listener);
  }

  private setStatus(next: number): void {
    this.status = next;
    for (const l of this.statusListeners) {
      try {
        l(next);
      } catch (e) {
        // 忽略监听器异常
      }
    }
  }

  /** 心跳检测到底层断链时调用：置为未连接（后续操作/心跳会静默重连）。 */
  markDisconnected(): void {
    if (this.status === ST_CONNECTED) {
      this.closeClient();
      this.setStatus(ST_DISCONNECTED);
    }
  }

  // ------------------------------------------------------------------ 连接

  /** 连接（可静默：失败只变胶囊不弹窗）。同一时刻只连一次。 */
  connect(silent: boolean): void {
    if (this.connectBusy || this.status === ST_CONNECTED) {
      return;
    }
    this.connectBusy = true;
    this.setStatus(ST_CONNECTING);
    this.io.run(async (): Promise<void> => {
      const host = Settings.host();
      const port = Settings.port();
      const connected = Settings.connectedMode();
      this.log('连接 ' + host + ':' + port + (connected ? '（连接型）' : '（标准）'));
      try {
        this.closeClient();
        const c = new CipClient(host, port, 8000, connected);
        await c.connect();
        this.client = c;
        this.setStatus(ST_CONNECTED);
        if (!silent) {
          const text = '已连接 ' + host + ':' + port;
          const h = this.toastHook;
          if (h !== null) {
            h(text);
          }
        }
      } catch (e) {
        this.closeClient();
        this.setStatus(ST_ERROR);
        this.log('连接失败：' + friendly(e));
        if (!silent) {
          const text = '连接失败：' + friendly(e);
          const h = this.toastHook;
          if (h !== null) {
            h(text);
          }
        }
      } finally {
        this.connectBusy = false;
      }
    }).catch((): void => {
    });
  }

  disconnect(): void {
    this.log('断开');
    this.setStatus(ST_DISCONNECTED);
    this.io.run(async (): Promise<void> => {
      this.closeClient();
    }).catch((): void => {
    });
  }

  private closeClient(): void {
    const c = this.client;
    if (c !== null) {
      try {
        c.close();
      } catch (e) {
        // 忽略
      }
      this.client = null;
    }
  }

  /** 取已连接客户端；断链后的首次操作按已保存设置自动重连一次（静默）。io 任务内调用。 */
  private async ensureConnected(): Promise<CipClient | null> {
    const c = this.client;
    if (c !== null && c.isConnected()) {
      return c;
    }
    try {
      const n = new CipClient(Settings.host(), Settings.port(), 4000, Settings.connectedMode());
      await n.connect();
      this.client = n;
      this.setStatus(ST_CONNECTED);
      return n;
    } catch (e) {
      this.closeClient();
      this.setStatus(ST_ERROR);
      return null;
    }
  }

  // ------------------------------------------------------------------ 读

  readValue(tag: string, index: number, cb: ReadCallback | null): void {
    this.io.run(async (): Promise<void> => {
      let value: number | null = null;
      try {
        const c = await this.ensureConnected();
        if (c === null) {
          this.postRead(tag, index, cb, null);
          return;
        }
        const chunk = await c.readTag(tag, index, 1, ValueType.AUTO);
        value = chunk.values[0];
        this.cache(tag, index, value);
        const vt = ValueType.fromTypeCode(chunk.typeCode);
        if (vt !== null) {
          this.types.set(key(tag, index), vt);
        }
        this.log('读 ' + tag + '[' + index + '] = ' + this.shortNum(value));
      } catch (e) {
        value = null;
        this.log('读 ' + tag + '[' + index + '] 失败：' + friendly(e));
      }
      this.postRead(tag, index, cb, value);
    }).catch((): void => {
    });
  }

  private postRead(tag: string, index: number, cb: ReadCallback | null, value: number | null): void {
    if (cb !== null) {
      cb(tag, index, value);
    }
  }

  readRange(tag: string, index: number, count: number, cb: ChunkCallback | null): void {
    this.io.run(async (): Promise<void> => {
      let chunk: TagChunk | null = null;
      try {
        const c = await this.ensureConnected();
        if (c === null) {
          this.postChunk(tag, index, cb, null);
          return;
        }
        const n = Math.min(64, Math.max(1, count));
        chunk = await c.readTag(tag, index, n, ValueType.AUTO);
        const ch = chunk;
        for (let i = 0; i < ch.values.length; i++) {
          this.cache(tag, index + i, ch.values[i]);
        }
        this.log(
          '读 ' + tag + '[' + index + '..' + (index + ch.values.length - 1) + '] ' +
          ch.values.length + ' 项'
        );
      } catch (e) {
        chunk = null;
        this.log('读 ' + tag + '[' + index + '] 失败：' + friendly(e));
      }
      this.postChunk(tag, index, cb, chunk);
    }).catch((): void => {
    });
  }

  private postChunk(tag: string, index: number, cb: ChunkCallback | null, chunk: TagChunk | null): void {
    if (cb !== null) {
      cb(tag, index, chunk);
    }
  }

  /** 首页采集：按间隔串行读 A[448]/A[449]/A[451]（同一 io 任务内完成）。 */
  sample(tagA: string, cb: SampleCallback | null): void {
    this.io.run(async (): Promise<void> => {
      let power: number | null = null;
      let freq: number | null = null;
      let speed: number | null = null;
      try {
        const c = await this.ensureConnected();
        if (c === null) {
          this.postSample(cb, power, freq, speed);
          return;
        }
        // 首页采集：功率 A[n][448]、频率 A[n][449]、速度 A[n][451]
        // A[451] 实测即 m/min（5 m/min 时读回 5.0），直接显示，不做换算
        power = await this.readOne(c, tagA, 448);
        freq = await this.readOne(c, tagA, 449);
        speed = await this.readOne(c, tagA, 451);
      } catch (e) {
        // 单个地址失败只置空，不中断
      }
      this.postSample(cb, power, freq, speed);
    }).catch((): void => {
    });
  }

  private postSample(cb: SampleCallback | null, power: number | null,
                     freq: number | null, speed: number | null): void {
    if (cb !== null) {
      cb(power, freq, speed);
    }
  }

  private async readOne(c: CipClient, tag: string, index: number): Promise<number | null> {
    try {
      const chunk = await c.readTag(tag, index, 1, ValueType.AUTO);
      const v = chunk.values[0];
      this.cache(tag, index, v);
      const vt = ValueType.fromTypeCode(chunk.typeCode);
      if (vt !== null) {
        this.types.set(key(tag, index), vt);
      }
      return v;
    } catch (e) {
      return null;
    }
  }

  // ------------------------------------------------------------------ 写

  /** 单地址串行写入（队列 = 串行队列，天然串行；写入后固定 300ms 间隔）。 */
  write(tag: string, index: number, value: number, cb: WriteCallback | null): void {
    this.io.run(async (): Promise<void> => {
      const error: string[] = [];
      let ok = 0;
      const c = await this.ensureConnected();
      if (c === null) {
        error.push('尚未连接设备');
      } else if (await this.writeOne(c, tag, index, value, error)) {
        ok = 1;
      }
      if (cb !== null) {
        cb(ok, error.join(''));
      }
    }).catch((): void => {
    });
  }

  /**
   * 两步序列（配方）：写 tag1/index1 → 300ms → 写 tag2/index2。
   * 第一步失败即中止，不再写第二步。verify 保留参数位（与 Java 版一致，当前所有写入均不回读）。
   */
  writePair(tag1: string, index1: number, value1: number,
            tag2: string, index2: number, value2: number,
            cb: WriteCallback | null, verify: boolean = false): void {
    this.io.run(async (): Promise<void> => {
      const error: string[] = [];
      let ok = 0;
      const c = await this.ensureConnected();
      if (c === null) {
        error.push('尚未连接设备');
      } else {
        if (await this.writeOne(c, tag1, index1, value1, error)) {
          if (await this.writeOne(c, tag2, index2, value2, error)) {
            ok = 2;
          }
        } else {
          const original = error.join('');
          error.length = 0;
          error.push('第一步失败已中止：' + original);
        }
      }
      if (cb !== null) {
        cb(ok, error.join(''));
      }
    }).catch((): void => {
    });
  }

  /**
   * 配方载入/保存（用户定义序列）：
   * 写 A[9]/A[10]=n（不回读确认）→ 300ms → 写 A[7]=1（不回读）→
   * 轮询 A[13]：0=处理中，1=载入/保存完成。最多等 5s（20 × 250ms）。
   */
  recipeSequence(load: boolean, n: number, cb: WriteCallback | null): void {
    this.io.run(async (): Promise<void> => {
      const error: string[] = [];
      let ok = 0;
      const c = await this.ensureConnected();
      if (c === null) {
        error.push('尚未连接设备');
      } else {
        const reg = load ? 9 : 10;
        if (!await this.writeOne(c, 'A', reg, n, error)) {
          const original = error.join('');
          error.length = 0;
          error.push('第一步失败已中止：' + original);
        } else if (!await this.writeOne(c, 'A', 7, 1.0, error)) {
          const original = error.join('');
          error.length = 0;
          error.push('第二步失败：' + original);
        } else {
          ok = 2;
          // 轮询 A[13]：0=处理中，1=完成
          let a13 = -1;
          let attempts = 0;
          while (attempts < 20) {
            attempts++;
            await sleep(250);
            try {
              const ch = await c.readTag('A', 13, 1, ValueType.AUTO);
              a13 = Math.trunc(ch.values[0]);
              if (a13 === 1) {
                break;
              }
            } catch (e) {
              // 轮询单次失败继续
            }
          }
          if (a13 !== 1) {
            error.push('已写入，但 A[13] 未变为 1（当前 ' + a13 + '），可能仍在处理');
            ok = 1;
          }
        }
      }
      if (cb !== null) {
        cb(ok, error.join(''));
      }
    }).catch((): void => {
    });
  }

  /**
   * 写一步：探读类型（未知地址先读一次确认实际类型）→ 写 → 300ms。
   * verify 与 Java 版一致保留参数但当前恒为不回读（所有参数写入不回读确认）。
   */
  private async writeOne(c: CipClient, tag: string, index: number, value: number, error: string[]): Promise<boolean> {
    try {
      let type = this.types.get(key(tag, index));
      if (type === undefined) {
        // 写前先读一次，按 PLC 实际类型写入（共用地址同样先读确认）
        try {
          const probe = await c.readTag(tag, index, 1, ValueType.AUTO);
          const vt = ValueType.fromTypeCode(probe.typeCode);
          if (vt !== null) {
            this.types.set(key(tag, index), vt);
            type = vt;
          }
        } catch (e) {
          // 探读失败不阻断写入
        }
      }
      if (type === undefined) {
        type = ValueType.REAL;
      }
      await c.writeTag(tag, index, type, [value]);
      // 用户要求：所有参数写入不回读确认，只写值；套用 A[7] 后由页面自行重读
      this.log('写 ' + tag + '[' + index + '] = ' + this.shortNum(value) + ' 成功');
      return true;
    } catch (e) {
      error.push(friendly(e));
      this.log('写 ' + tag + '[' + index + '] 失败：' + friendly(e));
      return false;
    } finally {
      await sleep(300);
    }
  }

  // ------------------------------------------------------------------ 激光

  laserCount(): number {
    return Math.max(1, Math.min(8, Settings.laserCount()));
  }

  laser(): number {
    return Math.max(1, Math.min(this.laserCount(), Settings.uiLaser()));
  }

  setLaser(n: number): void {
    Settings.setUiLaser(Math.max(1, Math.min(this.laserCount(), n)));
  }

  tagA(): string {
    return 'A' + this.laser();
  }

  // ------------------------------------------------------------------ 缓存

  cached(tag: string, index: number): number | null {
    const v = this.values.get(key(tag, index));
    return v === undefined ? null : v;
  }

  private cache(tag: string, index: number, v: number): void {
    this.values.set(key(tag, index), v);
  }

  // ------------------------------------------------------------------ 日志

  /** 记录一条操作日志（写/读/连接），主线程回调监听者。 */
  private log(line: string): void {
    const entry = logTime() + ' ' + line;
    this.logs.push(entry);
    while (this.logs.length > 500) {
      this.logs.shift();
    }
    for (const l of this.logListeners) {
      try {
        l(entry);
      } catch (e) {
        // 忽略监听器异常
      }
    }
  }

  addLogListener(l: LogListener | null): void {
    if (l !== null) {
      this.logListeners.push(l);
    }
  }

  removeLogListener(l: LogListener): void {
    const idx = this.logListeners.indexOf(l);
    if (idx >= 0) {
      this.logListeners.splice(idx, 1);
    }
  }

  logLines(): string[] {
    return this.logs.slice();
  }

  // ------------------------------------------------------------------ 其他

  shortNum(v: number): string {
    return Num.intString(v);
  }

  shutdown(): void {
    try {
      this.closeClient();
    } catch (e) {
      // 忽略
    }
  }
}

function key(tag: string, index: number): string {
  return tag + '|' + index;
}
