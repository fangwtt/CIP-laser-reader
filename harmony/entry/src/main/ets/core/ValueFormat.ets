import { ValueType } from '../cip/ValueType';

/**
 * 单个目录地址的显示/写入格式（ValueFormat.java 的移植）。
 * AUTO 信任 CIP 类型码；HEX 仅显示，写入回退 REAL（除非另选格式）。
 */
export class ValueFormat {
  readonly label: string;
  readonly type: ValueType | null;
  readonly hex: boolean;
  /** 枚举名（如 "REAL"，用于 FormatStore 持久化）。 */
  readonly enumName: string;

  private constructor(label: string, type: ValueType | null, hex: boolean, enumName: string) {
    this.label = label;
    this.type = type;
    this.hex = hex;
    this.enumName = enumName;
  }

  static readonly AUTO: ValueFormat = new ValueFormat('自动（PLC 类型）', null, false, 'AUTO');
  static readonly REAL: ValueFormat = new ValueFormat('REAL 浮点', ValueType.REAL, false, 'REAL');
  static readonly DINT: ValueFormat = new ValueFormat('DINT 32位整数', ValueType.DINT, false, 'DINT');
  static readonly UDINT: ValueFormat = new ValueFormat('UDINT 32位无符号', ValueType.UDINT, false, 'UDINT');
  static readonly DWORD: ValueFormat = new ValueFormat('DWORD 32位无符号', ValueType.DWORD, false, 'DWORD');
  static readonly INT: ValueFormat = new ValueFormat('INT 16位整数', ValueType.INT, false, 'INT');
  static readonly UINT: ValueFormat = new ValueFormat('UINT 16位无符号', ValueType.UINT, false, 'UINT');
  static readonly WORD: ValueFormat = new ValueFormat('WORD 16位', ValueType.WORD, false, 'WORD');
  static readonly BOOL: ValueFormat = new ValueFormat('BOOL', ValueType.BOOL, false, 'BOOL');
  static readonly HEX: ValueFormat = new ValueFormat('HEX 原始字节', null, true, 'HEX');

  static all(): ValueFormat[] {
    return [
      ValueFormat.AUTO, ValueFormat.REAL, ValueFormat.DINT, ValueFormat.UDINT,
      ValueFormat.DWORD, ValueFormat.INT, ValueFormat.UINT, ValueFormat.WORD,
      ValueFormat.BOOL, ValueFormat.HEX
    ];
  }

  writeType(): ValueType {
    return this.type === null ? ValueType.REAL : this.type;
  }

  /** 表格里的短徽标。 */
  badge(): string {
    if (this === ValueFormat.HEX) {
      return 'HEX';
    }
    if (this.type === null) {
      return 'AUTO';
    }
    return this.type.name();
  }

  static fromName(name: string): ValueFormat {
    const all = ValueFormat.all();
    for (const f of all) {
      if (f.enumName === name) {
        return f;
      }
    }
    return ValueFormat.AUTO;
  }
}
