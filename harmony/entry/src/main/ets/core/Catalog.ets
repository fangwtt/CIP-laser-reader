import common from '@ohos.app.ability.common';
import util from '@ohos.util';

/**
 * 参数目录条目（CatalogEntry.java 的 Kotlin 移植）。
 * 映射到 CIP 数组元素；源文档的 Modbus 地址被有意忽略。
 */
export class CatalogEntry {
  static readonly SECTION_COMMON = 'common';
  static readonly SECTION_A = 'laser_a';
  static readonly SECTION_B = 'laser_b';
  static readonly SECTION_C = 'c';
  static readonly SECTION_D = 'd';

  readonly id: string;
  readonly name: string;
  readonly section: string;
  readonly index: number;
  readonly unit: string;
  readonly defined: boolean;
  /** 文档中的功能页分组（laser、marking、tab、…）。 */
  readonly group: string;
  /** C/D：参数组 1..100；其他功能为 0。 */
  readonly subgroup: number;
  /** C/D：参数组内字段槽位 0..15。 */
  readonly slot: number;

  constructor(id: string, name: string, section: string, index: number, unit: string,
              defined: boolean, group: string, subgroup: number, slot: number) {
    this.id = id;
    this.name = name;
    this.section = section;
    this.index = index;
    this.unit = unit;
    this.defined = defined;
    this.group = group;
    this.subgroup = subgroup;
    this.slot = slot;
  }

  isLaserScoped(): boolean {
    return this.section === CatalogEntry.SECTION_A || this.section === CatalogEntry.SECTION_B;
  }

  /** CIP 标签名，如 A1、B3、A、C、D。 */
  tag(laser: number): string {
    switch (this.section) {
      case CatalogEntry.SECTION_A:
        return 'A' + laser;
      case CatalogEntry.SECTION_B:
        return 'B' + laser;
      case CatalogEntry.SECTION_C:
        return 'C';
      case CatalogEntry.SECTION_D:
        return 'D';
      default:
        return 'A';
    }
  }

  /** 显示地址，如 A1[45]、B2[0]、A[0]、C[1599]。 */
  address(laser: number): string {
    return this.tag(laser) + '[' + this.index + ']';
  }

  sectionLabel(): string {
    switch (this.section) {
      case CatalogEntry.SECTION_A:
        return 'A 激光';
      case CatalogEntry.SECTION_B:
        return 'B 極耳';
      case CatalogEntry.SECTION_C:
        return 'C 參數';
      case CatalogEntry.SECTION_D:
        return 'D 參數2';
      default:
        return '共用 A';
    }
  }
}

interface EntryJson {
  id: string;
  name: string;
  section: string;
  index: number;
  unit?: string;
  defined?: boolean;
  group?: string;
  subgroup?: number;
  slot?: number;
}

interface CatalogJson {
  version: number;
  lasers: number;
  entries: EntryJson[];
}

/**
 * 加载生成的目录资产（Catalog.java 的 Kotlin 移植）。
 * 目录顺序与源文档一致：共用 A、各激光 A、各激光 B、全局 C、全局 D。
 */
export class Catalog {
  readonly entries: CatalogEntry[];
  private readonly bySection: Map<string, CatalogEntry[]> = new Map();
  private readonly byGroup: Map<string, CatalogEntry[]> = new Map();

  constructor(entries: CatalogEntry[]) {
    this.entries = entries;
    for (const section of Catalog.sectionKeys()) {
      this.bySection.set(section, []);
    }
    for (const group of Catalog.groupKeys()) {
      this.byGroup.set(group, []);
    }
    for (const entry of entries) {
      const sec = this.bySection.get(entry.section);
      if (sec !== undefined) {
        sec.push(entry);
      }
      const grp = this.byGroup.get(entry.group);
      if (grp !== undefined) {
        grp.push(entry);
      }
    }
  }

  section(section: string): CatalogEntry[] {
    const v = this.bySection.get(section);
    return v === undefined ? [] : v;
  }

  group(group: string): CatalogEntry[] {
    const v = this.byGroup.get(group);
    return v === undefined ? [] : v;
  }

  subgroup(group: string, subgroup: number): CatalogEntry[] {
    const source = this.byGroup.get(group);
    if (source === undefined) {
      return [];
    }
    return source.filter((e: CatalogEntry): boolean => e.subgroup === subgroup);
  }

  findById(id: string): CatalogEntry | null {
    for (const e of this.entries) {
      if (e.id === id) {
        return e;
      }
    }
    return null;
  }

  /**
   * 从 rawfile 读取 catalog.json 并解析（资源：entry/src/main/resources/rawfile/catalog.json，
   * 内容与 Android 版 glass/app/src/main/assets/catalog.json 一致）。
   */
  static async load(context: common.UIAbilityContext): Promise<Catalog> {
    const data = await context.resourceManager.getRawFileContent('catalog.json');
    const decoder = util.TextDecoder.create('utf-8');
    const text = decoder.decodeToString(data);
    const root = JSON.parse(text) as CatalogJson;
    const list: CatalogEntry[] = [];
    for (const o of root.entries) {
      list.push(new CatalogEntry(
        o.id,
        o.name,
        o.section,
        typeof o.index === 'number' ? o.index : 0,
        o.unit === undefined ? '' : o.unit,
        o.defined === undefined ? true : o.defined,
        o.group === undefined ? 'reserved' : o.group,
        typeof o.subgroup === 'number' ? o.subgroup : 0,
        typeof o.slot === 'number' ? o.slot : 0
      ));
    }
    return new Catalog(list);
  }

  static groupKeys(): string[] {
    return [
      'common', 'laser', 'marking', 'lens', 'tab', 'shape', 'hole',
      'io', 'device', 'preview', 'correction', 'command',
      'pole_a', 'pole_b', 'c', 'd', 'reserved'
    ];
  }

  static groupLabel(group: string): string {
    switch (group) {
      case 'common':
        return '共用 A';
      case 'laser':
        return 'A 激光设定';
      case 'marking':
        return 'A 雷雕参数';
      case 'lens':
        return 'A 镜头校正';
      case 'tab':
        return 'A 极耳参数';
      case 'shape':
        return 'A 其他形状';
      case 'hole':
        return 'A 定位孔参数';
      case 'io':
        return 'A I/O 设定';
      case 'device':
        return 'A 设备设定';
      case 'preview':
        return 'A 轨迹预览';
      case 'correction':
        return 'A 纠偏';
      case 'command':
        return 'A 指令';
      case 'pole_a':
        return 'A 极片参数';
      case 'pole_b':
        return 'B 极片参数';
      case 'c':
        return 'C 极耳参数（100组）';
      case 'd':
        return 'D 极耳参数-2（100组）';
      default:
        return 'A 保留地址';
    }
  }

  static sectionKeys(): string[] {
    return [
      CatalogEntry.SECTION_COMMON,
      CatalogEntry.SECTION_A,
      CatalogEntry.SECTION_B,
      CatalogEntry.SECTION_C,
      CatalogEntry.SECTION_D
    ];
  }

  static sectionLabel(section: string): string {
    switch (section) {
      case CatalogEntry.SECTION_A:
        return 'A 激光';
      case CatalogEntry.SECTION_B:
        return 'B 極耳';
      case CatalogEntry.SECTION_C:
        return 'C 參數';
      case CatalogEntry.SECTION_D:
        return 'D 參數2';
      default:
        return '共用 A';
    }
  }

  static hasSubgroups(group: string): boolean {
    return group === 'c' || group === 'd';
  }
}
