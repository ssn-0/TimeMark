package com.ssn.timemark.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.ssn.timemark.R
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 除默认「手账 · 暖杏」之外的三套长图版式（纯 Canvas 绘制）：
 * - 牛皮纸 · 旧车票：主券 + 副券 + 两栏托运单 + 明信片随笔
 * - 夜航 · 星图：通栏星图头图 + 超大金色数字 + 星盘清单 + 航行日志
 * - 素笺 · 极简：杂志留白 + 细线 + 通栏照片 + 编号清单 + 引文随笔
 *
 * 同一份节点数据在四套样式里字段相同、排法不同；内容为空时对应版块自动收拢留白。
 */
internal object PosterStyles {

    const val WIDTH = 1080
    const val W = 1080f
    const val PAD = 68f
    const val FOOTER_H = 168f
    const val RIVER_BODY_TOP = 520f

    // —— 牛皮纸色板 ——
    val KRAFT_BG = 0xFFD9BE95.toInt()
    val KRAFT_PAPER = 0xFFF3E6CD.toInt()
    val KRAFT_CARD = 0xFFF5E9D3.toInt()
    val KRAFT_INK = 0xFF3A2A1B.toInt()
    val KRAFT_DEEP = 0xFF33231A.toInt()
    val KRAFT_BROWN = 0xFF6B4E33.toInt()
    val KRAFT_RED = 0xFF8B4A32.toInt()

    // —— 夜航色板 ——
    val NIGHT_BG = 0xFF0F1A27.toInt()
    val NIGHT_BG_DARK = 0xFF0D1724.toInt()
    val NIGHT_BG_MID = 0xFF152537.toInt()
    val NIGHT_BG_LIGHT = 0xFF1B2E41.toInt()
    val NIGHT_HEAD = 0xFF142334.toInt()
    val NIGHT_GOLD = 0xFFD9A35F.toInt()
    val NIGHT_CREAM = 0xFFEFE3CB.toInt()
    val NIGHT_WHITE = 0xFFF5EAD3.toInt()

    // —— 素笺色板 ——
    val PLAIN_BG = 0xFFF5F3EE.toInt()
    val PLAIN_INK = 0xFF1B1B19.toInt()
    val PLAIN_GRAY = 0xFF8A8882.toInt()
    val PLAIN_TER = 0xFFA9A49A.toInt()
    val PLAIN_LINE = 0xFFE2DDD3.toInt()

    val serif: Typeface get() = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
    val serifBold: Typeface get() = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    val sans: Typeface get() = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    val sansBold: Typeface get() = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val sansMedium: Typeface get() = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    val sansLight: Typeface get() = Typeface.create("sans-serif-light", Typeface.NORMAL)
    val mono: Typeface get() = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)

    // ———————————————————————————— 入口 ————————————————————————————

    fun renderNodePoster(context: Context, node: TimeNode, today: LocalDate, style: PosterStyle): File {
        val timing = TimeMath.timing(node, today)
        return when (style) {
            PosterStyle.KRAFT -> renderKraftNode(context, node, timing, today)
            PosterStyle.NIGHT -> renderNightNode(context, node, timing, today)
            PosterStyle.PLAIN -> renderPlainNode(context, node, timing, today)
            PosterStyle.HAND -> PosterRenderer.renderNodePoster(context, node, today, PosterStyle.HAND)
        }
    }

    fun renderRiverPoster(context: Context, nodes: List<TimeNode>, today: LocalDate, style: PosterStyle): File {
        if (style == PosterStyle.HAND) return PosterRenderer.renderRiverPoster(context, nodes, today, PosterStyle.HAND)
        return renderRiverThemed(context, nodes, today, style)
    }

    // ———————————————————————————— 通用小工具 ————————————————————————————

    fun paint(size: Float, color: Int, typeface: Typeface = sans, bold: Boolean = false): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            this.typeface = if (bold) Typeface.create(typeface, Typeface.BOLD) else typeface
        }

    fun paint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    fun stroke(color: Int, width: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = width
        }

    fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    fun layout(
        text: String,
        size: Float,
        color: Int,
        width: Int,
        typeface: Typeface = sans,
        bold: Boolean = false,
        maxLines: Int = Int.MAX_VALUE,
        lineSpacingMul: Float = 1.0f,
        align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL,
    ): StaticLayout {
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            this.typeface = if (bold) sansBold else typeface
        }
        val safeWidth = max(1, width)
        val unlimited = maxLines == Int.MAX_VALUE
        return StaticLayout.Builder.obtain(text, 0, text.length, textPaint, safeWidth)
            .setAlignment(align)
            .setLineSpacing(0f, lineSpacingMul)
            .setIncludePad(false)
            .setMaxLines(if (unlimited) 1000 else maxLines)
            .setEllipsize(if (unlimited) null else TextUtils.TruncateAt.END)
            .build()
    }

    fun Canvas.drawLayout(layout: StaticLayout, x: Float, y: Float) {
        val save = save()
        translate(x, y)
        layout.draw(this)
        restoreToCount(save)
    }

    fun fitTextSize(
        text: String,
        preferred: Float,
        minSize: Float,
        maxWidth: Float,
        typeface: Typeface,
        bold: Boolean = false,
    ): Float {
        var size = preferred
        while (size > minSize) {
            val p = paint(size, 0, typeface, bold)
            if (p.measureText(text) <= maxWidth) return size
            size -= 2f
        }
        return minSize
    }

    fun ellipsize(text: String, paint: Paint, maxWidth: Float): String =
        TextUtils.ellipsize(text, TextPaint(paint), maxWidth, TextUtils.TruncateAt.END).toString()

    fun drawDashedLine(
        canvas: Canvas,
        x1: Float,
        y1: Float,
        x2: Float,
        y2: Float,
        color: Int,
        width: Float,
        dash: Float,
        gap: Float,
    ) {
        val p = stroke(color, width).apply {
            pathEffect = DashPathEffect(floatArrayOf(dash, gap), 0f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(x1, y1, x2, y2, p)
    }

    fun drawGlow(canvas: Canvas, cx: Float, cy: Float, radius: Float, inner: Int, outer: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, radius, inner, outer, Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(cx, cy, radius, p)
    }

    fun Canvas.drawCrop(bitmap: Bitmap, dst: RectF, radius: Float? = null) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        if (bw <= 0f || bh <= 0f) return
        val dw = dst.width()
        val dh = dst.height()
        val scale = max(dw / bw, dh / bh)
        val cropW = (dw / scale).coerceAtMost(bw)
        val cropH = (dh / scale).coerceAtMost(bh)
        val sx = ((bw - cropW) / 2f).toInt().coerceIn(0, (bitmap.width - 1).coerceAtLeast(0))
        val sy = ((bh - cropH) / 2f).toInt().coerceIn(0, (bitmap.height - 1).coerceAtLeast(0))
        val src = Rect(
            sx, sy,
            (sx + cropW).toInt().coerceIn(sx + 1, bitmap.width),
            (sy + cropH).toInt().coerceIn(sy + 1, bitmap.height),
        )
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
        if (radius != null && radius > 0f) {
            val save = save()
            clipPath(Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) })
            drawBitmap(bitmap, src, dst, bitmapPaint)
            restoreToCount(save)
        } else {
            drawBitmap(bitmap, src, dst, bitmapPaint)
        }
    }

    /**
     * 完整显示（contain）：等比缩放后整个放进 [dst]，不裁掉任何一角；
     * 比例与框不一致时用 [bg] 铺底留白。用于所有照片，保证「图片都展示得全」。
     */
    fun Canvas.drawContain(bitmap: Bitmap, dst: RectF, radius: Float? = null, bg: Int? = null) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        if (bw <= 0f || bh <= 0f) return
        val save = save()
        if (radius != null && radius > 0f) {
            clipPath(Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) })
        }
        if (bg != null) drawRect(dst, paint(bg))
        val scale = min(dst.width() / bw, dst.height() / bh)
        val dw = bw * scale
        val dh = bh * scale
        val left = dst.left + (dst.width() - dw) / 2f
        val top = dst.top + (dst.height() - dh) / 2f
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
        drawBitmap(bitmap, null, RectF(left, top, left + dw, top + dh), bitmapPaint)
        restoreToCount(save)
    }

    /**
     * 按图片原始宽高比算出「宽度为 [width] 时的高度」，并限制在 [minH]..[maxH] 之间；
     * 超过上限的超长图会由 [drawContain] 居中留白完整显示，而不是被裁切。
     */
    fun fitHeight(bitmap: Bitmap?, width: Float, minH: Float, maxH: Float, defaultH: Float): Float {
        if (bitmap == null || bitmap.width <= 0 || bitmap.height <= 0) return defaultH
        return (width * bitmap.height.toFloat() / bitmap.width.toFloat()).coerceIn(minH, maxH)
    }

    fun loadBitmap(context: Context, path: String?, sample: Int = 2): Bitmap? {
        if (path.isNullOrBlank()) return null
        return runCatching {
            when (path) {
                SampleData.PHOTO_PRESET_AURORA -> decodeRes(context, R.drawable.sample_photo_aurora, sample)
                SampleData.PHOTO_PRESET_NOTEBOOK -> decodeRes(context, R.drawable.sample_photo_notebook, sample)
                SampleData.PHOTO_PRESET_SUNSET -> decodeRes(context, R.drawable.sample_photo_sunset, sample)
                "preset:cover_aurora" -> decodeRes(context, R.drawable.aurora_cover, sample)
                else -> {
                    val options = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeFile(path, options)
                }
            }
        }.getOrNull()
    }

    private fun decodeRes(context: Context, resId: Int, sample: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeResource(context.resources, resId, options)
    }

    fun loadCover(context: Context, node: TimeNode, sample: Int = 2): Bitmap? = when {
        node.coverPath != null -> loadBitmap(context, node.coverPath, sample)
            ?: loadBitmap(context, node.coverPath, sample + 1)
        node.coverPreset == "aurora" -> loadBitmap(context, "preset:cover_aurora", sample)
        else -> null
    }

    fun savePoster(context: Context, bitmap: Bitmap, name: String): File {
        val dir = File(context.filesDir, "posters").apply { mkdirs() }
        val file = File(dir, "$name.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return file
    }

    fun sparkle(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val waist = r * 0.24f
        val path = Path().apply {
            moveTo(cx, cy - r)
            lineTo(cx + waist, cy - waist)
            lineTo(cx + r, cy)
            lineTo(cx + waist, cy + waist)
            lineTo(cx, cy + r)
            lineTo(cx - waist, cy + waist)
            lineTo(cx - r, cy)
            lineTo(cx - waist, cy - waist)
            close()
        }
        canvas.drawPath(path, paint(color))
    }

    fun drawCheck(canvas: Canvas, cx: Float, cy: Float, size: Float, color: Int, strokeW: Float) {
        val path = Path().apply {
            moveTo(cx - size * 0.42f, cy + 0.02f * size)
            lineTo(cx - size * 0.1f, cy + size * 0.34f)
            lineTo(cx + size * 0.46f, cy - size * 0.32f)
        }
        canvas.drawPath(
            path,
            stroke(color, strokeW).apply {
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            },
        )
    }

    fun isTodayOnly(node: TimeNode, timing: TimeMath.Timing): Boolean =
        node.kind == NodeKind.COUNTDOWN && timing.days == 0L && !node.archived

    fun sealText(node: TimeNode, timing: TimeMath.Timing): String = when {
        node.archived -> "已归档"
        node.kind == NodeKind.COUNTDOWN -> when {
            timing.days > 0 -> when {
                !node.category.isCustom -> node.category.label
                node.repeat != RepeatRule.NONE -> "纪念日"
                else -> "倒数中"
            }
            timing.days == 0L -> "就在今天"
            else -> "已过去"
        }
        else -> if (timing.days >= 0) "正计时" else "等待中"
    }

    /** 大数字上方的引导语，与手账版口径一致 */
    fun countLabel(node: TimeNode, timing: TimeMath.Timing): String = when {
        node.archived -> "已经过去"
        node.kind == NodeKind.COUNTDOWN -> when {
            timing.days > 0 -> when {
                // 旅行计划沿用「出发」的措辞，其余非自定义类型用类型名（生日 / 纪念日 / 考试）
                !node.category.isCustom -> if (node.category == NodeCategory.TRAVEL) "距离出发还有" else "距离${node.category.label}还有"
                node.repeat != RepeatRule.NONE -> "距离纪念日还有"
                else -> "距离出发还有"
            }
            timing.days == 0L -> "今天就是"
            else -> "已经过去"
        }
        else -> if (timing.days >= 0) "已经记录" else "距离开始还有"
    }

    fun serialOf(node: TimeNode): String = "%03d".format(abs(node.id.hashCode()) % 1000)

    fun dateDot(date: LocalDate): String = "%04d.%02d.%02d".format(date.year, date.monthValue, date.dayOfMonth)

    fun shortMD(date: LocalDate): String = "%02d.%02d".format(date.monthValue, date.dayOfMonth)

    fun weekdayCn(date: LocalDate): String = when (date.dayOfWeek.value) {
        1 -> "星期一"; 2 -> "星期二"; 3 -> "星期三"; 4 -> "星期四"
        5 -> "星期五"; 6 -> "星期六"; else -> "星期日"
    }

    fun statusShortMark(node: TimeNode, timing: TimeMath.Timing): String = when {
        node.archived -> "ARCHIVE"
        node.kind == NodeKind.COUNTDOWN -> when {
            timing.days > 0 -> "D-${timing.days}"
            timing.days == 0L -> "TODAY"
            else -> "D+${-timing.days}"
        }
        else -> if (timing.days >= 0) "DAY ${timing.days}" else "D-${-timing.days}"
    }

    /** 旅行日志式短句：用于牛皮纸竖排副券 / 夜航信息块 */
    fun journeyLine(node: TimeNode, timing: TimeMath.Timing): String = when {
        node.archived -> "已归档 · 已过去 ${abs(timing.days)} 天"
        node.kind == NodeKind.COUNTDOWN -> when {
            timing.days > 0 -> when {
                !node.category.isCustom -> {
                    // 旅行计划沿用「出发 · 还有 N 天」，避免竖排副券过长
                    val name = if (node.category == NodeCategory.TRAVEL) "出发" else node.category.label
                    "$name · 还有 ${timing.days} 天"
                }
                node.repeat != RepeatRule.NONE -> "纪念日 · 还有 ${timing.days} 天"
                else -> "倒数第 ${timing.days} 天"
            }
            timing.days == 0L -> "就是今天"
            else -> "已过去 ${-timing.days} 天"
        }
        else -> if (timing.days >= 0) "正计时 · 已过 ${timing.days} 天" else "等待开始 · 还有 ${-timing.days} 天"
    }

    /** 旧车票 / 极简海报上的格式化日期 */
    fun targetDateLabel(node: TimeNode, target: LocalDate): String =
        if (node.kind == NodeKind.COUNTDOWN) dateDot(target) else dateDot(target) + " 起"

    // =====================================================================
    // 牛皮纸 · 旧车票
    // =====================================================================

    private class KraftCard(
        val index: Int,
        val rel: String,
        val dateLabel: String,
        val text: StaticLayout,
        val photos: List<Bitmap>,
        val cardH: Float,
    )

    private fun renderKraftNode(context: Context, node: TimeNode, timing: TimeMath.Timing, today: LocalDate): File {
        val todayOnly = isTodayOnly(node, timing)
        val seal = sealText(node, timing)
        val mark = statusShortMark(node, timing)
        val serial = serialOf(node)
        val created = TimeMath.createdDate(node)
        val target = timing.date
        val relCreated = TimeMath.relativeToAnchor(node, created)
        // 清单与随笔全部展示；明信片每篇最多配一张小邮票照片，避免图片喧宾夺主
        val checklist = node.checklist
        val moreChecklist = 0
        val notes = node.notes.sortedByDescending { it.createdAt }

        val cards = notes.mapIndexed { idx, note ->
            val noteDate = Instant.ofEpochMilli(note.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
            val rel = TimeMath.relativeToAnchor(node, noteDate)
            val dateLabel = TimeMath.noteDateLabel(note.createdAt, today)
            val photos = note.photos.take(1).mapNotNull { loadBitmap(context, it, sample = 2) }
            val textW = if (photos.isNotEmpty()) 700 else 888
            val text = layout(
                note.content.trim(), 25f, KRAFT_INK, textW,
                lineSpacingMul = 1.55f,
            )
            val signTop = 132f + text.height + 26f
            val ruleY = signTop + 34f + 50f
            val addTop = ruleY + 22f
            val contentBottom = addTop + 52f + 40f
            val stampH = photos.firstOrNull()?.let { stampFrameHeight(it) } ?: 0f
            val cardH = max(300f, max(contentBottom, if (stampH > 0f) stampH + 56f else 0f))
            KraftCard(idx + 1, rel, dateLabel, text, photos, cardH)
        }

        val ticketLeft = 56f
        val ticketTop = 84f
        val ticketW = 968f
        val ticketH = 800f
        val ticketBottom = ticketTop + ticketH
        var cursor = ticketBottom + 44f
        val listTop = cursor
        val listRows = (checklist.size + 1) / 2
        val listH = if (checklist.isNotEmpty()) 72f + listRows * 68f + (if (moreChecklist > 0) 30f else 0f) + 8f else 0f
        if (checklist.isNotEmpty()) cursor = listTop + listH + 44f
        val cardsTop = cursor
        cards.forEach { cursor += it.cardH + 38f }
        if (cards.isNotEmpty()) cursor -= 38f
        val footerTop = cursor + 26f
        val totalHeight = (footerTop + FOOTER_H).toInt()

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(KRAFT_BG)
        drawKraftTexture(canvas, totalHeight)
        drawGlow(canvas, W * 0.18f, 40f, 780f, 0x66FFF6E4, 0x00FFF6E4)
        drawGlow(canvas, W * 0.98f, totalHeight - 80f, 720f, 0x33905F26, 0x00905F26)

        // —— 纪念车票 ——
        val t = ticketTop
        val ticketRect = RectF(ticketLeft, t, ticketLeft + ticketW, t + ticketH)
        canvas.drawRoundRect(RectF(ticketRect.left + 4f, ticketRect.top + 16f, ticketRect.right - 4f, ticketRect.bottom + 16f), 24f, 24f, paint(0x3D3A2A1B))
        canvas.drawRoundRect(ticketRect, 24f, 24f, paint(KRAFT_PAPER))
        canvas.drawRoundRect(ticketRect, 24f, 24f, outline(KRAFT_INK, 0.12f, 2f))

        val perfX = ticketLeft + 712f
        val contentLeft = ticketLeft + 36f
        val mainRight = perfX - 28f

        // 票头
        val kraftTypeLabel = if (node.category.isCustom) "纪念车票" else node.category.label
        canvas.drawText("MEMORY TICKET · $kraftTypeLabel", contentLeft, t + 40f, paint(15f, KRAFT_BROWN, sans, bold = true).apply { letterSpacing = 0.12f })
        canvas.drawText("NO. $serial", mainRight, t + 40f, paint(15f, KRAFT_BROWN, sans, bold = true).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.1f })

        // 标题
        val titleSize = fitTextSize(node.title, 84f, 46f, 630f, serifBold)
        canvas.drawText(ellipsize(node.title, paint(titleSize, KRAFT_DEEP, serifBold), 630f), contentLeft, t + 126f, paint(titleSize, KRAFT_DEEP, serifBold))
        drawDashedLine(canvas, contentLeft, t + 164f, mainRight, t + 164f, withAlpha(KRAFT_INK, 0.32f), 3f, 9f, 7f)
        if (node.tags.isNotEmpty()) {
            val tagLine = node.tags.joinToString("  ") { "#$it" }
            val tagPaint = paint(14f, KRAFT_BROWN, sans, bold = true).apply { letterSpacing = 0.04f }
            canvas.drawText(ellipsize(tagLine, tagPaint, mainRight - contentLeft), contentLeft, t + 190f, tagPaint)
        }

        // 路线：创建日 -> 出发日
        val routeTop = t + 190f
        val fromLbl = "FROM · 创建日"
        val toLbl = if (node.kind == NodeKind.COUNTDOWN) "TO · 出发日" else "TO · 开始日"
        val toCity = when {
            node.archived -> "已归档"
            node.kind == NodeKind.COUNTDOWN -> when {
                !node.category.isCustom -> node.category.label
                node.repeat != RepeatRule.NONE -> "纪念日"
                else -> "目标日"
            }
            else -> "开始日"
        }
        canvas.drawText(fromLbl, contentLeft, routeTop + 26f, paint(14f, KRAFT_BROWN, sans, bold = true).apply { letterSpacing = 0.12f })
        canvas.drawText(shortMD(created), contentLeft, routeTop + 108f, paint(70f, KRAFT_DEEP, serif))
        canvas.drawText(ellipsize(relCreated, paint(15f, KRAFT_BROWN, sans), 190f), contentLeft, routeTop + 142f, paint(15f, KRAFT_BROWN, sans))
        canvas.drawText(toLbl, mainRight, routeTop + 26f, paint(14f, KRAFT_BROWN, sans, bold = true).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.12f })
        canvas.drawText(shortMD(target), mainRight, routeTop + 108f, paint(70f, KRAFT_DEEP, serif).apply { textAlign = Paint.Align.RIGHT })
        canvas.drawText(toCity, mainRight, routeTop + 142f, paint(15f, KRAFT_BROWN, sans).apply { textAlign = Paint.Align.RIGHT })

        val arrowY = routeTop + 82f
        drawDashedLine(canvas, 356f, arrowY, 466f, arrowY, KRAFT_BROWN, 3f, 4f, 8f)
        canvas.drawPath(
            Path().apply {
                moveTo(454f, arrowY - 10f); lineTo(476f, arrowY); lineTo(454f, arrowY + 10f)
            },
            stroke(KRAFT_BROWN, 3.2f).apply {
                strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            },
        )
        canvas.drawCircle(356f, arrowY, 5f, paint(KRAFT_BROWN))
        val gapDays = abs(ChronoUnit.DAYS.between(created, target))
        canvas.drawText("$gapDays 天", 416f, arrowY + 36f, paint(14f, KRAFT_BROWN, sans, bold = true).apply { textAlign = Paint.Align.CENTER })
        drawDashedLine(canvas, contentLeft, t + 356f, mainRight, t + 356f, withAlpha(KRAFT_INK, 0.32f), 3f, 9f, 7f)

        // 车票照片 + 邮戳：相框高度跟着照片比例走，照片完整不裁切
        val coverBmp = loadCover(context, node, sample = 2)
        val frameW = 248f
        val frameH = fitHeight(coverBmp, frameW - 20f, 150f, 250f, 178f) + 20f + 34f
        val frameTop = t + 398f
        val frameCx = contentLeft + 2f + frameW / 2f
        val frameCy = frameTop + frameH / 2f
        drawFramedPhoto(
            canvas = canvas,
            bitmap = coverBmp,
            cx = frameCx,
            cy = frameCy,
            frameW = frameW,
            frameH = frameH,
            angle = -2.4f,
            frameColor = 0xFFFCF5E6.toInt(),
            imgPadding = 10f,
            bottomExtra = 34f,
            caption = "AURORA · BOREALIS",
            captionColor = KRAFT_BROWN,
            captionSize = 12f,
            shadowColor = 0x3D382810,
        )
        drawPostmark(
            canvas = canvas,
            cx = frameCx + frameW / 2f - 14f,
            cy = frameTop + 34f,
            r = 52f,
            angle = 12f,
            color = KRAFT_RED,
            top = seal,
            bottom = mark,
            fill = 0x8CF3E6CD.toInt(),
        )

        // 大数字
        val countTop = t + 396f
        val countRight = mainRight
        canvas.drawText(countLabel(node, timing), countRight, countTop + 34f, paint(17f, KRAFT_BROWN, sans, bold = true).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.1f })
        val bigText = if (todayOnly) "今天" else abs(timing.days).toString()
        val unitText = if (todayOnly) "" else "天"
        val unitPaint = paint(30f, KRAFT_DEEP, sans)
        val unitGap = if (unitText.isEmpty()) 0f else 10f
        val unitW = if (unitText.isEmpty()) 0f else unitPaint.measureText(unitText)
        val maxNumW = 226f
        var numSize = if (todayOnly) 100f else 164f
        val numPaint = paint(numSize, KRAFT_DEEP, serif).apply { textAlign = Paint.Align.RIGHT }
        while (numPaint.measureText(bigText) > maxNumW && numSize > 84f) {
            numSize -= 4f
            numPaint.textSize = numSize
        }
        val numberRight = countRight - unitW - unitGap
        canvas.drawText(bigText, numberRight, countTop + 186f, numPaint)
        if (unitText.isNotEmpty()) {
            unitPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(unitText, countRight, countTop + 174f, unitPaint)
        }
        canvas.drawText(
            if (todayOnly) "TODAY" else if (node.kind == NodeKind.COUNTDOWN) "COUNTDOWN" else "COUNT UP",
            countRight, countTop + 226f,
            paint(13f, KRAFT_BROWN, sans).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.26f },
        )

        // 票脚
        canvas.drawText("${dateDot(target)} ${weekdayCn(target)}", contentLeft, t + 760f, paint(16f, KRAFT_BROWN, sans, bold = true).apply { letterSpacing = 0.04f })
        canvas.drawText("$seal · $mark", mainRight, t + 760f, paint(16f, KRAFT_BROWN, sans, bold = true).apply { textAlign = Paint.Align.RIGHT })

        // 撕口虚线 + 副券
        drawDashedLine(canvas, perfX, t + 24f, perfX, t + ticketH - 24f, withAlpha(KRAFT_INK, 0.46f), 3f, 12f, 12f)
        canvas.drawCircle(perfX, t, 26f, paint(KRAFT_BG))
        canvas.drawCircle(perfX, t + ticketH, 26f, paint(KRAFT_BG))
        val stubCx = perfX + 128f
        canvas.drawText("ADMIT ONE", stubCx, t + 42f, paint(14f, KRAFT_BROWN, sans, bold = true).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.18f })

        // 竖排小字：✦ 生日 · 还有 11 天（连续数字/字母作为一个整体，避免「11」被拆成两行）
        val vText = "✦ " + journeyLine(node, timing)
        val vRegionTop = t + 86f
        val vRegionH = 300f
        val vTokens = Regex("[0-9A-Za-z]+|\\s|.").findAll(vText).map { it.value }.toList()
        val vStep = min(34f, vRegionH / max(1, vTokens.size))
        val vFont = min(21f, vStep * 0.74f)
        var vy = vRegionTop
        vTokens.forEach { token ->
            if (token.isBlank()) {
                vy += vStep * 0.42f
            } else {
                val vp = paint(vFont, if (token == "✦") KRAFT_RED else KRAFT_INK, sans, bold = token != "✦").apply { textAlign = Paint.Align.CENTER }
                canvas.drawText(token, stubCx, vy + vFont * 0.82f, vp)
                vy += vStep
            }
        }

        canvas.drawText(serial, stubCx, t + 478f, paint(58f, KRAFT_DEEP, serif).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.06f })
        canvas.drawText("副 券 · STUB", stubCx, t + 516f, paint(13f, KRAFT_BROWN, sans).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.18f })
        drawBarcode(canvas, stubCx - 84f, t + 548f, 168f, 60f, KRAFT_INK, serial.hashCode())
        drawDashedLine(canvas, stubCx - 86f, t + 642f, stubCx + 86f, t + 642f, withAlpha(KRAFT_INK, 0.3f), 2.5f, 7f, 6f)
        canvas.drawText("TICKET NO. TM-$serial", stubCx, t + 690f, paint(13f, KRAFT_BROWN, sans).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.12f })

        // —— 托运清单（两栏）——
        if (checklist.isNotEmpty()) {
            val left = PAD
            val right = W - PAD
            val innerW = right - left
            val titlePaint = paint(30f, KRAFT_DEEP, serifBold).apply { letterSpacing = 0.08f }
            canvas.drawText("托运行李 · 准备清单", left, listTop + 30f, titlePaint)
            canvas.drawText(
                "已完成 ${node.checklistDone} / ${node.checklist.size}",
                right, listTop + 28f,
                paint(18f, KRAFT_BROWN, sans, bold = true).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.06f },
            )
            val barY = listTop + 46f
            canvas.drawRoundRect(RectF(left, barY, right, barY + 8f), 4f, 4f, paint(withAlpha(KRAFT_INK, 0.16f)))
            val ratio = if (node.checklist.isNotEmpty()) node.checklistDone.toFloat() / node.checklist.size else 0f
            if (ratio > 0f) {
                canvas.drawRoundRect(RectF(left, barY, left + innerW * ratio, barY + 8f), 4f, 4f, paint(KRAFT_RED))
            }
            val colW = (innerW - 36f) / 2f
            val gridTop = listTop + 72f
            checklist.forEachIndexed { index, item ->
                val col = index % 2
                val row = index / 2
                val x = left + col * (colW + 36f)
                val y = gridTop + row * 68f
                val boxSize = 24f
                val boxTop = y + 20f
                if (item.done) {
                    canvas.drawRect(x, boxTop, x + boxSize, boxTop + boxSize, paint(KRAFT_DEEP))
                    drawCheck(canvas, x + boxSize / 2f, boxTop + boxSize / 2f, boxSize * 0.8f, KRAFT_PAPER, 4f)
                } else {
                    canvas.drawRect(x + 1.5f, boxTop + 1.5f, x + boxSize - 1.5f, boxTop + boxSize - 1.5f, stroke(KRAFT_DEEP, 3f))
                }
                canvas.drawText("%02d".format(index + 1), x + 34f, y + 40f, paint(14f, withAlpha(KRAFT_BROWN, 0.7f), mono))
                val tp = paint(22f, if (item.done) withAlpha(KRAFT_INK, 0.56f) else KRAFT_INK, sans).apply { isStrikeThruText = item.done }
                canvas.drawText(ellipsize(item.text, tp, colW - 64f), x + 64f, y + 41f, tp)
                drawDashedLine(canvas, x, y + 68f, x + colW, y + 68f, withAlpha(KRAFT_INK, 0.26f), 2.5f, 6f, 5f)
            }
            if (moreChecklist > 0) {
                canvas.drawText(
                    "还有 $moreChecklist 项未展开",
                    left, listTop + listH - 14f,
                    paint(16f, KRAFT_BROWN, sans),
                )
            }
        }

        // —— 明信片随笔 ——
        cards.forEachIndexed { index, card ->
            val cardLeft = 56f
            val cardRight = 1024f
            val cardTop = cardsTop + cards.take(index).fold(0f) { acc, c -> acc + c.cardH + 38f }
            val cardW = cardRight - cardLeft
            val cx = cardLeft + cardW / 2f
            val cy = cardTop + card.cardH / 2f
            val save = canvas.save()
            canvas.rotate(-0.7f, cx, cy)
            canvas.drawRoundRect(RectF(cardLeft + 6f, cardTop + 14f, cardRight + 6f, cardTop + card.cardH + 14f), 10f, 10f, paint(0x3D382810))
            val cardRect = RectF(cardLeft, cardTop, cardRight, cardTop + card.cardH)
            canvas.drawRoundRect(cardRect, 10f, 10f, paint(KRAFT_CARD))

            val padL = cardLeft + 40f
            val padR = cardRight - 40f
            val headerBaseline = cardTop + 46f
            val headBold = paint(15f, KRAFT_DEEP, sans, bold = true).apply { letterSpacing = 0.1f }
            canvas.drawText("明信片", padL, headerBaseline, headBold)
            val hw = headBold.measureText("明信片")
            canvas.drawText(
                "  POSTCARD · TO 未来的自己",
                padL + hw, headerBaseline,
                paint(15f, KRAFT_BROWN, sans, bold = true).apply { letterSpacing = 0.12f },
            )
            canvas.drawText(
                "${card.rel} · ${card.dateLabel}",
                padL, cardTop + 112f,
                paint(19f, KRAFT_BROWN, sans, bold = true).apply { letterSpacing = 0.04f },
            )
            canvas.drawLayout(card.text, padL, cardTop + 132f)

            val signTop = 132f + card.text.height + 26f
            canvas.drawText(
                "—— 写于 ${card.rel}",
                padL, cardTop + signTop + 26f,
                paint(24f, KRAFT_BROWN, serif).apply { letterSpacing = 0.06f },
            )
            val ruleY = cardTop + signTop + 34f + 50f
            drawDashedLine(canvas, padL, ruleY, padR, ruleY, withAlpha(KRAFT_INK, 0.26f), 2.5f, 7f, 6f)
            val addTop = ruleY + 22f
            canvas.drawText("随笔 · 第 ${card.index} / ${notes.size} 篇", padL, addTop + 16f, paint(14f, KRAFT_BROWN, sans, bold = true).apply { letterSpacing = 0.1f })
            canvas.drawText(
                ellipsize("${node.title} · 记录于 ${dateDot(today)}", paint(14f, withAlpha(KRAFT_BROWN, 0.85f), sans), 480f),
                padL, addTop + 42f,
                paint(14f, withAlpha(KRAFT_BROWN, 0.85f), sans).apply { letterSpacing = 0.08f },
            )

            // 邮票式照片 + 邮戳：邮票高度随照片比例变化，照片完整显示
            if (card.photos.isNotEmpty()) {
                val stampW = STAMP_W
                val stampH = stampFrameHeight(card.photos[0])
                val stampLeft = padR - stampW
                val stampTop = cardTop + 28f
                drawStampPhoto(
                    canvas, card.photos[0],
                    stampLeft, stampTop, stampW, stampH,
                    angle = 2.4f,
                    frameColor = 0xFFFFFAF0.toInt(),
                    imgPadding = 10f,
                    bottomExtra = 32f,
                    caption = "AURORA · ${shortMD(today).replace(".", "·")}",
                    captionColor = KRAFT_BROWN,
                )
                drawPostmark(
                    canvas = canvas,
                    cx = stampLeft + 12f,
                    cy = stampTop + stampH - 6f,
                    r = 44f,
                    angle = -14f,
                    color = KRAFT_INK,
                    top = "POST",
                    bottom = shortMD(today).replace(".", "·"),
                    fill = 0xB3F5E9D3.toInt(),
                )
            }
            canvas.restoreToCount(save)
        }

        // —— 页脚 ——
        val fcx = W / 2f
        canvas.drawText("时光节点 · TIMEMARK", fcx, footerTop + 62f, paint(18f, KRAFT_DEEP, sans, bold = true).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.22f })
        canvas.drawText("记录于 ${TimeMath.formatSolar(today)}", fcx, footerTop + 102f, paint(15f, withAlpha(KRAFT_INK, 0.62f), sans).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.08f })

        return savePoster(context, bitmap, "node_kraft_${node.id.take(8)}_${System.currentTimeMillis()}")
    }

    private fun outline(color: Int, alpha: Float, width: Float): Paint = stroke(withAlpha(color, alpha), width)

    private fun drawKraftTexture(canvas: Canvas, height: Int) {
        val rnd = Random(20261215L)
        val fiber = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
            color = 0x0D3A2A1B
        }
        var i = 0
        while (i < 150) {
            val y = rnd.nextFloat() * height
            val x = rnd.nextFloat() * W * 0.6f
            canvas.drawLine(x, y, x + 180f + rnd.nextFloat() * 420f, y + rnd.nextFloat() * 4f - 2f, fiber)
            i++
        }
        val speck = paint(0x143A2A1B)
        var j = 0
        while (j < 260) {
            canvas.drawCircle(rnd.nextFloat() * W, rnd.nextFloat() * height, 1.2f + rnd.nextFloat() * 1.8f, speck)
            j++
        }
    }

    private fun drawBarcode(canvas: Canvas, left: Float, top: Float, width: Float, height: Float, color: Int, seed: Int) {
        val rnd = Random(seed.toLong())
        val p = paint(withAlpha(color, 0.58f))
        var x = left
        var i = 0
        while (x < left + width - 2f) {
            val barW = 2.4f + rnd.nextFloat() * 4.2f
            val draw = i % 3 != 1 || rnd.nextBoolean()
            if (draw && x + barW <= left + width) {
                canvas.drawRect(x, top, x + barW, top + height, p)
            }
            x += barW + 2.2f + rnd.nextFloat() * 3.4f
            i++
        }
    }

    private fun drawPostmark(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        angle: Float,
        color: Int,
        top: String,
        bottom: String,
        fill: Int?,
    ) {
        val save = canvas.save()
        canvas.rotate(angle, cx, cy)
        if (fill != null) canvas.drawCircle(cx, cy, r, paint(fill))
        canvas.drawCircle(cx, cy, r, stroke(withAlpha(color, 0.85f), r * 0.065f))
        canvas.drawCircle(cx, cy, r * 0.84f, stroke(withAlpha(color, 0.5f), r * 0.04f))
        // 上方大字（类型名 / 状态）按邮戳宽度自适应字号，四字类型名如「旅行计划」也能完整放下；
        // 字距会让实际宽度变大，所以用带 letterSpacing 的画笔来量
        val topMaxW = r * 1.66f
        var topSize = r * 0.42f
        val tp = paint(topSize, color, sans, bold = true).apply {
            textAlign = Paint.Align.CENTER
            letterSpacing = 0.08f
        }
        while (tp.measureText(top) > topMaxW && topSize > r * 0.2f) {
            topSize -= 1f
            tp.textSize = topSize
        }
        canvas.drawText(ellipsize(top, tp, topMaxW), cx, cy + r * 0.08f, tp)
        val bp = paint(r * 0.23f, color, sans).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.06f }
        canvas.drawText(ellipsize(bottom, bp, r * 1.46f), cx, cy + r * 0.42f, bp)
        canvas.restoreToCount(save)
    }

    private const val STAMP_W = 152f

    private fun stampFrameHeight(bitmap: Bitmap): Float =
        fitHeight(bitmap, STAMP_W - 20f, 110f, 175f, 158f) + 20f + 32f

    /** 带白边 / 留白底边的拍立得式照片框（可旋转），无照片时画柔和渐变占位 */
    private fun drawFramedPhoto(
        canvas: Canvas,
        bitmap: Bitmap?,
        cx: Float,
        cy: Float,
        frameW: Float,
        frameH: Float,
        angle: Float,
        frameColor: Int,
        imgPadding: Float,
        bottomExtra: Float,
        caption: String,
        captionColor: Int,
        captionSize: Float,
        shadowColor: Int = 0x3D382810,
    ) {
        val save = canvas.save()
        canvas.rotate(angle, cx, cy)
        val left = cx - frameW / 2f
        val top = cy - frameH / 2f
        canvas.drawRoundRect(RectF(left + 4f, top + 14f, left + frameW + 4f, top + frameH + 14f), 6f, 6f, paint(shadowColor))
        canvas.drawRoundRect(RectF(left, top, left + frameW, top + frameH), 4f, 4f, paint(frameColor))
        val imgDst = RectF(left + imgPadding, top + imgPadding, left + frameW - imgPadding, top + frameH - imgPadding - bottomExtra)
        if (bitmap != null) {
            canvas.drawContain(bitmap, imgDst, 2f, 0xFFF7EFE4.toInt())
        } else {
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    imgDst.left, imgDst.top, imgDst.right, imgDst.bottom,
                    intArrayOf(0xFFF7EFE4.toInt(), 0xFFE8EAE2.toInt(), 0xFFF1E3D3.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRoundRect(imgDst, 2f, 2f, bg)
            drawGlow(canvas, imgDst.centerX(), imgDst.top + imgDst.height() * 0.4f, imgDst.width() * 0.55f, 0x55A9DFC3, 0x00C8EED9)
        }
        if (caption.isNotEmpty()) {
            val cp = paint(captionSize, captionColor, sans).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.14f }
            canvas.drawText(ellipsize(caption, cp, frameW - imgPadding * 2f), cx, top + frameH - bottomExtra / 2f + captionSize * 0.35f, cp)
        }
        canvas.restoreToCount(save)
    }

    /** 邮票式照片：带虚线齿孔边框，可旋转 */
    private fun drawStampPhoto(
        canvas: Canvas,
        bitmap: Bitmap?,
        left: Float,
        top: Float,
        w: Float,
        h: Float,
        angle: Float,
        frameColor: Int,
        imgPadding: Float,
        bottomExtra: Float,
        caption: String,
        captionColor: Int,
    ) {
        val cx = left + w / 2f
        val cy = top + h / 2f
        val save = canvas.save()
        canvas.rotate(angle, cx, cy)
        canvas.drawRect(RectF(left + 4f, top + 12f, left + w + 4f, top + h + 12f), paint(0x3D382810))
        canvas.drawRect(RectF(left, top, left + w, top + h), paint(frameColor))
        val border = stroke(withAlpha(KRAFT_BROWN, 0.45f), 2.4f).apply {
            pathEffect = DashPathEffect(floatArrayOf(7f, 5f), 0f)
        }
        canvas.drawRect(RectF(left + 2f, top + 2f, left + w - 2f, top + h - 2f), border)
        val imgDst = RectF(left + imgPadding, top + imgPadding, left + w - imgPadding, top + h - imgPadding - bottomExtra)
        if (bitmap != null) {
            canvas.drawContain(bitmap, imgDst, 0f, 0xFFF7EFE4.toInt())
        } else {
            canvas.drawRect(imgDst, paint(0xFFE8EAE2.toInt()))
        }
        if (caption.isNotEmpty()) {
            val cp = paint(12f, captionColor, sans).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.12f }
            canvas.drawText(ellipsize(caption, cp, w - 20f), cx, top + h - bottomExtra / 2f + 4f, cp)
        }
        canvas.restoreToCount(save)
    }
    // =====================================================================
    // 夜航 · 星图
    // =====================================================================

    private class NightNoteBlock(
        val rel: String,
        val dateLabel: String,
        val text: StaticLayout,
        val photos: List<Bitmap>,
        val photoH: Float,
        val entryH: Float,
    )

    private fun renderNightNode(context: Context, node: TimeNode, timing: TimeMath.Timing, today: LocalDate): File {
        val todayOnly = isTodayOnly(node, timing)
        val seal = sealText(node, timing)
        val serial = serialOf(node)
        val created = TimeMath.createdDate(node)
        val target = timing.date
        val checklist = node.checklist

        // —— 封面：内嵌圆角横幅（不再通栏占满上半屏），让清单与随笔成为长图主体 ——
        val cover = loadCover(context, node, sample = 1) ?: loadCover(context, node, sample = 2)
        val coverTop = 128f
        // 封面高度按图片原始比例自适应（220..420），不再固定 356 裁掉上下；超宽/超高时用深蓝底留白完整显示
        val coverH = if (cover != null) fitHeight(cover, W - PAD * 2f, 220f, 420f, 356f) else 200f
        val coverLeft = PAD
        val coverRight = W - PAD
        val coverRect = RectF(coverLeft, coverTop, coverRight, coverTop + coverH)
        val titleBaseline = coverTop + coverH + 78f
        val hasTags = node.tags.isNotEmpty()
        val createdBaseline = titleBaseline + 40f + if (hasTags) 36f else 0f
        val numBaseline = createdBaseline + 190f
        val infoTop = numBaseline - 138f
        val checkTop = numBaseline + 56f

        val notes = node.notes.sortedByDescending { it.createdAt }
        val noteBlocks = notes.map { note ->
            val noteDate = Instant.ofEpochMilli(note.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
            val rel = TimeMath.relativeToAnchor(node, noteDate)
            val dateLabel = TimeMath.noteDateLabel(note.createdAt, today)
            val photos = note.photos.take(2).mapNotNull { loadBitmap(context, it, sample = 2) }
            val text = layout(
                note.content.trim(), 24f, withAlpha(NIGHT_CREAM, 0.92f), 856,
                lineSpacingMul = 1.62f,
            )
            val photoColW = (1012f - (PAD + 34f) - 20f) / 2f
            val photoH = if (photos.isEmpty()) 0f else photos.maxOf { fitHeight(it, photoColW, 190f, 300f, 190f) }
            var h = 38f + text.height
            if (photos.isNotEmpty()) h += 22f + photoH + 28f
            NightNoteBlock(rel, dateLabel, text, photos, photoH, h)
        }

        val checkH = if (checklist.isNotEmpty()) {
            max(196f, 50f + checklist.size * 54f) + 8f
        } else 0f
        val afterCheck = if (checklist.isNotEmpty()) checkTop + checkH else checkTop
        val notesTop = if (noteBlocks.isNotEmpty()) afterCheck + 56f else afterCheck
        val notesH = if (noteBlocks.isNotEmpty()) {
            44f + noteBlocks.foldIndexed(0f) { i, acc, b -> acc + b.entryH + if (i != noteBlocks.lastIndex) 34f else 0f }
        } else 0f
        val footerTop = notesTop + notesH + 18f
        val totalHeight = (footerTop + 176f).toInt()

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, totalHeight.toFloat(),
                intArrayOf(NIGHT_BG_DARK, NIGHT_BG_MID, NIGHT_BG_LIGHT),
                floatArrayOf(0f, 0.46f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, W, totalHeight.toFloat(), bgPaint)

        // 星点铺满整张长图
        val rnd = Random(20261215L)
        var si = 0
        while (si < 120) {
            val sx = rnd.nextFloat() * W
            val sy = rnd.nextFloat() * totalHeight
            val sr = 1.1f + rnd.nextFloat() * 1.7f
            val sa = 0.12f + rnd.nextFloat() * 0.4f
            canvas.drawCircle(sx, sy, sr, paint(withAlpha(0xFFFFFFFF.toInt(), sa)))
            si++
        }
        drawGlow(canvas, W * 0.2f, totalHeight * 0.62f, 460f, 0x334E8C96, 0x004E8C96)
        drawGlow(canvas, W * 0.92f, totalHeight * 0.92f, 380f, 0x22D9A35F, 0x00D9A35F)

        // 顶部标签
        val nightTypeLabel = if (node.category.isCustom) "星图" else node.category.label
        canvas.drawText("NIGHT FLIGHT · $nightTypeLabel", PAD, 64f, paint(16f, NIGHT_GOLD, sans, bold = true).apply { letterSpacing = 0.2f })
        canvas.drawText("NO. $serial", W - PAD, 64f, paint(16f, withAlpha(NIGHT_CREAM, 0.82f), sans, bold = true).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.2f })

        // 圆角封面横幅
        val coverSave = canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(coverRect, 22f, 22f, Path.Direction.CW) })
        if (cover != null) {
            canvas.drawContain(cover, coverRect, bg = NIGHT_BG_MID)
        } else {
            val fallback = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    coverLeft, coverTop, coverRight, coverTop + coverH,
                    intArrayOf(0xFF16283B.toInt(), 0xFF1D3143.toInt(), 0xFF122131.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(coverRect, fallback)
            drawGlow(canvas, W * 0.28f, coverTop + coverH * 0.36f, 420f, 0x6655A99A, 0x0055A99A)
            drawGlow(canvas, W * 0.74f, coverTop + coverH * 0.52f, 380f, 0x4D8A6FA8, 0x008A6FA8)
            drawGlow(canvas, W * 0.6f, coverTop + coverH * 0.86f, 320f, 0x33D9A35F, 0x00D9A35F)
        }
        // 顶部与底部略压暗，让封面和深蓝底自然衔接
        val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, coverTop, 0f, coverTop + coverH,
                intArrayOf(
                    withAlpha(0xFF0B1420.toInt(), 0.36f),
                    withAlpha(0xFF0B1420.toInt(), 0f),
                    withAlpha(0xFF0B1420.toInt(), 0.42f),
                ),
                floatArrayOf(0f, 0.42f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(coverRect, shade)
        // 月牙开在封面右上角
        val moonSave = canvas.saveLayer(coverRect, null)
        canvas.drawCircle(coverRight - 62f, coverTop + 62f, 30f, paint(withAlpha(NIGHT_CREAM, 0.94f)))
        val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
        canvas.drawCircle(coverRight - 62f + 13f, coverTop + 62f - 8f, 27f, clearPaint)
        canvas.restoreToCount(moonSave)
        canvas.restoreToCount(coverSave)
        canvas.drawRoundRect(coverRect, 22f, 22f, stroke(withAlpha(NIGHT_GOLD, 0.3f), 1.8f))

        // 标题与创建日期（放在封面下方，不再压在照片上）
        val titleSize = fitTextSize(node.title, 72f, 44f, 860f, serifBold)
        canvas.drawText(
            ellipsize(node.title, paint(titleSize, NIGHT_WHITE, serifBold), 860f),
            PAD, titleBaseline,
            paint(titleSize, NIGHT_WHITE, serifBold),
        )
        if (hasTags) {
            val tagLine = node.tags.joinToString("  ") { "#$it" }
            val tagPaint = paint(19f, withAlpha(NIGHT_GOLD, 0.9f), sans).apply { letterSpacing = 0.08f }
            canvas.drawText(ellipsize(tagLine, tagPaint, 900f), PAD, titleBaseline + 36f, tagPaint)
        }
        canvas.drawText(
            ellipsize(TimeMath.createdLabel(node), paint(16f, withAlpha(NIGHT_CREAM, 0.64f), sans), 900f),
            PAD, createdBaseline,
            paint(16f, withAlpha(NIGHT_CREAM, 0.64f), sans).apply { letterSpacing = 0.1f },
        )

        // 金色天数 + 右侧信息块
        val bigText = if (todayOnly) "今天" else abs(timing.days).toString()
        var numSize = if (todayOnly) 160f else 220f
        val numPaint = paint(numSize, NIGHT_GOLD, serif)
        while (numPaint.measureText(bigText) > 420f && numSize > 120f) {
            numSize -= 8f
            numPaint.textSize = numSize
        }
        canvas.drawText(bigText, 52f, numBaseline + 6f, paint(numSize, withAlpha(0xFF000000.toInt(), 0.4f), serif))
        canvas.drawText(bigText, 52f, numBaseline, numPaint)
        val numW = numPaint.measureText(bigText)
        val infoLeft = (52f + numW + 44f).coerceAtMost(1012f - 320f)
        val infoRight = 1012f
        val infoW = infoRight - infoLeft
        canvas.drawText(countLabel(node, timing), infoLeft, infoTop + 12f, paint(18f, NIGHT_GOLD, sans, bold = true).apply { letterSpacing = 0.18f })
        if (todayOnly) {
            canvas.drawText("今天", infoLeft, infoTop + 62f, paint(40f, NIGHT_CREAM, sans, bold = true))
            canvas.drawText("TODAY", infoLeft + 96f, infoTop + 62f, paint(13f, withAlpha(NIGHT_CREAM, 0.5f), sans).apply { letterSpacing = 0.2f })
        } else {
            canvas.drawText("天", infoLeft, infoTop + 62f, paint(40f, NIGHT_CREAM, sans, bold = true))
            canvas.drawText("DAYS TO GO", infoLeft + 50f, infoTop + 62f, paint(13f, withAlpha(NIGHT_CREAM, 0.5f), sans).apply { letterSpacing = 0.2f })
        }
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                infoLeft, 0f, infoRight, 0f,
                intArrayOf(withAlpha(NIGHT_GOLD, 0.6f), withAlpha(NIGHT_GOLD, 0f)),
                null, Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(infoLeft, infoTop + 80f, infoRight, infoTop + 82f, rulePaint)
        canvas.drawText(TimeMath.formatSolar(target), infoLeft, infoTop + 122f, paint(22f, withAlpha(NIGHT_CREAM, 0.9f), sans).apply { letterSpacing = 0.05f })
        canvas.drawText(
            ellipsize("${shortMD(created)} 创建 · $seal", paint(15f, withAlpha(NIGHT_CREAM, 0.5f), sans), infoW),
            infoLeft, infoTop + 152f,
            paint(15f, withAlpha(NIGHT_CREAM, 0.5f), sans),
        )

        // —— 星盘 + 观测清单（全部展示） ——
        if (checklist.isNotEmpty()) {
            val dialCx = PAD + 96f
            val dialCy = checkTop + 98f
            val dialR = 88f
            canvas.drawCircle(dialCx, dialCy, dialR, stroke(withAlpha(NIGHT_CREAM, 0.13f), 8f))
            val ratio = if (node.checklist.isNotEmpty()) node.checklistDone.toFloat() / node.checklist.size else 0f
            if (ratio > 0f) {
                canvas.drawArc(
                    RectF(dialCx - dialR, dialCy - dialR, dialCx + dialR, dialCy + dialR),
                    -90f, 360f * ratio, false,
                    stroke(NIGHT_GOLD, 8f).apply { strokeCap = Paint.Cap.ROUND },
                )
            }
            val innerDash = stroke(withAlpha(0xFFFFFFFF.toInt(), 0.08f), 2f).apply {
                pathEffect = DashPathEffect(floatArrayOf(4f, 10f), 0f)
            }
            canvas.drawCircle(dialCx, dialCy, 68f, innerDash)
            val donePaint = paint(44f, NIGHT_CREAM, serif).apply { textAlign = Paint.Align.RIGHT }
            val totalPaint = paint(23f, withAlpha(NIGHT_CREAM, 0.5f), serif).apply { textAlign = Paint.Align.LEFT }
            val doneText = "${node.checklistDone}"
            val totalText = "/${node.checklist.size}"
            val totalW = donePaint.measureText(doneText) + totalPaint.measureText(totalText)
            canvas.drawText(doneText, dialCx - totalPaint.measureText(totalText) / 2f, dialCy + 4f, donePaint)
            canvas.drawText(totalText, dialCx + totalW / 2f - totalPaint.measureText(totalText), dialCy + 4f, totalPaint)
            canvas.drawText("已完成", dialCx, dialCy + 36f, paint(13f, NIGHT_GOLD, sans, bold = true).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.16f })

            val listLeft = 320f
            val listRight = 1012f
            canvas.drawText("观测清单", listLeft, checkTop + 26f, paint(25f, NIGHT_GOLD, sans, bold = true).apply { letterSpacing = 0.2f })
            canvas.drawText(
                "OBSERVATION LOG · ${"%02d".format(node.checklistDone)} / ${"%02d".format(node.checklist.size)}",
                listRight, checkTop + 26f,
                paint(13f, withAlpha(NIGHT_CREAM, 0.42f), sans).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.12f },
            )
            val rowStart = checkTop + 50f
            canvas.drawRect(listLeft, checkTop + 40f, listRight, checkTop + 41.5f, paint(withAlpha(NIGHT_GOLD, 0.28f)))
            checklist.forEachIndexed { index, item ->
                val rowTop = rowStart + index * 54f
                val st = paint(20f, if (item.done) NIGHT_GOLD else withAlpha(NIGHT_CREAM, 0.32f), sans).apply { textAlign = Paint.Align.CENTER }
                canvas.drawText(if (item.done) "✦" else "✧", listLeft + 10f, rowTop + 35f, st)
                val tp = paint(23f, if (item.done) withAlpha(NIGHT_CREAM, 0.46f) else withAlpha(NIGHT_CREAM, 0.9f), sans).apply {
                    isStrikeThruText = item.done
                }
                canvas.drawText(ellipsize(item.text, tp, listRight - listLeft - 38f), listLeft + 36f, rowTop + 35f, tp)
                if (index != checklist.lastIndex) {
                    canvas.drawRect(listLeft, rowTop + 54f, listRight, rowTop + 55f, paint(withAlpha(0xFFFFFFFF.toInt(), 0.06f)))
                }
            }
        }

        // —— 星轨分隔线 ——
        if (noteBlocks.isNotEmpty()) {
            val orbitY = afterCheck + 24f
            val path = Path()
            val steps = 40
            for (i in 0..steps) {
                val x = PAD + (W - PAD * 2f) * i / steps
                val y = orbitY + sin(i * 0.62f) * 9f
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(
                path,
                stroke(withAlpha(NIGHT_GOLD, 0.42f), 2.4f).apply {
                    pathEffect = DashPathEffect(floatArrayOf(2f, 10f), 0f)
                    strokeCap = Paint.Cap.ROUND
                },
            )
            val starXs = listOf(PAD + 86f, PAD + 350f, PAD + 690f, PAD + 900f)
            val starRs = listOf(5f, 4f, 6f, 4f)
            starXs.forEachIndexed { i, sx ->
                val iStep = ((sx - PAD) / (W - PAD * 2f) * steps).toInt()
                val sy = orbitY + sin(iStep * 0.62f) * 9f
                sparkle(canvas, sx, sy, starRs[i], if (i == 2) NIGHT_GOLD else withAlpha(if (i % 2 == 0) NIGHT_GOLD else NIGHT_CREAM, 0.75f))
            }
        }

        // —— 航行日志（全部随笔，正文完整，照片改为小图并排） ——
        if (noteBlocks.isNotEmpty()) {
            canvas.drawText("航行日志", PAD, notesTop + 22f, paint(23f, NIGHT_GOLD, sans, bold = true).apply { letterSpacing = 0.2f })
            canvas.drawText(
                "LOG · ${"%02d".format(node.notes.size)} 篇",
                W - PAD, notesTop + 22f,
                paint(15f, withAlpha(NIGHT_CREAM, 0.45f), sans).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.12f },
            )
            var entryTop = notesTop + 44f
            noteBlocks.forEach { block ->
                val lineLeft = PAD + 16f
                val lineBottom = entryTop + block.entryH - 30f
                canvas.drawRect(lineLeft, entryTop + 4f, lineLeft + 4f, lineBottom, paint(withAlpha(NIGHT_GOLD, 0.62f)))
                val textLeft = PAD + 34f
                canvas.drawText(
                    ellipsize("${block.rel} · ${block.dateLabel}", paint(18f, withAlpha(NIGHT_CREAM, 0.5f), sans), 840f),
                    textLeft, entryTop + 22f,
                    paint(18f, withAlpha(NIGHT_CREAM, 0.5f), sans).apply { letterSpacing = 0.06f },
                )
                canvas.drawLayout(block.text, textLeft, entryTop + 38f)
                if (block.photos.isNotEmpty()) {
                    val photoTop = entryTop + 38f + block.text.height + 22f
                    val colW = (1012f - textLeft - 20f) / 2f
                    block.photos.forEachIndexed { i, bmp ->
                        val left = textLeft + i * (colW + 20f)
                        val dst = RectF(left, photoTop, left + colW, photoTop + block.photoH)
                        canvas.drawContain(bmp, dst, 12f, NIGHT_BG_MID)
                        canvas.drawRoundRect(dst, 12f, 12f, stroke(withAlpha(NIGHT_GOLD, 0.3f), 2f))
                        canvas.drawText(
                            "MEMORY · ${"%02d".format(i + 1)}",
                            left + colW / 2f, photoTop + block.photoH + 20f,
                            paint(13f, withAlpha(NIGHT_GOLD, 0.68f), sans).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.16f },
                        )
                    }
                }
                entryTop += block.entryH + 34f
            }
        }

        // —— 页脚 ——
        val fcx = W / 2f
        canvas.drawRect(fcx - 60f, footerTop + 24f, fcx + 60f, footerTop + 26f, paint(withAlpha(NIGHT_GOLD, 0.42f)))
        canvas.drawText("时光节点 · TIMEMARK", fcx, footerTop + 70f, paint(17f, withAlpha(0xFF9FB3C2.toInt(), 0.8f), sans).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.22f })
        canvas.drawText(
            "记录于 ${TimeMath.formatSolar(today)} · 愿每一段等待，都有星光。",
            fcx, footerTop + 108f,
            paint(18f, withAlpha(NIGHT_GOLD, 0.68f), sans).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.1f },
        )

        return savePoster(context, bitmap, "node_night_${node.id.take(8)}_${System.currentTimeMillis()}")
    }

    // =====================================================================
    // 素笺 · 极简
    // =====================================================================

    private class PlainNoteBlock(
        val text: StaticLayout,
        val photos: List<Bitmap>,
        val textW: Int,
        val blockH: Float,
        val shotHs: List<Float>,
    )

    private fun renderPlainNode(context: Context, node: TimeNode, timing: TimeMath.Timing, today: LocalDate): File {
        val todayOnly = isTodayOnly(node, timing)
        val seal = sealText(node, timing)
        val serial = serialOf(node)
        val created = TimeMath.createdDate(node)
        val target = timing.date
        val relCreated = TimeMath.relativeToAnchor(node, created)
        val checklist = node.checklist
        val moreChecklist = 0
        val innerW = 944f
        val notes = node.notes.sortedByDescending { it.createdAt }

        // —— 标题（左侧最多两行）——
        var titleLayout: StaticLayout? = null
        var titleSize = 112f
        val titleSizes = listOf(112f, 104f, 96f, 88f, 80f, 72f, 64f, 56f)
        // 优先找能把标题放进一行的最大字号，避免出现 「……之 / 旅」 这类孤字换行
        val singleLineSize = titleSizes.firstOrNull { size ->
            paint(size, PLAIN_INK, sansBold).measureText(node.title) <= 560f
        }
        if (singleLineSize != null) {
            titleLayout = layout(node.title, singleLineSize, PLAIN_INK, 560, bold = true, maxLines = 1, lineSpacingMul = 1.12f)
            titleSize = singleLineSize
        } else {
            for (size in titleSizes) {
                val candidate = layout(node.title, size, PLAIN_INK, 560, bold = true, maxLines = 2, lineSpacingMul = 1.12f)
                val ok = candidate.lineCount <= 2 && (candidate.lineCount < 2 || candidate.getEllipsisCount(1) == 0)
                if (ok || size == titleSizes.last()) {
                    titleLayout = candidate
                    titleSize = size
                    break
                }
            }
        }
        val title = titleLayout ?: layout(node.title, 56f, PLAIN_INK, 560, bold = true, maxLines = 2, lineSpacingMul = 1.12f)
        val titleTop = 156f
        val titleBottom = titleTop + title.height

        // —— 右侧大数字 ——
        val bigText = if (todayOnly) "今天" else abs(timing.days).toString()
        val unitText = if (todayOnly) "" else "天"
        val unitPaint = paint(32f, PLAIN_INK, sans, bold = true)
        val unitW = if (unitText.isEmpty()) 0f else unitPaint.measureText(unitText) + 10f
        val maxNumW = 338f - unitW
        var numSize = 280f
        val numPaint = paint(numSize, PLAIN_INK, sansLight)
        while (numPaint.measureText(bigText) > maxNumW && numSize > 96f) {
            numSize -= 6f
            numPaint.textSize = numSize
        }
        val numBaseline = 150f + numSize * 0.74f
        val capBaseline = numBaseline + 40f

        // —— 标签（标题下方小字）与三栏元信息 ——
        val hasPlainTags = node.tags.isNotEmpty()
        val tagsTop = titleBottom + 10f
        val metaTop = max(titleBottom + if (hasPlainTags) 34f else 0f, capBaseline) + 34f
        val photoTop = metaTop + 96f + 24f
        val cover = loadCover(context, node, sample = 1) ?: loadCover(context, node, sample = 2)
        // 有封面时高度按图片比例自适应（240..600）；没有封面时收矮为一条窄装饰带
        val bandH = if (cover != null) fitHeight(cover, innerW, 240f, 600f, 360f) else 160f
        val bandBottom = photoTop + bandH
        val figBaseline = bandBottom + 42f

        // —— 清单 ——
        val listTop = bandBottom + 90f
        val listHeaderH = 44f
        val rowH = 72f
        val listH = if (checklist.isNotEmpty()) listHeaderH + checklist.size * rowH + (if (moreChecklist > 0) 36f else 0f) else 0f
        var cursor = if (checklist.isNotEmpty()) listTop + listH + 46f else figBaseline + 44f

        // —— 随笔 ——
        val notesTop = cursor
        val notesBodyTop = notesTop + 44f + 28f
        val shotW = 272f
        val noteBlocks = notes.map { note ->
            val photos = note.photos.take(2).mapNotNull { loadBitmap(context, it, sample = 2) }
            val hasPhotos = photos.isNotEmpty()
            val textW = if (hasPhotos) 648 else 944
            val text = layout(
                note.content.trim(), 26f, PLAIN_INK, textW,
                typeface = sansMedium, lineSpacingMul = 1.55f,
            )
            val textBlockH = 30f + text.height + 6f
            val shotHs = photos.map { fitHeight(it, shotW, 144f, 300f, 144f) }
            val shotsH = when {
                shotHs.isEmpty() -> 0f
                shotHs.size >= 2 -> shotHs[0] + shotHs[1] + 16f
                else -> shotHs[0]
            }
            val blockH = max(textBlockH, shotsH)
            PlainNoteBlock(text, photos, textW, blockH, shotHs)
        }
        val notesH = if (noteBlocks.isNotEmpty()) {
            44f + 28f + noteBlocks.foldIndexed(0f) { i, acc, b -> acc + b.blockH + if (i != noteBlocks.lastIndex) 52f else 0f }
        } else 0f
        cursor = notesTop + notesH
        val footerTop = cursor + 18f
        val totalHeight = (footerTop + 112f).toInt()

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(PLAIN_BG)
        // 细点网格纸底纹
        val dot = paint(withAlpha(PLAIN_INK, 0.035f))
        var gx = 14f
        while (gx < W) {
            var gy = 14f
            while (gy < totalHeight) {
                canvas.drawCircle(gx, gy, 1.5f, dot)
                gy += 28f
            }
            gx += 28f
        }

        // 顶部刊头
        val plainTypeLabel = if (node.category.isCustom) "TIME MARK" else "TIME MARK · ${node.category.label}"
        canvas.drawText(plainTypeLabel, PAD, 64f, paint(17f, PLAIN_INK, sans, bold = true).apply { letterSpacing = 0.24f })
        canvas.drawText("NO. $serial — ${target.year}", W - PAD, 64f, paint(15f, PLAIN_GRAY, sans).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.16f })
        canvas.drawRect(PAD, 106f, W - PAD, 108f, paint(PLAIN_INK))

        // 标题
        canvas.drawLayout(title, 64f, titleTop)
        if (hasPlainTags) {
            val tagLine = node.tags.joinToString("  ") { "#$it" }
            val tagPaint = paint(20f, PLAIN_GRAY, sansMedium).apply { letterSpacing = 0.04f }
            canvas.drawText(ellipsize(tagLine, tagPaint, 900f), PAD, tagsTop + 20f, tagPaint)
        }

        // 大数字（右侧细体）
        val totalNumW = numPaint.measureText(bigText) + unitW
        val numRight = W - PAD
        val numStart = numRight - totalNumW
        canvas.drawText(bigText, numStart, numBaseline, numPaint)
        if (unitText.isNotEmpty()) {
            canvas.drawText(unitText, numStart + numPaint.measureText(bigText) + 10f, numBaseline - 4f, unitPaint)
        }
        canvas.drawText(countLabel(node, timing), numRight, capBaseline, paint(19f, PLAIN_GRAY, sans).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.06f })

        // 三栏元信息（第一栏：旅行与自定义写「出发」，其余倒数类型写类型名如「生日 / 考试」）
        val firstColLabel = if (node.kind == NodeKind.COUNTDOWN) {
            if (node.category.isCustom || node.category == NodeCategory.TRAVEL) "出发" else node.category.label
        } else "开始"
        val metaCols = listOf(
            Triple(68f, firstColLabel, dateDot(target)),
            Triple(320f, "创建", dateDot(created)),
            Triple(572f, "状态", "$seal · $relCreated"),
        )
        metaCols.forEachIndexed { index, (x, label, value) ->
            val colW = when (index) { 0 -> 236f; 1 -> 236f; else -> 440f }
            canvas.drawRect(x, metaTop, x + colW - 12f, metaTop + 2f, paint(PLAIN_INK))
            canvas.drawText(label, x, metaTop + 32f, paint(15f, PLAIN_GRAY, sans).apply { letterSpacing = 0.16f })
            val vp = paint(22f, PLAIN_INK, sansMedium)
            canvas.drawText(ellipsize(value, vp, colW - 16f), x, metaTop + 74f, vp)
        }

        // 内嵌插图（左右留出纸边，不再通栏占满半屏）
        val bandRect = RectF(PAD, photoTop, W - PAD, photoTop + bandH)
        val bandSave = canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(bandRect, 8f, 8f, Path.Direction.CW) })
        if (cover != null) {
            canvas.drawContain(cover, bandRect, bg = 0xFFF2E9DC.toInt())
        } else {
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    bandRect.left, bandRect.top, bandRect.right, bandRect.bottom,
                    intArrayOf(0xFFF8F1E8.toInt(), 0xFFF2E9DC.toInt(), 0xFFE4EAE5.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(bandRect, bg)
            drawGlow(canvas, W * 0.72f, bandRect.top + 140f, 420f, 0x66A9DFC3, 0x00C8EED9)
            drawGlow(canvas, W * 0.26f, bandRect.top + 90f, 340f, 0x55C9BCEB, 0x00C9BCEB)
            drawGlow(canvas, W * 0.66f, bandRect.bottom - 60f, 340f, 0x55F1C8B6, 0x00F1C8B6)
        }
        canvas.restoreToCount(bandSave)
        canvas.drawRoundRect(bandRect, 8f, 8f, stroke(withAlpha(PLAIN_INK, 0.14f), 1.5f))

        // 图注行
        canvas.drawText("FIG. 01", PAD, figBaseline, paint(14f, PLAIN_INK, mono, bold = true).apply { letterSpacing = 0.1f })
        canvas.drawText(
            "记忆切片 · ${TimeMath.formatSolar(target)}",
            W / 2f, figBaseline,
            paint(14f, PLAIN_GRAY, sans).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.14f },
        )
        canvas.drawText(
            if (todayOnly) "TODAY" else "${abs(timing.days)} DAYS",
            W - PAD, figBaseline,
            paint(14f, PLAIN_GRAY, sans).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.14f },
        )

        // —— 清单（编号索引）——
        if (checklist.isNotEmpty()) {
            canvas.drawText("清单", PAD, listTop + 28f, paint(25f, PLAIN_INK, sans, bold = true).apply { letterSpacing = 0.24f })
            canvas.drawText(
                "CHECKLIST — ${node.checklistDone} / ${node.checklist.size}",
                W - PAD, listTop + 28f,
                paint(14f, PLAIN_GRAY, mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.08f },
            )
            canvas.drawRect(PAD, listTop + listHeaderH - 2f, W - PAD, listTop + listHeaderH, paint(PLAIN_INK))
            checklist.forEachIndexed { index, item ->
                val rowTop = listTop + listHeaderH + index * rowH
                canvas.drawText("%02d".format(index + 1), PAD, rowTop + 45f, paint(17f, PLAIN_TER, mono))
                val tp = paint(24f, if (item.done) PLAIN_TER else PLAIN_INK, sans).apply { isStrikeThruText = item.done }
                canvas.drawText(ellipsize(item.text, tp, 736f), 116f, rowTop + 46f, tp)
                canvas.drawText(
                    if (item.done) "DONE" else "TODO",
                    W - PAD, rowTop + 46f,
                    paint(13f, if (item.done) PLAIN_TER else PLAIN_GRAY, mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.12f },
                )
                canvas.drawRect(PAD, rowTop + rowH, W - PAD, rowTop + rowH + 1.5f, paint(PLAIN_LINE))
            }
            if (moreChecklist > 0) {
                canvas.drawText(
                    "还有 $moreChecklist 项未展示",
                    PAD, listTop + listHeaderH + checklist.size * rowH + 28f,
                    paint(16f, PLAIN_GRAY, sans),
                )
            }
        }

        // —— 随笔（引文 + 右侧小图）——
        if (noteBlocks.isNotEmpty()) {
            canvas.drawText("随笔", PAD, notesTop + 28f, paint(25f, PLAIN_INK, sans, bold = true).apply { letterSpacing = 0.24f })
            canvas.drawText(
                "NOTES — ${"%02d".format(node.notes.size)} 篇",
                W - PAD, notesTop + 28f,
                paint(14f, PLAIN_GRAY, mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.08f },
            )
            canvas.drawRect(PAD, notesTop + 42f, W - PAD, notesTop + 44f, paint(PLAIN_INK))
            var blockTop = notesBodyTop
            noteBlocks.forEachIndexed { index, block ->
                val note = notes[index]
                val noteDate = Instant.ofEpochMilli(note.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
                val rel = TimeMath.relativeToAnchor(node, noteDate)
                val dateLabel = TimeMath.noteDateLabel(note.createdAt, today)
                canvas.drawText(
                    ellipsize("$rel · $dateLabel", paint(16f, PLAIN_GRAY, mono), block.textW.toFloat()),
                    PAD, blockTop + 14f,
                    paint(16f, PLAIN_GRAY, mono).apply { letterSpacing = 0.04f },
                )
                canvas.drawLayout(block.text, PAD, blockTop + 30f)
                if (block.photos.isNotEmpty()) {
                    val shotX = W - PAD - shotW
                    var shotTop = blockTop
                    block.photos.forEachIndexed { i, bmp ->
                        val h = block.shotHs.getOrElse(i) { 144f }
                        val dst = RectF(shotX, shotTop, shotX + shotW, shotTop + h)
                        canvas.drawContain(bmp, dst, 4f, 0xFFEFECE5.toInt())
                        shotTop += h + 16f
                    }
                }
                if (index != noteBlocks.lastIndex) {
                    val lineY = blockTop + block.blockH + 26f
                    canvas.drawRect(PAD, lineY, W - PAD, lineY + 1.5f, paint(PLAIN_LINE))
                    blockTop += block.blockH + 52f
                }
            }
        }

        // —— 页脚 ——
        canvas.drawRect(PAD, footerTop, W - PAD, footerTop + 2f, paint(PLAIN_INK))
        canvas.drawText("时光节点 · TIMEMARK", PAD, footerTop + 38f, paint(14f, PLAIN_GRAY, sans).apply { letterSpacing = 0.2f })
        canvas.drawText("素笺 · 记录于 ${dateDot(today)}", W - PAD, footerTop + 38f, paint(14f, PLAIN_GRAY, sans).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.16f })

        return savePoster(context, bitmap, "node_plain_${node.id.take(8)}_${System.currentTimeMillis()}")
    }

    // =====================================================================
    // 长河长图 · 三套底纹（手账版由 PosterRenderer 负责）
    // =====================================================================

    /** 长河卡片上的类型 + 标签小字：如「生日 · #家人 #妈妈」；自定义且无标签时为空 */
    private fun riverMetaLabel(node: TimeNode): String = buildList {
        if (!node.category.isCustom) add(node.category.label)
        if (node.tags.isNotEmpty()) add(node.tags.take(2).joinToString(" ") { "#$it" })
    }.joinToString(" · ")

    fun renderRiverThemed(context: Context, nodes: List<TimeNode>, today: LocalDate, style: PosterStyle): File {
        val entries = nodes
            .map { node -> node to TimeMath.timing(node, today) }
            .sortedWith(
                compareByDescending<Pair<TimeNode, TimeMath.Timing>> { it.second.date }
                    .thenByDescending { it.first.createdAt },
            )
        val grouped = entries.groupBy { it.second.date.year }.toSortedMap(compareByDescending { it })
        return when (style) {
            PosterStyle.KRAFT -> renderKraftRiver(context, entries, grouped, today)
            PosterStyle.NIGHT -> renderNightRiver(context, entries, grouped, today)
            else -> renderPlainRiver(context, entries, grouped, today)
        }
    }

    private fun riverSummary(node: TimeNode): String {
        val parts = mutableListOf<String>()
        if (node.checklist.isNotEmpty()) parts += "清单 ${node.checklistDone}/${node.checklist.size}"
        if (node.notes.isNotEmpty()) parts += "随笔 ${node.notes.size} 篇"
        return if (parts.isEmpty()) "只有日期，也值得记下" else parts.joinToString(" · ")
    }

    // —— 牛皮纸 · 旧地图航线 ——
    private fun renderKraftRiver(
        context: Context,
        entries: List<Pair<TimeNode, TimeMath.Timing>>,
        grouped: Map<Int, List<Pair<TimeNode, TimeMath.Timing>>>,
        today: LocalDate,
    ): File {
        val total = entries.size
        val earliest = entries.minByOrNull { it.second.date }?.second?.date ?: today
        val latest = entries.maxByOrNull { it.second.date }?.second?.date ?: today
        val spanDays = abs(ChronoUnit.DAYS.between(earliest, latest))

        val bodyTop = RIVER_BODY_TOP
        val cardLeft = 196f
        val cardW = W - PAD - cardLeft
        val cardH = 252f
        val cardGap = 34f
        val yearHeaderH = 112f
        val yearGap = 34f
        val routeX = 128f

        var measure = bodyTop
        grouped.keys.forEach { year ->
            measure += yearHeaderH + (grouped[year]?.size ?: 0) * (cardH + cardGap) + yearGap
        }
        val lastBottom = if (grouped.isEmpty()) bodyTop else measure - yearGap - cardGap
        val footerTop = lastBottom + 40f
        val totalHeight = (footerTop + 190f).toInt()

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(KRAFT_BG)
        drawKraftTexture(canvas, totalHeight)
        drawGlow(canvas, W * 0.16f, 30f, 760f, 0x66FFF6E4, 0x00FFF6E4)
        drawGlow(canvas, W * 0.98f, totalHeight - 60f, 700f, 0x33905F26, 0x00905F26)

        // —— 地图标题框（cartouche）——
        val frame = RectF(56f, 84f, W - 56f, 464f)
        canvas.drawRoundRect(RectF(frame.left + 4f, frame.top + 14f, frame.right - 4f, frame.bottom + 14f), 18f, 18f, paint(0x333A2A1B))
        canvas.drawRoundRect(frame, 18f, 18f, paint(KRAFT_PAPER))
        canvas.drawRoundRect(frame, 18f, 18f, outline(KRAFT_INK, 0.42f, 3f))
        canvas.drawRoundRect(RectF(frame.left + 12f, frame.top + 12f, frame.right - 12f, frame.bottom - 12f), 10f, 10f, outline(KRAFT_INK, 0.2f, 1.5f))

        canvas.drawText("ROUTE MAP · 旧地图航线", frame.left + 40f, frame.top + 50f, paint(15f, KRAFT_BROWN, sans, bold = true).apply { letterSpacing = 0.14f })
        canvas.drawText("STATIONS · ${"%02d".format(total)}", frame.right - 40f, frame.top + 50f, paint(15f, KRAFT_BROWN, sans, bold = true).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.12f })

        canvas.drawText("长河", frame.left + 40f, frame.top + 204f, paint(116f, KRAFT_DEEP, serifBold))
        canvas.drawText("把走过的日子，铺成一条回望的航线", frame.left + 44f, frame.top + 254f, paint(22f, KRAFT_BROWN, serif))

        // 罗盘
        val compCx = frame.right - 132f
        val compCy = frame.top + 166f
        val compR = 58f
        canvas.drawCircle(compCx, compCy, compR, outline(KRAFT_INK, 0.38f, 2f))
        canvas.drawCircle(compCx, compCy, compR - 10f, outline(KRAFT_INK, 0.2f, 1.2f))
        val starPath = Path().apply {
            moveTo(compCx, compCy - compR + 8f)
            lineTo(compCx + 11f, compCy - 11f)
            lineTo(compCx + compR - 8f, compCy)
            lineTo(compCx + 11f, compCy + 11f)
            lineTo(compCx, compCy + compR - 8f)
            lineTo(compCx - 11f, compCy + 11f)
            lineTo(compCx - compR + 8f, compCy)
            lineTo(compCx - 11f, compCy - 11f)
            close()
        }
        canvas.drawPath(starPath, paint(KRAFT_RED))
        canvas.drawCircle(compCx, compCy, 5f, paint(KRAFT_PAPER))
        canvas.drawText("N", compCx, compCy - compR - 12f, paint(14f, KRAFT_BROWN, sans, bold = true).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.1f })

        drawDashedLine(canvas, frame.left + 32f, frame.top + 292f, frame.right - 32f, frame.top + 292f, withAlpha(KRAFT_INK, 0.3f), 2.5f, 8f, 7f)
        val infoBaseline = frame.top + 340f
        canvas.drawText("始于 ${dateDot(earliest)}", frame.left + 40f, infoBaseline, paint(16f, KRAFT_BROWN, sans, bold = true).apply { letterSpacing = 0.04f })
        canvas.drawText("全程 ${spanDays} 天 · ${grouped.size} 个年份", W / 2f, infoBaseline, paint(16f, KRAFT_BROWN, sans).apply { textAlign = Paint.Align.CENTER })
        canvas.drawText("记录于 ${dateDot(today)}", frame.right - 40f, infoBaseline, paint(16f, KRAFT_BROWN, sans, bold = true).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.04f })

        // —— 航线虚线 ——
        drawDashedLine(canvas, routeX, bodyTop + 16f, routeX, footerTop - 20f, withAlpha(KRAFT_INK, 0.42f), 3f, 10f, 9f)

        var cursor = bodyTop
        var station = 0
        grouped.forEach { (year, list) ->
            // 路标
            val plate = RectF(PAD, cursor + 14f, PAD + 176f, cursor + 86f)
            canvas.drawRoundRect(RectF(plate.left + 2f, plate.top + 6f, plate.right - 2f, plate.bottom + 6f), 8f, 8f, paint(0x223A2A1B))
            canvas.drawRoundRect(plate, 8f, 8f, paint(KRAFT_RED))
            canvas.drawText("$year", plate.left + 18f, plate.bottom - 20f, paint(42f, KRAFT_CARD, serifBold).apply { letterSpacing = 0.02f })
            canvas.drawText("YEAR · ${list.size} 站", plate.right + 24f, cursor + 58f, paint(15f, KRAFT_BROWN, sans, bold = true).apply { letterSpacing = 0.14f })
            drawDashedLine(canvas, plate.right + 230f, cursor + 52f, W - PAD, cursor + 52f, withAlpha(KRAFT_INK, 0.3f), 2f, 7f, 6f)
            cursor += yearHeaderH

            list.forEach { (node, timing) ->
                station++
                val top = cursor
                val seal = sealText(node, timing)
                val mark = statusShortMark(node, timing)
                val created = TimeMath.createdDate(node)
                val relCreated = TimeMath.relativeToAnchor(node, created)
                val target = timing.date
                val todayOnly = isTodayOnly(node, timing)

                // 日期石 + 连接线
                val markerY = top + cardH / 2f
                drawDashedLine(canvas, routeX + 26f, markerY, cardLeft - 4f, markerY, withAlpha(KRAFT_INK, 0.32f), 2f, 6f, 6f)
                canvas.drawCircle(routeX, markerY, 26f, paint(KRAFT_BG))
                canvas.drawCircle(routeX, markerY, 24f, paint(KRAFT_PAPER))
                canvas.drawCircle(routeX, markerY, 24f, stroke(KRAFT_RED, 2.5f))
                canvas.drawText(shortMD(target), routeX, markerY + 4.5f, paint(12f, KRAFT_RED, mono, bold = true).apply { textAlign = Paint.Align.CENTER })

                // 车票卡片
                val rect = RectF(cardLeft, top, cardLeft + cardW, top + cardH)
                canvas.drawRoundRect(RectF(rect.left + 3f, rect.top + 10f, rect.right - 3f, rect.bottom + 10f), 12f, 12f, paint(0x2E3A2A1B))
                canvas.drawRoundRect(rect, 12f, 12f, paint(KRAFT_PAPER))
                canvas.drawRoundRect(rect, 12f, 12f, outline(KRAFT_INK, 0.14f, 2f))

                val left = cardLeft + 34f
                val right = rect.right - 34f
                val kraftRiverMeta = riverMetaLabel(node)
                canvas.drawText(
                    "STATION ${"%02d".format(station)} · " + if (kraftRiverMeta.isNotEmpty()) kraftRiverMeta else "NO. ${serialOf(node)}",
                    left, top + 44f, paint(14f, KRAFT_BROWN, mono, bold = true).apply { letterSpacing = 0.08f },
                )
                canvas.drawText("$seal · $mark", right, top + 44f, paint(14f, KRAFT_BROWN, sans, bold = true).apply { textAlign = Paint.Align.RIGHT })

                val titleMaxW = cardW - 68f - 232f
                val titleSize = fitTextSize(node.title, 46f, 30f, titleMaxW, serifBold)
                canvas.drawText(ellipsize(node.title, paint(titleSize, KRAFT_DEEP, serifBold), titleMaxW), left, top + 106f, paint(titleSize, KRAFT_DEEP, serifBold))
                canvas.drawText(
                    ellipsize("创建于 ${dateDot(created)} · $relCreated", paint(17f, KRAFT_BROWN, sans), titleMaxW),
                    left, top + 142f, paint(17f, KRAFT_BROWN, sans),
                )

                // 大数字
                val bigText = if (todayOnly) "今天" else abs(timing.days).toString()
                val unit = if (todayOnly) "" else "天"
                val unitP = paint(26f, KRAFT_BROWN, sans)
                val unitW = if (unit.isEmpty()) 0f else unitP.measureText(unit) + 8f
                var numSize = if (todayOnly) 72f else 98f
                val numP = paint(numSize, KRAFT_DEEP, serif).apply { textAlign = Paint.Align.RIGHT }
                val limit = 236f - unitW
                while (numP.measureText(bigText) > limit && numSize > 52f) {
                    numSize -= 4f
                    numP.textSize = numSize
                }
                canvas.drawText(bigText, right - unitW, top + 132f, numP)
                if (unit.isNotEmpty()) {
                    unitP.textAlign = Paint.Align.RIGHT
                    canvas.drawText(unit, right, top + 124f, unitP)
                }
                canvas.drawText(countLabel(node, timing), right, top + 160f, paint(13f, KRAFT_BROWN, sans).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.06f })

                drawDashedLine(canvas, left, top + 172f, right, top + 172f, withAlpha(KRAFT_INK, 0.28f), 2.5f, 8f, 7f)
                val footBaseline = top + 214f
                canvas.drawText("✦ ${journeyLine(node, timing)}", left, footBaseline, paint(18f, KRAFT_BROWN, sans, bold = true).apply { letterSpacing = 0.02f })
                canvas.drawText(riverSummary(node), right, footBaseline, paint(16f, KRAFT_BROWN, sans).apply { textAlign = Paint.Align.RIGHT })

                cursor += cardH + cardGap
            }
            cursor += yearGap
        }

        // —— 页脚 ——
        drawDashedLine(canvas, PAD, footerTop, W - PAD, footerTop, withAlpha(KRAFT_INK, 0.4f), 3f, 9f, 8f)
        canvas.drawText("时光节点 · TIMEMARK", PAD, footerTop + 46f, paint(16f, KRAFT_BROWN, sans, bold = true).apply { letterSpacing = 0.18f })
        canvas.drawText("旧地图航线 · 记录于 ${dateDot(today)}", W - PAD, footerTop + 46f, paint(15f, KRAFT_BROWN, sans).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.06f })
        canvas.drawText("从 ${dateDot(earliest)} 到 ${dateDot(today)}，共走过 $spanDays 天。", W / 2f, footerTop + 104f, paint(19f, KRAFT_INK, serif).apply { textAlign = Paint.Align.CENTER })

        return savePoster(context, bitmap, "river_kraft_${System.currentTimeMillis()}")
    }

    // —— 夜航 · 星河轨迹 ——
    private fun renderNightRiver(
        context: Context,
        entries: List<Pair<TimeNode, TimeMath.Timing>>,
        grouped: Map<Int, List<Pair<TimeNode, TimeMath.Timing>>>,
        today: LocalDate,
    ): File {
        val total = entries.size
        val earliest = entries.minByOrNull { it.second.date }?.second?.date ?: today
        val latest = entries.maxByOrNull { it.second.date }?.second?.date ?: today
        val spanDays = abs(ChronoUnit.DAYS.between(earliest, latest))

        val bodyTop = 520f
        val cardLeft = 186f
        val cardW = W - PAD - cardLeft
        val cardH = 248f
        val cardGap = 34f
        val yearHeaderH = 112f
        val yearGap = 30f
        val routeX = 118f

        var measure = bodyTop
        grouped.keys.forEach { year ->
            measure += yearHeaderH + (grouped[year]?.size ?: 0) * (cardH + cardGap) + yearGap
        }
        val lastBottom = if (grouped.isEmpty()) bodyTop else measure - yearGap - cardGap
        val footerTop = lastBottom + 44f
        val totalHeight = (footerTop + 190f).toInt()

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, totalHeight.toFloat(),
                intArrayOf(NIGHT_BG_DARK, NIGHT_BG_MID, NIGHT_BG_LIGHT),
                floatArrayOf(0f, 0.46f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, W, totalHeight.toFloat(), bgPaint)

        // 星点
        val rnd = Random(20261215L)
        var si = 0
        while (si < 150) {
            val sx = rnd.nextFloat() * W
            val sy = rnd.nextFloat() * totalHeight
            val sr = 1.1f + rnd.nextFloat() * 1.8f
            val sa = 0.14f + rnd.nextFloat() * 0.4f
            canvas.drawCircle(sx, sy, sr, paint(withAlpha(0xFFFFFFFF.toInt(), sa)))
            si++
        }
        drawGlow(canvas, W * 0.16f, 120f, 520f, 0x334E8C96, 0x004E8C96)
        drawGlow(canvas, W * 0.88f, totalHeight * 0.58f, 480f, 0x22D9A35F, 0x00D9A35F)
        drawGlow(canvas, W * 0.12f, totalHeight - 120f, 440f, 0x224E8C96, 0x004E8C96)

        // —— 页眉 ——
        canvas.drawText("NIGHT VOYAGE · 星河轨迹", PAD, 70f, paint(15f, NIGHT_GOLD, sans, bold = true).apply { letterSpacing = 0.16f })
        canvas.drawText("STARS · ${"%02d".format(total)}", W - PAD, 70f, paint(14f, withAlpha(NIGHT_CREAM, 0.6f), mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.12f })
        canvas.drawText("长河", PAD, 226f, paint(108f, NIGHT_CREAM, serifBold))
        canvas.drawText("把走过的日子，连成一条星河", PAD + 4f, 278f, paint(22f, withAlpha(NIGHT_CREAM, 0.62f), serif))

        // 月牙
        val layer = canvas.saveLayer(0f, 0f, W, 430f, null)
        canvas.drawCircle(948f, 150f, 44f, paint(NIGHT_GOLD))
        val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        canvas.drawCircle(966f, 138f, 39f, clear)
        canvas.restoreToCount(layer)

        // 统计
        val stats = listOf("STARS" to "$total", "YEARS" to "${grouped.size}", "DAYS" to "$spanDays")
        stats.forEachIndexed { index, (label, value) ->
            val x = PAD + index * 214f
            canvas.drawText(value, x, 366f, paint(46f, NIGHT_GOLD, serif))
            canvas.drawText(label, x + 2f, 398f, paint(13f, withAlpha(NIGHT_CREAM, 0.5f), sans).apply { letterSpacing = 0.2f })
        }
        canvas.drawText("始于 ${dateDot(earliest)}", W - PAD, 352f, paint(15f, withAlpha(NIGHT_CREAM, 0.58f), mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.06f })
        canvas.drawText("至今 ${dateDot(today)}", W - PAD, 382f, paint(15f, withAlpha(NIGHT_CREAM, 0.58f), mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.06f })

        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                PAD, 0f, W - PAD, 0f,
                intArrayOf(0x00D9A35F, 0x66D9A35F, 0x00D9A35F),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(PAD, 444f, W - PAD, 446f, rulePaint)
        sparkle(canvas, W - 86f, 444f, 8f, withAlpha(NIGHT_GOLD, 0.9f))

        // —— 星轨 ——
        val routePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.5f
            shader = LinearGradient(
                0f, bodyTop, 0f, footerTop,
                intArrayOf(0x00D9A35F, 0x99D9A35F.toInt(), 0x99D9A35F.toInt(), 0x00D9A35F),
                floatArrayOf(0f, 0.1f, 0.88f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawLine(routeX, bodyTop, routeX, footerTop, routePaint)

        var cursor = bodyTop
        var starNo = 0
        grouped.forEach { (year, list) ->
            val starY = cursor + 50f
            drawGlow(canvas, routeX, starY, 34f, 0x66D9A35F, 0x00D9A35F)
            sparkle(canvas, routeX, starY, 11f, NIGHT_GOLD)
            canvas.drawCircle(routeX, starY, 3.5f, paint(NIGHT_WHITE))

            canvas.drawText("$year", PAD + 178f, cursor + 68f, paint(38f, NIGHT_CREAM, serifBold))
            canvas.drawText("YEAR · ${list.size} 颗星", PAD + 326f, cursor + 64f, paint(14f, withAlpha(NIGHT_GOLD, 0.86f), sans, bold = true).apply { letterSpacing = 0.16f })
            canvas.drawRect(PAD + 178f, cursor + 96f, W - PAD, cursor + 97.5f, paint(withAlpha(NIGHT_GOLD, 0.14f)))
            cursor += yearHeaderH

            list.forEach { (node, timing) ->
                starNo++
                val top = cursor
                val seal = sealText(node, timing)
                val mark = statusShortMark(node, timing)
                val created = TimeMath.createdDate(node)
                val relCreated = TimeMath.relativeToAnchor(node, created)
                val todayOnly = isTodayOnly(node, timing)

                // 节点星
                val nodeStarY = top + cardH / 2f
                drawGlow(canvas, routeX, nodeStarY, 36f, 0x55D9A35F, 0x00D9A35F)
                sparkle(canvas, routeX, nodeStarY, 12f, NIGHT_GOLD)
                canvas.drawCircle(routeX, nodeStarY, 4f, paint(NIGHT_WHITE))
                drawDashedLine(canvas, routeX + 18f, nodeStarY, cardLeft - 4f, nodeStarY, withAlpha(NIGHT_GOLD, 0.28f), 2f, 5f, 7f)

                val rect = RectF(cardLeft, top, cardLeft + cardW, top + cardH)
                canvas.drawRoundRect(rect, 18f, 18f, paint(withAlpha(0xFFFFFFFF.toInt(), 0.045f)))
                canvas.drawRoundRect(rect, 18f, 18f, stroke(withAlpha(NIGHT_GOLD, 0.18f), 1.6f))

                val left = cardLeft + 32f
                val right = rect.right - 32f
                val nightRiverMeta = riverMetaLabel(node)
                canvas.drawText(
                    "STAR ${"%02d".format(starNo)} · " + if (nightRiverMeta.isNotEmpty()) nightRiverMeta else seal,
                    left, top + 46f, paint(13f, withAlpha(NIGHT_GOLD, 0.88f), sans, bold = true).apply { letterSpacing = 0.16f },
                )
                canvas.drawText("$mark · ${serialOf(node)}", right, top + 46f, paint(13f, withAlpha(NIGHT_GOLD, 0.88f), mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.1f })

                val titleMaxW = cardW - 64f - 212f
                val titleSize = fitTextSize(node.title, 46f, 30f, titleMaxW, serifBold)
                canvas.drawText(ellipsize(node.title, paint(titleSize, NIGHT_WHITE, serifBold), titleMaxW), left, top + 108f, paint(titleSize, NIGHT_WHITE, serifBold))
                canvas.drawText(
                    ellipsize("创建于 ${dateDot(created)} · $relCreated", paint(17f, withAlpha(NIGHT_CREAM, 0.55f), sans), titleMaxW),
                    left, top + 142f, paint(17f, withAlpha(NIGHT_CREAM, 0.55f), sans),
                )

                // 金色大数字
                val bigText = if (todayOnly) "今天" else abs(timing.days).toString()
                val unit = if (todayOnly) "" else "天"
                val unitP = paint(24f, withAlpha(NIGHT_GOLD, 0.88f), sans)
                val unitW = if (unit.isEmpty()) 0f else unitP.measureText(unit) + 6f
                var numSize = if (todayOnly) 64f else 100f
                val numP = paint(numSize, NIGHT_GOLD, serif).apply { textAlign = Paint.Align.RIGHT }
                val limit = 204f - unitW
                while (numP.measureText(bigText) > limit && numSize > 48f) {
                    numSize -= 4f
                    numP.textSize = numSize
                }
                canvas.drawText(bigText, right - unitW, top + 130f, numP)
                if (unit.isNotEmpty()) {
                    unitP.textAlign = Paint.Align.RIGHT
                    canvas.drawText(unit, right, top + 122f, unitP)
                }
                canvas.drawText(countLabel(node, timing), right, top + 160f, paint(13f, withAlpha(NIGHT_GOLD, 0.82f), sans).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.06f })

                canvas.drawRect(left, top + 174f, right, top + 175.5f, paint(withAlpha(NIGHT_GOLD, 0.14f)))
                val footBaseline = top + 212f
                sparkle(canvas, left + 7f, footBaseline - 6f, 6f, withAlpha(NIGHT_GOLD, 0.9f))
                canvas.drawText(ellipsize(journeyLine(node, timing), paint(18f, withAlpha(NIGHT_CREAM, 0.84f), sans), 430f), left + 24f, footBaseline, paint(18f, withAlpha(NIGHT_CREAM, 0.84f), sans))
                canvas.drawText(riverSummary(node), right, footBaseline, paint(15f, withAlpha(NIGHT_CREAM, 0.5f), sans).apply { textAlign = Paint.Align.RIGHT })

                cursor += cardH + cardGap
            }
            cursor += yearGap
        }

        // —— 页脚 ——
        drawGlow(canvas, W / 2f, footerTop + 8f, 120f, 0x55D9A35F, 0x00D9A35F)
        canvas.drawRect(W / 2f - 32f, footerTop + 6f, W / 2f + 32f, footerTop + 8f, paint(withAlpha(NIGHT_GOLD, 0.8f)))
        canvas.drawText("时光节点 · TIMEMARK", W / 2f, footerTop + 52f, paint(15f, withAlpha(NIGHT_CREAM, 0.82f), sans, bold = true).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.2f })
        canvas.drawText("星河轨迹 · 记录于 ${dateDot(today)}", W / 2f, footerTop + 84f, paint(14f, withAlpha(NIGHT_CREAM, 0.46f), mono).apply { textAlign = Paint.Align.CENTER; letterSpacing = 0.1f })
        canvas.drawText("愿每一段等待，都有星光。", W / 2f, footerTop + 132f, paint(20f, withAlpha(NIGHT_CREAM, 0.82f), serif).apply { textAlign = Paint.Align.CENTER })

        return savePoster(context, bitmap, "river_night_${System.currentTimeMillis()}")
    }

    // —— 素笺 · 极简时间线 ——
    private fun renderPlainRiver(
        context: Context,
        entries: List<Pair<TimeNode, TimeMath.Timing>>,
        grouped: Map<Int, List<Pair<TimeNode, TimeMath.Timing>>>,
        today: LocalDate,
    ): File {
        val total = entries.size
        val earliest = entries.minByOrNull { it.second.date }?.second?.date ?: today
        val latest = entries.maxByOrNull { it.second.date }?.second?.date ?: today
        val spanDays = abs(ChronoUnit.DAYS.between(earliest, latest))

        val bodyTop = 452f
        val lineX = 122f
        val left = 168f
        val right = W - PAD
        val entryH = 168f
        val yearH = 104f
        val yearGap = 40f

        var measure = bodyTop
        grouped.keys.forEach { year ->
            measure += yearH + (grouped[year]?.size ?: 0) * entryH + yearGap
        }
        val lastBottom = if (grouped.isEmpty()) bodyTop else measure - yearGap - 12f
        val footerTop = lastBottom + 44f
        val totalHeight = (footerTop + 112f).toInt()

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(PLAIN_BG)
        val dot = paint(withAlpha(PLAIN_INK, 0.035f))
        var gx = 14f
        while (gx < W) {
            var gy = 14f
            while (gy < totalHeight) {
                canvas.drawCircle(gx, gy, 1.5f, dot)
                gy += 28f
            }
            gx += 28f
        }

        // —— 刊头 ——
        canvas.drawText("TIME MARK", PAD, 64f, paint(17f, PLAIN_INK, sans, bold = true).apply { letterSpacing = 0.24f })
        canvas.drawText("TIMELINE — ${"%02d".format(total)} NODES", W - PAD, 64f, paint(14f, PLAIN_GRAY, mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.12f })
        canvas.drawRect(PAD, 106f, W - PAD, 108f, paint(PLAIN_INK))

        canvas.drawText("长河", PAD, 252f, paint(108f, PLAIN_INK, serifBold))
        canvas.drawText("按时间排列的 $total 个节点，从最近的一天回望。", PAD + 4f, 302f, paint(20f, PLAIN_GRAY, sans))
        canvas.drawText("始于 ${dateDot(earliest)}", W - PAD, 166f, paint(15f, PLAIN_GRAY, mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.06f })
        canvas.drawText("至今 ${dateDot(today)}", W - PAD, 198f, paint(15f, PLAIN_GRAY, mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.06f })
        canvas.drawText("跨度 $spanDays 天", W - PAD, 230f, paint(15f, PLAIN_GRAY, mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.06f })

        canvas.drawText("TIMELINE", PAD, 394f, paint(13f, PLAIN_INK, mono, bold = true).apply { letterSpacing = 0.2f })
        canvas.drawText("按时间倒序 · ${grouped.size} 个年份", W - PAD, 394f, paint(13f, PLAIN_GRAY, mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.08f })
        canvas.drawRect(PAD, 404f, W - PAD, 405.5f, paint(PLAIN_LINE))

        // 时间轴线
        canvas.drawRect(lineX - 0.75f, bodyTop, lineX + 0.75f, footerTop - 24f, paint(PLAIN_LINE))

        var cursor = bodyTop
        var index = 0
        grouped.forEach { (year, list) ->
            // 年份
            val yearCenter = cursor + 54f
            canvas.drawCircle(lineX, yearCenter, 8f, paint(PLAIN_INK))
            canvas.drawText("$year", left, cursor + 72f, paint(56f, PLAIN_INK, serifBold))
            canvas.drawText("${list.size} 个节点", right, cursor + 68f, paint(13f, PLAIN_GRAY, mono).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.08f })
            canvas.drawRect(left, cursor + 92f, right, cursor + 93.5f, paint(PLAIN_LINE))
            cursor += yearH

            list.forEach { (node, timing) ->
                index++
                val top = cursor
                val seal = sealText(node, timing)
                val mark = statusShortMark(node, timing)
                val created = TimeMath.createdDate(node)
                val relCreated = TimeMath.relativeToAnchor(node, created)
                val target = timing.date
                val todayOnly = isTodayOnly(node, timing)

                val centerY = top + 62f
                canvas.drawCircle(lineX, centerY, 5f, paint(PLAIN_BG))
                canvas.drawCircle(lineX, centerY, 5f, stroke(PLAIN_INK, 2f))

                canvas.drawText("%02d".format(index), PAD, top + 24f, paint(14f, PLAIN_TER, mono).apply { letterSpacing = 0.06f })
                canvas.drawText("${dateDot(target)} ${weekdayCn(target)} · $mark · $seal", left, top + 24f, paint(14f, PLAIN_GRAY, mono).apply { letterSpacing = 0.04f })

                val titleMaxW = right - left - 226f
                val titleSize = fitTextSize(node.title, 46f, 30f, titleMaxW, serifBold)
                canvas.drawText(ellipsize(node.title, paint(titleSize, PLAIN_INK, serifBold), titleMaxW), left, top + 82f, paint(titleSize, PLAIN_INK, serifBold))
                val plainRiverMeta = riverMetaLabel(node)
                val plainSubLine = if (plainRiverMeta.isEmpty()) {
                    "${journeyLine(node, timing)} · 创建于 ${dateDot(created)}"
                } else {
                    "$plainRiverMeta · ${journeyLine(node, timing)} · 创建于 ${dateDot(created)}"
                }
                canvas.drawText(
                    ellipsize(plainSubLine, paint(17f, PLAIN_GRAY, sans), titleMaxW + 30f),
                    left, top + 118f, paint(17f, PLAIN_GRAY, sans),
                )

                // 细体大数字
                val bigText = if (todayOnly) "今天" else abs(timing.days).toString()
                val unit = if (todayOnly) "" else "天"
                val unitP = paint(26f, PLAIN_INK, sans, bold = true)
                val unitW = if (unit.isEmpty()) 0f else unitP.measureText(unit) + 8f
                var numSize = if (todayOnly) 56f else 88f
                val numP = paint(numSize, PLAIN_INK, sansLight)
                val limit = 212f - unitW
                while (numP.measureText(bigText) > limit && numSize > 44f) {
                    numSize -= 4f
                    numP.textSize = numSize
                }
                val baseline = top + 92f
                val totalNumW = numP.measureText(bigText) + unitW
                val numStart = right - totalNumW
                canvas.drawText(bigText, numStart, baseline, numP)
                if (unit.isNotEmpty()) {
                    canvas.drawText(unit, numStart + numP.measureText(bigText) + 8f, baseline - 4f, unitP)
                }

                canvas.drawRect(left, top + entryH - 10f, right, top + entryH - 8.5f, paint(PLAIN_LINE))
                cursor += entryH
            }
            cursor += yearGap
        }

        // —— 页脚 ——
        canvas.drawRect(PAD, footerTop, W - PAD, footerTop + 2f, paint(PLAIN_INK))
        canvas.drawText("时光节点 · TIMEMARK", PAD, footerTop + 40f, paint(14f, PLAIN_GRAY, sans).apply { letterSpacing = 0.2f })
        canvas.drawText("极简时间线 · 记录于 ${dateDot(today)}", W - PAD, footerTop + 40f, paint(14f, PLAIN_GRAY, sans).apply { textAlign = Paint.Align.RIGHT; letterSpacing = 0.14f })

        return savePoster(context, bitmap, "river_plain_${System.currentTimeMillis()}")
    }
}
