import { Tokens } from './Theme';

/**
 * 玻璃组件库：ArkUI 自带半透明/毛玻璃能力实现（Android 版 backdrop 液态玻璃的近似）：
 * 半透明白填充 + backdropBlur 背景模糊 + 细边框 + 阴影 + 圆角。
 * 不追求像素级一致，布局与交互对齐安卓版。
 */

/** 玻璃卡片（分组卡/指标卡通用）。 */
@Component
export struct GlassCard {
  title: string = '';
  subtitle: string = '';
  @BuilderParam content: () => void = this.defaultContent;

  @Builder
  defaultContent() {
  }

  build() {
    Column() {
      if (this.title !== '') {
        Row() {
          Text(this.title)
            .fontSize(14)
            .fontWeight(FontWeight.Medium)
            .fontColor(Tokens.TextPrimary)
          Blank()
          if (this.subtitle !== '') {
            Text(this.subtitle)
              .fontSize(10)
              .fontColor(Tokens.TextMuted)
          }
        }
        .width('100%')
        Blank().height(8)
      }
      this.content()
    }
    .width('100%')
    .padding(14)
    .borderRadius(20)
    .backgroundColor(Tokens.GlassFill)
    .backdropBlur(10)
    .border({ width: 1, color: Tokens.EdgeBlue })
    .shadow({ radius: 16, color: 'rgba(10,30,60,0.10)', offsetY: 4 })
  }
}

/** 玻璃胶囊（状态/选择 chips）。 */
@Component
export struct GlassPill {
  text: string = '';
  selected: boolean = false;
  enabled: boolean = true;
  fill: string = '';
  onClick: () => void = (): void => {
  };

  build() {
    Text(this.text)
      .fontSize(12)
      .fontWeight(this.selected ? FontWeight.Bold : FontWeight.Normal)
      .fontColor(this.selected ? Tokens.AccentDark : Tokens.TextPrimary)
      .padding({ left: 12, right: 12, top: 6, bottom: 6 })
      .borderRadius(16)
      .backgroundColor(this.selected
        ? 'rgba(0,96,223,0.12)'
        : (this.fill !== '' ? this.fill : Tokens.GlassFill))
      .border({ width: 1, color: this.selected ? 'rgba(0,96,223,0.35)' : Tokens.EdgeBlue })
      .enabled(this.enabled)
      .opacity(this.enabled ? 1 : 0.5)
      .onClick(() => {
        if (this.enabled) {
          this.onClick();
        }
      })
  }
}

/** 玻璃按钮。 */
@Component
export struct GlassButton {
  text: string = '';
  primary: boolean = true;
  enabled: boolean = true;
  fill: string = '';
  onClick: () => void = (): void => {
  };

  build() {
    Text(this.text)
      .fontSize(13)
      .fontWeight(FontWeight.Medium)
      .fontColor(this.primary ? '#FFFFFF' : Tokens.AccentDark)
      .textAlign(TextAlign.Center)
      .height(36)
      .padding({ left: 12, right: 12 })
      .borderRadius(18)
      .backgroundColor(this.primary
        ? (this.fill !== '' ? this.fill : Tokens.Accent)
        : Tokens.GlassFill)
      .border({ width: 1, color: this.primary ? (this.fill !== '' ? this.fill : Tokens.Accent) : Tokens.EdgeBlue })
      .enabled(this.enabled)
      .opacity(this.enabled ? 1 : 0.45)
      .onClick(() => {
        if (this.enabled) {
          this.onClick();
        }
      })
  }
}

/** 参数行（名称+地址 左，数值+单位 右）。 */
@Component
export struct FieldRow {
  name: string = '';
  address: string = '';
  valueText: string = '';
  unit: string = '';
  dirty: boolean = false;
  onClick: (() => void) | null = null;

  build() {
    Row() {
      Column() {
        Row() {
          Text(this.name)
            .fontSize(13)
            .fontColor(Tokens.TextPrimary)
          if (this.dirty) {
            Text('●')
              .fontSize(9)
              .fontColor(Tokens.Warn)
              .margin({ left: 5 })
          }
        }
        Text(this.address)
          .fontSize(10)
          .fontColor(Tokens.TextMuted)
      }
      .alignItems(HorizontalAlign.Start)
      .layoutWeight(1)

      Text(this.valueText)
        .fontSize(14)
        .fontWeight(FontWeight.Medium)
        .fontColor(this.dirty ? Tokens.AccentDark : Tokens.TextPrimary)
      Text(this.unit.length > 0 ? ' ' + this.unit : '')
        .fontSize(10)
        .fontColor(Tokens.TextSecondary)
    }
    .width('100%')
    .padding({ top: 7, bottom: 7 })
    .alignItems(VerticalAlign.Center)
    .border({ width: { bottom: 0.5 }, color: Tokens.Divider })
    .onClick(() => {
      if (this.onClick !== null) {
        this.onClick();
      }
    })
  }
}

/** 编辑弹窗（覆盖层实现，避免 CustomDialogController 的复杂性）：单输入框。 */
@Component
export struct EditOverlay {
  title: string = '';
  unit: string = '';
  initial: string = '';
  onCancel: () => void = (): void => {
  };
  onOk: (text: string) => void = (t: string): void => {
  };
  @State text: string = '';

  aboutToAppear(): void {
    this.text = this.initial;
  }

  build() {
    Stack({ alignContent: Alignment.Center }) {
      Column()
        .width('100%')
        .height('100%')
        .backgroundColor('rgba(20,30,50,0.30)')
        .onClick(() => {
          this.onCancel();
        })
      Column() {
        Text(this.title)
          .fontSize(14)
          .fontWeight(FontWeight.Bold)
          .fontColor(Tokens.TextPrimary)
        TextInput({ text: this.text, placeholder: '新值（' + this.unit + '）' })
          .fontSize(14)
          .margin({ top: 12 })
          .onChange((v: string) => {
            this.text = v;
          })
        Row() {
          GlassButton({ text: '取消', primary: false, onClick: (): void => this.onCancel() })
            .layoutWeight(1)
          GlassButton({ text: '写入', primary: true, onClick: (): void => this.onOk(this.text) })
            .layoutWeight(1)
            .margin({ left: 10 })
        }
        .width('100%')
        .margin({ top: 14 })
      }
      .width('82%')
      .padding(18)
      .borderRadius(20)
      .backgroundColor('rgba(255,255,255,0.96)')
      .shadow({ radius: 24, color: 'rgba(10,30,60,0.25)', offsetY: 8 })
    }
    .width('100%')
    .height('100%')
  }
}

/** 双输入框编辑弹窗（极耳间距行：长度 + 极耳参数）。 */
@Component
export struct RowEditOverlay {
  title: string = '';
  lenInitial: string = '';
  paramInitial: string = '';
  onCancel: () => void = (): void => {
  };
  onOk: (lenText: string, paramText: string) => void = (l: string, p: string): void => {
  };
  @State lenText: string = '';
  @State paramText: string = '';

  aboutToAppear(): void {
    this.lenText = this.lenInitial;
    this.paramText = this.paramInitial;
  }

  build() {
    Stack({ alignContent: Alignment.Center }) {
      Column()
        .width('100%')
        .height('100%')
        .backgroundColor('rgba(20,30,50,0.30)')
        .onClick(() => {
          this.onCancel();
        })
      Column() {
        Text(this.title)
          .fontSize(14)
          .fontWeight(FontWeight.Bold)
          .fontColor(Tokens.TextPrimary)
          .margin({ bottom: 12 })
        TextInput({ text: this.lenText, placeholder: '间距（mm）' })
          .fontSize(14)
          .onChange((v: string) => {
            this.lenText = v;
          })
        TextInput({ text: this.paramText, placeholder: '极耳参数（1~100）' })
          .fontSize(14)
          .margin({ top: 10 })
          .onChange((v: string) => {
            this.paramText = v;
          })
        Row() {
          GlassButton({ text: '取消', primary: false, onClick: (): void => this.onCancel() })
            .layoutWeight(1)
          GlassButton({
            text: '写入',
            primary: true,
            onClick: (): void => this.onOk(this.lenText, this.paramText)
          })
            .layoutWeight(1)
            .margin({ left: 10 })
        }
        .width('100%')
        .margin({ top: 14 })
      }
      .width('82%')
      .padding(18)
      .borderRadius(20)
      .backgroundColor('rgba(255,255,255,0.96)')
      .shadow({ radius: 24, color: 'rgba(10,30,60,0.25)', offsetY: 8 })
    }
    .width('100%')
    .height('100%')
  }
}
