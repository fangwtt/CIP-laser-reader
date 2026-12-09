package com.dsh.cipreader.core

/**
 * 目录中的一个参数项（CatalogEntry.java 的 Kotlin 移植）。
 * 映射到 CIP 数组元素；源文档的 Modbus 地址被有意忽略。
 */
class CatalogEntry(
    val id: String,
    val name: String,
    val section: String,
    val index: Int,
    val unit: String,
    val defined: Boolean,
    /** 文档中的功能页分组（laser、marking、tab、…）。 */
    val group: String,
    /** C/D：参数组 1..100；其他功能为 0。 */
    val subgroup: Int,
    /** C/D：参数组内字段槽位 0..15。 */
    val slot: Int
) {
    fun isLaserScoped(): Boolean =
        section == SECTION_A || section == SECTION_B

    /** CIP 标签名，如 A1、B3、A、C、D。 */
    fun tag(laser: Int): String = when (section) {
        SECTION_A -> "A$laser"
        SECTION_B -> "B$laser"
        SECTION_C -> "C"
        SECTION_D -> "D"
        SECTION_COMMON -> "A"
        else -> "A"
    }

    /** 显示地址，如 A1[45]、B2[0]、A[0]、C[1599]。 */
    fun address(laser: Int): String = "${tag(laser)}[$index]"

    fun sectionLabel(): String = when (section) {
        SECTION_A -> "A 激光"
        SECTION_B -> "B 極耳"
        SECTION_C -> "C 參數"
        SECTION_D -> "D 參數2"
        SECTION_COMMON -> "共用 A"
        else -> "共用 A"
    }

    companion object {
        const val SECTION_COMMON = "common"
        const val SECTION_A = "laser_a"
        const val SECTION_B = "laser_b"
        const val SECTION_C = "c"
        const val SECTION_D = "d"
    }
}
