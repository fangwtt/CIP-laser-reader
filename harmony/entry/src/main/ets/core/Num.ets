/**
 * 跨平台数字格式化（Java 端 String.format(Locale.US, ...) 的等价实现，
 * 供 Ui / TagChunk / CipSession 使用；不依赖 java.text / java.util.Locale）。
 */
export class Num {

  /** 四舍五入到 decimals 位小数，固定位宽输出（如 fmt(1.5, 4) = "1.5000"）。 */
  static fixed(v: number, decimals: number): string {
    if (Number.isNaN(v)) {
      return 'NaN';
    }
    if (!Number.isFinite(v)) {
      return v > 0 ? '∞' : '-∞';
    }
    const neg = v < 0.0;
    const av = Math.abs(v);
    if (av >= 1e15) {
      // 超出精确表示范围，退回科学计数
      return Num.sci(v, decimals);
    }
    let s = av.toFixed(decimals);
    return neg && av !== 0 ? '-' + s : s;
  }

  /** fixed(v, 4)，去掉末尾多余的 0 和小数点（trimNum 语义）。 */
  static trim4(v: number): string {
    return Num.trimZeros(Num.fixed(v, 4));
  }

  /** fixed(v, 2)，去掉末尾多余的 0 和小数点（Java "0.####" 近似）。 */
  static trim2(v: number): string {
    return Num.trimZeros(Num.fixed(v, 2));
  }

  /** 与 Java TagChunk.formatDouble 一致的显示格式：0.####，超出范围用 0.####E0。 */
  static display(v: number): string {
    const absV = Math.abs(v);
    if (absV !== 0.0 && (absV >= 10_000_000.0 || absV < 0.0001)) {
      return Num.sci(v, 4);
    }
    return Num.trim4(v);
  }

  /** 手动科学计数法：d.ddddE±n。 */
  static sci(v: number, decimals: number): string {
    if (v === 0.0) {
      return '0';
    }
    const neg = v < 0.0;
    const av = Math.abs(v);
    let exp = Math.floor(Math.log10(av));
    let mant = av / Math.pow(10, exp);
    if (mant >= 10.0) {
      mant /= 10.0;
      exp++;
    }
    if (mant < 1.0) {
      mant *= 10.0;
      exp--;
    }
    const mantStr = Num.trimZeros(Num.fixed(mant, decimals));
    return (neg ? '-' : '') + mantStr + 'E' + (exp >= 0 ? '+' : '') + exp;
  }

  /** 恰好 decimals 位小数（Java String.format("%.Nf") 语义）。 */
  static fmt(v: number, decimals: number): string {
    return Num.fixed(v, decimals);
  }

  /** 去掉小数末尾多余的 0 与孤立小数点。 */
  static trimZeros(s: string): string {
    if (s.indexOf('.') < 0) {
      return s;
    }
    let end = s.length;
    while (end > 0 && s.charAt(end - 1) === '0') {
      end--;
    }
    if (end > 0 && s.charAt(end - 1) === '.') {
      end--;
    }
    return s.substring(0, end);
  }

  /** 无符号 64 位十进制：hi/lo 为高/低 32 位（无符号），精确转十进制字符串。 */
  static u64ToString(hi: number, lo: number): string {
    const B = 10000;
    const H = hi >>> 0;
    const L = lo >>> 0;
    const h1 = Math.floor(H / B);
    const h0 = H - h1 * B;
    // value = H * 2^32 + L = h1*429496*B^2 + h0*429496*B + h1*7296*B + h0*7296 + L
    let t0 = h0 * 7296 + L;
    const d0 = t0 % B;
    let c = Math.floor(t0 / B);
    let t1 = c + h0 * 429496 + h1 * 7296;
    const d1 = t1 % B;
    c = Math.floor(t1 / B);
    let t2 = c + h1 * 429496;
    const d2 = t2 % B;
    c = Math.floor(t2 / B);
    let t3 = c;
    const d3 = t3 % B;
    c = Math.floor(t3 / B);
    let t4 = c;
    const d4 = t4 % B;
    const groups: number[] = [d4, d3, d2, d1, d0];
    let out = '';
    let started = false;
    for (const g of groups) {
      if (!started && g === 0) {
        continue;
      }
      if (started) {
        let p = String(g);
        while (p.length < 4) {
          p = '0' + p;
        }
        out += p;
      } else {
        out += String(g);
        started = true;
      }
    }
    return started ? out : '0';
  }

  /** 数值安全解析（Java Ui.parseNumber）。 */
  static parseNumber(text: string): number | null {
    const t = text.trim();
    if (t.length === 0) {
      return null;
    }
    const v = Number(t);
    if (Number.isNaN(v) || !Number.isFinite(v)) {
      return null;
    }
    return v;
  }

  /** 整数显示（|v|<1e12 时去掉小数）。 */
  static intString(v: number): string {
    if (v === Math.floor(v) && Math.abs(v) < 1e12) {
      return String(v);
    }
    return Num.fmt(v, 4);
  }
}
