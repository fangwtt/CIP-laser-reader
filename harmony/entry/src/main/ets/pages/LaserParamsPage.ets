import { AppState } from '../core/AppState';
import { Ui } from '../core/Ui';
import { GlassCard, FieldRow, EditOverlay } from '../ui/GlassComponents';

/**
 * 激光参数页：切割示意图 + 两列玻璃分组卡（A~E 切割段、定位孔）+ 单列卡（激光参数）。
 * 首次进入/切换激光/读取本页/套用后自动读本页；字段点击弹窗写单地址（未自动套用）。
 */

class FieldDef {
  readonly name: string;
  readonly index: number;
  readonly unit: string;

  constructor(name: string, index: number, unit: string) {
    this.name = name;
    this.index = index;
    this.unit = unit;
  }
}

class GroupDef {
  readonly title: string;
  readonly fields: FieldDef[];
  readonly wide: boolean;

  constructor(title: string, fields: FieldDef[], wide: boolean = false) {
    this.title = title;
    this.fields = fields;
    this.wide = wide;
  }
}

const PARAM_GROUPS: GroupDef[] = [
  new GroupDef('极耳顶部切割(A)', [
    new FieldDef('极耳顶部功率', 444, '%'),
    new FieldDef('极耳顶部频率', 445, 'kHz')
  ]),
  new GroupDef('箔材切割(B)', [
    new FieldDef('箔材功率', 1, '%'),
    new FieldDef('箔材频率', 267, 'kHz')
  ]),
  new GroupDef('削薄切割(C)', [
    new FieldDef('削薄高度', 423, 'mm'),
    new FieldDef('削薄功率', 424, '%'),
    new FieldDef('削薄频率', 425, 'kHz')
  ]),
  new GroupDef('基材切割(D)', [
    new FieldDef('基材高度', 278, 'mm'),
    new FieldDef('基材功率', 280, '%'),
    new FieldDef('基材频率', 405, 'kHz')
  ]),
  new GroupDef('直线切割(E)', [
    new FieldDef('直线功率', 446, '%'),
    new FieldDef('直线频率', 447, 'kHz')
  ]),
  new GroupDef('定位孔切割参数', [
    new FieldDef('定位孔功率', 409, '%'),
    new FieldDef('定位孔频率', 410, 'kHz')
  ]),
  new GroupDef('激光参数（单列）', [
    new FieldDef('激光波型', 406, '0~63'),
    new FieldDef('激光速度', 0, 'mm/s'),
    new FieldDef('激光功率', 421, '%'),
    new FieldDef('激光频率', 2, 'kHz'),
    new FieldDef('激光占空比', 3, '%'),
    new FieldDef('光学脉宽', 9, 'us')
  ], true)
];

class EditRequest {
  readonly name: string;
  readonly tag: string;
  readonly index: number;
  readonly unit: string;
  readonly initial: string;

  constructor(name: string, tag: string, index: number, unit: string, initial: string) {
    this.name = name;
    this.tag = tag;
    this.index = index;
    this.unit = unit;
    this.initial = initial;
  }
}

@Component
export struct LaserParamsPage {
  @State tag: string = 'A1';
  @State values: Map<string, number | null> = new Map();
  @State reading: boolean = false;
  @State writing: boolean = false;
  @State editing: EditRequest | null = null;
  private shownOnce: boolean = false;

  aboutToAppear(): void {
    const app = AppState.get();
    this.tag = app.session.tagA();
    app.onLaser((n: number): void => {
      this.tag = 'A' + n;
      this.readAll();
    });
    app.onReadRequest((n: number): void => {
      this.readAll();
    });
    app.onRefreshTick((n: number): void => {
      this.readAll();
    });
  }

  private readAll(): void {
    if (this.reading || this.writing) {
      return;
    }
    this.reading = true;
    let total = 0;
    for (const g of PARAM_GROUPS) {
      total += g.fields.length;
    }
    let remaining = total;
    const session = AppState.get().session;
    for (const g of PARAM_GROUPS) {
      for (const f of g.fields) {
        session.readValue(this.tag, f.index, (t: string, i: number, v: number | null): void => {
          this.values.set(t + '|' + i, v);
          remaining--;
          if (remaining <= 0) {
            this.reading = false;
            AppState.get().toast('已读取本页 ' + total + ' 项');
          }
        });
      }
    }
  }

  private openEdit(f: FieldDef): void {
    const k = this.tag + '|' + f.index;
    const cur = this.values.get(k);
    const initial = cur === undefined || cur === null ? '' : Ui.trimNum(cur);
    this.editing = new EditRequest(f.name, this.tag, f.index, f.unit, initial);
  }

  private commitEdit(text: string): void {
    const req = this.editing;
    if (req === null) {
      return;
    }
    const v = Ui.parseNumber(text);
    if (v === null) {
      AppState.get().toast('无效数值');
      return;
    }
    const session = AppState.get().session;
    session.write(req.tag, req.index, v, (ok: number, msg: string): void => {
      if (ok > 0) {
        this.values.set(req.tag + '|' + req.index, v);
        AppState.get().toast('已写入 1 个地址（未自动套用）');
        this.editing = null;
      } else {
        AppState.get().toast('写入失败：' + msg);
      }
    });
  }

  private narrowGroups(): GroupDef[] {
    const out: GroupDef[] = [];
    for (const g of PARAM_GROUPS) {
      if (!g.wide) {
        out.push(g);
      }
    }
    return out;
  }

  private wideGroups(): GroupDef[] {
    const out: GroupDef[] = [];
    for (const g of PARAM_GROUPS) {
      if (g.wide) {
        out.push(g);
      }
    }
    return out;
  }

  @Builder
  GroupCardBuilder(g: GroupDef) {
    GlassCard({ title: g.title }) {
      ForEach(g.fields, (f: FieldDef) => {
        FieldRow({
          name: f.name,
          address: this.tag + '[' + f.index + ']',
          valueText: this.fieldValue(f),
          unit: f.unit,
          dirty: false,
          onClick: (): void => this.openEdit(f)
        })
      }, (f: FieldDef) => this.tag + '|' + f.index)
    }
  }

  private fieldValue(f: FieldDef): string {
    const cur = this.values.get(this.tag + '|' + f.index);
    const v = cur === undefined ? null : cur;
    return Ui.valueText(v, f.unit);
  }

  build() {
    Stack({ alignContent: Alignment.Center }) {
      Scroll() {
        Column({ space: 10 }) {
          // 切割示意图
          GlassCard({ title: '切割示意图', subtitle: 'A/B/C/D/E 切割段' }) {
            Image($rawfile('laser_diagram.png'))
              .width('100%')
              .height(220)
              .objectFit(ImageFit.Contain)
          }

          // 两列玻璃分组卡
          ForEach(this.narrowGroups(), (g: GroupDef, i: number) => {
            if (i % 2 === 0) {
              Row({ space: 10 }) {
                Column() {
                  this.GroupCardBuilder(g)
                }
                .layoutWeight(1)
                if (i + 1 < this.narrowGroups().length) {
                  Column() {
                    this.GroupCardBuilder(this.narrowGroups()[i + 1])
                  }
                  .layoutWeight(1)
                } else {
                  Column().layoutWeight(1)
                }
              }
              .width('100%')
            }
          }, (g: GroupDef) => 'narrow' + g.title)

          // 单列卡
          ForEach(this.wideGroups(), (g: GroupDef) => {
            this.GroupCardBuilder(g)
          }, (g: GroupDef) => 'wide' + g.title)

          Blank().height(8)
        }
        .width('100%')
        .padding({ left: 12, right: 12, top: 6, bottom: 6 })
      }
      .width('100%')
      .height('100%')
      .scrollable(ScrollDirection.Vertical)
      .scrollBar(BarState.Off)
      .onVisibleAreaChange([0, 1], (isVisible: boolean, ratio: number) => {
        if (!isVisible) {
          return;
        }
        if (!this.shownOnce) {
          this.shownOnce = true;
          this.readAll();
          return;
        }
        this.readAll();
      })

      if (this.editing !== null) {
        EditOverlay({
          title: this.editing.name + ' · ' + this.editing.tag + '[' + this.editing.index + ']',
          unit: this.editing.unit,
          initial: this.editing.initial,
          onCancel: (): void => {
            this.editing = null;
          },
          onOk: (text: string): void => {
            this.commitEdit(text);
          }
        })
      }
    }
    .width('100%')
    .height('100%')
  }
}
