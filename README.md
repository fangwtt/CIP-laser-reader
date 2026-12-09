# CIP激光通讯

激光切割机参数工具（EtherNet/IP CIP 协议，只用文档的 CIP 地址，不用 Modbus）。

- 最新版：**v4.9**（Android）
- Release 下载：https://github.com/fangwtt/CIP-laser-reader/releases

## 架构

- **UI**：`glass/` — Kotlin Multiplatform + Compose Multiplatform + 开源液态玻璃库
  [Kashif-E/KMPLiquidGlass](https://github.com/Kashif-E/KMPLiquidGlass)（backdrop 玻璃组件）。
  界面已按双端共用改造（commonMain），iOS 复用同一套 UI。
- **数据层**：CIP 会话（串行单地址读写、写前探类型、写入不回读）、参数目录、设置。
- **协议层**：EtherNet/IP CIP（RegisterSession / Forward Open / ReadTag / WriteTag）。
  **设备专用索引段：`0x29 + 00 + 16位小端`**（标准格式是值在前填充在后，勿改）。

## v4.9 功能

- 首页：功率% / 频率kHz / 流水线速度m/min 三条独立趋势曲线（180 点环形缓冲，采集间隔 1/2/5/10s）
- 激光参数：极耳顶部(A)/箔材(B)/削薄(C)/基材(D)/直线(E)/定位孔 玻璃分组卡片 + 切割示意图
- 极耳极片：极耳示意图、C/D 参数组 1~100（切组/切C/D 自动读）、极耳间距 L1~L140（翻页/切激光自动读）、段数 A[255]/起始段数 A[418]/总段长修改量 A[439]
- 配方：载入/保存 = 写 A[9]/A[10]=n → 300ms → 写 A[7]=1 → 轮询 A[13]（0=处理中，1=完成）
- 顶部统一「读取本页」+ 浅橙「套用」（写 A[7]=1 后读 A[6]：0=参数正确，1=有参数不正确，并重读当前页）
- 设置：激光数量 1~8、各激光器名称、IP/端口/模式、使用者分级 A[8]、操作日志（导出 TXT/CSV）
- 页面内流水通知（顶部标题下方滚动文字），无系统弹窗

## 构建 Android

```bash
# 工具链：JDK 21、Gradle 8.14、Android SDK 35
cd glass
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-arm64
/opt/gradle-8.14/bin/gradle :app:assembleRelease
```

- 本机是 arm64 Linux，官方 aapt2 没有 arm64 版，`glass/gradle.properties` 里写死了 qemu 包装的
  aapt2 覆盖（`android.aapt2FromMavenOverride=/opt/aapt2/aapt2`）。**在 x86_64 电脑上构建请删掉这一行。**
- 产物：`glass/app/build/outputs/apk/release/app-release.apk`（签名密钥 `glass/keystore/release.jks`）。

## iOS（开发中）

- 无 Mac 方案：GitHub Actions `macos-15` 云端构建未签名 IPA
  （`.github/workflows/ios.yml`），下载后用 AltStore / Sideloadly + 免费 Apple ID 自签安装（7 天续签）。
- `glass/iosApp/` 是 KMP 模板 Xcode 工程；CIP 网络层 iOS actual 用 NWConnection。

## 目录说明

| 目录 | 内容 |
|---|---|
| `glass/` | 当前双端工程（KMP + Compose，v4.9） |
| `app/` | 早期纯 Android View 工程（已被 glass/ 取代，保留作参考） |
| `webapp/` | React + liquid-glass Web 版（设计参考，已不用于安卓） |
| `ios/` | 早期 WKWebView 壳骨架（已被 KMP 方案取代） |
| `DESIGN-*.md` | 页面逻辑与 UI 设计文档 |
| `tools/` | 模拟器与协议探测工具 |

## 界面示例

![首页](/docs/images/app-1.jpg)
![激光参数](/docs/images/app-2.jpg)
![极耳极片](/docs/images/app-3.jpg)
![配方](/docs/images/app-4.jpg)
![设置](/docs/images/app-5.jpg)

## 同步

手机端与电脑端用 Git 同步（本仓库）。改完代码 commit 后我会直接 push；
电脑端 `git pull`，安卓重新构建见上文，iOS 用 Xcode 打开 `glass/iosApp`。
