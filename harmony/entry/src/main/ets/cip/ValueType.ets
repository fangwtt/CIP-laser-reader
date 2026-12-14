/**
 * CIP 元素类型（ValueType.java / ValueType.kt 的 ArkTS 移植）。
 * AUTO 使用 PLC 返回的类型码。
 *
 * 说明：ArkTS 的 enum 不支持方法，因此用「类 + 静态实例」实现；
 * 全工程均以 ValueType.AUTO 等静态引用比较（引用相等），语义与 Kotlin enum 一致。
 */
export class ValueType {
  readonly label: string;
  readonly width: number;
  readonly floating: boolean;
  readonly unsigned: boolean;
  /** CIP 类型码（AUTO 为 0）。 */
  readonly code: number;

  private constructor(label: string, width: number, floating: boolean, unsigned: boolean, code: number) {
    this.label = label;
    this.width = width;
    this.floating = floating;
    this.unsigned = unsigned;
    this.code = code;
  }

  static readonly AUTO: ValueType = new ValueType('自动识别', 0, false, false, 0);
  static readonly BOOL: ValueType = new ValueType('BOOL', 1, false, true, 0x00C1);
  static readonly SINT: ValueType = new ValueType('SINT 8位有符号', 1, false, false, 0x00C2);
  static readonly INT: ValueType = new ValueType('INT 16位有符号', 2, false, false, 0x00C3);
  static readonly DINT: ValueType = new ValueType('DINT 32位有符号', 4, false, false, 0x00C4);
  static readonly LINT: ValueType = new ValueType('LINT 64位有符号', 8, false, false, 0x00C5);
  static readonly USINT: ValueType = new ValueType('USINT 8位无符号', 1, false, true, 0x00C6);
  static readonly UINT: ValueType = new ValueType('UINT 16位无符号', 2, false, true, 0x00C7);
  static readonly UDINT: ValueType = new ValueType('UDINT 32位无符号', 4, false, true, 0x00C8);
  static readonly ULINT: ValueType = new ValueType('ULINT 64位无符号', 8, false, true, 0x00C9);
  static readonly REAL: ValueType = new ValueType('REAL 32位浮点', 4, true, false, 0x00CA);
  static readonly LREAL: ValueType = new ValueType('LREAL 64位浮点', 8, true, false, 0x00CB);
  static readonly BYTE: ValueType = new ValueType('BYTE 8位', 1, false, true, 0x00D1);
  static readonly WORD: ValueType = new ValueType('WORD 16位', 2, false, true, 0x00D2);
  static readonly DWORD: ValueType = new ValueType('DWORD 32位', 4, false, true, 0x00D3);
  static readonly LWORD: ValueType = new ValueType('LWORD 64位', 8, false, true, 0x00D4);

  static all(): ValueType[] {
    return [
      ValueType.AUTO, ValueType.BOOL, ValueType.SINT, ValueType.INT,
      ValueType.DINT, ValueType.LINT, ValueType.USINT, ValueType.UINT,
      ValueType.UDINT, ValueType.ULINT, ValueType.REAL, ValueType.LREAL,
      ValueType.BYTE, ValueType.WORD, ValueType.DWORD, ValueType.LWORD
    ];
  }

  /** 按枚举名（如 "REAL"）查找，未知返回 AUTO。 */
  static fromName(name: string): ValueType {
    const all = ValueType.all();
    for (const t of all) {
      if (t.name() === name) {
        return t;
      }
    }
    return ValueType.AUTO;
  }

  /** 按 CIP 类型码查找，未知返回 null。 */
  static fromTypeCode(code: number): ValueType | null {
    switch (code) {
      case 0x00C1:
        return ValueType.BOOL;
      case 0x00C2:
        return ValueType.SINT;
      case 0x00C3:
        return ValueType.INT;
      case 0x00C4:
        return ValueType.DINT;
      case 0x00C5:
        return ValueType.LINT;
      case 0x00C6:
        return ValueType.USINT;
      case 0x00C7:
        return ValueType.UINT;
      case 0x00C8:
        return ValueType.UDINT;
      case 0x00C9:
        return ValueType.ULINT;
      case 0x00CA:
        return ValueType.REAL;
      case 0x00CB:
        return ValueType.LREAL;
      case 0x00D1:
        return ValueType.BYTE;
      case 0x00D2:
        return ValueType.WORD;
      case 0x00D3:
        return ValueType.DWORD;
      case 0x00D4:
        return ValueType.LWORD;
      default:
        return null;
    }
  }

  /** CIP 类型码的显示名。 */
  static typeName(code: number): string {
    switch (code) {
      case 0x00C1:
        return 'BOOL';
      case 0x00C2:
        return 'SINT';
      case 0x00C3:
        return 'INT';
      case 0x00C4:
        return 'DINT';
      case 0x00C5:
        return 'LINT';
      case 0x00C6:
        return 'USINT';
      case 0x00C7:
        return 'UINT';
      case 0x00C8:
        return 'UDINT';
      case 0x00C9:
        return 'ULINT';
      case 0x00CA:
        return 'REAL';
      case 0x00CB:
        return 'LREAL';
      case 0x00D1:
        return 'BYTE';
      case 0x00D2:
        return 'WORD';
      case 0x00D3:
        return 'DWORD';
      case 0x00D4:
        return 'LWORD';
      default:
        return 'TYPE_0x' + hex4(code);
    }
  }

  /** 枚举名（如 "REAL"，用于 FormatStore 持久化）。 */
  name(): string {
    if (this === ValueType.BOOL) {
      return 'BOOL';
    }
    if (this === ValueType.SINT) {
      return 'SINT';
    }
    if (this === ValueType.INT) {
      return 'INT';
    }
    if (this === ValueType.DINT) {
      return 'DINT';
    }
    if (this === ValueType.LINT) {
      return 'LINT';
    }
    if (this === ValueType.USINT) {
      return 'USINT';
    }
    if (this === ValueType.UINT) {
      return 'UINT';
    }
    if (this === ValueType.UDINT) {
      return 'UDINT';
    }
    if (this === ValueType.ULINT) {
      return 'ULINT';
    }
    if (this === ValueType.REAL) {
      return 'REAL';
    }
    if (this === ValueType.LREAL) {
      return 'LREAL';
    }
    if (this === ValueType.BYTE) {
      return 'BYTE';
    }
    if (this === ValueType.WORD) {
      return 'WORD';
    }
    if (this === ValueType.DWORD) {
      return 'DWORD';
    }
    if (this === ValueType.LWORD) {
      return 'LWORD';
    }
    return 'AUTO';
  }
}

function hex4(v: number): string {
  let s = v.toString(16).toUpperCase();
  while (s.length < 4) {
    s = '0' + s;
  }
  return s;
}
