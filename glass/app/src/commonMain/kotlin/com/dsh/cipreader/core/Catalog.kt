package com.dsh.cipreader.core

import kotlin.concurrent.Volatile

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 加载生成的目录资产（Catalog.java 的 Kotlin 移植）。
 * 目录顺序与源文档一致：共用 A、各激光 A、各激光 B、全局 C、全局 D。
 */
class Catalog private constructor(
    val entries: List<CatalogEntry>
) {
    private val bySection = LinkedHashMap<String, MutableList<CatalogEntry>>()
    private val byGroup = LinkedHashMap<String, MutableList<CatalogEntry>>()

    init {
        for (section in sectionKeys()) {
            bySection[section] = mutableListOf()
        }
        for (group in groupKeys()) {
            byGroup[group] = mutableListOf()
        }
        for (entry in entries) {
            bySection[entry.section]?.add(entry)
            byGroup[entry.group]?.add(entry)
        }
    }

    fun section(section: String): List<CatalogEntry> =
        bySection[section] ?: emptyList()

    fun group(group: String): List<CatalogEntry> =
        byGroup[group] ?: emptyList()

    fun subgroup(group: String, subgroup: Int): List<CatalogEntry> {
        val source = byGroup[group] ?: return emptyList()
        return source.filter { it.subgroup == subgroup }
    }

    fun findBySectionIndex(section: String, index: Int): CatalogEntry? =
        bySection[section]?.firstOrNull { it.index == index }

    fun findById(id: String): CatalogEntry? =
        entries.firstOrNull { it.id == id }

    companion object {
        @Volatile
        private var instance: Catalog? = null

        fun get(): Catalog {
            instance?.let { return it }
            val loaded = load()
            instance = loaded
            return loaded
        }

        private val json = Json { ignoreUnknownKeys = true }

        private fun load(): Catalog {
            val text = readCatalogAsset()
                ?: throw IllegalStateException("参数目录加载失败：catalog.json 资产不存在")
            return try {
                val root = json.decodeFromString(CatalogJson.serializer(), text)
                val list = root.entries.map { o ->
                    CatalogEntry(
                        id = o.id,
                        name = o.name,
                        section = o.section,
                        index = o.index,
                        unit = o.unit,
                        defined = o.defined,
                        group = o.group,
                        subgroup = o.subgroup,
                        slot = o.slot
                    )
                }
                Catalog(list)
            } catch (e: Exception) {
                throw IllegalStateException("参数目录加载失败: ${e.message}", e)
            }
        }

        fun groupKeys(): List<String> = listOf(
            "common", "laser", "marking", "lens", "tab", "shape", "hole",
            "io", "device", "preview", "correction", "command",
            "pole_a", "pole_b", "c", "d", "reserved"
        )

        fun groupLabel(group: String): String = when (group) {
            "common" -> "共用 A"
            "laser" -> "A 激光设定"
            "marking" -> "A 雷雕参数"
            "lens" -> "A 镜头校正"
            "tab" -> "A 极耳参数"
            "shape" -> "A 其他形状"
            "hole" -> "A 定位孔参数"
            "io" -> "A I/O 设定"
            "device" -> "A 设备设定"
            "preview" -> "A 轨迹预览"
            "correction" -> "A 纠偏"
            "command" -> "A 指令"
            "pole_a" -> "A 极片参数"
            "pole_b" -> "B 极片参数"
            "c" -> "C 极耳参数（100组）"
            "d" -> "D 极耳参数-2（100组）"
            "reserved" -> "A 保留地址"
            else -> "A 保留地址"
        }

        fun sectionKeys(): List<String> = listOf(
            CatalogEntry.SECTION_COMMON,
            CatalogEntry.SECTION_A,
            CatalogEntry.SECTION_B,
            CatalogEntry.SECTION_C,
            CatalogEntry.SECTION_D
        )

        fun sectionLabel(section: String): String = when (section) {
            CatalogEntry.SECTION_A -> "A 激光"
            CatalogEntry.SECTION_B -> "B 極耳"
            CatalogEntry.SECTION_C -> "C 參數"
            CatalogEntry.SECTION_D -> "D 參數2"
            CatalogEntry.SECTION_COMMON -> "共用 A"
            else -> "共用 A"
        }

        fun hasSubgroups(group: String): Boolean = group == "c" || group == "d"
    }
}

@Serializable
private data class CatalogJson(
    val entries: List<EntryJson>
)

@Serializable
private data class EntryJson(
    val id: String,
    val name: String,
    val section: String,
    val index: Int,
    val unit: String = "",
    val defined: Boolean = true,
    val group: String = "reserved",
    val subgroup: Int = 0,
    val slot: Int = 0
)
