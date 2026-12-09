#!/usr/bin/env python3
"""Generate the catalog of names -> CIP addresses from the project spec.

The source data comes from 極耳專案通訊規格.docx, tables:
  1) common A registers + per-laser A1..A8[0..503]
  2) per-laser B1..B8[0..499]
  3) global C[0..1599] and D[0..1599]

All values in the spec are float (CIP REAL / 0x00CA).
"""
import json
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "catalog.json")

COMMON_A = {
    0: ("開始", "0/1"),
    1: ("停止", "0/1"),
    6: ("參數設定回傳", "0: 正確其他: 錯誤位址"),
    7: ("參數套用", "0/1"),
    8: ("使用者權限", "0:操作員1:工程師2:管理員"),
    9: ("配方載入", "1~10"),
    10: ("配方保存", "1~10"),
    13: ("配方載入/保存狀態", "0:配方載入/保存中1:配方載入/保存完成"),
    16: ("編碼器比值提醒", "0:未到期(未啟用) 1:到期提醒"),
}

A = {}


def a(index, name, unit=""):
    if index in A:
        raise SystemExit("duplicate A[%d]" % index)
    A[index] = (name, unit)


for i, (n, u) in {
    0: ("激光速度", "mm/s"),
    1: ("薄材功率", "%"),
    2: ("激光頻率", "KHz"),
    3: ("激光占空比", "%"),
    9: ("光學脈寬", "us"),
    10: ("起始點延遲", "ms"),
    11: ("轉角延遲", "ms"),
    12: ("終止點延遲", "ms"),
    13: ("雕刻延遲", "ms"),
    14: ("位移速度", ""),
    15: ("位移延遲", ""),
    17: ("比值X", "脈/毫米"),
    21: ("雕刻範圍", "mm"),
    22: ("偏位X", "mm"),
    23: ("偏位Y", "mm"),
    24: ("比例X", "%"),
    25: ("比例Y", "%"),
    26: ("旋轉角度", "度"),
    27: ("旋轉中心X", "mm"),
    28: ("旋轉中心Y", "mm"),
    29: ("X反向", "0/1"),
    30: ("Y反向", "0/1"),
    31: ("XY互換", "0/1"),
    32: ("桶形X+補償", "無"),
    33: ("桶形X-補償", "無"),
    34: ("桶形Y+補償", "無"),
    35: ("桶形Y-補償", "無"),
    36: ("梯形補償X", "無"),
    37: ("梯形補償X", "無"),
    38: ("平行四邊形補償X", "無"),
    39: ("平行四邊形補償Y", "無"),
    145: ("定位孔水平距離(L)", "mm"),
    146: ("定位孔垂直高度(F)", "mm"),
    147: ("定位孔直徑(D)", "mm"),
    148: ("定位孔底弧半徑(R)", "mm"),
    149: ("定位孔模式", "0:反向極耳1:定位孔2:缺角極耳"),
    255: ("極耳段數", "1~100"),
    256: ("輸出延遲距離", "mm"),
    257: ("輸出脈衝寬度", "ms"),
    258: ("定位孔水平距離(L)", "mm"),
    259: ("定位孔垂直距離(F)", "mm"),
    260: ("定位孔圓弧直徑(D)", "mm"),
    261: ("定位孔垂直長度(H)", "mm"),
    262: ("流水線極速", "m/min"),
    264: ("輸出延遲時間", "ms"),
    266: ("雕刻總長", "pulse"),
    267: ("薄材頻率", "KHz"),
    271: ("使用極耳", "0/1"),
    272: ("使用定位孔", "0/1"),
    274: ("等待長度", "mm"),
    276: ("極片總長度", "mm"),
    277: ("感測器距離", "mm"),
    278: ("基材高度", "mm"),
    280: ("基材功率", "%"),
    281: ("定位孔位置", "0:極耳前1:極耳中"),
    383: ("全極耳", "0/1"),
    387: ("使用V槽", "0/1"),
    388: ("V槽水平距離(Dv)", "mm"),
    391: ("使用能量速度跟隨", "0/1"),
    392: ("流水線低速", "m/min"),
    393: ("最低功率", "%"),
    394: ("紅光預覽on/off", "0/1"),
    395: ("流水線速", "m/min"),
    396: ("預覽軌跡高", "mm"),
    397: ("預覽軌跡寬", "mm"),
    401: ("使用切入線", "mm"),
    402: ("切入線高", "mm"),
    403: ("切入線寬", "mm"),
    404: ("切入線平移", "mm"),
    405: ("基材頻率", "kHz"),
    406: ("激光波型", "0~63"),
    407: ("使用起始等待", "0/1"),
    409: ("定位孔功率", "%"),
    410: ("定位孔頻率", "kHz"),
    411: ("使用切出線", "0/1"),
    413: ("切入線圓角", "0/1"),
    414: ("使用頻率速度跟隨", "0/1"),
    415: ("最高功率", "%"),
    416: ("最高頻率", "kHz"),
    417: ("最低頻率", "kHz"),
    418: ("起始段數", "1~100"),
    419: ("極片尾直線長度", "mm"),
    420: ("切出線角度", "度"),
    421: ("激光功率", "%"),
    422: ("定位孔所在段", "1~100"),
    423: ("削薄高度", "mm"),
    424: ("削薄功率", "%"),
    425: ("削薄頻率", "kHz"),
    426: ("缺角極耳水平距離(F)", "mm"),
    427: ("缺角極耳垂直高度(H)", "mm"),
    428: ("缺角極耳圓弧R1", "mm"),
    429: ("缺角極耳圓弧R2", "mm"),
    430: ("缺角極耳圓弧R3", "mm"),
    431: ("段長漸變-起始段", "mm"),
    432: ("段長漸變-漸變段數", "mm"),
    433: ("段長漸變-間隔段數", "mm"),
    434: ("段長漸變-漸變值", "mm"),
    435: ("高度漸變-起始段", "mm"),
    436: ("高度漸變-漸變段數", "mm"),
    437: ("高度漸變-間隔段數", "mm"),
    438: ("高度漸變-漸變值", "mm"),
    439: ("總段長修改量", "mm"),
    440: ("右削薄功率", "%"),
    441: ("右削薄頻率", "kHz"),
    442: ("使用間歇塗布工藝", "0/1"),
    443: ("Reset感測器距離", "mm"),
    444: ("極耳頂部功率", "%"),
    445: ("極耳頂部頻率", "kHz"),
    446: ("直線功率", "%"),
    447: ("直線頻率", "kHz"),
    448: ("當前輸出功率", "%"),
    449: ("當前輸出頻率", "kHz"),
    450: ("單邊出光", "0/1"),
    451: ("當前流水線速度", "m/min"),
    452: ("當前頂部段速度", "mm/s"),
    453: ("當前箔材段速度", "mm/s"),
    454: ("當前削薄段速度", "mm/s"),
    455: ("當前基材段速度", "mm/s"),
    456: ("當前直線段速度", "mm/s"),
    457: ("當前定位孔速度", "mm/s"),
    458: ("使用糾偏", "0/1"),
    459: ("偏位模式", "0:絕對座標1:相對座標"),
    460: ("偏位反應距離", "mm"),
    461: ("參數套用", "0/1"),
    462: ("糾偏偏移量(Y)", "mm"),
    463: ("參數已從UI修改", "0/1"),
}.items():
    a(i, n, u)

for n in range(1, 101):
    a(45 + n - 1, "L%d 極耳長度" % n, "mm")
for n in range(101, 141):
    a(150 + n - 101, "L%d 極耳長度" % n, "mm")
for n in range(101, 141):
    a(190 + n - 101, "L%d 極耳各段使用參數" % n, "1~100")
for n in range(1, 101):
    a(283 + n - 1, "L%d 極耳各段使用參數" % n, "1~100")
for n in range(101, 141):
    a(464 + n - 101, "L%d 極耳各段使用倍數" % n, "")

B = {}
for n in range(1, 101):
    B[n - 1] = ("L%d 極耳各段使用倍數" % n, "")
for n in range(1, 101):
    B[100 + n - 1] = ("L%d 極耳各段重複次數" % n, "1~2000")
for n in range(1, 101):
    B[200 + n - 1] = ("L%d 極耳各段抬高高度" % n, "mm")
for node in range(1, 6):
    B[300 + node - 1] = ("能量速度跟隨-速度(節點%d)" % node, "m/min")
for node in range(1, 6):
    B[305 + node - 1] = ("能量速度跟隨-功率(節點%d)" % node, "%")
for node in range(1, 6):
    B[310 + node - 1] = ("頻率速度跟隨-速度(節點%d)" % node, "m/min")
for node in range(1, 6):
    B[315 + node - 1] = ("頻率速度跟隨-頻率(節點%d)" % node, "kHz")
for n in range(1, 101):
    B[320 + n - 1] = ("L%d 極耳各段疊片孔水平距離" % n, "")
for n in range(101, 141):
    B[420 + n - 101] = ("L%d 極耳各段重複次數" % n, "1~2000")
for n in range(101, 141):
    B[460 + n - 101] = ("L%d 極耳各段抬高高度" % n, "mm")

C_FIELDS = [
    ("極耳高度(H)", "mm"),
    ("極耳頂部寬度(N)", "mm"),
    ("極耳底部寬度(M)", "mm"),
    ("頂部圓角半徑1(Rt1)", "mm"),
    ("頂部圓角半徑2(Rt2)", "mm"),
    ("左底部圓角半徑(Rb1)", "mm"),
    ("使用階梯極耳", "0/1"),
    ("極耳階梯高度(Hs)", "mm"),
    ("階梯頂內縮寬度(Ns)", "mm"),
    ("左階梯底部寬度(Ws1)", "mm"),
    ("右階梯底部寬度(Ws2)", "mm"),
    ("左階梯頂部圓角(Rs1)", "mm"),
    ("右階梯頂部圓角(Rs2)", "mm"),
    ("左階梯底部圓角(Rs1)", "mm"),
    ("右底部圓角半徑(Rb2)", "0/1"),
    ("右階梯底部圓角(Rs2)", "0/1"),
]

D_FIELDS = [
    ("極耳頂部寬度與極耳邊夾角切換", "0: 極耳邊夾角1: 極耳頂部寬度2: 兩側夾角"),
    ("極耳傾斜角度(IA)", "度"),
    ("極耳左側夾角(LA)", "度"),
    ("極耳右側夾角(RA)", "度"),
] + [("欄位%d" % i, "") for i in range(5, 17)]

GROUPS = [
    ("common", "共用 A"),
    ("laser", "A 激光设定"),
    ("marking", "A 雷雕参数"),
    ("lens", "A 镜头校正"),
    ("tab", "A 极耳参数"),
    ("shape", "A 其他形状"),
    ("hole", "A 定位孔参数"),
    ("io", "A I/O 设定"),
    ("device", "A 设备设定"),
    ("preview", "A 轨迹预览"),
    ("correction", "A 纠偏"),
    ("command", "A 指令"),
    ("pole_a", "A 极片参数"),
    ("pole_b", "B 极片参数"),
    ("c", "C 极耳参数"),
    ("d", "D 极耳参数-2"),
    ("reserved", "A 保留地址"),
]
GROUP_INDEX = {key: i for i, (key, _) in enumerate(GROUPS)}

A_GROUP = {}


def agroup(group, indices):
    for i in indices:
        if i in A_GROUP:
            raise SystemExit("duplicate group for A[%d]" % i)
        A_GROUP[i] = group


agroup("laser", [0, 1, 2, 3, 17, 421])
agroup("marking", [9, 267, 393, 405, 406, 409, 410, 415, 416, 417,
                  423, 424, 425, 440, 441, 444, 445, 446, 447])
agroup("lens", list(range(10, 16)) + list(range(21, 40)))
agroup("tab", list(range(45, 145)) + list(range(150, 230)) + [255, 278, 280, 422, 450])
agroup("hole", list(range(145, 150)) + list(range(258, 262)) + [281])
agroup("io", [256, 257, 264, 266])
agroup("device", [262, 271, 272, 274, 277, 387, 388, 391, 392,
                  401, 402, 403, 404, 407, 411, 413, 414, 420, 442, 443])
agroup("preview", list(range(394, 398)) + [448, 449] + list(range(451, 458)))
agroup("correction", [458, 459, 460])
agroup("command", [461, 462, 463])
agroup("pole_a", [276, 383, 418, 419] + list(range(283, 383)) + list(range(464, 504)))
agroup("shape", list(range(426, 440)))

# Every defined A row must get exactly one group.
missing = sorted(set(A) - set(A_GROUP))
if missing:
    raise SystemExit("A rows without group: %r" % missing)
extra = sorted(set(A_GROUP) - set(A))
if extra:
    raise SystemExit("group assigned to undefined A rows: %r" % extra)

entries = []


def add(section, index, name, unit="", defined=True, group="", subgroup=0, slot=0):
    entries.append({
        "id": "%s:%d" % (section, index),
        "name": name,
        "section": section,
        "index": index,
        "unit": unit,
        "defined": defined,
        "group": group,
        "subgroup": subgroup,
        "slot": slot,
        "seq": len(entries),
    })


for i in sorted(COMMON_A):
    name, unit = COMMON_A[i]
    add("common", i, name, unit, group="common")

for i in range(0, 504):
    if i in A:
        name, unit = A[i]
        add("laser_a", i, name, unit, defined=True, group=A_GROUP[i])
    else:
        add("laser_a", i, "未定義 A[%d]" % i, "", False, group="reserved")

for i in range(0, 500):
    name, unit = B[i]
    add("laser_b", i, name, unit, group="pole_b")

for g in range(1, 101):
    for f, (field, unit) in enumerate(C_FIELDS):
        idx = (g - 1) * 16 + f
        if g == 1:
            name = "參數1-%s" % field
        else:
            name = "極耳參數%d-%s" % (g, field)
        add("c", idx, name, unit, group="c", subgroup=g, slot=f)

for g in range(1, 101):
    for f, (field, unit) in enumerate(D_FIELDS):
        idx = (g - 1) * 16 + f
        name = "極耳參數%d-2-%s" % (g, field)
        add("d", idx, name, unit, group="d", subgroup=g, slot=f)

entries.sort(key=lambda e: (GROUP_INDEX[e["group"]], e["seq"]))
for i, e in enumerate(entries):
    e["seq"] = i

os.makedirs(os.path.dirname(OUT), exist_ok=True)
with open(OUT, "w", encoding="utf-8") as fh:
    json.dump({"version": 2, "lasers": 8, "entries": entries},
              fh, ensure_ascii=False, separators=(",", ":"))

print("wrote", OUT)
print("entries", len(entries))
for section in ("common", "laser_a", "laser_b", "c", "d"):
    count = sum(1 for e in entries if e["section"] == section)
    print(section, count)
print("first A:", [e for e in entries if e["section"] == "laser_a"][:4])
print("A45:", [e for e in entries if e["section"] == "laser_a" and e["index"] == 45])
print("A464:", [e for e in entries if e["section"] == "laser_a" and e["index"] == 464])
print("B499:", [e for e in entries if e["section"] == "laser_b" and e["index"] == 499])
print("C1599:", [e for e in entries if e["section"] == "c" and e["index"] == 1599])
print("D1599:", [e for e in entries if e["section"] == "d" and e["index"] == 1599])
for key in ("c", "d"):
    sizes = {}
    for e in entries:
        if e["group"] == key:
            sizes[e["subgroup"]] = sizes.get(e["subgroup"], 0) + 1
    print(key, "subgroups", len(sizes), "sizes", sorted(set(sizes.values())))
print("groups:")
for key, label in GROUPS:
    count = sum(1 for e in entries if e["group"] == key)
    print("  %-10s %-12s %d" % (key, label, count))
