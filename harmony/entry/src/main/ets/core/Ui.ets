import { Num } from './Num';

/**
 * 页面构建小工具（Ui.java 的 Kotlin 移植）。
 * 格式化函数 + 时间戳函数（ArkTS 版直接内联实现，不再需要 expect/actual）。
 */
export class Ui {

  /** 恰好 4 位小数；空值显示 —。 */
  static fmt4(v: number | null): string {
    return v === null ? '—' : Num.fmt(v, 4);
  }

  /** 恰好 2 位小数；空值显示 —。 */
  static fmt2(v: number | null): string {
    return v === null ? '—' : Num.fmt(v, 2);
  }

  /** 最多 4 位小数并去掉末尾多余的 0。 */
  static trimNum(v: number | null): string {
    return v === null ? '—' : Num.trim4(v);
  }

  /** 参数页数值显示：4 位小数；0/1 字段显示 开/关；区间语义字段显示整数。 */
  static valueText(v: number | null, unit: string): string {
    if (v === null) {
      return '—';
    }
    if (unit === '0/1') {
      if (v === 1.0) {
        return '开';
      }
      if (v === 0.0) {
        return '关';
      }
      return Num.trim4(v);
    }
    if (Ui.isRangeUnit(unit)) {
      return String(Math.round(v));
    }
    return Num.fmt(v, 4);
  }

  /** 判断 unit 是否为 "数字~数字" 区间语义（如 "1~100"、"0~63"）。 */
  static isRangeUnit(unit: string): boolean {
    const tilde = unit.indexOf('~');
    if (tilde <= 0 || tilde >= unit.length - 1) {
      return false;
    }
    for (let i = 0; i < unit.length; i++) {
      if (i === tilde) {
        continue;
      }
      const c = unit.charCodeAt(i);
      if (c < 48 || c > 57) {
        return false;
      }
    }
    return true;
  }

  /** 安全解析小数。 */
  static parseNumber(text: string): number | null {
    return Num.parseNumber(text);
  }

  /** mm:ss 时间轴标签。 */
  static mmss(totalSeconds: number): string {
    const m = Math.floor(totalSeconds / 60);
    const s = totalSeconds % 60;
    return '-' + m + ':' + pad2(s);
  }
}

/** 导出文件名时间戳 "yyyyMMdd_HHmmss"。 */
export function fileTimestamp(): string {
  const d = new Date();
  return String(d.getFullYear()) + pad2(d.getMonth() + 1) + pad2(d.getDate()) +
    '_' + pad2(d.getHours()) + pad2(d.getMinutes()) + pad2(d.getSeconds());
}

/** 日志时间戳 "HH:mm:ss"。 */
export function logTime(): string {
  const d = new Date();
  return pad2(d.getHours()) + ':' + pad2(d.getMinutes()) + ':' + pad2(d.getSeconds());
}

function pad2(n: number): string {
  return n < 10 ? '0' + n : String(n);
}
