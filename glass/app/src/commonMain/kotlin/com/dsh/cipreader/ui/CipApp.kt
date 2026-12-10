package com.dsh.cipreader.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.cipreader.core.CipSession
import com.kashif_e.backdrop.drawBackdrop
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

@Composable
fun CipApp() {
    val session = remember { CipSession() }
    val appState = remember { AppState(session) }
    DisposableEffect(Unit) {
        onDispose { session.shutdown() }
    }

    // 打开软件自动连接（失败只变胶囊）
    LaunchedEffect(Unit) {
        session.connect(true)
    }

    LaunchedEffect(appState.notice) {
        if (appState.notice.isNotEmpty()) {
            delay(3500)
            appState.clearNotice()
        }
    }

    // 套用 A[7] 后：首页立即补采一次
    LaunchedEffect(appState.refreshTick) {
        if (appState.refreshTick > 0 && appState.status == CipSession.ST_CONNECTED) {
            val tag = session.tagA()
            val (p, f, s) = session.awaitSample(tag)
            if (p != null || f != null || s != null) {
                appState.addSample(p, f, if (s != null) s / 1000.0 * 60.0 else null)
            }
        }
    }

    // 全局采集循环（首页趋势数据源；未连接时暂停）
    LaunchedEffect(appState.intervalSec) {
        while (isActive) {
            if (appState.status == CipSession.ST_CONNECTED) {
                val tag = session.tagA()
                val (p, f, s) = session.awaitSample(tag)
                if (p != null || f != null || s != null) {
                    appState.addSample(
                        p,
                        f,
                        if (s != null) s / 1000.0 * 60.0 else null
                    )
                }
            }
            delay(appState.intervalSec * 1000L)
        }
    }

    val backdrop = rememberCipBackdrop()

    // 五个页签（宽屏侧栏与窄屏底栏共用）
    val tabs = listOf(
        TabItem("首页", AppIcons.Home),
        TabItem("激光参数", AppIcons.Laser),
        TabItem("极耳极片", AppIcons.Pole),
        TabItem("配方", AppIcons.Recipe),
        TabItem("设置", AppIcons.Settings)
    )

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .drawBackdrop(
                backdrop = backdrop,
                shape = { RectangleShape },
                effects = {}
            )
    ) {
        // iPhone Duo 展开态 / 平板：可用宽度 ≥ 700dp 时切换宽屏双栏布局
        val wide = maxWidth >= 700.dp
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            TopBar(appState, session, backdrop)
            if (wide) {
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    WideNavPanel(appState, backdrop, tabs)
                    Box(Modifier.weight(1f).fillMaxHeight().padding(start = 10.dp)) {
                        PageContent(appState, session, backdrop)
                    }
                }
            } else {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    PageContent(appState, session, backdrop)
                }
                GlassBottomBar(
                    selectedIndex = appState.page,
                    onTabSelected = { appState.selectPage(it) },
                    backdrop = backdrop,
                    tabs = tabs,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

/** 当前页签对应的页面内容（宽窄屏共用）。 */
@Composable
private fun PageContent(appState: AppState, session: CipSession, backdrop: com.kashif_e.backdrop.Backdrop) {
    when (appState.page) {
        0 -> HomePage(appState, session, backdrop)
        1 -> LaserParamsPage(appState, session, backdrop)
        2 -> PolePage(appState, session, backdrop)
        3 -> RecipePage(appState, session, backdrop)
        else -> SettingsPage(appState, session, backdrop)
    }
}

/** 宽屏（≥700dp）左侧 200dp 竖排导航：五个 GlassPill 页签，选中高亮，复用 selectPage。 */
@Composable
private fun WideNavPanel(
    appState: AppState,
    backdrop: com.kashif_e.backdrop.Backdrop,
    tabs: List<TabItem>
) {
    GlassSurface(
        backdrop = backdrop,
        modifier = Modifier.width(200.dp).fillMaxHeight()
    ) {
        Column(
            Modifier.fillMaxWidth().padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tabs.forEachIndexed { index, item ->
                GlassPill(
                    backdrop = backdrop,
                    text = item.label,
                    modifier = Modifier.fillMaxWidth(),
                    selected = index == appState.page,
                    onClick = { appState.selectPage(index) }
                )
            }
        }
    }
}

@Composable
private fun TopBar(appState: AppState, session: CipSession, backdrop: com.kashif_e.backdrop.Backdrop) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        // 第一行：状态胶囊 + 标题 + 连接/断开 + 套用
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassPill(
                backdrop = backdrop,
                text = appState.statusText(),
                selected = false,
                fill = Color.White.copy(alpha = 0.5f),
                textColor = appState.statusColor(),
                dot = appState.statusColor()
            )
            Column(Modifier.weight(1f)) {
                Text(
                    "CIP激光通讯",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = Tokens.TextPrimary,
                    maxLines = 1
                )
                if (appState.notice.isNotEmpty()) {
                    Text(
                        appState.notice,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Tokens.AccentDark,
                        maxLines = 1,
                        modifier = Modifier.basicMarquee(iterations = 2)
                    )
                }
            }
            if (appState.status == CipSession.ST_CONNECTED) {
                GlassButton(backdrop, "断开", primary = false) {
                    appState.disconnect()
                }
            } else {
                GlassButton(backdrop, "连接", enabled = appState.status != CipSession.ST_CONNECTING) {
                    appState.connect()
                }
            }
            GlassButton(
                backdrop,
                "读取本页",
                modifier = Modifier.height(44.dp),
                primary = false,
                enabled = appState.status == CipSession.ST_CONNECTED
            ) {
                appState.requestRead()
            }
            GlassButton(
                backdrop,
                "套用",
                modifier = Modifier.height(44.dp),
                enabled = appState.pendingWrites == 0,
                fill = Color(0xFFFFB35C)
            ) {
                appState.apply()
            }
        }

        // 第二行：激光 L1~Ln chips
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (n in 1..appState.laserCount) {
                GlassPill(
                    backdrop = backdrop,
                    text = appState.laserLabel(n),
                    selected = n == appState.laser,
                    onClick = { appState.selectLaser(n) }
                )
            }
        }
    }
}

/** 挂起等待单次采集。 */
private suspend fun CipSession.awaitSample(tag: String): Triple<Double?, Double?, Double?> =
    suspendCancellableCoroutine { cont ->
        sample(tag) { p, f, s ->
            if (cont.isActive) cont.resume(Triple(p, f, s))
        }
    }
