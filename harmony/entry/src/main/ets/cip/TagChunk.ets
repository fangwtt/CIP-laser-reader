import { Num } from '../core/Num';
import { ValueType } from './ValueType';

/**
 * 一次 CIP 标签读取的块数据（TagChunk.java / TagChunk.kt 的 ArkTS 移植）。
 * 保留原始字节，UI 可以按 REAL/DINT/UDINT/WORD/BOOL/HEX 重解释而无需再次联网。
 */
export class TagChunk {
  readonly startIndex: number;
  readonly typeCode: number;
  readonly typeName: string;
  readonly floating: boolean;
  readonly unsigned: boolean;
  readonly width: number;
  readonly values: number[];
  readonly raw: Uint8Array;

  constructor(startIndex: number, typeCode: number, typeName: string,
              floating: boolean, unsigned: boolean, width: number,
              values: number[], raw: Uint8Array | null) {
    this.startIndex = startIndex;
    this.typeCode = typeCode;
    this.typeName = typeName;
    this.floating = floating;
    this.unsigned = unsigned;
    this.width = width;
    this.values = values;
    this.raw = raw === null ? new Uint8Array(0) : raw;
  }

  format(i: number): string {
    const value = this.values[i];
    if (this.floating) {
      return Num.display(value);
    }
    if (this.width === 8) {
      const off = i * 8;
      if (this.unsigned) {
        return Num.u64ToString(TagChunk.le32(this.raw, off + 4), TagChunk.le32(this.raw, off));
      }
      return String(TagChunk.le64Signed(this.raw, off));
    }
    const v = Math.trunc(value);
    if (this.unsigned) {
      // 32 位以内：value 已经是无符号数（0..2^32-1），整数显示即可
      return String(v);
    }
    return String(v);
  }

  /** 用同宽度的另一种 CIP 类型重解释元素 i；宽度不符时返回提示而非抛异常。 */
  formatAs(i: number, type: ValueType | null): string {
    if (type === null || type === ValueType.AUTO) {
      return this.format(i);
    }
    if (type.width !== this.width) {
      return '格式不符 ' + type.width + '≠' + this.width;
    }
    const off = i * this.width;
    if (off < 0 || off + this.width > this.raw.length) {
      return '—';
    }
    if (type === ValueType.BOOL) {
      return this.raw[off] === 0 ? '0' : '1';
    }
    if (type === ValueType.SINT) {
      const b = this.raw[off];
      return String(b > 0x7F ? b - 0x100 : b);
    }
    if (type === ValueType.USINT || type === ValueType.BYTE) {
      return String(this.raw[off]);
    }
    if (type === ValueType.INT) {
      return String(signed16(TagChunk.u16(this.raw, off)));
    }
    if (type === ValueType.UINT || type === ValueType.WORD) {
      return String(TagChunk.u16(this.raw, off));
    }
    if (type === ValueType.DINT) {
      return String(signed32(TagChunk.le32(this.raw, off)));
    }
    if (type === ValueType.UDINT || type === ValueType.DWORD) {
      return String(TagChunk.le32(this.raw, off));
    }
    if (type === ValueType.LINT) {
      return String(TagChunk.le64Signed(this.raw, off));
    }
    if (type === ValueType.ULINT || type === ValueType.LWORD) {
      return Num.u64ToString(TagChunk.le32(this.raw, off + 4), TagChunk.le32(this.raw, off));
    }
    if (type === ValueType.REAL) {
      return Num.display(f32At(this.raw, off));
    }
    if (type === ValueType.LREAL) {
      return Num.display(f64At(this.raw, off));
    }
    return this.format(i);
  }

  /** 元素 i 的原始字节，大写十六进制带空格。 */
  hex(i: number): string {
    const off = i * this.width;
    if (off < 0 || off + this.width > this.raw.length) {
      return '—';
    }
    let sb = '';
    for (let k = 0; k < this.width; k++) {
      if (k > 0) {
        sb += ' ';
      }
      sb += hex2(this.raw[off + k]);
    }
    return sb;
  }

  /** 小端读取 16 位无符号。 */
  static u16(b: Uint8Array, off: number): number {
    return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
  }

  /** 小端读取 32 位无符号。 */
  static le32(b: Uint8Array, off: number): number {
    return ((b[off] & 0xFF) |
      ((b[off + 1] & 0xFF) << 8) |
      ((b[off + 2] & 0xFF) << 16) |
      ((b[off + 3] & 0xFF) << 24)) >>> 0;
  }

  /** 小端读取 64 位无符号（Number 近似，超出 2^53 有精度损失；显示请用 u64ToString）。 */
  static le64(b: Uint8Array, off: number): number {
    return TagChunk.le32(b, off) + TagChunk.le32(b, off + 4) * 0x100000000;
  }

  /** 小端读取 64 位有符号（符号准确；量级超出 2^53 时近似）。 */
  static le64Signed(b: Uint8Array, off: number): number {
    const lo = TagChunk.le32(b, off);
    const hi = TagChunk.le32(b, off + 4);
    if (hi < 0x80000000) {
      return lo + hi * 0x100000000;
    }
    const mag = (0xFFFFFFFF - hi) * 0x100000000 + (0x100000000 - lo);
    return -mag;
  }
}

function signed16(v: number): number {
  return v >= 0x8000 ? v - 0x10000 : v;
}

function signed32(v: number): number {
  return v >= 0x80000000 ? v - 0x100000000 : v;
}

function hex2(v: number): string {
  let s = v.toString(16).toUpperCase();
  if (s.length < 2) {
    s = '0' + s;
  }
  return s;
}

function f32At(b: Uint8Array, off: number): number {
  const dv = new DataView(b.buffer, b.byteOffset + off, 4);
  return dv.getFloat32(0, true);
}

function f64At(b: Uint8Array, off: number): number {
  const dv = new DataView(b.buffer, b.byteOffset + off, 8);
  return dv.getFloat64(0, true);
}

/** TagChunk 内元素的引用（ValueRef.java 的移植），用于格式切换。 */
export class ValueRef {
  readonly chunk: TagChunk;
  readonly offset: number;

  constructor(chunk: TagChunk, offset: number) {
    this.chunk = chunk;
    this.offset = offset;
  }

  hex(): string {
    return this.chunk.hex(this.offset);
  }

  actualType(): string {
    return this.chunk.typeName;
  }
}
