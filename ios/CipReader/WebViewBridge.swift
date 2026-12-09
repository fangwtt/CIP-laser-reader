import WebKit
import Foundation

/// 与安卓 CipBridge 同契约的 JS 桥骨架（CIP 网络层待移植，字段顺序见安卓 CipClient.java）。
final class WebViewBridge: NSObject, WKScriptMessageHandler {
    private weak var webView: WKWebView?
    private var callbacks: [String: (String) -> Void] = [:]

    func attach(to webView: WKWebView) {
        self.webView = webView
        let controller = webView.configuration.userContentController
        controller.add(self, name: "cipCall")
        controller.addUserScript(WKUserScript(source: Self.stub, injectionTime: .atDocumentStart, forMainFrameOnly: false))
    }

    func userContentController(_ userContentController: WKUserContentController,
                               didReceive message: WKScriptMessage) {
        guard let body = message.body as? [String: Any],
              let id = body["id"] as? String,
              let method = body["method"] as? String else { return }
        let args = body["args"] as? [Any] ?? []
        var result: String
        switch method {
        case "connect": result = "ok"
        case "disconnect": result = "ok"
        case "readTag": result = #"{"ok":false,"error":"CIP 网络层待移植"}"#
        case "writeTag": result = #"{"ok":false,"error":"CIP 网络层待移植"}"#
        case "getCatalog": result = #"{"entries":[]}"#
        case "getSettings": result = #"{"host":"","port":44818,"mode":"connected","laserCount":8,"laser":1}"#
        case "saveSettings": result = "ok"
        default: result = #"{"ok":false,"error":"未知方法"}"#
        }
        let json = result.replacingOccurrences(of: "\\", with: "\\\\").replacingOccurrences(of: "\"", with: "\\\"")
        webView?.evaluateJavaScript("window.CipNative && window.CipNative._reply('\(id)', '\(json)')")
    }

    /// 同步契约 stub：把异步消息转发为 CipNative 的同步返回（按 id 回填）。
    private static let stub = """
    (function(){
      if (window.CipNative) return;
      var pending = {};
      var seq = 0;
      window.CipNative = {
        _reply: function(id, json){ var p = pending[id]; if (p) { p(json); delete pending[id]; } },
        _call: function(method, args){ return new Promise(function(resolve){
          var id = 'c' + (++seq); pending[id] = resolve;
          window.webkit.messageHandlers.cipCall.postMessage({id: id, method: method, args: args});
        }); }
      };
    })();
    """
}
