import common from '@ohos.app.ability.common';
import { AppState } from '../core/AppState';
import { Settings } from '../core/Settings';
import { Export } from '../core/Export';
import { fileTimestamp } from '../core/Ui';
import { Tokens } from '../ui/Theme';
import { GlassCard, GlassPill, GlassButton } from '../ui/GlassComponents';

/**
 * 设置页（内嵌页，底栏保持可见）：
 * 使用者分级（读 A[8]）、激光数量 1~8 chips（改后刷新顶部 chips 并静默重连）、
 * 激光名称、连接设置（IP/端口/模式/保存/测试连接）、关于 v5.3、
 * 操作日志（最近 300 条，位于「关于」下方）+ 导出 TXT/CSV。
 */
@Component
export struct SettingsPage {
  @State userLevel: number | null = null;
  @State readingLevel: boolean = false;
  @State ip: string = '192.168.1.10';
  @State port: string = '44818';
  @State mode: number = 0;
  @State testing: boolean = false;
  @State laserCount: number = 8;
  @State logLines: string[] = [];
  @State names: string[] = [];

  aboutToAppear(): void {
    const app = AppState.get();
    this.ip = Settings.host();
    this.port = Settings.portText();
    this.mode = Settings.modeInt();
    this.laserCount = app.laserCount;
    this.reloadNames();
    // 日志：先灌入历史，再实时追加（最近 300 条）
    const lines = app.session.logLines();
    for (const line of lines) {
      this.logLines.push(line);
    }
    app.session.addLogListener((line: string): void => {
      this.logLines.push(line);
      while (this.logLines.length > 300) {
        this.logLines.shift();
      }
    });
    app.onLaserCount((n: number): void => {
      this.laserCount = n;
      this.reloadNames();
    });
    this.readLevel();
  }

  private reloadNames(): void {
    const out: string[] = [];
    for (let n = 1; n <= this.laserCount; n++) {
      out.push(AppState.get().laserLabel(n));
    }
    this.names = out;
  }

  private readLevel(): void {
    if (this.readingLevel) {
      return;
    }
    this.readingLevel = true;
    AppState.get().session.readValue('A', 8, (t: string, i: number, v: number | null): void => {
      this.readingLevel = false;
      if (v !== null) {
        this.userLevel = v;
      } else {
        AppState.get().toast('读取使用者分级失败');
      }
    });
  }

  private levelLabel(): string {
    if (this.userLevel === null) {
      return '未读取';
    }
    const lv = Math.trunc(this.userLevel);
    if (lv === 0) {
      return '0 · 操作员';
    }
    if (lv === 1) {
      return '1 · 工程师';
    }
    if (lv === 2) {
      return '2 · 管理员';
    }
    return String(lv);
  }

  private saveConn(): void {
    const p = Number(this.port.trim());
    if (Number.isNaN(p) || p !== Math.floor(p) || p <= 0 || p >= 65536) {
      AppState.get().toast('端口无效（1~65535）');
      return;
    }
    Settings.save(this.ip.trim(), p, this.mode === 1);
    AppState.get().toast('已保存连接设置');
    AppState.get().reconnectSilent();
  }

  private testConn(): void {
    if (this.testing) {
      return;
    }
    this.testing = true;
    AppState.get().connectManual();
    // 状态由胶囊反馈；短暂延时后复位 busy
    setTimeout((): void => {
      this.testing = false;
    }, 4000);
  }

  private saveName(n: number): void {
    const name = this.names[n - 1];
    AppState.get().setLaserName(n, name);
    AppState.get().toast('已保存激光 ' + n + ' 的名称');
  }

  private updateName(n: number, v: string): void {
    const next = this.names.slice();
    next[n - 1] = v;
    this.names = next;
  }

  private recentLogs(): string[] {
    const out: string[] = [];
    const start = Math.max(0, this.logLines.length - 80);
    for (let i = this.logLines.length - 1; i >= start; i--) {
      out.push(this.logLines[i]);
    }
    return out;
  }

  private async exportTxt(): Promise<void> {
    const content = this.logLines.join('\n');
    const msg = await Export.saveFile(
      getContext(this) as common.UIAbilityContext,
      'cip日志_' + fileTimestamp() + '.txt',
      content
    );
    AppState.get().toast(msg);
  }

  private async exportCsv(): Promise<void> {
    let csv = '时间,内容\n';
    for (const line of this.logLines) {
      csv += '"' + line.split('"').join('""') + '"\n';
    }
    const msg = await Export.saveFile(
      getContext(this) as common.UIAbilityContext,
      'cip日志_' + fileTimestamp() + '.csv',
      csv
    );
    AppState.get().toast(msg);
  }

  private laserNumbers(): number[] {
    const out: number[] = [];
    for (let n = 1; n <= 8; n++) {
      out.push(n);
    }
    return out;
  }

  private nameRows(): number[] {
    const out: number[] = [];
    for (let n = 1; n <= this.laserCount; n++) {
      out.push(n);
    }
    return out;
  }

  build() {
    Scroll() {
      Column({ space: 10 }) {
        // 使用者分级
        GlassCard({ title: '使用者分级', subtitle: 'A[8]' }) {
          Row() {
            Text(this.levelLabel())
              .fontSize(16)
              .fontWeight(FontWeight.Bold)
              .fontColor(Tokens.TextPrimary)
              .layoutWeight(1)
            GlassButton({
              text: '读取',
              primary: false,
              enabled: !this.readingLevel,
              onClick: (): void => this.readLevel()
            })
          }
          .width('100%')
        }

        // 激光数量
        GlassCard({ title: '激光数量', subtitle: '改后静默重连' }) {
          Row({ space: 8 }) {
            ForEach(this.laserNumbers(), (n: number) => {
              GlassPill({
                text: String(n),
                selected: n === this.laserCount,
                onClick: (): void => AppState.get().updateLaserCount(n)
              })
            }, (n: number) => 'count' + n)
          }
          .width('100%')
        }

        // 激光名称
        GlassCard({ title: '激光名称', subtitle: '各激光器的显示名称（其他页面同步显示）' }) {
          ForEach(this.nameRows(), (n: number) => {
            Row() {
              Text('激光 ' + n)
                .fontSize(12)
                .fontColor(Tokens.TextSecondary)
                .width(56)
              TextInput({ text: this.names[n - 1], placeholder: '名称' })
                .fontSize(13)
                .layoutWeight(1)
                .onChange((v: string): void => {
                  this.updateName(n, v);
                })
              GlassButton({
                text: '保存',
                primary: false,
                onClick: (): void => this.saveName(n)
              })
                .margin({ left: 8 })
            }
            .width('100%')
            .margin({ top: n === 1 ? 0 : 8 })
          }, (n: number) => 'name' + n)
        }

        // 连接设置
        GlassCard({ title: '连接设置' }) {
          TextInput({ text: this.ip, placeholder: 'IP 地址' })
            .fontSize(13)
            .onChange((v: string): void => {
              this.ip = v;
            })
          TextInput({ text: this.port, placeholder: '端口' })
            .fontSize(13)
            .margin({ top: 10 })
            .onChange((v: string): void => {
              this.port = v;
            })
          Row({ space: 8 }) {
            Text('模式')
              .fontSize(12)
              .fontColor(Tokens.TextSecondary)
            GlassPill({
              text: '非连接式',
              selected: this.mode === 0,
              onClick: (): void => {
                this.mode = 0;
              }
            })
            GlassPill({
              text: '连接式',
              selected: this.mode === 1,
              onClick: (): void => {
                this.mode = 1;
              }
            })
          }
          .width('100%')
          .margin({ top: 10 })

          Row({ space: 10 }) {
            GlassButton({
              text: '保存',
              primary: true,
              onClick: (): void => this.saveConn()
            })
              .layoutWeight(1)
            GlassButton({
              text: '测试连接',
              primary: false,
              enabled: !this.testing,
              onClick: (): void => this.testConn()
            })
              .layoutWeight(1)
          }
          .width('100%')
          .margin({ top: 12 })
        }

        // 关于
        GlassCard({ title: '关于' }) {
          Row() {
            Column() {
              Text('CIP激光通讯')
                .fontSize(15)
                .fontWeight(FontWeight.Bold)
                .fontColor(Tokens.TextPrimary)
              Text('CIP 参数工作台 · HarmonyOS 移植版')
                .fontSize(11)
                .fontColor(Tokens.TextSecondary)
            }
            .alignItems(HorizontalAlign.Start)
            .layoutWeight(1)
            Text('v5.3')
              .fontSize(14)
              .fontWeight(FontWeight.Bold)
              .fontColor(Tokens.AccentDark)
          }
          .width('100%')
        }

        // 操作日志（在「关于」下方）
        GlassCard({ title: '操作日志', subtitle: '读写/连接记录（最近 300 条）' }) {
          Scroll() {
            Column() {
              const lines = this.recentLogs();
              if (lines.length === 0) {
                Text('暂无日志')
                  .fontSize(11)
                  .fontColor(Tokens.TextMuted)
              } else {
                ForEach(lines, (line: string) => {
                  Text(line)
                    .fontSize(10)
                    .fontColor(Tokens.TextSecondary)
                    .width('100%')
                }, (line: string, i: number) => 'log' + i + line)
              }
            }
            .width('100%')
            .alignItems(HorizontalAlign.Start)
          }
          .width('100%')
          .height(170)
          .scrollable(ScrollDirection.Vertical)
          .scrollBar(BarState.Off)

          Row({ space: 10 }) {
            GlassButton({
              text: '导出 TXT',
              primary: false,
              onClick: (): void => {
                this.exportTxt();
              }
            })
              .layoutWeight(1)
            GlassButton({
              text: '导出 CSV',
              primary: false,
              onClick: (): void => {
                this.exportCsv();
              }
            })
              .layoutWeight(1)
          }
          .width('100%')
          .margin({ top: 8 })
        }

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
