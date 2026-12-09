package com.dsh.cipreader;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 原生工作台（纯 View + Java，无 WebView、无 AndroidX）：
 * 顶部常驻：标题 + 连接状态胶囊 + 激光 L1~Ln chips + 连接/断开 + 套用（写共用 A[7]=1）；
 * 底部五页签：首页 / 激光参数 / 极耳极片 / 配方 / 设置（设置打开 SettingsActivity，
 * 返回后滑动条停回当前页签）。
 * 打开软件自动连接：只连一次，失败不弹窗只变胶囊。
 */
public final class MainActivity extends Activity {
    private static final int REQ_SETTINGS = 1;

    private CipSession session;
    private TextView tvStatus;
    private Button btnConnect;
    private LinearLayout laserHost;
    private FrameLayout pageHost;
    private SlidingTabBar tabs;

    private PageHome pageHome;
    private PageLaserParams pageLaser;
    private PageTabParams pageTab;
    private PageRecipe pageRecipe;
    private PageSettings pageSettings;
    private final View[] pageViews = new View[5];
    private int currentTab;
    private boolean destroyed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        installCrashLog();
        setContentView(R.layout.activity_main);
        GlassTheme.applyActivity(this);

        session = new CipSession(this);
        tvStatus = findViewById(R.id.tvStatus);
        btnConnect = findViewById(R.id.btnConnect);
        laserHost = findViewById(R.id.laserChipsHost);
        pageHost = findViewById(R.id.pageHost);
        tabs = findViewById(R.id.slidingTabs);
        GlassTheme.styleButton(btnConnect, GlassDrawable.STYLE_SECONDARY);

        // 五个页签：首页 / 激光参数 / 极耳极片 / 配方（内容页）；设置走 SettingsActivity
        pageHome = new PageHome(this, session);
        pageLaser = new PageLaserParams(this, session);
        pageTab = new PageTabParams(this, session);
        pageRecipe = new PageRecipe(this, session);
        pageSettings = new PageSettings(this, session, this::afterSettingsSaved);
        pageViews[0] = pageHome.build();
        pageViews[1] = pageLaser.build();
        pageViews[2] = pageTab.build();
        pageViews[3] = pageRecipe.build();
        pageViews[4] = pageSettings.build();
        for (View v : pageViews) {
            pageHost.addView(v, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        refreshLaserChips();
        updateStatusCapsule(session.status());
        showPage(0);

        tabs.setListener(index -> {
            try {
                currentTab = index;
                showPage(index);
            } catch (Throwable t) {
                // 临时兜底：切页异常不再闪退，显示原因便于现场定位
                String msg = t.getMessage();
                Ui.toastLong(this, "页面错误：" + (msg == null ? t.getClass().getSimpleName() : msg));
            }
        });

        btnConnect.setOnClickListener(v -> {
            if (session.isConnected()) {
                session.disconnect();
            } else {
                session.connect(false);
            }
        });
        findViewById(R.id.btnApply).setOnClickListener(v -> applyNow());

        session.addStatusListener(status -> {
            if (destroyed) return;
            updateStatusCapsule(status);
            pageHome.onStatusChanged(status);
        });

        // 打开软件自动连接：只连一次（connect 内部有 connectBusy 守卫），
        // 失败不弹窗只变胶囊
        if (CipSettings.prefs(this).getBoolean("auto_connect", true)) {
            session.connect(true);
        }
    }

    /** 崩溃兜底：把堆栈写到 Download/DSH-Go/cip-crash.log 便于排查。 */
    private void installCrashLog() {
        Thread.setDefaultUncaughtExceptionHandler((t, e) -> {
            try {
                java.io.StringWriter sw = new java.io.StringWriter();
                e.printStackTrace(new java.io.PrintWriter(sw));
                android.content.ContentValues cv = new android.content.ContentValues();
                cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, "cip-crash.log");
                cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain");
                cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH,
                        android.os.Environment.DIRECTORY_DOWNLOADS + "/DSH-Go");
                android.net.Uri uri = getContentResolver().insert(
                        android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri != null) {
                    java.io.OutputStream os = getContentResolver().openOutputStream(uri);
                    if (os != null) {
                        os.write(sw.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        os.close();
                    }
                }
            } catch (Throwable ignored) {
            }
            System.exit(2);
        });
    }

    // ------------------------------------------------------------------ 页签

    private void showPage(int index) {
        for (int i = 0; i < pageViews.length; i++) {
            pageViews[i].setVisibility(i == index ? View.VISIBLE : View.GONE);
        }
        try {
            pageHome.onVisible(index == 0);
        } catch (Throwable ignored) {
        }
        try {
            pageTab.onVisible(index == 2);
        } catch (Throwable ignored) {
        }
        try {
            pageSettings.onVisible(index == 4);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ 顶栏

    private void updateStatusCapsule(int status) {
        int bg;
        int color;
        String text;
        switch (status) {
            case CipSession.ST_CONNECTING:
                bg = R.drawable.bg_chip_warn;
                color = 0xFFB45309;
                text = "连接中";
                break;
            case CipSession.ST_CONNECTED:
                bg = R.drawable.bg_chip_ok;
                color = 0xFF15803D;
                text = "已连接";
                break;
            case CipSession.ST_ERROR:
                bg = R.drawable.bg_chip_error;
                color = 0xFFB91C1C;
                text = "错误";
                break;
            case CipSession.ST_DISCONNECTED:
            default:
                bg = R.drawable.bg_chip_idle;
                color = 0xFF6E6E73;
                text = "未连接";
                break;
        }
        tvStatus.setBackgroundResource(bg);
        tvStatus.setTextColor(color);
        tvStatus.setText(text);
        if (btnConnect != null) {
            btnConnect.setText(session.isConnected() ? "断开"
                    : status == CipSession.ST_CONNECTING ? "连接中…" : "连接");
            btnConnect.setEnabled(status != CipSession.ST_CONNECTING);
        }
    }

    private void refreshLaserChips() {
        laserHost.removeAllViews();
        int count = session.laserCount();
        int current = session.laser();
        if (current > count) {
            current = count;
            session.setLaser(current);
        }
        for (int i = 0; i < count; i++) {
            final int n = i + 1;
            TextView chip = Ui.chip(this, "L" + n, 44, n == current);
            chip.setOnClickListener(v -> selectLaser(n));
            laserHost.addView(chip);
        }
    }

    private void selectLaser(int n) {
        if (n == session.laser()) return;
        session.setLaser(n);
        refreshLaserChips();
        pageHome.onLaserChanged();
        pageLaser.onLaserChanged();
        pageTab.onLaserChanged();
        pageRecipe.onLaserChanged();
    }

    /** 套用：写共用 A[7]=1（先读确认类型再写），成功 toast「参数已套用」。 */
    private void applyNow() {
        if (!session.isConnected()) {
            Ui.toast(this, "尚未连接设备，请先在设置中连接");
            return;
        }
        session.write("A", 7, 1.0d, (okCount, msg) -> {
            if (destroyed) return;
            Ui.toast(this, okCount > 0 ? "参数已套用" : "套用失败：" + msg);
        });
    }

    // ------------------------------------------------------------------ 设置改动

    /** 设置页保存连接/激光数量后：刷新 chips 并静默重连。 */
    private void afterSettingsSaved() {
        refreshLaserChips();
        session.disconnect();
        session.connect(true);
    }

    // ------------------------------------------------------------------ 生命周期

    @Override
    protected void onDestroy() {
        destroyed = true;
        pageHome.detach();
        pageLaser.detach();
        pageTab.detach();
        pageSettings.detach();
        pageRecipe.detach();
        session.shutdown();
        super.onDestroy();
    }
}
