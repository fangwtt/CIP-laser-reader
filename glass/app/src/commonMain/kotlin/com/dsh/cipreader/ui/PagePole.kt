package com.dsh.cipreader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.cipreader.core.Catalog
import com.dsh.cipreader.core.CatalogEntry
import com.dsh.cipreader.core.CipSession
import com.dsh.cipreader.core.Ui
import com.kashif_e.backdrop.Backdrop

/** 示意图 13 标注：标签 → C 参数组槽位。 */
private data class DiagramLabel(val label: String, val slot: Int)

private val DIAGRAM_LABELS = listOf(
    DiagramLabel("H", 0),
    DiagramLabel("N", 1),
    DiagramLabel("M", 2),
    DiagramLabel("Rt1", 3),
    DiagramLabel("Rt2", 4),
    DiagramLabel("Rb1", 5),
    DiagramLabel("Hs", 7),
    DiagramLabel("Ns", 8),
    DiagramLabel("Ms1", 9),
    DiagramLabel("Ms2", 10),
    DiagramLabel("Rs1", 11),
    DiagramLabel("Rs2", 12),
    DiagramLabel("Rb2", 14)
)

@Composable
fun PolePage(appState: AppState, session: CipSession, backdrop: Backdrop) {
    val tag = session.tagA()
    val catalog = remember { Catalog.get() }

    // C/D 组
    var cdMode by remember { mutableStateOf("C") }
    var cdGroup by remember { mutableIntStateOf(1) }
    val cdValues = remember { mutableStateMapOf<String, Double?>() }
    var cdReading by remember { mutableStateOf(false) }
    var editCd by remember { mutableStateOf<CatalogEntry?>(null) }

    // L1~L140 表
    var tablePage by remember { mutableIntStateOf(0) }
    val tabValues = remember { mutableStateMapOf<String, Double?>() }
    val selected = remember { mutableStateMapOf<Int, Boolean>() }
    val dirtyLen = remember { mutableStateMapOf<Int, Double>() }
    val dirtyParam = remember { mutableStateMapOf<Int, Double>() }
    var tableBusy by remember { mutableStateOf(false) }
    var editRow by remember { mutableStateOf<Int?>(null) }
    var editSeg by remember { mutableStateOf(false) }
    var editSegField by remember { mutableStateOf<Int?>(null) }

    val totalPages = 7
    val pageStart = tablePage * 20 + 1

    fun lenIdx(n: Int) = if (n <= 100) 44 + n else 49 + n
    fun paramIdx(n: Int) = if (n <= 100) 282 + n else 89 + n
    fun lenKey(n: Int) = "$tag|${lenIdx(n)}"
    fun paramKey(n: Int) = "$tag|${paramIdx(n)}"

    fun readCd() {
        if (cdReading) return
        cdReading = true
        val start = (cdGroup - 1) * 16
        var remaining = 2
        session.readRange("C", start, 16) { t, i, chunk ->
            if (chunk != null) {
                for (k in chunk.values.indices) {
                    val v = (chunk.values[k] as? Number)?.toDouble()
                    cdValues["$t|${i + k}"] = v
                }
            }
            if (--remaining == 0) cdReading = false
        }
        session.readRange("D", start, 16) { t, i, chunk ->
            if (chunk != null) {
                for (k in chunk.values.indices) {
                    val v = (chunk.values[k] as? Number)?.toDouble()
                    cdValues["$t|${i + k}"] = v
                }
            }
            if (--remaining == 0) cdReading = false
        }
    }

    fun readTablePage() {
        if (tableBusy) return
        tableBusy = true
        val startN = tablePage * 20 + 1
        val endN = startN + 19
        val lenStart = lenIdx(startN)
        val paramStart = paramIdx(startN)
        var remaining = 6
        fun readOneRange(t: String, start: Int, count: Int) {
            session.readRange(t, start, count) { tt, ii, chunk ->
                if (chunk != null) {
                    for (k in chunk.values.indices) {
                        val v = (chunk.values[k] as? Number)?.toDouble()
                        tabValues["$tt|${ii + k}"] = v
                    }
                }
                if (--remaining == 0) {
                    tableBusy = false
                    appState.toast("已读取本页 L$startN~L$endN")
                }
            }
        }
        readOneRange(tag, lenStart, 20)
        readOneRange(tag, paramStart, 20)
        readOneRange(tag, 255, 1) // 段数
        readOneRange(tag, 418, 1) // 起始段数
        readOneRange(tag, 439, 1) // 总段长修改量
        readOneRange(tag, 276, 1) // 极片总长度
    }

    fun readSelected() {
        if (tableBusy) return
        val rows = selected.filterValues { it }.keys.sorted()
        if (rows.isEmpty()) {
            appState.toast("未勾选行")
            return
        }
        if (rows.size > 100) {
            appState.toast("批量上限 100")
            return
        }
        tableBusy = true
        // 按连续段合并（每段 ≤64）
        fun runsOf(idx: (Int) -> Int): List<Pair<Int, Int>> {
            val runs = mutableListOf<Pair<Int, Int>>()
            var start = -1
            var prev = -1
            for (n in rows) {
                val i = idx(n)
                if (start == -1) {
                    start = i
                } else if (i != prev + 1 || i - start >= 64) {
                    runs.add(start to prev)
                    start = i
                }
                prev = i
            }
            if (start != -1) runs.add(start to prev)
            return runs
        }
        val lenRuns = runsOf(::lenIdx)
        val paramRuns = runsOf(::paramIdx)
        var remaining = lenRuns.size + paramRuns.size
        fun readRun(t: String, start: Int, end: Int) {
            session.readRange(t, start, end - start + 1) { tt, ii, chunk ->
                if (chunk != null) {
                    for (k in chunk.values.indices) {
                        val v = (chunk.values[k] as? Number)?.toDouble()
                        tabValues["$tt|${ii + k}"] = v
                    }
                }
                if (--remaining == 0) {
                    tableBusy = false
                    appState.toast("已批量读取 ${rows.size} 行")
                }
            }
        }
        lenRuns.forEach { (s, e) -> readRun(tag, s, e) }
        paramRuns.forEach { (s, e) -> readRun(tag, s, e) }
    }

    /** 单地址写成功回调：更新显示并清对应脏项。 */
    fun onOneWritten(t: String, idx: Int, v: Double) {
        tabValues["$t|$idx"] = v
        // 按地址反查行号清脏
        for (n in 1..140) {
            if (lenIdx(n) == idx && t == tag) dirtyLen.remove(n)
            if (paramIdx(n) == idx && t == tag) dirtyParam.remove(n)
        }
    }

    /** 写已改行（pageOnly：只写当前页；否则只写已勾选行）。 */
    fun writeDirty(pageOnly: Boolean) {
        if (tableBusy) return
        val rows = (if (pageOnly) (pageStart..pageStart + 19)
        else selected.filterValues { it }.keys).toList()
        val work = rows.filter { dirtyLen.containsKey(it) || dirtyParam.containsKey(it) }
        if (work.isEmpty()) {
            appState.toast(if (pageOnly) "本页没有已修改的行" else "没有已修改且勾选的行")
            return
        }
        tableBusy = true
        val addrs = mutableListOf<Triple<Int, String, Double>>() // n, kind(len/param), value
        work.forEach { n ->
            dirtyLen[n]?.let { addrs.add(Triple(n, "len", it)) }
            dirtyParam[n]?.let { addrs.add(Triple(n, "param", it)) }
        }
        var ok = 0
        var done = 0
        addrs.forEach { (n, kind, v) ->
            val idx = if (kind == "len") lenIdx(n) else paramIdx(n)
            session.write(tag, idx, v) { okCount, _ ->
                if (okCount > 0) {
                    ok++
                    tabValues["$tag|$idx"] = v
                    if (kind == "len") dirtyLen.remove(n) else dirtyParam.remove(n)
                }
                done++
                if (done == addrs.size) {
                    tableBusy = false
                    appState.toast("已写入 $ok 个地址（未自动套用）")
                }
            }
        }
    }

    LaunchedEffect(tag) {
        readTablePage()
    }
    LaunchedEffect(cdGroup) {
        readCd()
    }

    LaunchedEffect(appState.refreshTick) {
        if (appState.refreshTick > 0) {
            readCd()
            readTablePage()
        }
    }

    LaunchedEffect(appState.readRequest) {
        if (appState.readRequest > 0) {
            readCd()
            readTablePage()
        }
    }

    // 切换上一页/下一页时自动读取当前页参数
    LaunchedEffect(tablePage) {
        readTablePage()
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        // 1) 梯形示意图
        TabDiagramCard(
            backdrop = backdrop,
            cdMode = cdMode,
            onMode = { cdMode = it; readCd() },
            group = cdGroup,
            cdValues = cdValues
        )

        // 2) C/D 参数组
        CdGroupCard(
            backdrop = backdrop,
            mode = cdMode,
            onMode = { cdMode = it; readCd() },
            group = cdGroup,
            onGroup = { cdGroup = it; readCd() },
            reading = cdReading,
            onRead = { readCd() },
            entries = catalog.group(if (cdMode == "C") "c" else "d")
                .filter { it.subgroup == cdGroup }
                .sortedBy { it.slot },
            values = cdValues,
            onEdit = { editCd = it }
        )

        // 3) L1~L140 表
        TableCard(
            backdrop = backdrop,
            page = tablePage,
            totalPages = totalPages,
            onPage = { tablePage = it },
            selectedCount = selected.count { it.value },
            tag = tag,
            values = tabValues,
            selected = selected,
            dirtyLen = dirtyLen,
            dirtyParam = dirtyParam,
            onRowEdit = { editRow = it },
            onEditSegment = { editSeg = true },
            onEditSegField = { editSegField = it },
            onToggleAll = { check ->
                for (n in pageStart..pageStart + 19) {
                    if (check) {
                        if (selected.count { it.value } < 100) selected[n] = true
                        else {
                            appState.toast("批量上限 100")
                            break
                        }
                    } else selected.remove(n)
                }
            }
        )

        // 4) 极片总长度（只读，无写入按钮）
        GlassCard(backdrop = backdrop, title = "极片总长度", subtitle = "A[276] · 只读") {
            Text(
                Ui.valueText(tabValues["$tag|276"], "mm") + " mm",
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = Tokens.TextPrimary
            )
        }

        Spacer(Modifier.height(8.dp))
    }

    // C/D 单项编辑弹窗
    editCd?.let { entry ->
        val editTag = cdMode
        var text by remember(entry) {
            mutableStateOf(
                cdValues["$editTag|${entry.index}"]?.let { Ui.trimNum(it) } ?: ""
            )
        }
        GlassDialog(
            backdrop,
            "${entry.name} · $editTag[${entry.index}]",
            onDismiss = { editCd = null }
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("新值（${entry.unit}）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(backdrop, "取消", primary = false, modifier = Modifier.weight(1f)) {
                    editCd = null
                }
                GlassButton(backdrop, "写入", modifier = Modifier.weight(1f)) {
                    val v = Ui.parseNumber(text)
                    if (v == null) {
                        appState.toast("无效数值")
                    } else {
                        session.write(editTag, entry.index, v) { ok, msg ->
                            if (ok > 0) {
                                cdValues["$editTag|${entry.index}"] = v
                                appState.toast("已写入 1 个地址（未自动套用）")
                                editCd = null
                            } else {
                                appState.toast("写入失败：" + msg)
                            }
                        }
                    }
                }
            }
        }
    }

    // 段字段编辑弹窗（段数/起始段数/总段长修改量）
    editSegField?.let { idx ->
        val labels = mapOf(255 to "段数", 418 to "起始段数", 439 to "总段长修改量")
        val units = mapOf(255 to "1~100", 418 to "1~100", 439 to "mm")
        val label = labels[idx] ?: "段数"
        val unit = units[idx] ?: ""
        var segText by remember(idx) {
            mutableStateOf(tabValues["$tag|$idx"]?.let { Ui.trimNum(it) } ?: "")
        }
        GlassDialog(
            backdrop,
            "$label · $tag[$idx]",
            onDismiss = { editSegField = null }
        ) {
            OutlinedTextField(
                value = segText,
                onValueChange = { segText = it },
                label = { Text("$label（$unit）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(backdrop, "取消", primary = false, modifier = Modifier.weight(1f)) {
                    editSegField = null
                }
                GlassButton(backdrop, "写入", modifier = Modifier.weight(1f)) {
                    val v = Ui.parseNumber(segText)
                    if (v == null) {
                        appState.toast("无效数值")
                        return@GlassButton
                    }
                    session.write(tag, idx, v) { okCount, msg ->
                        if (okCount > 0) {
                            tabValues["$tag|$idx"] = v
                            appState.toast("$label 已写入 $tag[$idx] = ${Ui.trimNum(v)}（未自动套用）")
                            editSegField = null
                        } else {
                            appState.toast("写入失败：" + msg)
                        }
                    }
                }
            }
        }
    }

    // 段数编辑弹窗（A[255]）
    editSeg.let { show ->
        if (show) {
            var segText by remember { mutableStateOf(
                tabValues["$tag|255"]?.let { Ui.trimNum(it) } ?: ""
            ) }
            GlassDialog(
                backdrop,
                "极耳段数 · A[255]",
                onDismiss = { editSeg = false }
            ) {
                OutlinedTextField(
                    value = segText,
                    onValueChange = { segText = it },
                    label = { Text("段数（1~100）") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GlassButton(backdrop, "取消", primary = false, modifier = Modifier.weight(1f)) {
                        editSeg = false
                    }
                    GlassButton(backdrop, "写入", modifier = Modifier.weight(1f)) {
                        val v = Ui.parseNumber(segText)
                        if (v == null) {
                            appState.toast("无效数值")
                            return@GlassButton
                        }
                        session.write(tag, 255, v) { okCount, msg ->
                            if (okCount > 0) {
                                tabValues["$tag|255"] = v
                                appState.toast("段数已写入 A[255] = ${Ui.trimNum(v)}（未自动套用）")
                                editSeg = false
                            } else {
                                appState.toast("写入失败：" + msg)
                            }
                        }
                    }
                }
            }
        }
    }

    // L 行编辑弹窗（长度 / 使用参数）
    editRow?.let { n ->
        var lenText by remember(n) {
            mutableStateOf(
                dirtyLen[n]?.let { Ui.trimNum(it) }
                    ?: tabValues[lenKey(n)]?.let { Ui.trimNum(it) } ?: ""
            )
        }
        var paramText by remember(n) {
            mutableStateOf(
                dirtyParam[n]?.let { Ui.trimNum(it) }
                    ?: tabValues[paramKey(n)]?.let { Ui.trimNum(it) } ?: ""
            )
        }
        GlassDialog(
            backdrop,
            "L$n · 长度 A[${lenIdx(n)}] · 参数 A[${paramIdx(n)}]",
            onDismiss = { editRow = null }
        ) {
            OutlinedTextField(
                value = lenText,
                onValueChange = { lenText = it },
                label = { Text("间距（mm）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = paramText,
                onValueChange = { paramText = it },
                label = { Text("极耳参数（1~100）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(backdrop, "取消", primary = false, modifier = Modifier.weight(1f)) {
                    editRow = null
                }
                GlassButton(backdrop, "写入", modifier = Modifier.weight(1f)) {
                    val lenV = Ui.parseNumber(lenText)
                    val paramV = Ui.parseNumber(paramText)
                    if (lenV == null || paramV == null) {
                        appState.toast("无效数值")
                        return@GlassButton
                    }
                    val lenChanged = lenV != tabValues[lenKey(n)]
                    val paramChanged = paramV != tabValues[paramKey(n)]
                    val addrs = mutableListOf<Triple<Int, String, Double>>()
                    if (lenChanged) addrs.add(Triple(n, "len", lenV))
                    if (paramChanged) addrs.add(Triple(n, "param", paramV))
                    if (addrs.isEmpty()) {
                        appState.toast("数值未变化")
                        editRow = null
                        return@GlassButton
                    }
                    var ok = 0
                    var done = 0
                    addrs.forEach { (rn, kind, v) ->
                        val idx = if (kind == "len") lenIdx(rn) else paramIdx(rn)
                        session.write(tag, idx, v) { okCount, _ ->
                            if (okCount > 0) {
                                ok++
                                tabValues["$tag|$idx"] = v
                                if (kind == "len") dirtyLen.remove(rn) else dirtyParam.remove(rn)
                            }
                            done++
                            if (done == addrs.size) {
                                appState.toast("已写入 $ok 个地址（未自动套用）")
                                editRow = null
                            }
                        }
                    }
                }
            }
        }
    }
}

/* ---------------- 梯形示意图 ---------------- */

@Composable
private fun TabDiagramCard(
    backdrop: Backdrop,
    cdMode: String,
    onMode: (String) -> Unit,
    group: Int,
    cdValues: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Double?>
) {
    GlassCard(backdrop = backdrop, title = "极耳梯形示意图", subtitle = "第 $group 组 · C/D") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassPill(backdrop, "C 组", selected = cdMode == "C", onClick = { onMode("C") })
            GlassPill(backdrop, "D 组", selected = cdMode == "D", onClick = { onMode("D") })
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .height(240.dp)
        ) {
            poleDiagramPainter()?.let { painter ->
                Image(
                    painter = painter,
                    contentDescription = "极耳示意图",
                    modifier = Modifier.fillMaxWidth().height(240.dp),
                    contentScale = ContentScale.Fit
                )
            }
        }
    }
}

/* ---------------- C/D 参数组 ---------------- */

@Composable
private fun CdGroupCard(
    backdrop: Backdrop,
    mode: String,
    onMode: (String) -> Unit,
    group: Int,
    onGroup: (Int) -> Unit,
    reading: Boolean,
    onRead: () -> Unit,
    entries: List<CatalogEntry>,
    values: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Double?>,
    onEdit: (CatalogEntry) -> Unit
) {
    var showPicker by remember { mutableStateOf(false) }
    GlassCard(backdrop = backdrop, title = "C/D 参数组", subtitle = "第 $group 组 · 16 项") {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassPill(backdrop, "C", selected = mode == "C", onClick = { onMode("C") })
            GlassPill(backdrop, "D", selected = mode == "D", onClick = { onMode("D") })
            GlassPill(backdrop, "◀", onClick = { onGroup((group + 98) % 100 + 1) })
            GlassPill(backdrop, "第 $group 组", selected = true, onClick = { showPicker = true })
            GlassPill(backdrop, "▶", onClick = { onGroup(group % 100 + 1) })
            GlassButton(backdrop, "读取", primary = false, enabled = !reading) { onRead() }
        }
    Column(Modifier.padding(top = 6.dp)) {
            entries.forEach { e ->
                val k = "$mode|${e.index}"
                val v = values[k]
                FieldRow(
                    name = e.name,
                    address = "$mode[${e.index}]",
                    valueText = Ui.valueText(v, e.unit),
                    unit = e.unit,
                    onClick = { onEdit(e) }
                )
            }
        }
    }

    if (showPicker) {
        GlassDialog(backdrop, "选择参数组（1~100）", onDismiss = { showPicker = false }) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(10),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(100) { i ->
                    val g = i + 1
                    Text(
                        "$g",
                        textAlign = TextAlign.Center,
                        fontSize = 12.sp,
                        color = if (g == group) Tokens.AccentDark else Tokens.TextPrimary,
                        fontWeight = if (g == group) FontWeight.Bold else FontWeight.Normal,
                        modifier = Modifier
                            .padding(4.dp)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                onGroup(g)
                                showPicker = false
                            }
                    )
                }
            }
        }
    }
}

/* ---------------- L1~L140 表 ---------------- */

@Composable
private fun TableCard(
    backdrop: Backdrop,
    page: Int,
    totalPages: Int,
    onPage: (Int) -> Unit,
    selectedCount: Int,
    tag: String,
    values: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Double?>,
    selected: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, Boolean>,
    dirtyLen: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, Double>,
    dirtyParam: androidx.compose.runtime.snapshots.SnapshotStateMap<Int, Double>,
    onRowEdit: (Int) -> Unit,
    onToggleAll: (Boolean) -> Unit,
    onEditSegment: () -> Unit,
    onEditSegField: (Int) -> Unit
) {
    val startN = page * 20 + 1
    fun lenIdx(n: Int) = if (n <= 100) 44 + n else 49 + n
    fun paramIdx(n: Int) = if (n <= 100) 282 + n else 89 + n
    val segCount = values["$tag|255"]

    GlassCard(
        backdrop = backdrop,
        title = "极耳间距 L1~L140",
        subtitle = "已选 $selectedCount/100"
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
            FieldRow(
                name = "段数",
                address = "$tag[255]",
                valueText = Ui.valueText(values["$tag|255"], "1~100"),
                unit = "1~100",
                onClick = { onEditSegField(255) }
            )
            FieldRow(
                name = "起始段数",
                address = "$tag[418]",
                valueText = Ui.valueText(values["$tag|418"], "1~100"),
                unit = "1~100",
                onClick = { onEditSegField(418) }
            )
            FieldRow(
                name = "总段长修改量",
                address = "$tag[439]",
                valueText = Ui.valueText(values["$tag|439"], "mm"),
                unit = "mm",
                onClick = { onEditSegField(439) }
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = (startN..startN + 19).all { selected[it] == true },
                onCheckedChange = { onToggleAll(it) },
                colors = CheckboxDefaults.colors(checkedColor = Tokens.AccentDark)
            )
            Text(
                "全选本页",
                fontSize = 11.sp,
                color = Tokens.TextSecondary,
                modifier = Modifier.weight(0.14f)
            )
            Text(
                "地址",
                fontSize = 11.sp,
                color = Tokens.TextSecondary,
                modifier = Modifier.weight(0.28f),
                textAlign = TextAlign.Center
            )
            Text(
                "间距 mm",
                fontSize = 11.sp,
                color = Tokens.TextSecondary,
                modifier = Modifier.weight(0.34f),
                textAlign = TextAlign.End
            )
            Text(
                "极耳参数",
                fontSize = 11.sp,
                color = Tokens.TextSecondary,
                modifier = Modifier.weight(0.30f),
                textAlign = TextAlign.End
            )
        }
        HorizontalDivider(color = Tokens.Divider, modifier = Modifier.padding(vertical = 4.dp))
        for (n in startN..startN + 19) {
            val lenVal = dirtyLen[n] ?: values["$tag|${lenIdx(n)}"]
            val paramVal = dirtyParam[n] ?: values["$tag|${paramIdx(n)}"]
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 3.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onRowEdit(n) }
                    ),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = selected[n] == true,
                    onCheckedChange = { check ->
                        if (check) {
                            if (selected.count { it.value } >= 100) {
                                // 批量上限 100：静默忽略（全选时外层已提示）
                            } else selected[n] = true
                        } else selected.remove(n)
                    },
                    colors = CheckboxDefaults.colors(checkedColor = Tokens.AccentDark)
                )
                Text(
                    "L$n",
                    fontSize = 12.sp,
                    color = Tokens.TextPrimary,
                    modifier = Modifier.weight(0.16f)
                )
                Text(
                    "A[${lenIdx(n)}]/A[${paramIdx(n)}]",
                    fontSize = 9.sp,
                    color = Tokens.TextMuted,
                    modifier = Modifier.weight(0.28f),
                    textAlign = TextAlign.Center
                )
                Text(
                    Ui.valueText(lenVal, "mm"),
                    fontSize = 12.sp,
                    color = if (dirtyLen.containsKey(n)) Tokens.AccentDark else Tokens.TextPrimary,
                    modifier = Modifier.weight(0.32f),
                    textAlign = TextAlign.End
                )
                Text(
                    Ui.valueText(paramVal, "1~100"),
                    fontSize = 12.sp,
                    color = if (dirtyParam.containsKey(n)) Tokens.AccentDark else Tokens.TextPrimary,
                    modifier = Modifier.weight(0.22f),
                    textAlign = TextAlign.End
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GlassPill(backdrop, "◀", onClick = { onPage((page + totalPages - 1) % totalPages) })
            Text(
                "${page + 1} / $totalPages",
                fontSize = 12.sp,
                color = Tokens.TextSecondary,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center
            )
            GlassPill(backdrop, "▶", onClick = { onPage((page + 1) % totalPages) })
        }
    }
}
