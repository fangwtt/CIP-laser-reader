import { AppState } from '../core/AppState';
import { Tokens } from '../ui/Theme';
import { GlassCard, GlassPill, GlassButton } from '../ui/GlassComponents';

/**
 * 配方页：配方号 1~10 chips。
 * 载入 = 写 A[9]=n → 300ms → 写 A[7]=1；
 * 保存 = 写 A[10]=n → 300ms → 写 A[7]=1；
 * 两步串行、第一步失败中止，写后轮询 A[13]（0=处理中，1=完成，最多 5s）。
 */
@Component
export struct RecipePage {
  @State recipe: number = 1;
  @State busy: boolean = false;
  @State lastResult: string = '';
  @State lastOk: boolean = false;

  private runPair(load: boolean): void {
    if (this.busy) {
      return;
    }
    this.busy = true;
    this.lastResult = '';
    const label = load ? '载入' : '保存';
    const session = AppState.get().session;
    session.recipeSequence(load, this.recipe, (ok: number, msg: string): void => {
      this.busy = false;
      if (ok === 2) {
        this.lastOk = true;
        this.lastResult = '配方 ' + this.recipe + ' ' + label + ' 成功（A[13]=1，已完成）';
        AppState.get().toast(this.lastResult);
      } else {
        this.lastOk = false;
        this.lastResult = '配方 ' + this.recipe + ' ' + label + '：' + msg;
        AppState.get().toast(this.lastResult);
      }
    });
  }

  private recipes(a: number, b: number): number[] {
    const out: number[] = [];
    for (let n = a; n <= b; n++) {
      out.push(n);
    }
    return out;
  }

  build() {
    Scroll() {
      Column({ space: 10 }) {
        GlassCard({ title: '配方号', subtitle: '1~10' }) {
          Row({ space: 8 }) {
            ForEach(this.recipes(1, 5), (n: number) => {
              GlassPill({
                text: String(n),
                selected: n === this.recipe,
                onClick: (): void => {
                  this.recipe = n;
                }
              })
                .layoutWeight(1)
            }, (n: number) => 'recipeA' + n)
          }
          .width('100%')

          Row({ space: 8 }) {
            ForEach(this.recipes(6, 10), (n: number) => {
              GlassPill({
                text: String(n),
                selected: n === this.recipe,
                onClick: (): void => {
                  this.recipe = n;
                }
              })
                .layoutWeight(1)
            }, (n: number) => 'recipeB' + n)
          }
          .width('100%')
          .margin({ top: 8 })
        }

        GlassCard({ title: '配方操作', subtitle: '当前：配方 ' + this.recipe }) {
          Text('载入：写 A[9]=' + this.recipe + ' → 300ms → 写 A[7]=1')
            .fontSize(11)
            .fontColor(Tokens.TextSecondary)
          Text('保存：写 A[10]=' + this.recipe + ' → 300ms → 写 A[7]=1')
            .fontSize(11)
            .fontColor(Tokens.TextSecondary)

          Row({ space: 10 }) {
            GlassButton({
              text: '载入配方 ' + this.recipe,
              primary: true,
              enabled: !this.busy,
              onClick: (): void => this.runPair(true)
            })
              .layoutWeight(1)
            GlassButton({
              text: '保存配方 ' + this.recipe,
              primary: false,
              enabled: !this.busy,
              onClick: (): void => this.runPair(false)
            })
              .layoutWeight(1)
          }
          .width('100%')
          .margin({ top: 12 })

          if (this.lastResult !== '') {
            Text(this.lastResult)
              .fontSize(12)
              .fontColor(this.lastOk ? Tokens.Ok : Tokens.Error)
              .margin({ top: 10 })
          }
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
