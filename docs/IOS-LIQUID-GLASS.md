# iOS 版：iOS 27 液态玻璃 + iPhone Duo 适配（代码已落地，待 CI 真机验证）

## 1. iOS 27 液态玻璃
- Compose Multiplatform 的 UI 由 Skia 渲染，系统玻璃不会自动出现在 Compose 内容上。
- 接入方式（官方 JetBrains 方案）：在 `MainViewController` 的 `ComposeUIViewController` 外层
  放一层原生 `UIVisualEffectView` 作为背景玻璃层，并把 Compose 根节点设为透明，
  让 iOS 26+ 的 Liquid Glass（`UIVisualEffectView(effect: .glassEffect(.regular))`，iOS 27 同 API）
  透过 Compose 显示；同时保留 Compose 内部的 backdrop 玻璃组件作为卡片表面效果。
- 旧 iOS 回退：`UIBlurEffect(style: .systemUltraThinMaterial)`。
- 已落地实现（v5.0）：
  - `iosApp/iosApp/GlassBackground.swift`：UIViewRepresentable，iOS 26+ 用 `.glassEffect(.regular)`，
    旧版回退 ultraThinMaterial 模糊。
  - `iosApp/iosApp/ContentView.swift`：`ZStack { GlassBackground(); Color.white.opacity(0.2); ComposeView() }`
    全部 `.ignoresSafeArea(.all)` + GeometryReader 铺满（去上下白边）。
  - `MainViewController.kt`：`ComposeUIViewController(configure = { opaque = false })`
    让 Skia 画布未绘制处透明，系统玻璃透出。
  - `useNativeGlass` expect/actual（commonMain 声明，androidMain=false，iosMain=true）：
    `BackdropScene.rememberCipBackdrop()` 在 iOS 上不再画底色渐变，只铺 Color.White 8% 极淡白雾；
    Android 视觉不变。
- 状态说明：Android 端 KMPLiquidGlass（backdrop）已就绪；**系统玻璃在 iOS 27 实机才完全可见，
  CI（macos-15）只保证编译通过**。

## 2. iPhone Duo 适配
- 折叠展开后为更大画布：CipApp.kt 用 `BoxWithConstraints` 断点做自适应布局：
  - 窄屏（折叠/单屏）：维持现状五页签 GlassBottomBar + 单栏卡片。
  - 宽屏（可用宽度 ≥ 700.dp）：**双栏**——左侧固定 200dp 竖排导航（五个 GlassPill 页签，
    选中高亮，复用 `appState.selectPage`），右侧当前页面内容占满剩余；顶栏照旧，不显示底部 bar。
- Android 平板同样生效（本地编译验证 BUILD SUCCESSFUL；宽屏视觉无设备未确认，保守实现）。
- 顶部激光 chips、页签在宽屏下保持常驻。

## 3. 当前进度
- [x] UI 迁 commonMain（双端共用）
- [x] 数据层/协议层 Kotlin 化（expect/actual，iOS NWConnection）
- [x] iosApp Xcode 工程 + GitHub Actions 未签名 IPA 流水线
- [x] iOS 27 Liquid Glass 系统玻璃层接入（GlassBackground + opaque=false + useNativeGlass）
- [x] iPhone Duo 双栏自适应布局（≥700dp 断点）
- [x] 应用名（CFBundleDisplayName/CFBundleName=CIP激光通讯）+ PRODUCT_NAME=CipLaserReader + 去安全区白边
- [ ] iOS 首次云端构建（需要你在 GitHub Actions 触发 ios.yml 验证 macos-15 编译）
- [ ] iOS 26+/27 真机视觉验收（系统玻璃可见性、宽屏双栏效果）
