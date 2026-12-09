package com.dsh.cipreader.core

/** 按目录条目 id 存储的地址级显示/写入格式覆盖（FormatStore.java 的 Kotlin 移植）。 */
object FormatStore {
    private const val PREFIX = "fmt:"

    fun get(entryId: String): ValueFormat {
        val name = settingsGetString(PREFIX + entryId, null)
        return ValueFormat.fromName(name)
    }

    fun set(entryId: String, format: ValueFormat) {
        settingsPutString(PREFIX + entryId, format.name)
    }
}
