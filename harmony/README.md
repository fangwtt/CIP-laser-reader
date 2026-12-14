# CIP激光通讯 · HarmonyOS 版（harmony/）

Android（Compose/Kotlin）版 `glass/` 的完整 HarmonyOS NEXT 移植：**DevEco Studio 5.x 可直接打开、构建 HAP**。
协议层逐字节复刻 Android 版 `CipClient.kt`，会话层语义逐条对齐 `CipSession.kt`，UI 布局与交互对齐 v5.3 安卓版
（毛玻璃风格用 ArkUI 自带半透明 + backdropBlur 近似，不追求像素级一致）。

- 工程模型：Stage 模型（`compatibleSdkVersion: "5.0.0(12)"`，HarmonyOS NEXT 5.x / API 12+）
- bundleName：`com.dsh.cipreader.harmony`，版本 `5.3.0`
- 网络：`@ohos.net.socket`（TCPSocket，bind+connect，on('message') 累积 recv）
- 设置：`@ohos.data.preferences`（键名与 Android SharedPreferences 完全一致）
- 资源：`catalog.json` 与两张示意图 PNG 在 `entry/src/main/resources/rawfile/`

## 一、本机构建（DevEco Studio）

1. 安装 **DevEco Studio 5.x**（含 HarmonyOS NEXT SDK，5.0.0(12) 或更高）。
2. 打开本目录：`File → Open → 选择 harmony/`（注意不是仓库根目录）。IDE 会自动 Sync。
3. （首次/真机）配置签名：`File → Project Structure → Signing Configs`，
   勾选 Automatically generate signature 登录华为账号，或导入自己的证书；
   模拟器调试可先用自动签名。
4. 运行：连上设备/模拟器后 `Run → Run 'entry'`；出包：`Build → Build Hap(s)/APP(s)`，
   产物在 `entry/build/default/outputs/default/*.hap`。

命令行（可选，需要 hvigor）：

```bash
cd harmony
./hvigorw assembleHap --mode module -p product=default -p buildMode=release --no-daemon
```

`hvigorw` 会按顺序查找 hvigor：项目 `node_modules/@ohos/hvigor`（先 `ohpm install --all`）→
DevEco Studio / 华为 command-line-tools 自带路径。找不到时给出明确提示
（`@ohos/hvigor` 发行包在华为/OpenHarmony ohpm 仓库，npmjs 上没有同名包）。

## 二、云端构建（GitHub Actions）

仓库根 `.github/workflows/harmony.yml`（**不在 harmony/ 内**）：

- `runs-on: ubuntu-24.04`：checkout → Node 20 / JDK 17 → 下载 OpenHarmony 公开 SDK
  （[openharmony-rs/ohos-sdk](https://github.com/openharmony-rs/ohos-sdk/releases) v6.1，
  `ohos-sdk-windows_linux-public.tar.gz.aa/.ab` 两分卷 `cat` 合并解压，`actions/cache` 缓存
  key=`ohos-sdk-v6.1`）→ 在 `harmony/` 执行
  `./hvigorw assembleHap --mode module -p product=default -p buildMode=release --no-daemon`
  → 产物复制为 `CIP-laser-reader-v5.3-unsigned.hap` → `upload-artifact`。
- 触发：手动（workflow_dispatch）或 push 到 main/master 且改动 `harmony/**`。
- 已知限制与调整点（工作流内有注释）：
  1. **未签名**：公开 SDK 出包无签名，真机安装必须回 DevEco Studio 用 AGC 证书签名。
  2. **SDK 版本匹配**：若 hvigor 报 `SDK component missing` / SDK 版本错误
     （v6.1 目录无法满足工程 `5.0.0(12)` 组件查找），把 workflow 里 `SDK_TAG` 换成与
     API 12 匹配的镜像 tag（如 `v5.1.0`、`v5.0.0.1`），并同步修改 cache key。
  3. **hvigor 获取**：`@ohos/hvigor` 不在 npmjs。若仓库配置了华为 command-line-tools
     镜像（Secret `COMMAND_LINE_TOOLS_URL`，zip 含 hvigor/ohpm）则优先使用；
     否则尝试 `ohpm install --all`（ohpm 公共仓库 https://ohpm.openharmony.cn/ohpm/）；
     都不可用时 `hvigor/hvigor.js` 会打印明确的修复指引。

## 三、真机安装签名说明

- HarmonyOS NEXT 真机只能安装已签名 HAP：在 DevEco Studio 登录**华为 AGC 账号**，
  用自动签名（Debug）或上传自有证书（Release，需要 `.p12`/`.cer`/`.p7b`，Profile 从
  AppGallery Connect 申请）。云端出的 unsigned HAP 不能直接 `hdc install` 到真机。
- 签名后重打包：DevEco `Build → Build Hap(s)/APP(s)`（选已配置的 signingConfig），
  或在云端 workflow 里补充 `-p defaultConfig.signingConfigs=xxx` 及证书 Secret（不建议在公开仓库放证书）。

## 四、与安卓版功能对照

| 功能 | 安卓（glass/） | HarmonyOS（harmony/） | 状态 |
| --- | --- | --- | --- |
| CIP 协议层（RegisterSession/Forward Open/SendRRData/SendUnitData/Read/Write Tag、0x29+00 数组索引段、plausible 自动纠型） | CipClient.kt | `ets/cip/CipClient.ets` | ✅ 逐字节对齐 |
| TCP 通道（连接超时 8s、readFully） | java.net.Socket | `@ohos.net.socket` TCPSocket（on('message') 累积） | ✅ 语义对齐 |
| 会话（串行读写、写前探读、写后 300ms、不回读、A[7]/A[13] 流程、心跳、日志） | CipSession.kt | `ets/core/CipSession.ets` + AppState 心跳/自动重连 | ✅ |
| 首页三曲线（功率/频率/速度 180 点环形缓冲、间隔 1/2/5/10） | PageHome.kt | `pages/HomePage.ets`（Canvas） | ✅ 速度直接 m/min 不换算 |
| 激光参数分组 + 示意图 | PageLaserParams.kt | `pages/LaserParamsPage.ets` | ✅ |
| 极耳极片（C/D 组、L1~L140 双地址表、段字段、翻页/切组/切激光自动读） | PagePole.kt | `pages/PolePage.ets` | ✅ |
| 配方载入/保存（A[9]/A[10]→300ms→A[7]=1→轮询 A[13] ≤5s） | PageRecipe.kt | `pages/RecipePage.ets` | ✅ |
| 设置（连接、激光数量/名称、使用者分级、操作日志+导出） | PageSettings.kt | `pages/SettingsPage.ets` | ✅ |
| 顶部「读取本页」「套用」（A[7]=1→读 A[6] 判定） | CipApp.kt | `pages/Index.ets` | ✅ |
| catalog.json / 示意图 | assets/drawable | rawfile（原文件复制） | ✅ |
| 液态玻璃背景 | Compose backdrop 库 | ArkUI 半透明 + backdropBlur + 渐变背景 | 近似 |
| 日志导出到 Download/DSH-Go | MediaStore | DocumentViewPicker 保存（失败回退应用沙箱 `filesDir/cip_logs/`） | ⚠️ 交互不同 |

## 五、已知差异 / 遗留风险

1. **无法在本机编译验证**：本仓库在 Linux 环境开发，ArkTS 无法离线编译；
   代码已按 HarmonyOS NEXT 官方文档 API 用法编写并做语法预检，但**首次构建请以
   DevEco Studio 编译输出为准**，如遇 API 签名差异按 IDE 提示微调（主要集中在
   `@ohos.net.socket` 的回调类型名与 `picker.DocumentViewPicker` 构造参数）。
2. **64 位整型显示**：ArkTS 无 64 位整数，LINT/ULINT 的 8 字节显示用
   `hi/lo` 双 32 位精确转十进制（`Num.u64ToString`）；写入 64 位类型时值域
   `|v| < 2^53` 内精确（本设备参数实际不涉及 64 位写入）。
3. **日志导出**：HarmonyOS 无 MediaStore 等价物，导出走系统文件保存器
   （用户选择位置）；用户取消时回退写应用沙箱并在通知中给出路径。
4. **页面切换自动读**：用 `onVisibleAreaChange` 对齐 TabContent 生命周期；
   Android 版切换页签不重读，本版切换回页签会再读一次当前页（更及时，无害）。
5. **批量勾选**：L1~L140 表保留「全选本页」勾选（上限 100），与安卓版一致；
   批量读取/写入入口与安卓版同样未在 UI 暴露（保留扩展点）。
6. **签名**：`build-profile.json5` 的 `signingConfigs` 留空，用户自填（见第三节）。
7. **图标**：App 图标复用仓库根 `icon-512.png`（占位）；如需要可替换
   `AppScope/resources/base/media/app_icon.png` 与
   `entry/src/main/resources/base/media/app_icon.png`。
8. **云端 CI 首次跑通可能需要迭代**：SDK 镜像 tag 与工程 API 版本不匹配时按
   工作流注释调整（详见第二节）。

## 六、目录结构

```
harmony/
├── AppScope/                    # app.json5（bundleName/版本/图标）+ 资源
├── entry/                       # entry 模块（Stage 模型）
│   ├── build-profile.json5      # 模块构建配置（release 未开混淆）
│   ├── obfuscation-rules.txt
│   └── src/main/
│       ├── module.json5         # 权限（ohos.permission.INTERNET）、EntryAbility
│       ├── ets/
│       │   ├── entryability/EntryAbility.ets
│       │   ├── cip/             # 协议层：CipClient / CipSocket / TagChunk / ValueType / CipException
│       │   ├── core/            # 会话与数据：CipSession / AppState / Catalog / Settings / Ui / Num / ValueFormat / FormatStore / Export
│       │   ├── ui/              # Theme（设计令牌）+ GlassComponents（玻璃卡片/胶囊/按钮/编辑弹窗）
│       │   └── pages/           # Index / HomePage / LaserParamsPage / PolePage / RecipePage / SettingsPage
│       └── resources/
│           ├── base/            # strings / color / profile(main_pages) / media(app_icon)
│           └── rawfile/         # catalog.json / laser_diagram.png / pole_diagram.png
├── hvigor/                      # hvigor-config.json5 + hvigor.js（命令行启动器）
├── hvigorw / hvigorw.bat        # hvigor 包装脚本
├── build-profile.json5          # 应用级：signingConfigs 留空、product=default（API 12）
├── hvigorfile.ts / oh-package.json5
└── README.md
```

## 云端构建（GitHub Actions）· 华为工具链上传说明

云端的 OpenHarmony 公开 SDK 已自动下载，但 **hvigor/ohpm（华为 command-line-tools）需要华为账号下载一次**：

1. 电脑浏览器登录 developer.huawei.com（免费注册即可）
2. 下载 Linux 版命令行工具包：DevEco Studio 下载页 → 底部「Command Line Tools for HarmonyOS」→ Linux 版
   （文件名形如 commandline-tools-linux-x64-5.x.x.x.zip）
3. 打开本仓库 Releases → **Draft a new release** → Tag 填 `toolchain`（标题随意）
   → 把下载的 zip 作为附件上传 → Publish
4. 之后每次推送，GitHub Actions 会自动下载该附件并执行 hvigorw 出未签名 HAP

> 上传一次即可，之后升级 DevEco 版本时替换附件。
