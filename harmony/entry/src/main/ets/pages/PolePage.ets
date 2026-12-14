import common from '@ohos.app.ability.common';
import { AppState } from '../core/AppState';
import { Catalog, CatalogEntry } from '../core/Catalog';
import { Ui } from '../core/Ui';
import { TagChunk } from '../cip/TagChunk';
import { Tokens } from '../ui/Theme';
import { GlassCard, GlassPill, GlassButton, FieldRow, EditOverlay, RowEditOverlay } from '../ui/GlassComponents';

/**
 * 极耳极片页：
 * - 极耳梯形示意图 + C/D 组切换（切换自动读）；
 * - C/D 参数组（1~100 组 × 16 项，◀/▶/选择器/读取，切换自动读）；
 * - 极耳间距 L1~L140 表：20/页分页（翻页自动读）、地址列双地址 A[间距]/A[极耳参数]、
 *   段数/起始段数/总段长修改量三个字段、极片总长度 A[276] 只读；
 * - 切换激光/读取本页/套用后自动读。
 *
 * 地址映射（设备专用）：lenIdx(n) = n<=100 ? 44+n : 49+n；paramIdx(n) = n<=100 ? 282+n : 89+n。
 */

const TOTAL_PAGES = 7;

class EditCdRequest {
  readonly entry: CatalogEntry;
  readonly tag: string;
  readonly initial: string;

  constructor(entry: CatalogEntry, tag: string, initial: string) {
    this.entry = entry;
    this.tag = tag;
    this.initial = initial;
  }
}

class EditSegRequest {
  readonly label: string;
  readonly idx: number;
  readonly unit: string;
  readonly initial: string;

  constructor(label: string, idx: number, unit: string, initial: string) {
    this.label = label;
    this.idx = idx;
    this.unit = unit;
    this.initial = initial;
  }
}

@Component
export struct PolePage {
  @State tag: string = 'A1';
  @State cdMode: string = 'C';
  @State cdGroup: number = 1;
  @State cdValues: Map<string, number | null> = new Map();
  @State cdReading: boolean = false;
  @State editCd: EditCdRequest | null = null;
  @State showGroupPicker: boolean = false;

  @State @Watch('onTablePage') tablePage: number = 0;
  @State tabValues: Map<string, number | null> = new Map();
  @State selected: Map<number, boolean> = new Map();
  @State dirtyLen: Map<number, number> = new Map();
  @State dirtyParam: Map<number, number> = new Map();
  @State tableBusy: boolean = false;
  @State editRow: number | null = null;
  @State editSegField: EditSegRequest | null = null;

  @State catalog: Catalog | null = null;
  private shownOnce: boolean = false;

  aboutToAppear(): void {
    const app = AppState.get();
    this.tag = app.session.tagA();
    app.onLaser((n: number): void => {
      this.tag = 'A' + n;
      this.readTablePage();
    });
    app.onReadRequest((n: number): void => {
      this.readCd();
      this.readTablePage();
    });
    app.onRefreshTick((n: number): void => {
      this.readCd();
      this.readTablePage();
    });
    const ctx = getContext(this) as common.UIAbilityContext;
    Catalog.load(ctx).then((c: Catalog): void => {
      this.catalog = c;
    }).catch((): void => {
      AppState.get().toast('参数目录加载失败：catalog.json 读取失败');
    });
  }

  // ------------------------------------------------------------------ 地址映射

  private lenIdx(n: number): number {
    return n <= 100 ? 44 + n : 49 + n;
  }

  private paramIdx(n: number): number {
    return n <= 100 ? 282 + n : 89 + n;
  }

  // ------------------------------------------------------------------ 读取

  private readCd(): void {
    if (this.cdReading) {
      return;
    }
    this.cdReading = true;
    const start = (this.cdGroup - 1) * 16;
    let remaining = 2;
    const session = AppState.get().session;
    const onChunk = (t: string, i: number, chunk: TagChunk | null): void => {
      if (chunk !== null) {
        for (let k = 0; k < chunk.values.length; k++) {
          this.cdValues.set(t + '|' + (i + k), chunk.values[k]);
        }
      }
      remaining--;
      if (remaining <= 0) {
        this.cdReading = false;
      }
    };
    session.readRange('C', start, 16, onChunk);
    session.readRange('D', start, 16, onChunk);
  }

  private readTablePage(): void {
    if (this.tableBusy) {
      return;
    }
    this.tableBusy = true;
    const startN = this.tablePage * 20 + 1;
    const endN = startN + 19;
    const lenStart = this.lenIdx(startN);
    const paramStart = this.paramIdx(startN);
    let remaining = 6;
    const session = AppState.get().session;
    const onChunk = (t: string, i: number, chunk: TagChunk | null): void => {
      if (chunk !== null) {
        for (let k = 0; k < chunk.values.length; k++) {
          this.tabValues.set(t + '|' + (i + k), chunk.values[k]);
        }
      }
      remaining--;
      if (remaining <= 0) {
        this.tableBusy = false;
        AppState.get().toast('已读取本页 L' + startN + '~L' + endN);
      }
    };
    session.readRange(this.tag, lenStart, 20, onChunk);
    session.readRange(this.tag, paramStart, 20, onChunk);
    session.readRange(this.tag, 255, 1, onChunk); // 段数
    session.readRange(this.tag, 418, 1, onChunk); // 起始段数
    session.readRange(this.tag, 439, 1, onChunk); // 总段长修改量
    session.readRange(this.tag, 276, 1, onChunk); // 极片总长度
  }

  // ------------------------------------------------------------------ 写入

  /** 写 C/D 单项。 */
  private commitCd(text: string): void {
    const req = this.editCd;
    if (req === null) {
      return;
    }
    const v = Ui.parseNumber(text);
    if (v === null) {
      AppState.get().toast('无效数值');
      return;
    }
    const session = AppState.get().session;
    session.write(req.tag, req.entry.index, v, (ok: number, msg: string): void => {
      if (ok > 0) {
        this.cdValues.set(req.tag + '|' + req.entry.index, v);
        AppState.get().toast('已写入 1 个地址（未自动套用）');
        this.editCd = null;
      } else {
        AppState.get().toast('写入失败：' + msg);
      }
    });
  }

  /** 写段字段（段数/起始段数/总段长修改量）。 */
  private commitSeg(text: string): void {
    const req = this.editSegField;
    if (req === null) {
      return;
    }
    const v = Ui.parseNumber(text);
    if (v === null) {
      AppState.get().toast('无效数值');
      return;
    }
    const session = AppState.get().session;
    session.write(this.tag, req.idx, v, (ok: number, msg: string): void => {
      if (ok > 0) {
        this.tabValues.set(this.tag + '|' + req.idx, v);
        AppState.get().toast(req.label + ' 已写入 ' + this.tag + '[' + req.idx + '] = ' + Ui.trimNum(v) + '（未自动套用）');
        this.editSegField = null;
      } else {
        AppState.get().toast('写入失败：' + msg);
      }
    });
  }

  /** 写 L 行（长度 / 使用参数）。 */
  private commitRow(lenText: string, paramText: string): void {
    const n = this.editRow;
    if (n === null) {
      return;
    }
    const lenV = Ui.parseNumber(lenText);
    const paramV = Ui.parseNumber(paramText);
    if (lenV === null || paramV === null) {
      AppState.get().toast('无效数值');
      return;
    }
    const lenKey = this.tag + '|' + this.lenIdx(n);
    const paramKey = this.tag + '|' + this.paramIdx(n);
    const curLen = this.tabValues.get(lenKey);
    const curParam = this.tabValues.get(paramKey);
    const lenChanged = lenV !== (curLen === undefined ? null : curLen);
    const paramChanged = paramV !== (curParam === undefined ? null : curParam);
    const session = AppState.get().session;

    let ok = 0;
    let done = 0;
    let total = 0;
    if (lenChanged) {
      total++;
    }
    if (paramChanged) {
      total++;
    }
    if (total === 0) {
      AppState.get().toast('数值未变化');
      this.editRow = null;
      return;
    }
    const onDone = (): void => {
      done++;
      if (done >= total) {
        AppState.get().toast('已写入 ' + ok + ' 个地址（未自动套用）');
        this.editRow = null;
      }
    };
    if (lenChanged) {
      session.write(this.tag, this.lenIdx(n), lenV, (okCount: number, msg: string): void => {
        if (okCount > 0) {
          ok++;
          this.tabValues.set(lenKey, lenV);
          this.dirtyLen.delete(n);
        }
        onDone();
      });
    }
    if (paramChanged) {
      session.write(this.tag, this.paramIdx(n), paramV, (okCount: number, msg: string): void => {
        if (okCount > 0) {
          ok++;
          this.tabValues.set(paramKey, paramV);
          this.dirtyParam.delete(n);
        }
        onDone();
      });
    }
  }

  // ------------------------------------------------------------------ 渲染辅助

  /** 翻页自动读当前页（对齐 Kotlin LaunchedEffect(tablePage)）。 */
  onTablePage(): void {
    this.readTablePage();
  }

  private cdEntries(): CatalogEntry[] {
    if (this.catalog === null) {
      return [];
    }
    const g = this.cdMode === 'C' ? 'c' : 'd';
    const filtered = this.catalog.group(g).filter((e: CatalogEntry): boolean => e.subgroup === this.cdGroup);
    return filtered.sort((a: CatalogEntry, b: CatalogEntry): number => a.slot - b.slot);
  }

  private pageRows(): number[] {
    const out: number[] = [];
    const startN = this.tablePage * 20 + 1;
    for (let n = startN; n <= startN + 19; n++) {
      out.push(n);
    }
    return out;
  }

  private segValue(idx: number): string {
    const cur = this.tabValues.get(this.tag + '|' + idx);
    const v = cur === undefined ? null : cur;
    return Ui.valueText(v, idx === 439 ? 'mm' : '1~100');
  }

  private lenValue(n: number): string {
    const k = this.tag + '|' + this.lenIdx(n);
    const dirty = this.dirtyLen.get(n);
    if (dirty !== undefined) {
      return Ui.valueText(dirty, 'mm');
    }
    const cur = this.tabValues.get(k);
    const v = cur === undefined ? null : cur;
    return Ui.valueText(v, 'mm');
  }

  private paramValue(n: number): string {
    const k = this.tag + '|' + this.paramIdx(n);
    const dirty = this.dirtyParam.get(n);
    if (dirty !== undefined) {
      return Ui.valueText(dirty, '1~100');
    }
    const cur = this.tabValues.get(k);
    const v = cur === undefined ? null : cur;
    return Ui.valueText(v, '1~100');
  }

  private lenDirty(n: number): boolean {
    return this.dirtyLen.has(n);
  }

  private paramDirty(n: number): boolean {
    return this.dirtyParam.has(n);
  }

  private selectedCount(): number {
    let c = 0;
    for (const v of this.selected.values()) {
      if (v) {
        c++;
      }
    }
    return c;
  }

  private pageAllSelected(): boolean {
    const startN = this.tablePage * 20 + 1;
    for (let n = startN; n <= startN + 19; n++) {
      if (this.selected.get(n) !== true) {
        return false;
      }
    }
    return true;
  }

  private toggleAll(check: boolean): void {
    const startN = this.tablePage * 20 + 1;
    for (let n = startN; n <= startN + 19; n++) {
      if (check) {
        if (this.selectedCount() < 100) {
          this.selected.set(n, true);
        } else {
          AppState.get().toast('批量上限 100');
          break;
        }
      } else {
        this.selected.delete(n);
      }
    }
  }

  private openRowEdit(n: number): void {
    this.editRow = n;
  }

  private openSegEdit(idx: number): void {
    const labels: Map<number, string> = new Map();
    labels.set(255, '段数');
    labels.set(418, '起始段数');
    labels.set(439, '总段长修改量');
    const label = labels.get(idx);
    const cur = this.tabValues.get(this.tag + '|' + idx);
    const initial = cur === undefined || cur === null ? '' : Ui.trimNum(cur);
    this.editSegField = new EditSegRequest(
      label === undefined ? '段数' : label,
      idx,
      idx === 439 ? 'mm' : '1~100',
      initial
    );
  }

  @Builder
  CdRow(e: CatalogEntry) {
    const k = this.cdMode + '|' + e.index;
    const cur = this.cdValues.get(k);
    const v = cur === undefined ? null : cur;
    FieldRow({
      name: e.name,
      address: this.cdMode + '[' + e.index + ']',
      valueText: Ui.valueText(v, e.unit),
      unit: e.unit,
      dirty: false,
      onClick: (): void => {
        const initial = cur === undefined || cur === null ? '' : Ui.trimNum(cur);
        this.editCd = new EditCdRequest(e, this.cdMode, initial);
      }
    })
  }

  build() {
    Stack({ alignContent: Alignment.Center }) {
      Scroll() {
        Column({ space: 10 }) {
          // 1) 梯形示意图
          GlassCard({ title: '极耳梯形示意图', subtitle: '第 ' + this.cdGroup + ' 组 · C/D' }) {
            Row({ space: 8 }) {
              GlassPill({
                text: 'C 组',
                selected: this.cdMode === 'C',
                onClick: (): void => {
                  this.cdMode = 'C';
                  this.readCd();
                }
              })
              GlassPill({
                text: 'D 组',
                selected: this.cdMode === 'D',
                onClick: (): void => {
                  this.cdMode = 'D';
                  this.readCd();
                }
              })
            }
            Image($rawfile('pole_diagram.png'))
              .width('100%')
              .height(240)
              .objectFit(ImageFit.Contain)
              .margin({ top: 6 })
          }

          // 2) C/D 参数组
          GlassCard({ title: 'C/D 参数组', subtitle: '第 ' + this.cdGroup + ' 组 · 16 项' }) {
            Row({ space: 8 }) {
              GlassPill({
                text: 'C',
                selected: this.cdMode === 'C',
                onClick: (): void => {
                  this.cdMode = 'C';
                  this.readCd();
                }
              })
              GlassPill({
                text: 'D',
                selected: this.cdMode === 'D',
                onClick: (): void => {
                  this.cdMode = 'D';
                  this.readCd();
                }
              })
              GlassPill({
                text: '◀',
                onClick: (): void => {
                  this.cdGroup = (this.cdGroup + 98) % 100 + 1;
                  this.readCd();
                }
              })
              GlassPill({
                text: '第 ' + this.cdGroup + ' 组',
                selected: true,
                onClick: (): void => {
                  this.showGroupPicker = true;
                }
              })
              GlassPill({
                text: '▶',
                onClick: (): void => {
                  this.cdGroup = this.cdGroup % 100 + 1;
                  this.readCd();
                }
              })
              GlassButton({
                text: '读取',
                primary: false,
                enabled: !this.cdReading,
                onClick: (): void => this.readCd()
              })
            }
            .width('100%')

            Column() {
              ForEach(this.cdEntries(), (e: CatalogEntry) => {
                this.CdRow(e)
              }, (e: CatalogEntry) => this.cdMode + '|' + e.index)
            }
            .width('100%')
            .margin({ top: 6 })
          }

          // 3) L1~L140 表
          GlassCard({
            title: '极耳间距 L1~L140',
            subtitle: '已选 ' + this.selectedCount() + '/100'
          }) {
            // 段字段
            Column() {
              FieldRow({
                name: '段数',
                address: this.tag + '[255]',
                valueText: this.segValue(255),
                unit: '1~100',
                dirty: false,
                onClick: (): void => this.openSegEdit(255)
              })
              FieldRow({
                name: '起始段数',
                address: this.tag + '[418]',
                valueText: this.segValue(418),
                unit: '1~100',
                dirty: false,
                onClick: (): void => this.openSegEdit(418)
              })
              FieldRow({
                name: '总段长修改量',
                address: this.tag + '[439]',
                valueText: this.segValue(439),
                unit: 'mm',
                dirty: false,
                onClick: (): void => this.openSegEdit(439)
              })
            }
            .width('100%')
            .padding({ bottom: 6 })

            // 表头
            Row() {
              Checkbox({ name: 'selectAll' })
                .select(this.pageAllSelected())
                .onChange((checked: boolean) => {
                  this.toggleAll(checked);
                })
              Text('全选本页')
                .fontSize(11)
                .fontColor(Tokens.TextSecondary)
                .width('14%')
              Text('地址')
                .fontSize(11)
                .fontColor(Tokens.TextSecondary)
                .layoutWeight(1)
                .textAlign(TextAlign.Center)
              Text('间距 mm')
                .fontSize(11)
                .fontColor(Tokens.TextSecondary)
                .width('24%')
                .textAlign(TextAlign.End)
              Text('极耳参数')
                .fontSize(11)
                .fontColor(Tokens.TextSecondary)
                .width('20%')
                .textAlign(TextAlign.End)
            }
            .width('100%')

            Divider()
              .color(Tokens.Divider)
              .margin({ top: 4, bottom: 4 })

            // 行
            ForEach(this.pageRows(), (n: number) => {
              Row() {
                Checkbox({ name: 'row' + n })
                  .select(this.selected.get(n) === true)
                  .onChange((checked: boolean) => {
                    if (checked) {
                      if (this.selectedCount() >= 100) {
                        // 批量上限 100：静默忽略（全选时外层已提示）
                        this.selected.set(n, false);
                      } else {
                        this.selected.set(n, true);
                      }
                    } else {
                      this.selected.delete(n);
                    }
                  })
                Text('L' + n)
                  .fontSize(12)
                  .fontColor(Tokens.TextPrimary)
                  .width('12%')
                Text(this.tag + '[' + this.lenIdx(n) + ']/' + this.tag + '[' + this.paramIdx(n) + ']')
                  .fontSize(9)
                  .fontColor(Tokens.TextMuted)
                  .layoutWeight(1)
                  .textAlign(TextAlign.Center)
                Text(this.lenValue(n))
                  .fontSize(12)
                  .fontColor(this.lenDirty(n) ? Tokens.AccentDark : Tokens.TextPrimary)
                  .width('24%')
                  .textAlign(TextAlign.End)
                Text(this.paramValue(n))
                  .fontSize(12)
                  .fontColor(this.paramDirty(n) ? Tokens.AccentDark : Tokens.TextPrimary)
                  .width('20%')
                  .textAlign(TextAlign.End)
              }
              .width('100%')
              .padding({ top: 3, bottom: 3 })
              .onClick(() => {
                this.openRowEdit(n);
              })
            }, (n: number) => 'row' + n)

            // 分页
            Row({ space: 8 }) {
              GlassPill({
                text: '◀',
                onClick: (): void => {
                  this.tablePage = (this.tablePage + TOTAL_PAGES - 1) % TOTAL_PAGES;
                }
              })
              Text((this.tablePage + 1) + ' / ' + TOTAL_PAGES)
                .fontSize(12)
                .fontColor(Tokens.TextSecondary)
                .layoutWeight(1)
                .textAlign(TextAlign.Center)
              GlassPill({
                text: '▶',
                onClick: (): void => {
                  this.tablePage = (this.tablePage + 1) % TOTAL_PAGES;
                }
              })
            }
            .width('100%')
            .margin({ top: 8 })
          }

          // 4) 极片总长度（只读，无写入按钮）
          GlassCard({ title: '极片总长度', subtitle: this.tag + '[276] · 只读' }) {
            Text(this.segValue276() + ' mm')
              .fontSize(20)
              .fontWeight(FontWeight.Bold)
              .fontColor(Tokens.TextPrimary)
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
      .onVisibleAreaChange([0, 1], (isVisible: boolean, ratio: number) => {
        if (!isVisible) {
          return;
        }
        if (!this.shownOnce) {
          this.shownOnce = true;
          this.readCd();
          this.readTablePage();
          return;
        }
        this.readCd();
        this.readTablePage();
      })

      // 组选择器弹层
      if (this.showGroupPicker) {
        Stack({ alignContent: Alignment.Center }) {
          Column()
            .width('100%')
            .height('100%')
            .backgroundColor('rgba(20,30,50,0.30)')
            .onClick(() => {
              this.showGroupPicker = false;
            })
          Column() {
            Text('选择参数组（1~100）')
              .fontSize(14)
              .fontWeight(FontWeight.Bold)
              .fontColor(Tokens.TextPrimary)
              .margin({ bottom: 10 })
            Grid() {
              ForEach(this.groupNumbers(), (g: number) => {
                GridItem() {
                  Text(String(g))
                    .textAlign(TextAlign.Center)
                    .width('100%')
                    .padding({ top: 5, bottom: 5 })
                    .fontSize(12)
                    .fontColor(g === this.cdGroup ? Tokens.AccentDark : Tokens.TextPrimary)
                    .fontWeight(g === this.cdGroup ? FontWeight.Bold : FontWeight.Normal)
                    .onClick(() => {
                      this.cdGroup = g;
                      this.showGroupPicker = false;
                      this.readCd();
                    })
                }
              }, (g: number) => 'group' + g)
            }
            .columnsTemplate('1fr 1fr 1fr 1fr 1fr 1fr 1fr 1fr 1fr 1fr')
            .rowsTemplate('1fr 1fr 1fr 1fr 1fr 1fr 1fr 1fr 1fr 1fr')
            .width('100%')
            .height(300)
            .margin({ top: 4 })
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

      // C/D 单项编辑弹窗
      if (this.editCd !== null) {
        EditOverlay({
          title: this.editCd.entry.name + ' · ' + this.editCd.tag + '[' + this.editCd.entry.index + ']',
          unit: this.editCd.entry.unit,
          initial: this.editCd.initial,
          onCancel: (): void => {
            this.editCd = null;
          },
          onOk: (text: string): void => {
            this.commitCd(text);
          }
        })
      }

      // 段字段编辑弹窗
      if (this.editSegField !== null) {
        EditOverlay({
          title: this.editSegField.label + ' · ' + this.tag + '[' + this.editSegField.idx + ']',
          unit: this.editSegField.unit,
          initial: this.editSegField.initial,
          onCancel: (): void => {
            this.editSegField = null;
          },
          onOk: (text: string): void => {
            this.commitSeg(text);
          }
        })
      }

      // L 行编辑弹窗（长度 / 使用参数）
      if (this.editRow !== null) {
        RowEditOverlay({
          title: 'L' + this.editRow + ' · 长度 ' + this.tag + '[' + this.lenIdx(this.editRow) + '] · 参数 ' +
          this.tag + '[' + this.paramIdx(this.editRow) + ']',
          lenInitial: this.rowLenInitial(this.editRow),
          paramInitial: this.rowParamInitial(this.editRow),
          onCancel: (): void => {
            this.editRow = null;
          },
          onOk: (lenText: string, paramText: string): void => {
            this.commitRow(lenText, paramText);
          }
        })
      }
    }
    .width('100%')
    .height('100%')
  }

  private groupNumbers(): number[] {
    const out: number[] = [];
    for (let g = 1; g <= 100; g++) {
      out.push(g);
    }
    return out;
  }

  private segValue276(): string {
    const cur = this.tabValues.get(this.tag + '|' + 276);
    const v = cur === undefined ? null : cur;
    return Ui.valueText(v, 'mm');
  }

  private rowLenInitial(n: number): string {
    const k = this.tag + '|' + this.lenIdx(n);
    const dirty = this.dirtyLen.get(n);
    if (dirty !== undefined) {
      return Ui.trimNum(dirty);
    }
    const cur = this.tabValues.get(k);
    return cur === undefined || cur === null ? '' : Ui.trimNum(cur);
  }

  private rowParamInitial(n: number): string {
    const k = this.tag + '|' + this.paramIdx(n);
    const dirty = this.dirtyParam.get(n);
    if (dirty !== undefined) {
      return Ui.trimNum(dirty);
    }
    const cur = this.tabValues.get(k);
    return cur === undefined || cur === null ? '' : Ui.trimNum(cur);
  }
}
