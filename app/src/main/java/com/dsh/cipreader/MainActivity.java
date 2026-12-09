package com.dsh.cipreader;

import android.app.Activity;
import android.os.Bundle;
import android.view.KeyEvent;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * WebView 壳：加载 assets/web 里的液态玻璃 Web UI（React + liquid-glass 组件），
 * 通过 window.CipNative 桥接原生 EtherNet/IP CIP 客户端。
 * 同一套 Web UI 之后复用给 iOS 的 WKWebView 壳，实现两端一套代码。
 */
public final class MainActivity extends Activity {
    private WebView webView;
    private CipBridge bridge;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        webView = new WebView(this);
        setContentView(webView);
        bridge = new CipBridge(this);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setAllowFileAccessFromFileURLs(true);
        settings.setAllowUniversalAccessFromFileURLs(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setMediaPlaybackRequiresUserGesture(false);

        webView.setBackgroundColor(0xFFEFF7FF);
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(bridge, "CipNative");
        webView.loadUrl("file:///android_asset/web/index.html");
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && webView != null && webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        if (bridge != null) {
            bridge.shutdown();
            bridge = null;
        }
        super.onDestroy();
    }
}
