import common from '@ohos.app.ability.common';
import { CipSession, ST_DISCONNECTED, ST_CONNECTING, ST_CONNECTED, ST_ERROR } from './CipSession';
import { Settings } from './Settings';

/** 首页采集样本（功率% / 频率kHz / 速度 m/min / 累计秒）。 */
export class Sample {
  readonly power: number | null;
  readonly freq: number | null;
  readonly speedMmin: number | null;
  readonly tSec: number;

  constructor(power: number | null, freq: number | null, speedMmin: number | null, tSec: number) {
    this.power = power;
    this.freq = freq;
    this.speedMmin = speedMmin;
    this.tSec = tSec;
  }
}

type StatusCb = (s: number) => void;
type NoticeCb = (msg: string) => void;
type LaserCb = (n: number) => void;
type LaserCountCb = (n: number) => void;
type PendingCb = (n: number) => void;
type IntervalCb = (n: number) => void;
type SamplesCb = (arr: Sample[]) => void;
type ReadRequestCb = (n: number) => void;
type RefreshTickCb = (n: number) => void;

/**
 * 全局应用状态：连接、页签、激光、采集缓冲、写队列计数。
 * 数据读写一律经 CipSession（单地址串行、写后 300ms、写前探读、写后不回读）。
 * A[6] 判定在这里：套用 A[7]=1（不回读）后读 A[6]，0=参数正确，1=有参数不正确。
 *
 * 本类为单例（EntryAbility.onCreate 中 init）；ArkTS 单线程，所有回调直接通知
 * 已注册的页面监听器（组件内部再写入 @State 触发渲染）。
 */
export class AppState {
  private static instance: AppState | null = null;

  static init(context: common.UIAbilityContext): void {
    Settings.init(context);
    if (AppState.instance === null) {
      AppState.instance = new AppState();
    }
  }

  static get(): AppState {
    if (AppState.instance === null) {
      throw new Error('AppState 尚未初始化（请在 EntryAbility.onCreate 调用 AppState.init）');
    }
    return AppState.instance;
  }

  readonly session: CipSession = new CipSession();

  status: number = ST_DISCONNECTED;
  notice: string = '';
  /** 当前页签（Index 的 Tabs.onChange 同步）。 */
  page: number = 0;
  laser: number = 1;
  laserCount: number = 8;
  intervalSec: number = 2;
  pendingWrites: number = 0;
  readRequest: number = 0;
  refreshTick: number = 0;
  /** 首页趋势：180 点环形缓冲。 */
  samples: Sample[] = [];

  private sampleCount: number = 0;
  private everConnected: boolean = false;
  private userDisconnected: boolean = false;
  private sampleTimer: number = -1;
  private heartbeatTimer: number = -1;
  private noticeTimer: number = -1;

  // 监听器注册表（页面在 aboutToAppear 注册；应用级单例，无需注销）
  private readonly statusCbs: StatusCb[] = [];
  private readonly noticeCbs: NoticeCb[] = [];
  private readonly laserCbs: LaserCb[] = [];
  private readonly laserCountCbs: LaserCountCb[] = [];
  private readonly pendingCbs: PendingCb[] = [];
  private readonly intervalCbs: IntervalCb[] = [];
  private readonly samplesCbs: SamplesCb[] = [];
  private readonly readRequestCbs: ReadRequestCb[] = [];
  private readonly refreshTickCbs: RefreshTickCb[] = [];

  private constructor() {
    this.laserCount = this.session.laserCount();
    this.laser = this.session.laser();
    this.intervalSec = Math.min(10, Math.max(1, Settings.sampleInterval()));
    this.session.addStatusListener((s: number): void => {
      this.onStatus(s);
    });
    this.session.toastHook = (msg: string): void => {
      this.toast(msg);
    };
  }

  // ------------------------------------------------------------------ 订阅

  onStatus(cb: StatusCb): void {
    this.statusCbs.push(cb);
  }

  onNotice(cb: NoticeCb): void {
    this.noticeCbs.push(cb);
  }

  onLaser(cb: LaserCb): void {
    this.laserCbs.push(cb);
  }

  onLaserCount(cb: LaserCountCb): void {
    this.laserCountCbs.push(cb);
  }

  onPendingWrites(cb: PendingCb): void {
    this.pendingCbs.push(cb);
  }

  onInterval(cb: IntervalCb): void {
    this.intervalCbs.push(cb);
  }

  onSamples(cb: SamplesCb): void {
    this.samplesCbs.push(cb);
  }

  onReadRequest(cb: ReadRequestCb): void {
    this.readRequestCbs.push(cb);
  }

  onRefreshTick(cb: RefreshTickCb): void {
    this.refreshTickCbs.push(cb);
  }

  // ------------------------------------------------------------------ 定时器（采样 / 心跳自动重连）

  /** 启动采样与心跳定时器（EntryAbility.onCreate 调用一次）。 */
  startTimers(): void {
    this.stopTimers();
    this.sampleTimer = setInterval((): void => {
      this.tickSample();
    }, this.intervalSec * 1000);
    this.heartbeatTimer = setInterval((): void => {
      this.tickHeartbeat();
    }, 5000);
    // 打开软件自动连接（失败只变胶囊）
    this.session.connect(true);
  }

  stopTimers(): void {
    if (this.sampleTimer >= 0) {
      clearInterval(this.sampleTimer);
      this.sampleTimer = -1;
    }
    if (this.heartbeatTimer >= 0) {
      clearInterval(this.heartbeatTimer);
      this.heartbeatTimer = -1;
    }
    if (this.noticeTimer >= 0) {
      clearTimeout(this.noticeTimer);
      this.noticeTimer = -1;
    }
  }

  private tickSample(): void {
    if (this.status !== ST_CONNECTED) {
      return;
    }
    const tag = this.session.tagA();
    this.session.sample(tag, (p: number | null, f: number | null, s: number | null): void => {
      if (p !== null || f !== null || s !== null) {
        this.addSample(p, f, s);
      }
    });
  }

  private tickHeartbeat(): void {
    if (this.status === ST_CONNECTED && !this.session.isConnected()) {
      this.session.markDisconnected();
    }
    // 自动重连：手动断开后不再自动重连；断链/失败后每 5s 静默重试一次
    if (!this.userDisconnected && (this.status === ST_DISCONNECTED || this.status === ST_ERROR)) {
      this.session.connect(true);
    }
  }

  // ------------------------------------------------------------------ 状态流转

  private onStatus(s: number): void {
    this.status = s;
    if (s === ST_CONNECTED) {
      this.everConnected = true;
      this.userDisconnected = false;
    }
    for (const cb of this.statusCbs) {
      try {
        cb(s);
      } catch (e) {
        // 忽略
      }
    }
  }

  statusText(): string {
    return this.session.statusText();
  }

  statusColor(): string {
    switch (this.status) {
      case ST_CONNECTED:
        return '#16A34A';
      case ST_CONNECTING:
        return '#D97706';
      case ST_ERROR:
        return '#DC2626';
      default:
        return '#8E8E93';
    }
  }

  /** 页面内流水通知（替代系统 Toast），3.5s 自动消失。 */
  toast(msg: string): void {
    this.notice = msg;
    for (const cb of this.noticeCbs) {
      try {
        cb(msg);
      } catch (e) {
        // 忽略
      }
    }
    if (this.noticeTimer >= 0) {
      clearTimeout(this.noticeTimer);
    }
    this.noticeTimer = setTimeout((): void => {
      this.noticeTimer = -1;
      this.notice = '';
      for (const cb of this.noticeCbs) {
        try {
          cb('');
        } catch (e) {
          // 忽略
        }
      }
    }, 3500);
  }

  /** 顶部「读取本页」：所有页面统一入口。 */
  requestRead(): void {
    this.readRequest++;
    for (const cb of this.readRequestCbs) {
      try {
        cb(this.readRequest);
      } catch (e) {
        // 忽略
      }
    }
  }

  /** 套用 A[7]=1（不回读）；写后读 A[6]：0=参数正确，1=有参数不正确。 */
  apply(onDone: ((ok: boolean, msg: string) => void) | null = null): void {
    this.pendingWrites++;
    this.notifyPending();
    this.session.write('A', 7, 1.0, (ok: number, msg: string): void => {
      this.pendingWrites--;
      this.notifyPending();
      if (ok > 0) {
        this.session.readValue('A', 6, (t: string, i: number, v: number | null): void => {
          this.refreshTick++;
          this.notifyRefreshTick();
          if (v === null || v === 0.0) {
            this.toast('参数已套用（A[6]=0，参数正确），已重新读取当前页');
            if (onDone !== null) {
              onDone(true, '');
            }
          } else {
            this.toast('参数已写入，但 A[6]=1：存在不正确的参数，请检查');
            if (onDone !== null) {
              onDone(false, 'A[6]=1 参数不正确');
            }
          }
        });
        // 套用后首页立即补采一次
        this.tickSample();
      } else {
        this.toast('套用失败：' + msg);
        if (onDone !== null) {
          onDone(false, msg);
        }
      }
    });
  }

  private notifyPending(): void {
    for (const cb of this.pendingCbs) {
      try {
        cb(this.pendingWrites);
      } catch (e) {
        // 忽略
      }
    }
  }

  private notifyRefreshTick(): void {
    for (const cb of this.refreshTickCbs) {
      try {
        cb(this.refreshTick);
      } catch (e) {
        // 忽略
      }
    }
  }

  // ------------------------------------------------------------------ 激光

  /** 激光器显示名称：优先自定义名，否则 L1..L8。 */
  laserLabel(n: number): string {
    const name = Settings.laserName(n);
    return name.trim().length === 0 ? 'L' + n : name;
  }

  setLaserName(n: number, name: string): void {
    Settings.setLaserName(n, name.trim());
  }

  selectLaser(n: number): void {
    this.session.setLaser(n);
    this.laser = this.session.laser();
    for (const cb of this.laserCbs) {
      try {
        cb(this.laser);
      } catch (e) {
        // 忽略
      }
    }
    // 切换激光后触发各页自动重读（对齐 Android 版 selectLaser）
    this.requestRead();
  }

  /** 设置页改激光数量：静默重连。 */
  updateLaserCount(n: number): void {
    const v = Math.min(8, Math.max(1, n));
    Settings.setLaserCount(v);
    this.laserCount = this.session.laserCount();
    this.laser = this.session.laser();
    for (const cb of this.laserCountCbs) {
      try {
        cb(this.laserCount);
      } catch (e) {
        // 忽略
      }
    }
    for (const cb of this.laserCbs) {
      try {
        cb(this.laser);
      } catch (e) {
        // 忽略
      }
    }
    this.reconnectSilent();
  }

  // ------------------------------------------------------------------ 采集间隔

  setIntervalSec(n: number): void {
    this.intervalSec = Math.min(10, Math.max(1, n));
    Settings.setSampleInterval(this.intervalSec);
    this.stopTimers();
    this.startTimers();
    for (const cb of this.intervalCbs) {
      try {
        cb(this.intervalSec);
      } catch (e) {
        // 忽略
      }
    }
  }

  addSample(power: number | null, freq: number | null, speedMmin: number | null): void {
    this.sampleCount++;
    this.samples.push(new Sample(power, freq, speedMmin, this.sampleCount * this.intervalSec));
    while (this.samples.length > 180) {
      this.samples.shift();
    }
    const snapshot = this.samples.slice();
    for (const cb of this.samplesCbs) {
      try {
        cb(snapshot);
      } catch (e) {
        // 忽略
      }
    }
  }

  // ------------------------------------------------------------------ 连接操作（供 UI）

  connectManual(): void {
    this.userDisconnected = false;
    this.session.connect(false);
  }

  disconnectManual(): void {
    this.userDisconnected = true;
    this.session.disconnect();
  }

  /** 设置页保存连接设置 / 改激光数量后：静默重连。 */
  reconnectSilent(): void {
    this.userDisconnected = false;
    this.session.disconnect();
    this.session.connect(true);
  }

  selectPage(p: number): void {
    this.page = p;
  }

  shutdown(): void {
    this.stopTimers();
    this.session.shutdown();
  }
}
