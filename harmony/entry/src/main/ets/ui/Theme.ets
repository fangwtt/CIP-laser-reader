/**
 * 设计令牌（DESIGN-UI §1）：冷蓝浅色液态玻璃体系。
 * Android 版 Tokens.kt 的 ArkTS 等价（ArkUI 颜色直接用字符串）。
 */
export class Tokens {
  // 背景
  static readonly BgTop: string = '#F6FAFF';
  static readonly BgBottom: string = '#EFF7FF';
  static readonly BgDeep: string = '#E9F3FF';

  // 玻璃
  static readonly GlassFill: string = 'rgba(255,255,255,0.55)';
  static readonly GlassFillLight: string = 'rgba(255,255,255,0.42)';
  static readonly EdgeBlue: string = 'rgba(47,107,180,0.18)';
  static readonly Divider: string = '#E3E9F5';

  // 主色 / 文字 / 状态
  static readonly Accent: string = '#3291FF';
  static readonly AccentDark: string = '#0060DF';
  static readonly AccentSoft: string = '#E8F1FF';
  static readonly TextPrimary: string = '#1D1D1F';
  static readonly TextSecondary: string = '#6E6E73';
  static readonly TextMuted: string = '#8E8E93';
  static readonly Ok: string = '#16A34A';
  static readonly OkSoft: string = '#DCFCE7';
  static readonly Warn: string = '#D97706';
  static readonly WarnSoft: string = '#FEF3C7';
  static readonly Error: string = '#DC2626';
  static readonly ErrorSoft: string = '#FEE2E2';

  // 套用按钮
  static readonly ApplyFill: string = '#FFB35C';
}

/** 渐变背景的起止色（根页面用线性渐变模拟液态玻璃背景）。 */
export function bgGradient(): string {
  return 'linear-gradient(180deg, ' + Tokens.BgTop + ' 0%, ' + Tokens.BgBottom + ' 60%, ' + Tokens.BgDeep + ' 100%)';
}
