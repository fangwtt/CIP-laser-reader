package com.dsh.cipreader.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.kashif_e.backdrop.Backdrop

/**
 * 配方页：配方号 1~10 chips。
 * 载入 = 写 A[9]=n → 300ms → 写 A[7]=1；
 * 保存 = 写 A[10]=n → 300ms → 写 A[7]=1；
 * 两步串行、第一步失败中止（CipSession.writePair）。
 */
@Composable
fun RecipePage(appState: AppState, session: CipSession, backdrop: Backdrop) {
    var recipe by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var lastResult by remember { mutableStateOf("") }
    var lastOk by remember { mutableStateOf(false) }

    fun runPair(load: Boolean) {
        if (busy) return
        busy = true
        lastResult = ""
        val (firstIndex, label) =
            if (load) 9 to "载入" else 10 to "保存"
        // 写 A[first]=n → 300ms → 写 A[7]=1；第一步失败自动中止
        session.writePair("A", firstIndex, recipe.toDouble(), "A", 7, 1.0) { ok, msg ->
            busy = false
            if (ok == 2) {
                lastOk = true
                lastResult = "配方 $recipe $label 成功（已自动套用）"
                appState.toast(lastResult)
            } else {
                lastOk = false
                lastResult = "配方 $recipe $label 失败：$msg"
                appState.toast(lastResult)
            }
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassCard(backdrop = backdrop, title = "配方号", subtitle = "1~10") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (n in 1..5) {
                    GlassPill(
                        backdrop = backdrop,
                        text = "$n",
                        selected = n == recipe,
                        modifier = Modifier.weight(1f),
                        onClick = { recipe = n }
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (n in 6..10) {
                    GlassPill(
                        backdrop = backdrop,
                        text = "$n",
                        selected = n == recipe,
                        modifier = Modifier.weight(1f),
                        onClick = { recipe = n }
                    )
                }
            }
        }

        GlassCard(backdrop = backdrop, title = "配方操作", subtitle = "当前：配方 $recipe") {
            Text(
                "载入：写 A[9]=$recipe → 300ms → 写 A[7]=1",
                fontSize = 11.sp,
                color = Tokens.TextSecondary
            )
            Text(
                "保存：写 A[10]=$recipe → 300ms → 写 A[7]=1",
                fontSize = 11.sp,
                color = Tokens.TextSecondary
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    backdrop,
                    "载入配方 $recipe",
                    modifier = Modifier.weight(1f),
                    enabled = !busy
                ) { runPair(true) }
                GlassButton(
                    backdrop,
                    "保存配方 $recipe",
                    primary = false,
                    modifier = Modifier.weight(1f),
                    enabled = !busy
                ) { runPair(false) }
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(
                    backdrop,
                    "套用 A[7]=1",
                    modifier = Modifier.weight(1f),
                    enabled = !busy && appState.pendingWrites == 0
                ) { appState.apply() }
            }
            if (lastResult.isNotEmpty()) {
                Text(
                    lastResult,
                    fontSize = 12.sp,
                    color = if (lastOk) Tokens.Ok else Tokens.Error,
                    modifier = Modifier.padding(top = 10.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))
    }
}
