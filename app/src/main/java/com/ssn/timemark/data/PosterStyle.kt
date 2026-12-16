package com.ssn.timemark.data

/**
 * 时光长图样式：四套样式不只是换底色，而是各自独立的版式骨架。
 *
 * - [HAND] 手账 · 暖杏（默认）：拱窗 + 徽章 + 票根清单 + 拍立得随笔
 * - [KRAFT] 牛皮纸 · 旧车票：主券 + 副券 + 两栏托运单 + 明信片
 * - [NIGHT] 夜航 · 星图：通栏星图 + 超大金色数字 + 星盘清单 + 航行日志
 * - [PLAIN] 素笺 · 极简：杂志留白 + 细线 + 通栏照片 + 编号清单
 */
enum class PosterStyle(val key: String, val label: String, val fullName: String) {
    HAND("hand", "手账", "手账 · 暖杏"),
    KRAFT("kraft", "旧车票", "牛皮纸 · 旧车票"),
    NIGHT("night", "夜航", "夜航 · 星图"),
    PLAIN("plain", "素笺", "素笺 · 极简");

    companion object {
        fun fromKey(key: String?): PosterStyle = entries.firstOrNull { it.key == key } ?: HAND
    }
}
