import { AppState, Sample } from '../core/AppState';
import { ST_CONNECTED } from '../core/CipSession';
import { Ui } from '../core/Ui';
import { Tokens } from '../ui/Theme';
import { GlassCard, GlassPill } from '../ui/GlassComponents';

/**
 * 首页：采集间隔 chips（1/2/5/10s，默认 2s）、三张指标卡
 * （功率 % / 频率 kHz / 流水线速度 m/min）、三条 180 点环形缓冲趋势曲线。
 * A[451] 实测即 m/min，直接显示不做换算。
 */
@Component
export struct HomePage {
  private static readonly INTERVALS: number[] = [1, 2, 5, 10];

  @State intervalSec: number = 2;
  @State connected: boolean = false;
  @State samples: Sample[] = [];
  @State sampleVersion: number = 0;

  aboutToAppear(): void {
    const app = AppState.get();
    this.intervalSec = app.intervalSec;
    this.connected = app.status === ST_CONNECTED;
    this.samples = app.samples.slice();
    app.onInterval((n: number): void => {
      this.intervalSec = n;
    });
    app.onStatus((s: number): void => {
      this.connected = s === ST_CONNECTED;
    });
    app.onSamples((arr: Sample[]): void => {
      this.samples = arr;
      this.sampleVersion++;
    });
  }

  private latest(): Sample | null {
    if (this.samples.length === 0) {
      return null;
    }
    return this.samples[this.samples.length - 1];
  }

  private fmtPower(): string {
    const l = this.latest();
    return l === null || l.power === null ? '—' : Ui.fmt2(l.power);
  }

  private fmtFreq(): string {
    const l = this.latest();
    return l === null || l.freq === null ? '—' : Ui.trimNum(l.freq);
  }

  private fmtSpeed(): string {
    const l = this.latest();
    return l === null || l.speedMmin === null ? '—' : Ui.fmt2(l.speedMmin);
  }

  private trendPower(): string {
    const l = this.latest();
    return l === null || l.power === null ? '—' : Ui.trimNum(l.power);
  }

  private trendFreq(): string {
    const l = this.latest();
    return l === null || l.freq === null ? '—' : Ui.trimNum(l.freq);
  }

  private trendSpeed(): string {
    const l = this.latest();
    return l === null || l.speedMmin === null ? '—' : Ui.fmt2(l.speedMmin);
  }

  build() {
    Scroll() {
      Column({ space: 10 }) {
        // 采集间隔 chips
        Row({ space: 8 }) {
          Text('采集间隔')
            .fontSize(12)
            .fontColor(Tokens.TextSecondary)
          ForEach(HomePage.INTERVALS, (n: number) => {
            GlassPill({
              text: n + 's',
              selected: n === this.intervalSec,
              onClick: (): void => AppState.get().setIntervalSec(n)
            })
          }, (n: number) => 'interval' + n)
        }
        .width('100%')

        // 三张玻璃指标卡
        Row({ space: 10 }) {
          MetricCard({ title: '功率', value: this.fmtPower(), unit: '%' })
            .layoutWeight(1)
          MetricCard({ title: '频率', value: this.fmtFreq(), unit: 'kHz' })
            .layoutWeight(1)
          MetricCard({ title: '流水线速度', value: this.fmtSpeed(), unit: 'm/min' })
            .layoutWeight(1)
        }
        .width('100%')

        // 三条独立曲线
        TrendCard({
          title: '功率 %',
          latestText: this.trendPower(),
          color: Tokens.Accent,
          samples: this.samples,
          intervalSec: this.intervalSec,
          connected: this.connected,
          fixedMax: 100.0,
          version: this.sampleVersion,
          valueOf: (s: Sample): number | null => s.power
        })
        TrendCard({
          title: '频率 kHz',
          latestText: this.trendFreq(),
          color: Tokens.Warn,
          samples: this.samples,
          intervalSec: this.intervalSec,
          connected: this.connected,
          fixedMax: -1,
          version: this.sampleVersion,
          valueOf: (s: Sample): number | null => s.freq
        })
        TrendCard({
          title: '流水线速度 m/min',
          latestText: this.trendSpeed(),
          color: Tokens.Ok,
          samples: this.samples,
          intervalSec: this.intervalSec,
          connected: this.connected,
          fixedMax: -1,
          version: this.sampleVersion,
          valueOf: (s: Sample): number | null => s.speedMmin
        })

        Blank().height(8)
      }
      .width('100%')
      .padding({ left: 12, right: 12, top: 6, bottom: 6 })
    }
    .width('100%')
    .height('100%')
    .scrollable(ScrollDirection.Vertical)
    .scrollBar(BarState.Off)
  }
}

/** 指标卡。 */
@Component
struct MetricCard {
  title: string = '';
  value: string = '';
  unit: string = '';

  build() {
    GlassCard({ title: this.title }) {
      Row() {
        Text(this.value)
          .fontSize(20)
          .fontWeight(FontWeight.Bold)
          .fontColor(Tokens.TextPrimary)
          .maxLines(1)
        Text(this.unit)
          .fontSize(10)
          .fontColor(Tokens.TextSecondary)
          .margin({ left: 3, bottom: 2 })
      }
      .alignItems(VerticalAlign.Bottom)
    }
  }
}

/** 趋势卡片（标题 + 最新值 + Canvas 曲线）。 */
@Component
struct TrendCard {
  title: string = '';
  latestText: string = '';
  color: string = Tokens.Accent;
  samples: Sample[] = [];
  intervalSec: number = 2;
  connected: boolean = false;
  fixedMax: number = -1;
  version: number = 0;
  valueOf: (s: Sample) => number | null = (s: Sample): number | null => s.power;

  build() {
    GlassCard({
      title: this.title,
      subtitle: '最新 ' + this.latestText + ' · ' + this.intervalSec + 's/点 · 180 点'
    }) {
      TrendCanvas({
        samples: this.samples,
        intervalSec: this.intervalSec,
        connected: this.connected,
        color: this.color,
        fixedMax: this.fixedMax,
        version: this.version,
        valueOf: this.valueOf
      })
        .width('100%')
        .height(150)
        .margin({ top: 4 })
    }
  }
}

/** Canvas 趋势图：网格 + 左轴刻度 + mm:ss 时间轴 + 折线。 */
@Component
struct TrendCanvas {
  samples: Sample[] = [];
  intervalSec: number = 2;
  connected: boolean = false;
  color: string = Tokens.Accent;
  fixedMax: number = -1;
  version: number = 0;
  valueOf: (s: Sample) => number | null = (s: Sample): number | null => s.power;
  private settings: RenderingContextSettings = new RenderingContextSettings(true);
  private ctx: CanvasRenderingContext2D = new CanvasRenderingContext2D(this.settings);

  build() {
    Canvas(this.ctx)
      .width('100%')
      .height(150)
      .onReady(() => {
        this.draw();
      })
  }

  private draw(): void {
    const version = this.version; // 引用 @State 以触发 Canvas 重绘
    if (version < 0) {
      return;
    }
    const ctx = this.ctx;
    const w = ctx.width;
    const h = ctx.height;
    ctx.clearRect(0, 0, w, h);

    const padLeft = 34;
    const padRight = 10;
    const padTop = 8;
    const padBottom = 16;
    const chartW = w - padLeft - padRight;
    const chartH = h - padTop - padBottom;

    // 量程
    let vMin = 0;
    let vMax = 1;
    let hasValue = false;
    for (const s of this.samples) {
      const v = this.valueOf(s);
      if (v === null) {
        continue;
      }
      if (!hasValue) {
        vMin = v;
        vMax = v;
        hasValue = true;
      } else {
        if (v < vMin) {
          vMin = v;
        }
        if (v > vMax) {
          vMax = v;
        }
      }
    }
    if (this.fixedMax > 0) {
      vMin = 0;
      vMax = this.fixedMax;
    } else {
      if (!hasValue) {
        vMin = 0;
        vMax = 1;
      }
      if (vMax - vMin < 0.001) {
        vMax = vMin + 1.0;
      }
      const padV = (vMax - vMin) * 0.1;
      vMin = Math.max(0.0, vMin - padV);
      vMax = vMax + padV;
    }

    const yOf = (v: number): number => padTop + chartH * (1 - (v - vMin) / (vMax - vMin));

    // 网格 + 左轴刻度
    const ticks = this.fixedMax > 0 ? 4 : 3;
    ctx.strokeStyle = '#D9E7F6';
    ctx.lineWidth = 1;
    ctx.font = '9vp sans-serif';
    ctx.fillStyle = Tokens.TextMuted;
    ctx.textAlign = 'right';
    for (let g = 0; g <= ticks; g++) {
      const v = vMin + (vMax - vMin) * g / ticks;
      const y = yOf(v);
      ctx.beginPath();
      ctx.moveTo(padLeft, y);
      ctx.lineTo(padLeft + chartW, y);
      ctx.stroke();
      const label = v >= 100.0
        ? (Math.abs(v) < 1e12 ? String(Math.round(v)) : v.toFixed(0))
        : v.toFixed(1);
      ctx.fillText(label, padLeft - 4, y + 3);
    }

    // 时间轴（mm:ss）：右端为当前，向左回溯
    ctx.textAlign = 'center';
    for (let g = 0; g <= 2; g++) {
      const frac = 1 - g / 2;
      const x = padLeft + chartW * frac;
      const deltaSec = Math.max(0, Math.round((1 - frac) * this.samples.length * this.intervalSec));
      ctx.fillText(mmssLabel(deltaSec), x, h - 4);
    }

    // 折线
    ctx.strokeStyle = this.color;
    ctx.lineWidth = 2;
    ctx.lineCap = 'round';
    ctx.beginPath();
    let started = false;
    const n = this.samples.length;
    for (let i = 0; i < n; i++) {
      const v = this.valueOf(this.samples[i]);
      if (v === null) {
        continue;
      }
      const step = n > 1 ? chartW / (n - 1) : chartW;
      const x = padLeft + i * step;
      const y = yOf(v);
      if (!started) {
        ctx.moveTo(x, y);
        started = true;
      } else {
        ctx.lineTo(x, y);
      }
    }
    ctx.stroke();

    // 空态提示
    if (!this.connected || this.samples.length < 2) {
      const hint = !this.connected ? '未连接，暂停采集' : '采集中…';
      ctx.fillStyle = Tokens.TextMuted;
      ctx.font = '12vp sans-serif';
      ctx.textAlign = 'center';
      ctx.fillText(hint, padLeft + chartW / 2, padTop + chartH / 2);
    }
  }
}

/** mm:ss 时间轴标签：0:00 / -1:00 / -2:00。 */
function mmssLabel(deltaSec: number): string {
  const m = Math.floor(deltaSec / 60);
  const s = deltaSec % 60;
  return deltaSec === 0 ? '0:00' : '-' + m + ':' + (s < 10 ? '0' + s : String(s));
}
