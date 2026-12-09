# CIP 极耳通讯 v4.0

Android 端的 EtherNet/IP CIP 参数工具，只使用文档中的 **CIP 地址**，不包含 Modbus 地址。

## 界面结构

- **底部三个入口**：主页 / 读写 / 设置。底部指示块按住可左右拖动、跟手滑动，松手弹簧归位。
- 读取和写入合并到同一个「读写」页面；主页只读。
- 顶部工具栏：能量测试 / 配方载入 / 配方保存 / 轨迹预览 / 导出 + 连接状态胶囊。
- 第一行：**激光选择** L1–L8（chips，一次只选一台；C/D 数据对所有激光生效时该行灰化提示）。
- 第二行：**六个内容页签**：激光参数 / 极片设定 / 极耳参数 / 其他形状参数 / 设备设定 / 通讯设定（仿激光软件界面；选中后自动预设 A/B/C/D 与功能）。
- 第三行：A/B/C/D 分段 + 功能（A/B）或参数组 1–100（C/D）。
- **激光参数页**：仿软件的两列分组卡片（极耳顶部切割参数(A) / 定位孔切割参数 / 极耳切割参数(B) / 基材切割参数(D) / 直线切割参数(E) + 激光参数单列），名称·值·单位，4 位小数。
- 不再有“选单里面再弹选单”。

## 工作页

### 主页
- 当前激光、类型、功能/参数组下的参数表。
- 显示已读取的数值，只读查看。

### 读写（读取和写入合并）
- 同一个表格里完成读取和写入；数值可直接修改。
- **读取本页**：读取当前页全部地址。
- **批量读取**：读取勾选地址。
- **写入本页**：逐个写入当前页地址。
- **批量写入**：勾选地址后逐个核对/修改再写入。
- 每行右侧「写」：单个地址写入。
- 「套用 A[7]」：向共用地址 `A[7]` 写入 1，让之前写入的参数在激光软件中生效。
- 功能页地址可能不连续，所有写入都按**单个 CIP 地址**发送，不会误按连续地址写入。

### 设置
- 连接设置：IP、端口、标准 UCMM / 连接型 Forward Open、测试连接。
- 外观：**液态玻璃 / 小米磨砂（系统级模糊）/ 亚克力 / 纯色** 四档 + 模糊强度、玻璃浓度、阴影深度滑杆；设置页即时预览。
- 多激光自动巡检入口。
- 设置是独立页面，不是弹窗套弹窗。

## 极耳参数 C/D

C/D 各 **100 组 × 每组 16 项**，不省略：

- 参数组 1：`C[0..15]` / `D[0..15]`
- 参数组 2：`C[16..31]` / `D[16..31]`
- …
- 参数组 100：`C[1584..1599]` / `D[1584..1599]`

进入 C 或 D 后，在第三行选参数组，表格只显示这一组的 16 项。

## 液态玻璃与可读性

- 参考了 **OpalDesk** 一类应用的做法：浅色背景、白色半透明大圆角卡片、分段控件、悬浮底栏，文字保持深色高对比。
- 也查看过开源的 [QWEA0/Liquid-Glass-Android](https://github.com/QWEA0/Liquid-Glass-Android)，但其自适应材质在这台手机上实际显示为深灰色、低对比，所以没有保留该控件；改为自绘高不透明度玻璃表面。
- 顶部选择器、表格、底栏都用白色或近白色表面，避免字看不清。
- Android 12+ 使用 `RenderEffect` 背景模糊；旧版本使用降采样柔化。
- 外观设置独立放在「设置」页，可选液态玻璃 / 小米磨砂 / 亚克力 / 纯色，并调模糊、浓度、阴影深度。

## 数据格式修正

文档标注为 float，但现场个别地址可能实际为整数或字节位不同：

1. 点该行名称打开详情。
2. 查看「PLC 类型」和「HEX」原始字节。
3. 把显示/写入格式改为 DINT、INT、UINT、WORD、BOOL、HEX 等。
4. 表格会用已读取的原始字节重新解释，不用重读。
5. 自动模式下写入时继承 PLC 实际类型，不会一律按 REAL 写。

## 构建

需要 JDK 17、Android SDK Platform 34、Build-Tools 34.0.0。

```bash
# 普通 x86_64 电脑 / Android Studio
./gradlew assembleRelease

# arm64 Linux 上（官方 SDK 的 aapt2 只有 x86_64）：
ANDROID_HOME=/path/to/android-sdk \
  ./gradlew assembleRelease -Pandroid.aapt2FromMavenOverride=/usr/bin/aapt2
```

APK 输出：`app/build/outputs/apk/release/app-release.apk`。当前版本 4.0。

## iOS 说明

当前构建机是 Android/Linux，没有 macOS/Xcode，**不能在本机编译 IPA**。iOS 版需要在 macOS 或 GitHub Actions 的 macOS runner 上用 Xcode 构建未签名 IPA，再由用户自签。请不要把 APK 当 IPA 使用。

## 协议测试

```bash
MOCK_CIP_PORT=44820 python3 tools/mock_cip_server.py

javac -encoding UTF-8 -d /tmp/ciptest \
  app/src/main/java/com/dsh/cip/*.java tools/CipClientTest.java
java -cp /tmp/ciptest CipClientTest 44820
```
