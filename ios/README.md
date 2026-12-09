# iOS 版（统一 Web UI + WKWebView 壳）

与安卓共用同一套界面代码：`webapp/`（React + liquid-glass 组件，构建产物 dist/）。
iOS 壳只做三件事：
1. WKWebView 加载打包进 Bundle 的 `web/`（把 webapp/dist 原样拷入 Xcode 资源）；
2. 注入 `window.CipNative` 桥（协议与安卓 CipBridge 完全一致，见 webapp/README 或 android 端 CipBridge.java 的注释）；
3. 用 Network 框架实现 EtherNet/IP CIP（RegisterSession / Forward Open / ReadTag / WriteTag，索引段格式：0x29 + 00 + 16位小端）。

## 在 Mac 上出包步骤
1. 克隆仓库，`cd webapp && npm install && npm run build`；
2. Xcode 新建 iOS App，把 `ios/CipReader/*.swift` 加入工程，把 `webapp/dist` 作为 folder reference 拷入并重命名 `web`；
3. Info.plist 加 `NSAppTransportSecurity → NSAllowsLocalNetworking = true`；
4. 用你的开发者证书签名，真机安装。

## 桥契约（与安卓一致）
- connect(host, port, mode) -> "ok" / "err:..."
- disconnect() -> "ok"
- readTag(tag, index, count) -> {"ok":true,"typeCode","typeName","values":[...]} / {"ok":false,"error"}
- writeTag(tag, index, valuesJson) -> "ok" / "err:..."（写入前先读一次确认实际类型）
- getCatalog() -> {"entries":[...]}
- getSettings() / saveSettings(json) / log(msg)

Swift 侧用 `WKScriptMessageHandler` 接收消息，完成后用 `evaluateJavaScript("window.CipNative._reply(id, json)")` 回包；
CIP 网络层先复用安卓端 CipClient.java 的字段顺序实现（参考该文件的 buildTagPath/writeTag/readTag 注释）。
