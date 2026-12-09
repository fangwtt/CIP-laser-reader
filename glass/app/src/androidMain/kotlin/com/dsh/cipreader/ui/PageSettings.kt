package com.dsh.cipreader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.cipreader.CipSession
import com.dsh.cipreader.CipSettings
import com.dsh.cipreader.Ui
import com.kashif_e.backdrop.Backdrop

/**
 * 设置（内嵌页，底栏保持可见）：
 * 使用者分级（读 A[8]）、激光数量 1~8 chips（改后刷新顶部 chips 并静默重连）、
 * IP/端口/模式/保存/测试连接、关于 v4.9。
 */
@Composable
fun SettingsPage(appState: AppState, session: CipSession, backdrop: Backdrop) {
    val logLines = remember { mutableStateListOf<String>() }
    DisposableEffect(Unit) {
        val listener = CipSession.LogListener { line ->
            logLines.add(line)
            while (logLines.size > 300) logLines.removeAt(0)
        }
        session.addLogListener(listener)
        session.logLines().forEach { logLines.add(it) }
        onDispose { session.removeLogListener(listener) }
    }
    val prefs = remember { CipSettings.prefs(appState.context) }
    var userLevel by remember { mutableStateOf<Double?>(null) }
    var readingLevel by remember { mutableStateOf(false) }

    var ip by remember { mutableStateOf(CipSettings.host(appState.context)) }
    var port by remember { mutableStateOf(CipSettings.prefs(appState.context).getString("port", "44818")!!) }
    var mode by remember { mutableIntStateOf(CipSettings.prefs(appState.context).getInt("mode", 0)) }
    var testing by remember { mutableStateOf(false) }

    fun readLevel() {
        if (readingLevel) return
        readingLevel = true
        session.readValue("A", 8) { _, _, v ->
            readingLevel = false
            if (v != null) {
                userLevel = v
            } else {
                appState.toast("读取使用者分级失败")
            }
        }
    }

    fun saveConn() {
        val p = port.trim().toIntOrNull()
        if (p == null || p <= 0 || p >= 65536) {
            appState.toast("端口无效（1~65535）")
            return
        }
        CipSettings.save(appState.context, ip.trim(), p, mode == 1)
        appState.toast("已保存连接设置")
        session.disconnect()
        session.connect(true)
    }

    fun testConn() {
        if (testing) return
        testing = true
        session.connect(false)
        // 状态由胶囊反馈；短暂延时后复位 busy
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            testing = false
        }, 4000)
    }

    LaunchedEffect(Unit) {
        readLevel()
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 使用者分级
        GlassCard(backdrop = backdrop, title = "使用者分级", subtitle = "A[8]") {
            val label = when (userLevel?.toInt()) {
                0 -> "0 · 操作员"
                1 -> "1 · 工程师"
                2 -> "2 · 管理员"
                else -> "未读取"
            }
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    label,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Tokens.TextPrimary,
                    modifier = Modifier.weight(1f)
                )
                GlassButton(backdrop, "读取", primary = false, enabled = !readingLevel) {
                    readLevel()
                }
            }
        }

        // 激光数量
        GlassCard(backdrop = backdrop, title = "激光数量", subtitle = "改后静默重连") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (n in 1..8) {
                    GlassPill(
                        backdrop = backdrop,
                        text = "$n",
                        selected = n == appState.laserCount,
                        onClick = { appState.updateLaserCount(n) }
                    )
                }
            }
        }

        // 激光名称
        GlassCard(backdrop = backdrop, title = "激光名称", subtitle = "各激光器的显示名称（其他页面同步显示）") {
            for (n in 1..appState.laserCount) {
                var name by remember(n) { mutableStateOf(appState.laserLabel(n)) }
                Row(
                    Modifier.fillMaxWidth().padding(top = if (n == 1) 0.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("激光 $n", fontSize = 12.sp, color = Tokens.TextSecondary,
                        modifier = Modifier.width(64.dp))
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        label = { Text("名称") },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(backdrop, "保存", primary = false) {
                        appState.setLaserName(n, name)
                        appState.toast("已保存激光 $n 的名称")
                    }
                }
            }
        }

        // 操作日志
        GlassCard(backdrop = backdrop, title = "操作日志", subtitle = "读写/连接记录（最近 300 条）") {
            Column(
                Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                val lines = logLines.takeLast(80).reversed()
                if (lines.isEmpty()) {
                    Text("暂无日志", fontSize = 11.sp, color = Tokens.TextMuted)
                } else {
                    lines.forEach { line ->
                        Text(line, fontSize = 10.sp, color = Tokens.TextSecondary)
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(backdrop, "导出 TXT", primary = false, modifier = Modifier.weight(1f)) {
                    val time = java.text.SimpleDateFormat(
                        "yyyyMMdd_HHmmss", java.util.Locale.US
                    ).format(java.util.Date())
                    val ok = Ui.saveToDownloads(
                        appState.context,
                        "cip日志_" + time + ".txt",
                        logLines.joinToString("\n")
                    )
                    appState.toast(if (ok) "日志已导出到 Download/DSH-Go" else "导出失败")
                }
                GlassButton(backdrop, "导出 CSV", primary = false, modifier = Modifier.weight(1f)) {
                    val time = java.text.SimpleDateFormat(
                        "yyyyMMdd_HHmmss", java.util.Locale.US
                    ).format(java.util.Date())
                    val csv = StringBuilder("时间,内容\n")
                    logLines.forEach { line ->
                        csv.append('"').append(line.replace("\"", "\"\"")).append("\"\n")
                    }
                    val ok = Ui.saveToDownloads(
                        appState.context,
                        "cip日志_" + time + ".csv",
                        csv.toString()
                    )
                    appState.toast(if (ok) "日志已导出到 Download/DSH-Go" else "导出失败")
                }
            }
        }

        // 连接设置
        GlassCard(backdrop = backdrop, title = "连接设置") {
            OutlinedTextField(
                value = ip,
                onValueChange = { ip = it },
                label = { Text("IP 地址") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = port,
                onValueChange = { port = it },
                label = { Text("端口") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("模式", fontSize = 12.sp, color = Tokens.TextSecondary)
                GlassPill(
                    backdrop = backdrop,
                    text = "非连接式",
                    selected = mode == 0,
                    onClick = { mode = 0 }
                )
                GlassPill(
                    backdrop = backdrop,
                    text = "连接式",
                    selected = mode == 1,
                    onClick = { mode = 1 }
                )
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(backdrop, "保存", modifier = Modifier.weight(1f)) { saveConn() }
                GlassButton(
                    backdrop,
                    "测试连接",
                    primary = false,
                    modifier = Modifier.weight(1f),
                    enabled = !testing
                ) { testConn() }
            }
        }

        // 关于
        GlassCard(backdrop = backdrop, title = "关于") {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "CIP激光通讯",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Tokens.TextPrimary
                    )
                    Text(
                        "CIP 参数工作台 · 液态玻璃重制版",
                        fontSize = 11.sp,
                        color = Tokens.TextSecondary
                    )
                }
                Text(
                    "v4.9",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = Tokens.AccentDark
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}
