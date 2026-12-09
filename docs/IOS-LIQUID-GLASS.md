# iOS 版：iOS 27 液态玻璃 + iPhone Duo 适配（待 CI 首次跑通后落地）

## 1. iOS 27 液态玻璃
- Compose Multiplatform 的 UI 由 Skia 渲染，系统玻璃不会自动出现在 Compose 内容上。
- 接入方式（官方 JetBrains 方案）：在 `MainViewController` 的 `ComposeUIViewController` 外层
  放一层原生 `UIVisualEffectView` 作为背景玻璃层，并把 Compose 根节点设为透明，
  让 iOS 26+ 的 Liquid Glass（`UIVisualEffectView(effect: .glassEffect(.regular))`，iOS 27 同 API）
  透过 Compose 显示；同时保留 Compose 内部的 backdrop 玻璃组件作为卡片表面效果。
- 旧 iOS 回退：`UIBlurEffect(style: .systemUltraThinMaterial)`。
- Swift 参考代码（放入 iosApp 的 ContentView/UIKit 包装层）：
```swift
import SwiftUI
import UIKit

struct GlassHost: UIViewRepresentable {
    func makeUIView(context: Context) -> UIView {
        let container = UIView()
        if #available(iOS 26.0, *) {
            let glass = UIVisualEffectView(effect: .glassEffect(.regular))
            glass.frame = container.bounds
            glass.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            container.addSubview(glass)
        } else {
            let blur = UIVisualEffectView(effect: UIBlurEffect(style: .systemUltraThinMaterial))
            blur.frame = container.bounds
            blur.autoresizingMask = [.flexibleWidth, .flexibleHeight]
            container.addSubview(blur)
        }
        return container
    }
    func updateUIView(_ uiView: UIView, context: Context) {}
}
```
- 状态说明：Android 端 KMPLiquidGlass（backdrop）已就绪；iOS 端此层在 **CI 首次构建通过后** 接入
  （当前 iOS 编译只能在 macos-15 云端验证，先保证出 IPA，再叠加系统玻璃层，避免一次改动过大）。

## 2. iPhone Duo 适配
- 折叠展开后为更大画布：使用 Compose 的 `WindowWidthSizeClass`/窗口尺寸断点做自适应布局：
  - 窄屏（折叠/单屏）：维持现状五页签 + 单栏卡片。
  - 宽屏（展开）：**双栏**——左侧参数列表/分组导航，右侧详情与曲线；
    极耳间距表显示更多行；示意图与参数并列。
- 需在 commonMain 的 CipApp 里增加断点分支（Compose Multiplatform 1.8 支持），
  Android 平板同时受益；等 CI 首次出包后实现并验证。
- 顶部激光 chips、五页签在宽屏下保持常驻。

## 3. 当前进度
- [x] UI 迁 commonMain（双端共用）
- [x] 数据层/协议层 Kotlin 化（expect/actual，iOS NWConnection）
- [x] iosApp Xcode 工程 + GitHub Actions 未签名 IPA 流水线
- [ ] iOS 首次云端构建（需要你在 GitHub Actions 触发）
- [ ] iOS 27 Liquid Glass 系统玻璃层接入
- [ ] iPhone Duo 双栏自适应布局
