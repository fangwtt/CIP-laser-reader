// CIP 极耳通讯 —— 与原生壳（Android WebView）的桥接契约 + 浏览器 Mock。
//
// 契约要点（与壳已定稿版本一致）：
// - window.CipNative 为「同步阻塞式」API，全部方法返回字符串，最长约 8s（connect）。
// - writeTag 的第 4 个参数是 number 数组的 JSON 字符串（如 "[2]"），不是数组本身。
// - readTag 返回 JSON 字符串：{"ok":true,"typeCode":202,"typeName":"REAL","values":[...]}
//   或 {"ok":false,"error":"..."}。
// - getCatalog 返回 {"entries":[{id,name,section,index,unit,group,subgroup,slot,tagBase,
//   laserScoped,defined},...]}，其中 tagBase 已按当前激光拼好（"A1"/"A"/"B2"/"C"/"D"）。
// - 浏览器无壳时使用下方 Mock，契约与壳完全一致（含 writeTag 的 JSON 字符串参数）。

export type ConnectMode = 'standard' | 'connected'

export interface CipSettings {
  host: string
  port: number
  mode: ConnectMode
  laserCount: number
  laser: number
}

/** 原生壳注入的同步桥（Android WebView 的 window.CipNative）。 */
export interface CipNative {
  connect(host: string, port: number, mode: string): string
  disconnect(): string
  readTag(tag: string, index: number, count: number): string
  writeTag(tag: string, index: number, valuesJson: string): string
  getCatalog(): string
  getSettings(): string
  saveSettings(json: string): string
  log(msg: string): void
}

export interface ReadResult {
  ok: boolean
  typeCode?: number
  typeName?: string
  values?: number[]
  error?: string
}

export interface CatalogEntry {
  id: string
  name: string
  section: string
  index: number
  unit?: string
  group?: string
  subgroup?: string
  slot?: number
  /** 已按当前激光拼好的 tag（"A1"/"A"/"B2"/"C"/"D"）。 */
  tagBase?: string
  laserScoped?: boolean
  defined?: boolean
}

export interface CatalogPayload {
  entries: CatalogEntry[]
}

declare global {
  interface Window {
    CipNative?: CipNative
  }
}

export const DEFAULT_SETTINGS: CipSettings = {
  host: '192.168.0.23',
  port: 44818,
  mode: 'connected',
  laserCount: 8,
  laser: 1,
}

// ---------------------------------------------------------------------------
// 浏览器 Mock（与壳同一契约，供 npm run dev 调试）
// ---------------------------------------------------------------------------

const SETTINGS_KEY = 'cip.settings'

function hashCode(text: string): number {
  let h = 0
  for (let i = 0; i < text.length; i++) h = (h * 31 + text.charCodeAt(i)) | 0
  return Math.abs(h)
}

const mockStore = new Map<string, number>()

/** 各地址的伪随机基准值（近似物理量级）。 */
function mockBase(tag: string, index: number): number {
  const t = tag.toUpperCase()
  if (t === 'C') return 4 + (index % 16) * 1.5
  if (t.startsWith('A')) {
    switch (index) {
      case 0: return 480 // 激光速度 mm/s
      case 421: return 62 // 激光功率 %
      case 2: return 55 // 激光频率 kHz
      case 276: return 3500 // 极片总长度 mm
      case 255: return 4 // 段数
      case 8: return 2 // 使用者分级（工程师）
      case 3: return 50 // 占空比
      case 9: return 10 // 光學脈寬 us（配方载入也复用）
      case 406: return 1 // 激光波型
      case 423: return 0.8 // 削薄高度 mm
      case 7: return 0
      default:
        break
    }
    if (index >= 45 && index <= 189) return 6 + (index % 13) * 1.35 // L 长度
    if (index >= 190 && index <= 382) return 1 + (index % 13) // 各段使用参数
    return 40 + (index % 60)
  }
  return 30 + (hashCode(`${t}:${index}`) % 60)
}

function mockSpread(tag: string, index: number): number {
  const t = tag.toUpperCase()
  if (t.startsWith('A') && index === 0) return 24
  if (t.startsWith('A') && index === 421) return 2
  if (t.startsWith('A') && index >= 45 && index <= 189) return 0.25
  return 1.2
}

/** 随机游走，写入过的地址以写入值为基准继续游走。 */
function mockValue(tag: string, index: number): number {
  const key = `${tag}|${index}`
  let v = mockStore.get(key)
  if (v === undefined) {
    v = mockBase(tag, index)
    mockStore.set(key, v)
  }
  const next = Math.max(0, v + (Math.random() - 0.5) * 2 * mockSpread(tag, index))
  mockStore.set(key, next)
  return Math.round(next * 1000) / 1000
}

/** 内嵌 20 条样例目录：4 条 A + 16 条 C（含规格要求的 A[0]/A[45]/A[276]/A[421]）。 */
const MOCK_CATALOG: CatalogEntry[] = [
  { id: 'laser_a:0', name: '激光速度', section: 'laser_a', index: 0, unit: 'mm/s', group: 'laser', subgroup: 'base', slot: 0, tagBase: 'A1', laserScoped: true, defined: true },
  { id: 'laser_a:45', name: 'L1 極耳長度', section: 'laser_a', index: 45, unit: 'mm', group: 'laser', subgroup: 'length', slot: 45, tagBase: 'A1', laserScoped: true, defined: true },
  { id: 'laser_a:276', name: '極片總長度', section: 'laser_a', index: 276, unit: 'mm', group: 'laser', subgroup: 'total', slot: 276, tagBase: 'A1', laserScoped: true, defined: true },
  { id: 'laser_a:421', name: '激光功率', section: 'laser_a', index: 421, unit: '%', group: 'laser', subgroup: 'base', slot: 421, tagBase: 'A1', laserScoped: true, defined: true },
  { id: 'group_c:0', name: '极耳高度 H', section: 'group_c', index: 0, unit: 'mm', group: 'c', subgroup: 'tab', slot: 0, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:1', name: '极耳顶部宽度 N', section: 'group_c', index: 1, unit: 'mm', group: 'c', subgroup: 'tab', slot: 1, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:2', name: '极耳底部宽度 M', section: 'group_c', index: 2, unit: 'mm', group: 'c', subgroup: 'tab', slot: 2, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:3', name: '左侧顶部圆角 Rt1', section: 'group_c', index: 3, unit: 'mm', group: 'c', subgroup: 'tab', slot: 3, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:4', name: '右侧顶部圆角 Rt2', section: 'group_c', index: 4, unit: 'mm', group: 'c', subgroup: 'tab', slot: 4, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:5', name: '左侧底部圆角 Rb1', section: 'group_c', index: 5, unit: 'mm', group: 'c', subgroup: 'tab', slot: 5, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:6', name: '右侧底部圆角 Rb2', section: 'group_c', index: 6, unit: 'mm', group: 'c', subgroup: 'tab', slot: 6, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:7', name: '防焊高度 Hs', section: 'group_c', index: 7, unit: 'mm', group: 'c', subgroup: 'tab', slot: 7, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:8', name: '阶梯顶内缩宽度 Ns', section: 'group_c', index: 8, unit: 'mm', group: 'c', subgroup: 'tab', slot: 8, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:9', name: '左阶梯底部宽度 Ms1', section: 'group_c', index: 9, unit: 'mm', group: 'c', subgroup: 'tab', slot: 9, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:10', name: '右阶梯底部宽度 Ms2', section: 'group_c', index: 10, unit: 'mm', group: 'c', subgroup: 'tab', slot: 10, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:11', name: '左阶梯顶部圆角 Rs1', section: 'group_c', index: 11, unit: 'mm', group: 'c', subgroup: 'tab', slot: 11, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:12', name: '右阶梯顶部圆角 Rs2', section: 'group_c', index: 12, unit: 'mm', group: 'c', subgroup: 'tab', slot: 12, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:13', name: '附加参数 1', section: 'group_c', index: 13, unit: 'mm', group: 'c', subgroup: 'tab', slot: 13, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:14', name: '附加参数 2', section: 'group_c', index: 14, unit: 'mm', group: 'c', subgroup: 'tab', slot: 14, tagBase: 'C', laserScoped: false, defined: true },
  { id: 'group_c:15', name: '附加参数 3', section: 'group_c', index: 15, unit: 'mm', group: 'c', subgroup: 'tab', slot: 15, tagBase: 'C', laserScoped: false, defined: true },
]

function loadMockSettings(): CipSettings {
  try {
    const raw = localStorage.getItem(SETTINGS_KEY)
    if (raw) return { ...DEFAULT_SETTINGS, ...(JSON.parse(raw) as Partial<CipSettings>) }
  } catch {
    // 忽略损坏的本地设置
  }
  return DEFAULT_SETTINGS
}

function createMockBridge(): CipNative {
  return {
    connect(host, port, mode) {
      console.log(`[CipMock] connect(${host}:${port}, ${mode})`)
      return 'ok'
    },
    disconnect() {
      console.log('[CipMock] disconnect()')
      return 'ok'
    },
    readTag(tag, index, count) {
      const n = Math.max(0, Math.min(Math.round(count), 64))
      const values = Array.from({ length: n }, (_, i) => mockValue(tag, index + i))
      return JSON.stringify({ ok: true, typeCode: 202, typeName: 'REAL', values })
    },
    writeTag(tag, index, valuesJson) {
      let values: unknown
      try {
        values = JSON.parse(valuesJson)
      } catch {
        return 'err:valuesJson 不是合法 JSON'
      }
      if (!Array.isArray(values) || values.length !== 1 || typeof values[0] !== 'number') {
        return 'err:values 必须为 1 个数字'
      }
      mockStore.set(`${tag}|${index}`, values[0] as number)
      return 'ok'
    },
    getCatalog() {
      return JSON.stringify({ entries: MOCK_CATALOG })
    },
    getSettings() {
      return JSON.stringify(loadMockSettings())
    },
    saveSettings(json) {
      try {
        const parsed = JSON.parse(json) as Partial<CipSettings>
        localStorage.setItem(SETTINGS_KEY, JSON.stringify({ ...loadMockSettings(), ...parsed }))
        return 'ok'
      } catch {
        return 'err:settings 不是合法 JSON'
      }
    },
    log(msg) {
      console.log(`[CipMock] ${msg}`)
    },
  }
}

let cached: { bridge: CipNative; isMock: boolean } | null = null

/** 取桥：优先原生壳，无壳时安装浏览器 Mock（契约一致）。 */
export function getBridge(): { bridge: CipNative; isMock: boolean } {
  if (cached) return cached
  if (typeof window !== 'undefined' && window.CipNative) {
    cached = { bridge: window.CipNative, isMock: false }
  } else {
    cached = { bridge: createMockBridge(), isMock: true }
  }
  return cached
}
