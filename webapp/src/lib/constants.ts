// CIP 极耳通讯 —— 地址布局与静态文案（与设备文档一致）。

export interface FieldDef {
  name: string
  /** 激光域基名（"A"/"B"/"C"/"D"）；激光型地址按当前激光拼成 "A1" 等。 */
  base: string
  index: number
  unit: string
}

export interface ParamGroupDef {
  title: string
  /** 独占整行（激光参数单列）。 */
  wide?: boolean
  fields: FieldDef[]
}

/** 激光参数页：两列分组卡片 + 单列「激光参数」。 */
export const LASER_GROUPS: ParamGroupDef[] = [
  {
    title: '极耳顶部切割参数(A)',
    fields: [
      { name: '极耳顶部功率', base: 'A', index: 444, unit: '%' },
      { name: '极耳顶部频率', base: 'A', index: 445, unit: 'kHz' },
    ],
  },
  {
    title: '定位孔切割参数',
    fields: [
      { name: '定位孔功率', base: 'A', index: 409, unit: '%' },
      { name: '定位孔频率', base: 'A', index: 410, unit: 'kHz' },
    ],
  },
  {
    title: '极耳切割参数(B)',
    fields: [
      { name: '箔材功率', base: 'A', index: 1, unit: '%' },
      { name: '箔材频率', base: 'A', index: 267, unit: 'kHz' },
      { name: '削薄高度', base: 'A', index: 423, unit: 'mm' },
      { name: '削薄功率', base: 'A', index: 424, unit: '%' },
      { name: '削薄频率', base: 'A', index: 425, unit: 'kHz' },
    ],
  },
  {
    title: '基材切割参数(D)',
    fields: [
      { name: '基材功率', base: 'A', index: 280, unit: '%' },
      { name: '基材频率', base: 'A', index: 405, unit: 'kHz' },
    ],
  },
  {
    title: '直线切割参数(E)',
    fields: [
      { name: '直线功率', base: 'A', index: 446, unit: '%' },
      { name: '直线频率', base: 'A', index: 447, unit: 'kHz' },
    ],
  },
  {
    title: '激光参数',
    wide: true,
    fields: [
      { name: '激光波型', base: 'A', index: 406, unit: '' },
      { name: '激光速度', base: 'A', index: 0, unit: 'mm/s' },
      { name: '激光功率', base: 'A', index: 421, unit: '%' },
      { name: '激光頻率', base: 'A', index: 2, unit: 'kHz' },
      { name: '激光占空比', base: 'A', index: 3, unit: '%' },
      { name: '光學脈寬', base: 'A', index: 9, unit: 'us' },
    ],
  },
]

/** 关键寄存器地址（A 域，按当前激光拼 tag）。 */
export const APPLY_INDEX = 7 // 套用
export const USER_LEVEL_INDEX = 8 // 使用者分级
export const RECIPE_LOAD_INDEX = 9 // 载入配方
export const RECIPE_SAVE_INDEX = 10 // 保存配方
export const SEGMENT_INDEX = 255 // 段数（表头共用）
export const TOTAL_LENGTH_INDEX = 276 // 极片总长度

// 首页采集
export const POWER_INDEX = 421 // 功率 %
export const FREQ_INDEX = 2 // 频率 kHz
export const SPEED_INDEX = 0 // 速度 mm/s

export const SAMPLE_INTERVALS = [1, 2, 5, 10] as const
export const SAMPLE_INTERVAL_KEY = 'cip.interval'

// ---------------------------------------------------------------------------
// C/D 参数组（极耳极片参数页）
// ---------------------------------------------------------------------------

export const C_SLOT_COUNT = 16
export const C_GROUP_MAX = 100

/** C 组 16 个槽位：13 个示意图标注 + 3 个附加。 */
export const C_SLOT_LABELS: { key: string; name: string }[] = [
  { key: 'H', name: '极耳高度 H' },
  { key: 'N', name: '极耳顶部宽度 N' },
  { key: 'M', name: '极耳底部宽度 M' },
  { key: 'Rt1', name: '左侧顶部圆角 Rt1' },
  { key: 'Rt2', name: '右侧顶部圆角 Rt2' },
  { key: 'Rb1', name: '左侧底部圆角 Rb1' },
  { key: 'Rb2', name: '右侧底部圆角 Rb2' },
  { key: 'Hs', name: '防焊高度 Hs' },
  { key: 'Ns', name: '阶梯顶内缩宽度 Ns' },
  { key: 'Ms1', name: '左阶梯底部宽度 Ms1' },
  { key: 'Ms2', name: '右阶梯底部宽度 Ms2' },
  { key: 'Rs1', name: '左阶梯顶部圆角 Rs1' },
  { key: 'Rs2', name: '右阶梯顶部圆角 Rs2' },
  { key: 'X1', name: '附加参数 1' },
  { key: 'X2', name: '附加参数 2' },
  { key: 'X3', name: '附加参数 3' },
]

// ---------------------------------------------------------------------------
// 极耳极片表格（L1~L140）
// ---------------------------------------------------------------------------

export const ROW_COUNT = 140
export const PAGE_SIZE = 20
export const MAX_BATCH_SELECT = 100

/** 行号 1 起。长度：L1..L100 → A[45..144]，L101..L140 → A[150..189]。 */
export function rowLengthIndex(row: number): number {
  return row <= 100 ? 44 + row : 149 + row - 100
}

/** 行号 1 起。各段使用参数：L1..L100 → A[283..382]，L101..L140 → A[190..229]。 */
export function rowParamIndex(row: number): number {
  return row <= 100 ? 282 + row : 189 + row - 100
}

export const RECIPE_COUNT = 10
export const LASER_COUNT_MAX = 8
export const APP_VERSION = '4.5'
