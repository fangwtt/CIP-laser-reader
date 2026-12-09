package com.dsh.cipreader.ui

import com.dsh.cipreader.R
import androidx.compose.foundation.Image

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dsh.cipreader.CipSession
import com.dsh.cipreader.Ui
import com.kashif_e.backdrop.Backdrop
import com.kashif_e.backdrop.effects.lens

data class FieldDef(val name: String, val index: Int, val unit: String)

data class GroupDef(val title: String, val fields: List<FieldDef>, val wide: Boolean = false)

private val PARAM_GROUPS = listOf(
    GroupDef(
        "极耳顶部切割(A)",
        listOf(
            FieldDef("极耳顶部功率", 444, "%"),
            FieldDef("极耳顶部频率", 445, "kHz")
        )
    ),
    GroupDef(
        "箔材切割(B)",
        listOf(
            FieldDef("箔材功率", 1, "%"),
            FieldDef("箔材频率", 267, "kHz")
        )
    ),
    GroupDef(
        "削薄切割(C)",
        listOf(
            FieldDef("削薄高度", 423, "mm"),
            FieldDef("削薄功率", 424, "%"),
            FieldDef("削薄频率", 425, "kHz")
        )
    ),
    GroupDef(
        "基材切割(D)",
        listOf(
            FieldDef("基材高度", 278, "mm"),
            FieldDef("基材功率", 280, "%"),
            FieldDef("基材频率", 405, "kHz")
        )
    ),
    GroupDef(
        "直线切割(E)",
        listOf(
            FieldDef("直线功率", 446, "%"),
            FieldDef("直线频率", 447, "kHz")
        )
    ),
    GroupDef(
        "定位孔切割参数",
        listOf(
            FieldDef("定位孔功率", 409, "%"),
            FieldDef("定位孔频率", 410, "kHz")
        )
    ),
    GroupDef(
        "激光参数（单列）",
        listOf(
            FieldDef("激光波型", 406, "0~63"),
            FieldDef("激光速度", 0, "mm/s"),
            FieldDef("激光功率", 421, "%"),
            FieldDef("激光频率", 2, "kHz"),
            FieldDef("激光占空比", 3, "%"),
            FieldDef("光学脉宽", 9, "us")
        ),
        wide = true
    )
)

@Composable
fun LaserParamsPage(appState: AppState, session: CipSession, backdrop: Backdrop) {
    val tag = session.tagA()
    val values = remember { mutableStateMapOf<String, Double?>() }
    val dirty = remember { mutableStateMapOf<String, Double>() }
    var reading by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var editField by remember { mutableStateOf<Pair<FieldDef, String>?>(null) }

    fun key(f: FieldDef) = "$tag|${f.index}"

    fun readAll() {
        if (reading || writing) return
        reading = true
        var remaining = PARAM_GROUPS.sumOf { it.fields.size }
        PARAM_GROUPS.forEach { g ->
            g.fields.forEach { f ->
                session.readValue(tag, f.index) { t, i, v ->
                    values["$t|$i"] = v
                    remaining--
                    if (remaining == 0) {
                        reading = false
                        appState.toast("已读取本页 ${PARAM_GROUPS.sumOf { it.fields.size }} 项")
                    }
                }
            }
        }
    }

    fun writeDirty() {
        if (reading || writing) return
        if (dirty.isEmpty()) {
            appState.toast("没有已修改的地址")
            return
        }
        writing = true
        val pending = dirty.toMap()
        var ok = 0
        var done = 0
        pending.forEach { (k, v) ->
            val parts = k.split("|")
            session.write(parts[0], parts[1].toInt(), v) { okCount, msg ->
                if (okCount > 0) {
                    ok++
                    dirty.remove(k)
                    values[k] = v
                }
                done++
                if (done == pending.size) {
                    writing = false
                    appState.toast("已写入 $ok 个地址（未自动套用）")
                }
            }
        }
    }

    // 首次进入 / 切换激光：自动读取本页
    LaunchedEffect(tag) {
        readAll()
    }

    LaunchedEffect(appState.refreshTick) {
        if (appState.refreshTick > 0) readAll()
    }

    LaunchedEffect(appState.readRequest) {
        if (appState.readRequest > 0) readAll()
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {

        // 切割示意图
        GlassCard(backdrop = backdrop, title = "切割示意图", subtitle = "A/B/C/D/E 切割段") {
            Image(
                painter = painterResource(R.drawable.laser_diagram),
                contentDescription = "切割示意图",
                modifier = Modifier.fillMaxWidth().height(220.dp),
                contentScale = ContentScale.Fit
            )
        }

        // 两列玻璃分组卡 + 单列卡
        val narrow = PARAM_GROUPS.filter { !it.wide }
        narrow.chunked(2).forEach { row ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                row.forEach { g ->
                    GroupCard(
                        g = g,
                        tag = tag,
                        values = values,
                        dirty = dirty,
                        backdrop = backdrop,
                        modifier = Modifier.weight(1f),
                        onEdit = { f -> editField = f to tag }
                    )
                }
                if (row.size == 1) Box(Modifier.weight(1f))
            }
        }
        PARAM_GROUPS.filter { it.wide }.forEach { g ->
            GroupCard(
                g = g,
                tag = tag,
                values = values,
                dirty = dirty,
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
                onEdit = { f -> editField = f to tag }
            )
        }

        Box(Modifier.height(8.dp))
    }

    // 编辑弹窗：写单地址
    editField?.let { (f, editTag) ->
        var text by remember(f) {
            mutableStateOf(
                dirty["$editTag|${f.index}"]
                    ?.let { Ui.trimNum(it) }
                    ?: values["$editTag|${f.index}"]?.let { Ui.trimNum(it) }
                    ?: ""
            )
        }
        GlassDialog(backdrop, "${f.name} · $editTag[${f.index}]", onDismiss = { editField = null }) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("新值（${f.unit}）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                GlassButton(backdrop, "取消", primary = false, modifier = Modifier.weight(1f)) {
                    editField = null
                }
                GlassButton(backdrop, "写入", modifier = Modifier.weight(1f)) {
                    val v = Ui.parseNumber(text)
                    if (v == null) {
                        appState.toast("无效数值")
                    } else {
                        session.write(editTag, f.index, v) { ok, msg ->
                            if (ok > 0) {
                                values["$editTag|${f.index}"] = v
                                dirty.remove("$editTag|${f.index}")
                                appState.toast("已写入 1 个地址（未自动套用）")
                                editField = null
                            } else {
                                appState.toast("写入失败：" + msg)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupCard(
    g: GroupDef,
    tag: String,
    values: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Double?>,
    dirty: androidx.compose.runtime.snapshots.SnapshotStateMap<String, Double>,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    onEdit: (FieldDef) -> Unit
) {
    GlassCard(backdrop = backdrop, modifier = modifier, title = g.title) {
        Column {
            g.fields.forEach { f ->
                val k = "$tag|${f.index}"
                val cur = dirty[k] ?: values[k]
                FieldRow(
                    name = f.name,
                    address = "$tag[${f.index}]",
                    valueText = Ui.valueText(cur, f.unit),
                    unit = f.unit,
                    dirty = dirty.containsKey(k),
                    onClick = { onEdit(f) }
                )
            }
        }
    }
}
