import { Settings } from './Settings';
import { ValueFormat } from './ValueFormat';

/** 按目录条目 id 存储的地址级显示/写入格式覆盖（FormatStore.java 的移植）。 */
export class FormatStore {
  private static readonly PREFIX = 'fmt:';

  static get(entryId: string): ValueFormat {
    const name = Settings.getString(FormatStore.PREFIX + entryId, '');
    return ValueFormat.fromName(name);
  }

  static set(entryId: string, format: ValueFormat): void {
    Settings.putString(FormatStore.PREFIX + entryId, format.enumName);
  }
}
