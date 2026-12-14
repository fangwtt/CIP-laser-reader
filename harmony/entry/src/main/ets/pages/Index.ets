import { AppState } from '../core/AppState';
import { ST_CONNECTED, ST_CONNECTING } from '../core/CipSession';
import { Tokens } from '../ui/Theme';
import { GlassPill, GlassButton } from '../ui/GlassComponents';
import { HomePage } from './HomePage';
import { LaserParamsPage } from './LaserParamsPage';
import { PolePage } from './PolePage';
import { RecipePage } from './RecipePage';
import { SettingsPage } from './SettingsPage';

/**
 * 根页面：顶部状态胶囊 + 标题 + 流水通知（文字滚动）+ 读取本页/套用按钮、
 * 激光 chips、五页签 TabBar（首页/激光参数/极耳极片/配方/设置）+ TabContent 五页。
 * 页面切换：Tabs.onChange 同步 AppState.page；
 * 各页 onVisibleAreaChange 对齐安卓版页面生命周期（自动读当前页）。
 */
@Entry
@Component
struct Index {
  @State status: number = 0;
  @State notice: string = '';
  @State laser: number = 1;
  @State laserCount: number = 8;
  @State pendingWrites: number = 0;
  @State pageIndex: number = 0;

  aboutToAppear(): void {
    const app = AppState.get();
    this.status = app.status;
    this.notice = app.notice;
    this.laser = app.laser;
    this.laserCount = app.laserCount;
    this.pendingWrites = app.pendingWrites;
    app.onStatus((s: number): void => {
      this.status = s;
    });
    app.onNotice((msg: string): void => {
      this.notice = msg;
    });
    app.onLaser((n: number): void => {
      this.laser = n;
    });
    app.onLaserCount((n: number): void => {
      this.laserCount = n;
    });
    app.onPendingWrites((n: number): void => {
      this.pendingWrites = n;
    });
  }

  private statusText(): string {
    return AppState.get().session.statusText();
  }

  private statusColor(): string {
    switch (this.status) {
      case ST_CONNECTED:
        return Tokens.Ok;
      case ST_CONNECTING:
        return Tokens.Warn;
      default:
        return this.status === 3 ? Tokens.Error : Tokens.TextMuted;
    }
  }

  private laserRange(): number[] {
    const out: number[] = [];
    for (let n = 1; n <= this.laserCount; n++) {
      out.push(n);
    }
    return out;
  }

  @Builder
  tabBuilder(idx: number, label: string) {
    Column() {
      Text(label)
        .fontSize(12)
        .fontWeight(this.pageIndex === idx ? FontWeight.Bold : FontWeight.Normal)
        .fontColor(this.pageIndex === idx ? Tokens.AccentDark : Tokens.TextSecondary)
    }
    .width('100%')
    .height('100%')
    .justifyContent(FlexAlign.Center)
  }

  build() {
    Column() {
      // ---------------------------------------------------------------- 顶部
      Column() {
        Row() {
          // 状态胶囊
          Row() {
            Circle({ width: 8, height: 8 })
              .fill(this.statusColor())
            Text(this.statusText())
              .fontSize(12)
              .fontWeight(FontWeight.Medium)
              .fontColor(this.statusColor())
              .margin({ left: 5 })
          }
          .padding({ left: 10, right: 10, top: 5, bottom: 5 })
          .borderRadius(14)
          .backgroundColor('rgba(255,255,255,0.5)')
          .border({ width: 1, color: Tokens.EdgeBlue })

          // 标题 + 流水通知（marquee 文字滚动）
          Column() {
            Text('CIP激光通讯')
              .fontSize(15)
              .fontWeight(FontWeight.Bold)
              .fontColor(Tokens.TextPrimary)
              .maxLines(1)
            if (this.notice !== '') {
              Text(this.notice)
                .fontSize(12)
                .fontWeight(FontWeight.Bold)
                .fontColor(Tokens.AccentDark)
                .maxLines(1)
                .textOverflow({ overflow: TextOverflow.Marquee })
                .width('100%')
            }
          }
          .layoutWeight(1)
          .margin({ left: 8 })
          .alignItems(HorizontalAlign.Start)

          // 连接/断开
          if (this.status === ST_CONNECTED) {
            GlassButton({
              text: '断开',
              primary: false,
              onClick: (): void => AppState.get().disconnectManual()
            })
          } else {
            GlassButton({
              text: '连接',
              primary: true,
              enabled: this.status !== ST_CONNECTING,
              onClick: (): void => AppState.get().connectManual()
            })
          }
          GlassButton({
            text: '读取本页',
            primary: false,
            enabled: this.status === ST_CONNECTED,
            onClick: (): void => AppState.get().requestRead()
          })
            .margin({ left: 6 })
          GlassButton({
            text: '套用',
            primary: true,
            fill: Tokens.ApplyFill,
            enabled: this.pendingWrites === 0,
            onClick: (): void => AppState.get().apply()
          })
            .margin({ left: 6 })
        }
        .width('100%')

        // 激光 L1~Ln chips（横向滚动）
        Scroll() {
          Row({ space: 8 }) {
            ForEach(this.laserRange(), (n: number) => {
              GlassPill({
                text: AppState.get().laserLabel(n),
                selected: n === this.laser,
                onClick: (): void => AppState.get().selectLaser(n)
              })
            }, (n: number) => 'laser' + n)
          }
          .padding({ left: 1, right: 1 })
        }
        .scrollable(ScrollDirection.Horizontal)
        .scrollBar(BarState.Off)
        .width('100%')
        .margin({ top: 6 })
      }
      .width('100%')
      .padding({ left: 12, right: 12, top: 6, bottom: 6 })

      // ---------------------------------------------------------------- 五页签
      Tabs({ barPosition: BarPosition.End, index: this.pageIndex }) {
        TabContent() {
          HomePage()
        }
        .tabBar(this.tabBuilder(0, '首页'))

        TabContent() {
          LaserParamsPage()
        }
        .tabBar(this.tabBuilder(1, '激光参数'))

        TabContent() {
          PolePage()
        }
        .tabBar(this.tabBuilder(2, '极耳极片'))

        TabContent() {
          RecipePage()
        }
        .tabBar(this.tabBuilder(3, '配方'))

        TabContent() {
          SettingsPage()
        }
        .tabBar(this.tabBuilder(4, '设置'))
      }
      .layoutWeight(1)
      .width('100%')
      .scrollable(false)
      .barBackgroundColor('rgba(255,255,255,0.55)')
      .onChange((index: number) => {
        this.pageIndex = index;
        AppState.get().selectPage(index);
      })
    }
    .width('100%')
    .height('100%')
    .linearGradient({
      angle: 180,
      colors: [[Tokens.BgTop, 0.0], [Tokens.BgBottom, 0.6], [Tokens.BgDeep, 1.0]]
    })
  }
}
