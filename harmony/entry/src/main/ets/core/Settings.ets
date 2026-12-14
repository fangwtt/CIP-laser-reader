import preferences from '@ohos.data.preferences';
import common from '@ohos.app.ability.common';

/**
 * 连接/界面设置（CipSettings.java 的 Kotlin 移植）。
 * 存储用 @ohos.data.preferences（Preferences 文件 "cip_reader_settings"），
 * 键名与 Android 版 SharedPreferences 完全一致（ip / port / mode / laser_count /
 * laser_name_n / sample_interval / ui_laser / fmt:*）。
 */
export class Settings {
  private static prefs: preferences.Preferences | null = null;

  /** 必须在 EntryAbility.onCreate 中调用一次（传入 UIAbilityContext）。 */
  static init(context: common.UIAbilityContext): void {
    if (Settings.prefs === null) {
      Settings.prefs = preferences.getPreferencesSync(context, { name: 'cip_reader_settings' });
    }
  }

  private static p(): preferences.Preferences {
    if (Settings.prefs === null) {
      throw new Error('Settings 尚未初始化（请先在 EntryAbility 调用 Settings.init）');
    }
    return Settings.prefs;
  }

  static getString(key: string, def: string): string {
    const v = Settings.p().getSync(key, def);
    return typeof v === 'string' ? v as string : def;
  }

  static putString(key: string, value: string): void {
    Settings.p().putSync(key, value);
    Settings.flush();
  }

  static getInt(key: string, def: number): number {
    const v = Settings.p().getSync(key, def);
    return typeof v === 'number' ? v as number : def;
  }

  static putInt(key: string, value: number): void {
    Settings.p().putSync(key, value);
    Settings.flush();
  }

  private static flush(): void {
    Settings.p().flush().catch((): void => {
    });
  }

  // ------------------------------------------------------------------ CIP 连接

  static host(): string {
    const v = Settings.getString('ip', '192.168.1.10').trim();
    return v.length === 0 ? '192.168.1.10' : v;
  }

  static port(): number {
    const text = Settings.getString('port', '44818').trim();
    const p = Number(text);
    if (Number.isNaN(p) || p !== Math.floor(p) || p <= 0 || p >= 65536) {
      return 44818;
    }
    return p;
  }

  static connectedMode(): boolean {
    return Settings.getInt('mode', 0) === 1;
  }

  static save(host: string, port: number, connectedMode: boolean): void {
    Settings.putString('ip', host);
    Settings.putString('port', String(port));
    Settings.putInt('mode', connectedMode ? 1 : 0);
  }

  // ------------------------------------------------------------------ 其他 UI 设置

  /** 端口原样字符串（设置页编辑框用）。 */
  static portText(): string {
    return Settings.getString('port', '44818');
  }

  /** 模式 0/1（设置页 chips 用）。 */
  static modeInt(): number {
    return Settings.getInt('mode', 0);
  }

  static sampleInterval(): number {
    return Settings.getInt('sample_interval', 2);
  }

  static setSampleInterval(sec: number): void {
    Settings.putInt('sample_interval', sec);
  }

  static laserCount(): number {
    return Settings.getInt('laser_count', 8);
  }

  static setLaserCount(n: number): void {
    Settings.putInt('laser_count', n);
  }

  /** 激光器显示名（未设置返回空串）。 */
  static laserName(n: number): string {
    return Settings.getString('laser_name_' + n, '');
  }

  static setLaserName(n: number, name: string): void {
    Settings.putString('laser_name_' + n, name);
  }

  /** 当前选中的激光（UI 记忆，1..laserCount）。 */
  static uiLaser(): number {
    return Settings.getInt('ui_laser', 1);
  }

  static setUiLaser(n: number): void {
    Settings.putInt('ui_laser', n);
  }
}
