package com.ssn.timemark.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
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
import java.util.Random
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 宣纸手账风的「时光长图」渲染器（纯原生 Canvas 绘制）：
 * - 节点长图：拱窗封面 + 时钟徽章式大号天数 + 票根造型的准备清单 + 拍立得手账式随笔；
 * - 长河长图：手绘地图式版面，一条蜿蜒的河流串起日期卵石与手账页，年份像路标一样标在岸边。
 * 生成的 PNG 保存在 App 私有目录的 posters/ 下，由界面提供预览、保存到相册与分享。
 */
object PosterRenderer {

    private const val WIDTH = 1080
    private const val PAD = 64f

    // —— 节点长图版式常量 ——
    private const val COVER_TOP = 136f
    private const val COVER_LEFT = 150f
    private const val COVER_RIGHT = 930f
    private const val COVER_ARCH_R = (COVER_RIGHT - COVER_LEFT) / 2f
    private const val COVER_BOTTOM = COVER_TOP + COVER_ARCH_R + 250f
    private const val MEDALLION_CY = COVER_BOTTOM
    private const val MEDALLION_R = 150f
    private const val NODE_TITLE_Y = 1030f
    private const val NODE_SUB_Y = NODE_TITLE_Y + 104f
    private const val NODE_CREATED_Y = NODE_TITLE_Y + 150f
    private const val NODE_HEADER_BOTTOM = 1246f

    // —— 拍立得照片常量 ——
    private const val POLAROID_IMG = 232f
    private const val POLAROID_BORDER = 14f
    private const val POLAROID_BOTTOM = 60f
    private const val POLAROID_W = POLAROID_IMG + POLAROID_BORDER * 2
    private const val POLAROID_H = POLAROID_IMG + POLAROID_BORDER * 2 + POLAROID_BOTTOM

    // —— 长河长图版式常量 ——
    private const val RIVER_BODY_TOP = 662f
    private const val RIVER_TILE_LEFT = 322f
    private const val RIVER_TILE_W = WIDTH - PAD - RIVER_TILE_LEFT
    private const val RIVER_TILE_PAD = 34f
    private const val RIVER_PHOTO_W = 168f
    private const val RIVER_PHOTO_H = 206f
    private const val RIVER_PHOTO_GAP = 24f
    private const val RIVER_YEAR_HEADER_H = 136f
    private const val RIVER_TILE_GAP = 58f
    private const val RIVER_YEAR_GAP = 64f
    private const val FOOTER_H = 178f

    private val PAPER = 0xFFFAF9F6.toInt()
    private val CARD = 0xFFFFFDF9.toInt()
    private val INK = 0xFF2C2C2A.toInt()
    private val INK_SECONDARY = 0xFF8A8882.toInt()
    private val INK_TERTIARY = 0xFFB8B3AB.toInt()
    private val META_INK = 0xFFA69D92.toInt()
    private val NUMBER_INK = 0xFF956F59.toInt()
    private val APRICOT = 0xFFD98A63.toInt()
    private val APRICOT_DEEP = 0xFFC27550.toInt()
    private val APRICOT_SOFT = 0xFFFBEEE5.toInt()
    private val SAGE = 0xFFA9C4B5.toInt()
    private val HAIRLINE = 0xFFF1EEE8.toInt()
    private val RIVER_LIGHT = 0xFFDCE8E2.toInt()
    private val RIVER_MID = 0xFFE9F1ED.toInt()
    private val WHITE = 0xFFFFFFFF.toInt()

    private val serif: Typeface get() = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
    private val sans: Typeface get() = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
    private val sansBold: Typeface get() = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)

    // ———————————————————————————— 对外入口 ————————————————————————————

    /** 绘制单个节点的时光长图，返回生成的 PNG 文件 */
    fun renderNodePoster(
        context: Context,
        node: TimeNode,
        today: LocalDate,
        style: PosterStyle = PosterStyle.HAND,
    ): File {
        if (style != PosterStyle.HAND) return PosterStyles.renderNodePoster(context, node, today, style)
        val timing = TimeMath.timing(node, today)
        val noteInnerW = (WIDTH - PAD - 104f).toInt() // 912

        // —— 随笔块（全部展示，正文完整不截断；照片每篇最多两张拍立得，完整显示不裁切） ——
        val noteBlocks = node.notes.sortedByDescending { it.createdAt }.map { note ->
            val noteDate = Instant.ofEpochMilli(note.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
            val bitmaps = note.photos.take(2).mapNotNull { path -> loadBitmap(context, path, sample = 2) }
            val frameW = if (bitmaps.size >= 2) 400f else 440f
            val photos = bitmaps.map { bmp ->
                val imgW = frameW - POLAROID_BORDER * 2
                PosterPhoto(bmp, frameW, PosterStyles.fitHeight(bmp, imgW, 200f, 380f, imgW))
            }
            NodeNoteBlock(
                relLabel = TimeMath.relativeToAnchor(node, noteDate),
                dateLabel = TimeMath.noteDateLabel(note.createdAt, today),
                content = layout(note.content.trim(), 34f, INK, noteInnerW, lineSpacingMul = 1.5f),
                photos = photos,
            )
        }
        val checklistShown = node.checklist
        val checklistTruncated = node.checklist.size > checklistShown.size
        val checklistH = if (checklistShown.isNotEmpty()) {
            158f + checklistShown.size * 68f + if (checklistTruncated) 42f else 0f
        } else 0f
        val notesH = if (noteBlocks.isNotEmpty()) {
            NOTES_HEADER_H + noteBlocks.fold(0f) { acc, block -> acc + noteBlockHeight(block) + NOTE_GAP }
        } else 0f

        val header = headerLayout(context, node)
        var y = header.bottom
        if (checklistH > 0f) y += checklistH + 46f
        if (notesH > 0f) y += notesH
        val footerTop = y + 10f
        val totalHeight = (footerTop + FOOTER_H).toInt()

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(PAPER)
        drawPaperTexture(canvas, totalHeight)

        // 顶部与底部柔和光晕
        drawGlow(canvas, WIDTH * 0.94f, 90f, 520f, 0x55EAD6C6, 0x00EAD6C6)
        drawGlow(canvas, WIDTH * 0.04f, 420f, 460f, 0x40DCE7E0, 0x00DCE7E0)
        drawGlow(canvas, WIDTH * 0.96f, totalHeight - 180f, 360f, 0x38F1D9C6, 0x00F1D9C6)

        drawNodeHeader(canvas, node, timing, header)

        var cursor = header.bottom
        if (checklistH > 0f) {
            drawChecklistTicket(canvas, checklistShown, node.checklistDone, node.checklist.size, cursor, checklistH)
            cursor += checklistH + 46f
        }
        if (notesH > 0f) {
            drawNotesSection(canvas, noteBlocks, node.notes.size, cursor)
            cursor += notesH
        }
        drawFooter(canvas, footerTop, today)

        return savePoster(context, bitmap, "node_${node.id.take(8)}_${System.currentTimeMillis()}")
    }

    /** 绘制整条长河的回顾长图，返回生成的 PNG 文件 */
    fun renderRiverPoster(
        context: Context,
        nodes: List<TimeNode>,
        today: LocalDate,
        style: PosterStyle = PosterStyle.HAND,
    ): File {
        if (style != PosterStyle.HAND) return PosterStyles.renderRiverPoster(context, nodes, today, style)
        val entries = nodes
            .map { node -> node to TimeMath.timing(node, today) }
            .sortedWith(
                compareByDescending<Pair<TimeNode, TimeMath.Timing>> { it.second.date }
                    .thenByDescending { it.first.createdAt },
            )
        val grouped = entries.groupBy { it.second.date.year }.toSortedMap(compareByDescending { it })

        val innerW = (RIVER_TILE_W - RIVER_TILE_PAD * 2).toInt()
        val placedYears = mutableListOf<RiverYear>()
        val waypoints = mutableListOf<Pair<Float, Float>>()
        var y = RIVER_BODY_TOP
        var wpIndex = 0

        fun riverX(i: Int): Float = 178f + 30f * sin(i * 1.15f + 0.3f)

        waypoints += riverX(0) to RIVER_BODY_TOP

        grouped.forEach { (year, yearEntries) ->
            val yearTop = y
            waypoints += riverX(wpIndex++) to (yearTop + 68f)
            y += RIVER_YEAR_HEADER_H
            val placedBlocks = mutableListOf<PlacedBlock>()
            yearEntries.forEach { (node, timing) ->
                val block = buildRiverBlock(context, node, timing, innerW)
                val tileTop = y
                val stoneY = tileTop + min(126f, block.tileH / 2f)
                val sx = riverX(wpIndex++)
                waypoints += sx to stoneY
                val angle = if (placedBlocks.size % 2 == 0) -0.8f else 0.75f
                placedBlocks += PlacedBlock(block, tileTop, sx, stoneY, angle)
                y += block.tileH + RIVER_TILE_GAP
            }
            placedYears += RiverYear(year, yearTop, placedBlocks)
            y += RIVER_YEAR_GAP
        }
        val lakeY = y + 30f
        waypoints += riverX(wpIndex) to lakeY
        val footerTop = lakeY + 128f
        val totalHeight = (footerTop + FOOTER_H).toInt()

        val bitmap = Bitmap.createBitmap(WIDTH, totalHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(PAPER)
        drawPaperTexture(canvas, totalHeight)

        drawGlow(canvas, WIDTH * 0.92f, 90f, 520f, 0x55EAD6C6, 0x00EAD6C6)
        drawGlow(canvas, WIDTH * 0.04f, 360f, 440f, 0x40DCE7E0, 0x00DCE7E0)
        drawGlow(canvas, WIDTH * 0.08f, totalHeight * 0.62f, 440f, 0x36DCE7E0, 0x00DCE7E0)

        drawRiverHeader(canvas, nodes)

        // —— 蜿蜒的河流 ——
        val riverPath = smoothPath(waypoints)
        canvas.drawPath(
            riverPath,
            paintStroke(RIVER_LIGHT, 128f).apply {
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            },
        )
        canvas.drawPath(
            riverPath,
            paintStroke(RIVER_MID, 86f).apply {
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            },
        )
        canvas.drawPath(
            riverPath,
            paintStroke(withAlpha(WHITE, 0.78f), 3.2f).apply {
                pathEffect = DashPathEffect(floatArrayOf(16f, 28f), 0f)
                strokeCap = Paint.Cap.ROUND
            },
        )
        // 源头
        val source = waypoints.first()
        canvas.drawCircle(source.first, source.second, 20f, paint(RIVER_LIGHT))
        canvas.drawCircle(source.first, source.second, 20f, paintStroke(withAlpha(WHITE, 0.85f), 2.5f))
        canvas.drawCircle(source.first, source.second, 7f, paint(withAlpha(RIVER_MID, 1f)))
        // 尽头的小湖
        val lakeX = waypoints.last().first
        canvas.drawOval(RectF(lakeX - 112f, lakeY - 46f, lakeX + 112f, lakeY + 46f), paint(RIVER_LIGHT))
        canvas.drawOval(RectF(lakeX - 86f, lakeY - 33f, lakeX + 86f, lakeY + 33f), paint(RIVER_MID))
        canvas.drawOval(
            RectF(lakeX - 64f, lakeY - 22f, lakeX + 64f, lakeY + 22f),
            paintStroke(withAlpha(WHITE, 0.85f), 2.5f).apply {
                pathEffect = DashPathEffect(floatArrayOf(10f, 12f), 0f)
            },
        )

        // —— 年份路标、手账页与日期卵石 ——
        placedYears.forEach { year ->
            drawRiverYear(canvas, year.year, year.blocks.size, year.top)
            year.blocks.forEach { placed ->
                drawRiverTile(canvas, placed.block, RIVER_TILE_LEFT, placed.top, RIVER_TILE_W, placed.angle)
                drawDateStone(canvas, placed.stoneX, placed.stoneY, placed.block.date)
            }
        }

        drawFooter(canvas, footerTop, today)
        return savePoster(context, bitmap, "river_${System.currentTimeMillis()}")
    }

    // ———————————————————————————— 数据块 ————————————————————————————

    private class PosterPhoto(val bitmap: Bitmap, val frameW: Float, val imgH: Float) {
        val frameH: Float get() = imgH + POLAROID_BORDER * 2 + POLAROID_BOTTOM
    }

    private class NodeNoteBlock(
        val relLabel: String,
        val dateLabel: String,
        val content: StaticLayout,
        val photos: List<PosterPhoto>,
    )

    private const val NOTES_HEADER_H = 108f
    private const val NOTE_GAP = 54f

    private class RiverBlock(
        val node: TimeNode,
        val timing: TimeMath.Timing,
        val date: LocalDate,
        val title: StaticLayout,
        val meta: StaticLayout?,
        val status: StaticLayout,
        val excerpt: StaticLayout,
        val stats: StaticLayout?,
        val photo: Bitmap?,
        val textW: Int,
        val textH: Float,
        val contentH: Float,
        val tileH: Float,
    )

    private class PlacedBlock(
        val block: RiverBlock,
        val top: Float,
        val stoneX: Float,
        val stoneY: Float,
        val angle: Float,
    )

    private class RiverYear(
        val year: Int,
        val top: Float,
        val blocks: List<PlacedBlock>,
    )

    private fun noteBlockHeight(block: NodeNoteBlock): Float {
        var h = 50f + 18f + block.content.height
        if (block.photos.isNotEmpty()) {
            val photoBlockH = block.photos.maxOf { it.frameH } + if (block.photos.size > 1) 10f else 0f
            h += 26f + photoBlockH + 24f
        }
        return h
    }

    // ———————————————————————————— 节点长图：头图 ————————————————————————————

    private class HeaderLayout(
        val cover: Bitmap?,
        val coverBottom: Float,
        val medallionCy: Float,
        val titleY: Float,
        val bottom: Float,
    )

    private fun headerLayout(context: Context, node: TimeNode): HeaderLayout {
        val cover: Bitmap? = when {
            node.coverPath != null -> loadBitmap(context, node.coverPath, sample = 1)
                ?: loadBitmap(context, node.coverPath, sample = 2)

            node.coverPreset == "aurora" -> loadBitmap(context, "preset:cover_aurora", sample = 1)
            else -> null
        }
        val coverTop = 136f
        // 封面高度按照片原始比例自适应（320..620），完整展示不裁切
        val coverH = if (cover != null) PosterStyles.fitHeight(cover, 840f, 320f, 620f, 460f) else 460f
        val coverBottom = coverTop + coverH
        // 徽章放在封面下方，不再压住照片
        val medallionCy = coverBottom + MEDALLION_R + 8f
        val titleY = medallionCy + MEDALLION_R + 66f
        val bottom = titleY + 216f + if (node.tags.isNotEmpty()) 46f else 0f
        return HeaderLayout(cover, coverBottom, medallionCy, titleY, bottom)
    }

    private fun drawNodeHeader(
        canvas: Canvas,
        node: TimeNode,
        timing: TimeMath.Timing,
        header: HeaderLayout,
    ) {
        val todayOnly = node.kind == NodeKind.COUNTDOWN && timing.days == 0L && !node.archived
        val cover = header.cover
        val coverLeft = 120f
        val coverRight = WIDTH - 120f
        val coverTop = 136f
        val coverRect = RectF(coverLeft, coverTop, coverRight, header.coverBottom)
        val coverRadius = 28f

        // 顶部小字：品牌 + 类型
        canvas.drawText(
            "时光节点 · TimeMark",
            coverLeft,
            88f,
            paint(26f, INK_TERTIARY, sans).apply { letterSpacing = 0.14f },
        )
        val kindLabel = if (node.category.isCustom) {
            if (node.kind == NodeKind.COUNTDOWN) "倒数日 · COUNTDOWN" else "正计时 · COUNT UP"
        } else {
            "${node.category.label} · ${node.category.englishName}"
        }
        canvas.drawText(
            kindLabel,
            coverRight,
            88f,
            paint(23f, INK_TERTIARY, sans).apply {
                textAlign = Paint.Align.RIGHT
                letterSpacing = 0.08f
            },
        )

        // 圆角相纸封面：照片完整显示，比例与框不一致时用纸色留白
        canvas.drawRoundRect(
            RectF(coverRect.left + 2f, coverRect.top + 14f, coverRect.right + 2f, coverRect.bottom + 14f),
            coverRadius, coverRadius,
            paint(0x1F6B5B4A),
        )
        val save = canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(coverRect, coverRadius, coverRadius, Path.Direction.CW) })
        if (cover != null) {
            canvas.drawContainBitmap(cover, coverRect, null, 0xFFF3ECE2.toInt())
        } else {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    coverLeft, coverTop, coverRight, header.coverBottom,
                    intArrayOf(0xFFF8F1E8.toInt(), 0xFFF2E9DC.toInt(), 0xFFE4EAE5.toInt()),
                    null, Shader.TileMode.CLAMP,
                )
            }
            canvas.drawRect(coverRect, bgPaint)
            drawGlow(canvas, WIDTH * 0.84f, coverTop + 220f, 420f, 0x66A9DFC3, 0x00C8EED9)
            drawGlow(canvas, WIDTH * 0.36f, coverTop + 80f, 360f, 0x55C9BCEB, 0x00C9BCEB)
            drawGlow(canvas, WIDTH * 0.72f, header.coverBottom - 60f, 360f, 0x55F1C8B6, 0x00F1C8B6)
        }
        canvas.restoreToCount(save)
        // 暖白细边，像嵌在手账本里的相纸
        canvas.drawRoundRect(coverRect, coverRadius, coverRadius, paintStroke(withAlpha(WHITE, 0.94f), 14f))

        // 照片右上角的印章
        drawRoundSeal(canvas, coverRight - 96f, coverTop + 104f, 68f, nodeSealText(node, timing))

        // —— 封面下方的时钟徽章 ——
        val cx = WIDTH / 2f
        val cy = header.medallionCy
        canvas.drawCircle(cx, cy + 10f, MEDALLION_R + 20f, paint(0x1F6B5B4A))
        canvas.drawCircle(cx, cy, MEDALLION_R + 20f, paint(PAPER))
        canvas.drawCircle(cx, cy, MEDALLION_R, paint(CARD))
        canvas.drawCircle(cx, cy, MEDALLION_R, paintStroke(withAlpha(APRICOT, 0.42f), 3f))
        canvas.drawCircle(cx, cy, MEDALLION_R - 12f, paintStroke(0xFFF3ECE2.toInt(), 1.6f))
        // 表盘刻度
        val tickInner = MEDALLION_R - 34f
        val tickOuter = MEDALLION_R - 22f
        for (i in 0 until 60) {
            val angle = Math.toRadians((i * 6 - 90).toDouble())
            val major = i % 5 == 0
            val r1 = if (major) tickInner - 3f else tickInner + 3f
            val p = paintStroke(
                withAlpha(if (major) NUMBER_INK else INK_TERTIARY, if (major) 0.55f else 0.35f),
                if (major) 2.6f else 1.6f,
            )
            canvas.drawLine(
                cx + cos(angle).toFloat() * r1,
                cy + sin(angle).toFloat() * r1,
                cx + cos(angle).toFloat() * tickOuter,
                cy + sin(angle).toFloat() * tickOuter,
                p,
            )
        }

        if (todayOnly) {
            canvas.drawText(
                "就是今天",
                cx,
                cy + 20f,
                paint(60f, NUMBER_INK, serif).apply { textAlign = Paint.Align.CENTER },
            )
        } else {
            canvas.drawText(
                medallionLabel(node, timing),
                cx,
                cy - 36f,
                paint(23f, INK_SECONDARY, sans).apply {
                    textAlign = Paint.Align.CENTER
                    letterSpacing = 0.14f
                },
            )
            val numberText = "${abs(timing.days)}"
            var numSize = 98f
            val numberPaint = paint(numSize, NUMBER_INK, serif)
            val unitPaint = paint(30f, INK_SECONDARY, sans)
            val gap = 10f
            var totalW = numberPaint.measureText(numberText) + gap + unitPaint.measureText("天")
            if (totalW > 236f) {
                numSize *= 236f / totalW
                numberPaint.textSize = numSize
                totalW = numberPaint.measureText(numberText) + gap + unitPaint.measureText("天")
            }
            val startX = cx - totalW / 2f
            canvas.drawText(numberText, startX, cy + 48f, numberPaint)
            canvas.drawText("天", startX + numberPaint.measureText(numberText) + gap, cy + 44f, unitPaint)
        }

        // —— 标题、手绘下划线与副标题 ——
        val titleY = header.titleY
        val titleSize = fitTextSize(node.title, 66f, 38f, 900f, serif)
        canvas.drawText(
            node.title,
            cx,
            titleY,
            paint(titleSize, INK, serif).apply { textAlign = Paint.Align.CENTER },
        )
        val underline = Path().apply {
            moveTo(cx - 92f, titleY + 34f)
            cubicTo(cx - 40f, titleY + 44f, cx + 30f, titleY + 26f, cx + 92f, titleY + 36f)
        }
        canvas.drawPath(
            underline,
            paintStroke(withAlpha(APRICOT, 0.52f), 4.5f).apply { strokeCap = Paint.Cap.ROUND },
        )
        drawSparkle(canvas, cx - 214f, titleY - 32f, 11f, withAlpha(APRICOT, 0.55f))
        drawSparkle(canvas, cx + 210f, titleY - 48f, 7f, withAlpha(APRICOT, 0.45f))
        drawSparkle(canvas, cx + 232f, cy - 104f, 9f, withAlpha(SAGE, 0.85f))
        drawSparkle(canvas, cx - 236f, cy - 70f, 6f, withAlpha(APRICOT, 0.45f))

        canvas.drawText(
            nodePosterSubtitle(node, timing, todayOnly),
            cx,
            titleY + 104f,
            paint(31f, INK_SECONDARY, sans).apply { textAlign = Paint.Align.CENTER },
        )
        canvas.drawText(
            TimeMath.createdLabel(node),
            cx,
            titleY + 150f,
            paint(26f, META_INK, sans).apply { textAlign = Paint.Align.CENTER },
        )
        if (node.tags.isNotEmpty()) {
            val tagLine = node.tags.joinToString("  ") { "#$it" }
            val tagSize = fitTextSize(tagLine, 26f, 18f, 920f, sans)
            canvas.drawText(
                tagLine,
                cx,
                titleY + 196f,
                paint(tagSize, withAlpha(APRICOT_DEEP, 0.84f), sans).apply {
                    textAlign = Paint.Align.CENTER
                    letterSpacing = 0.04f
                },
            )
        }
    }

    private fun nodeSealText(node: TimeNode, timing: TimeMath.Timing): String = when {
        node.archived -> "已归档"
        node.kind == NodeKind.COUNTDOWN -> when {
            // 非自定义类型直接盖类型名（生日 / 纪念日 / 考试 / 旅行），自定义保持原来的时间语义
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

    private fun medallionLabel(node: TimeNode, timing: TimeMath.Timing): String = when {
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

    private fun nodePosterSubtitle(node: TimeNode, timing: TimeMath.Timing, todayOnly: Boolean): String {
        val magnitude = abs(timing.days)
        val alt = if (todayOnly) "今天" else TimeMath.breakdownText(magnitude, TimeMath.DisplayUnit.WEEKS)
        val datePart = when {
            node.kind == NodeKind.COUNTDOWN && node.calendar == CalendarMode.LUNAR &&
                node.lunarMonth != null && node.lunarDay != null -> {
                val base = LunarCalendar.label(node.lunarMonth, node.lunarDay)
                if (node.repeat != RepeatRule.NONE) "$base · ${node.repeat.suffix}" else base
            }

            node.kind == NodeKind.COUNTDOWN -> {
                val base = TimeMath.formatSolar(timing.date)
                if (node.repeat != RepeatRule.NONE) "$base · ${node.repeat.suffix}" else base
            }

            else -> TimeMath.formatSolar(timing.date) + "起"
        }
        return "$alt · $datePart"
    }

    // ———————————————————————————— 节点长图：票根清单 ————————————————————————————

    private fun drawChecklistTicket(
        canvas: Canvas,
        items: List<ChecklistItem>,
        doneCount: Int,
        totalCount: Int,
        top: Float,
        height: Float,
    ) {
        val left = PAD
        val right = WIDTH - PAD
        val rf = RectF(left, top, right, top + height)
        canvas.drawRoundRect(
            RectF(rf.left + 2f, rf.top + 9f, rf.right - 2f, rf.bottom + 9f),
            30f, 30f,
            paint(0x166B5B4A),
        )
        canvas.drawRoundRect(rf, 30f, 30f, paint(CARD))
        // 顶部浅杏色票头
        val save = canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(rf, 30f, 30f, Path.Direction.CW) })
        canvas.drawRect(left, top, right, top + 110f, paint(APRICOT_SOFT))
        canvas.restoreToCount(save)
        canvas.drawRoundRect(rf, 30f, 30f, paintStroke(HAIRLINE, 2.5f))

        // 票根齿孔：虚线 + 两侧半圆缺口
        val perfY = top + 110f
        drawDashedLine(canvas, left + 30f, perfY, right - 30f, perfY, withAlpha(APRICOT_DEEP, 0.38f), 2.5f, 8f, 7f)
        canvas.drawCircle(left, perfY, 16f, paint(PAPER))
        canvas.drawCircle(right, perfY, 16f, paint(PAPER))

        // 标题与完成数
        val titlePaint = paint(42f, INK, sans, bold = true)
        canvas.drawText("准备清单", left + 42f, top + 68f, titlePaint)
        canvas.drawText(
            "$doneCount/$totalCount",
            left + 42f + titlePaint.measureText("准备清单") + 16f,
            top + 66f,
            paint(31f, INK_SECONDARY, sans),
        )

        // 右上角进度环
        val ringCx = right - 88f
        val ringCy = top + 55f
        val ringR = 31f
        canvas.drawCircle(ringCx, ringCy, ringR, paintStroke(0xFFF0E7DC.toInt(), 9f))
        val ratio = if (totalCount > 0) doneCount.toFloat() / totalCount else 0f
        if (ratio > 0f) {
            canvas.drawArc(
                RectF(ringCx - ringR, ringCy - ringR, ringCx + ringR, ringCy + ringR),
                -90f,
                360f * ratio,
                false,
                paintStroke(APRICOT_DEEP, 9f).apply { strokeCap = Paint.Cap.ROUND },
            )
        }
        canvas.drawText(
            "${(ratio * 100).toInt()}%",
            ringCx,
            ringCy + 7f,
            paint(19f, NUMBER_INK, sans, bold = true).apply { textAlign = Paint.Align.CENTER },
        )

        // 和纸胶带
        drawWashiTape(canvas, right - 212f, top + 4f, 150f, 32f, 5f, withAlpha(APRICOT, 0.42f))

        // 清单项
        var rowTop = top + 110f + 22f
        items.forEachIndexed { index, item ->
            val cx = left + 48f
            val cy = rowTop + 34f
            if (item.done) {
                canvas.drawCircle(cx, cy, 19f, paint(APRICOT_DEEP))
                val check = Path().apply {
                    moveTo(cx - 8f, cy + 0.5f)
                    lineTo(cx - 2f, cy + 7f)
                    lineTo(cx + 9f, cy - 6f)
                }
                canvas.drawPath(
                    check,
                    paintStroke(WHITE, 4f).apply {
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                    },
                )
            } else {
                canvas.drawCircle(cx, cy, 18f, paintStroke(0xFFC9C2B8.toInt(), 3.5f))
            }
            val textPaint = paint(34f, if (item.done) INK_TERTIARY else INK, sans).apply {
                isStrikeThruText = item.done
            }
            val maxW = right - 30f - (left + 86f)
            val fitted = TextUtils.ellipsize(item.text, TextPaint(textPaint), maxW, TextUtils.TruncateAt.END).toString()
            canvas.drawText(fitted, left + 86f, rowTop + 46f, textPaint)
            if (index != items.lastIndex) {
                drawDashedLine(
                    canvas, left + 86f, rowTop + 68f, right - 30f, rowTop + 68f,
                    0xFFF3EFE8.toInt(), 1.6f, 2f, 6f,
                )
            }
            rowTop += 68f
        }
        if (totalCount > items.size) {
            canvas.drawText(
                "仅展示前 ${items.size} 项，还有 ${totalCount - items.size} 项未展开",
                left + 86f,
                top + height - 26f,
                paint(26f, INK_TERTIARY, sans),
            )
        }
    }

    // ———————————————————————————— 节点长图：拍立得随笔 ————————————————————————————

    private fun drawNotesSection(
        canvas: Canvas,
        blocks: List<NodeNoteBlock>,
        totalNotes: Int,
        top: Float,
    ) {
        val right = WIDTH - PAD
        val contentX = 104f
        // 区块标题
        canvas.drawRoundRect(RectF(PAD, top + 8f, PAD + 9f, top + 50f), 4.5f, 4.5f, paint(APRICOT))
        canvas.drawText("时光随笔", PAD + 24f, top + 46f, paint(42f, INK, sans, bold = true))
        val countText = if (totalNotes > blocks.size) "最新 ${blocks.size} 篇 · 共 $totalNotes 篇" else "共 $totalNotes 篇"
        canvas.drawText(
            countText,
            right,
            top + 42f,
            paint(27f, INK_TERTIARY, sans).apply { textAlign = Paint.Align.RIGHT },
        )
        drawSparkle(canvas, PAD - 22f, top + 22f, 8f, withAlpha(APRICOT, 0.5f))

        var y = top + NOTES_HEADER_H
        blocks.forEachIndexed { index, block ->
            val blockH = noteBlockHeight(block)
            // 左侧手账装订线
            val railX = 70f
            canvas.drawLine(
                railX, y + 6f, railX, y + blockH - 6f,
                paintStroke(withAlpha(APRICOT, 0.34f), 4f).apply { strokeCap = Paint.Cap.ROUND },
            )
            canvas.drawCircle(railX, y + 25f, 9f, paint(PAPER))
            canvas.drawCircle(railX, y + 25f, 6f, paint(APRICOT))

            // 时间胶囊标签：出发前 12 天 · 今天 15:40
            val relPaint = paint(28f, APRICOT_DEEP, sans, bold = true)
            val sepPaint = paint(24f, INK_TERTIARY, sans)
            val datePaint = paint(25f, INK_SECONDARY, sans)
            val relW = relPaint.measureText(block.relLabel)
            val sepW = sepPaint.measureText(" · ")
            val dateW = datePaint.measureText(block.dateLabel)
            val pillW = relW + sepW + dateW + 44f
            val pillH = 48f
            val pillRect = RectF(contentX, y, contentX + pillW, y + pillH)
            val pillSave = canvas.save()
            canvas.rotate(-1.4f, contentX + pillW / 2f, y + pillH / 2f)
            canvas.drawRoundRect(pillRect, 24f, 24f, paint(APRICOT_SOFT))
            canvas.drawRoundRect(pillRect, 24f, 24f, paintStroke(withAlpha(APRICOT, 0.48f), 1.8f))
            val baseline = y + 33f
            var tx = contentX + 22f
            canvas.drawText(block.relLabel, tx, baseline, relPaint)
            tx += relW
            canvas.drawText(" · ", tx, baseline, sepPaint)
            tx += sepW
            canvas.drawText(block.dateLabel, tx, baseline, datePaint)
            canvas.restoreToCount(pillSave)

            // 正文
            var cy = y + pillH + 18f
            canvas.drawLayout(block.content, contentX, cy)
            cy += block.content.height

            // 拍立得照片（最多两张，完整显示，轻微错落倾斜）
            if (block.photos.isNotEmpty()) {
                cy += 26f
                val photoBlockH = block.photos.maxOf { it.frameH } + if (block.photos.size > 1) 10f else 0f
                var photoX = contentX
                block.photos.forEachIndexed { i, photo ->
                    val angle = if (i == 0) -3.2f else 2.6f
                    val frameCx = photoX + photo.frameW / 2f
                    val frameCy = cy + photo.frameH / 2f + if (i == 1) 10f else 0f
                    val tapeColor = if (i == 0) withAlpha(APRICOT, 0.42f) else withAlpha(SAGE, 0.55f)
                    drawPolaroid(canvas, photo, frameCx, frameCy, angle, tapeColor)
                    photoX += photo.frameW + 38f
                }
                cy += photoBlockH + 24f
            }

            if (index != blocks.lastIndex) {
                drawDashedLine(
                    canvas, contentX, y + blockH + NOTE_GAP / 2f, right, y + blockH + NOTE_GAP / 2f,
                    0xFFE9E2D8.toInt(), 2f, 6f, 8f,
                )
            }
            y += blockH + NOTE_GAP
        }
    }

    private fun drawPolaroid(
        canvas: Canvas,
        photo: PosterPhoto,
        cx: Float,
        cy: Float,
        angle: Float,
        tapeColor: Int,
    ) {
        val save = canvas.save()
        canvas.rotate(angle, cx, cy)
        val fw = photo.frameW
        val fh = photo.frameH
        val left = cx - fw / 2f
        val top = cy - fh / 2f
        canvas.drawRoundRect(
            RectF(left + 2f, top + 10f, left + fw + 2f, top + fh + 10f),
            10f, 10f,
            paint(0x246B5B4A),
        )
        canvas.drawRoundRect(RectF(left, top, left + fw, top + fh), 8f, 8f, paint(WHITE))
        canvas.drawRoundRect(RectF(left, top, left + fw, top + fh), 8f, 8f, paintStroke(0xFFEDE6DC.toInt(), 1.5f))
        val dst = RectF(
            left + POLAROID_BORDER,
            top + POLAROID_BORDER,
            left + fw - POLAROID_BORDER,
            top + POLAROID_BORDER + photo.imgH,
        )
        canvas.drawContainBitmap(photo.bitmap, dst, 3f, 0xFFF3EEE6.toInt())
        // 拍立得底边的留白里写一行很小的品牌字
        canvas.drawText(
            "TimeMark",
            left + fw - 18f,
            top + fh - 20f,
            paint(20f, withAlpha(INK_TERTIARY, 0.9f), serif).apply {
                textAlign = Paint.Align.RIGHT
                letterSpacing = 0.08f
            },
        )
        drawWashiTape(canvas, left + fw / 2f, top + 2f, 128f, 34f, -4f, tapeColor)
        canvas.restoreToCount(save)
    }

    // ———————————————————————————— 长河长图：页眉 ————————————————————————————

    private fun drawRiverHeader(canvas: Canvas, nodes: List<TimeNode>) {
        canvas.drawText(
            "时光节点 · TimeMark",
            PAD,
            100f,
            paint(26f, INK_TERTIARY, sans).apply { letterSpacing = 0.14f },
        )
        drawCompass(canvas, WIDTH - 128f, 150f, 42f)

        canvas.drawText("时光长河", PAD - 4f, 248f, paint(100f, INK, serif))
        val underline = Path().apply {
            moveTo(PAD + 4f, 276f)
            cubicTo(PAD + 120f, 292f, PAD + 250f, 262f, PAD + 392f, 280f)
        }
        canvas.drawPath(
            underline,
            paintStroke(withAlpha(APRICOT, 0.55f), 9f).apply { strokeCap = Paint.Cap.ROUND },
        )
        drawSealSquare(canvas, PAD + 512f, 200f, 86f, listOf("长", "河"), 7f)

        canvas.drawText(
            "把重要的日子，安放在一条长河里。",
            PAD,
            340f,
            paint(31f, INK_SECONDARY, sans).apply { letterSpacing = 0.04f },
        )

        // 手绘票框样式的统计栏
        val top = 378f
        val bottom = 566f
        val rf = RectF(PAD, top, WIDTH - PAD, bottom)
        canvas.drawRoundRect(
            RectF(rf.left + 2f, rf.top + 8f, rf.right - 2f, rf.bottom + 8f),
            28f, 28f,
            paint(0x126B5B4A),
        )
        canvas.drawRoundRect(rf, 28f, 28f, paint(0xFFFFFBF5.toInt()))
        canvas.drawRoundRect(rf, 28f, 28f, paintStroke(0xFFEADFD3.toInt(), 2.5f))
        val inner = RectF(rf.left + 12f, rf.top + 12f, rf.right - 12f, rf.bottom - 12f)
        canvas.drawRoundRect(
            inner, 20f, 20f,
            paintStroke(withAlpha(APRICOT, 0.5f), 2f).apply { pathEffect = DashPathEffect(floatArrayOf(8f, 8f), 0f) },
        )
        val w = rf.width()
        val sepPaint = paintStroke(0xFFEDE4DA.toInt(), 2f).apply {
            pathEffect = DashPathEffect(floatArrayOf(4f, 7f), 0f)
        }
        for (k in 1..2) {
            val x = rf.left + w * k / 3f
            canvas.drawLine(x, rf.top + 46f, x, rf.bottom - 46f, sepPaint)
        }
        val totalNotes = nodes.sumOf { it.notes.size }
        val totalPhotos = nodes.sumOf { node -> node.notes.sumOf { it.photos.size } }
        val stats = listOf(
            Triple(nodes.size, "个重要日子", rf.left + w / 6f),
            Triple(totalNotes, "篇随笔", rf.left + w / 2f),
            Triple(totalPhotos, "张照片", rf.left + w * 5f / 6f),
        )
        stats.forEach { (value, label, cx) ->
            canvas.drawText(
                "$value",
                cx,
                rf.top + 112f,
                paint(74f, NUMBER_INK, serif).apply { textAlign = Paint.Align.CENTER },
            )
            canvas.drawText(
                label,
                cx,
                rf.top + 158f,
                paint(26f, INK_SECONDARY, sans).apply {
                    textAlign = Paint.Align.CENTER
                    letterSpacing = 0.06f
                },
            )
        }
        drawSparkle(canvas, PAD - 24f, 194f, 10f, withAlpha(APRICOT, 0.55f))
        drawSparkle(canvas, WIDTH - PAD + 16f, 304f, 8f, withAlpha(APRICOT, 0.45f))
    }

    private fun drawSealSquare(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        chars: List<String>,
        angle: Float,
    ) {
        val save = canvas.save()
        canvas.rotate(angle, cx, cy)
        val rf = RectF(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f)
        canvas.drawRoundRect(rf, size * 0.14f, size * 0.14f, paint(APRICOT_DEEP))
        val inner = RectF(rf.left + 7f, rf.top + 7f, rf.right - 7f, rf.bottom - 7f)
        canvas.drawRoundRect(inner, size * 0.09f, size * 0.09f, paintStroke(withAlpha(WHITE, 0.72f), 2.2f))
        val p = paint(size * 0.34f, WHITE, serif).apply { textAlign = Paint.Align.CENTER }
        if (chars.size == 1) {
            canvas.drawText(chars[0], cx, cy + size * 0.12f, p)
        } else {
            val step = size * 0.30f
            chars.forEachIndexed { i, ch ->
                val offset = (i - (chars.size - 1) / 2f) * step
                canvas.drawText(ch, cx, cy + offset + size * 0.12f, p)
            }
        }
        canvas.restoreToCount(save)
    }

    private fun drawRoundSeal(canvas: Canvas, cx: Float, cy: Float, radius: Float, text: String) {
        val save = canvas.save()
        canvas.rotate(-11f, cx, cy)
        canvas.drawCircle(cx, cy, radius, paint(withAlpha(PAPER, 0.94f)))
        canvas.drawCircle(cx, cy, radius, paintStroke(APRICOT_DEEP, 5f))
        canvas.drawCircle(
            cx, cy, radius - 13f,
            paintStroke(withAlpha(APRICOT_DEEP, 0.65f), 2.2f).apply {
                pathEffect = DashPathEffect(floatArrayOf(5f, 6f), 0f)
            },
        )
        val size = fitTextSize(text, 32f, 20f, radius * 1.55f, sansBold, bold = true)
        canvas.drawText(
            text,
            cx,
            cy + size * 0.36f,
            paint(size, APRICOT_DEEP, sans, bold = true).apply {
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.02f
            },
        )
        canvas.restoreToCount(save)
    }

    private fun drawCompass(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        canvas.drawCircle(cx, cy, r, paintStroke(withAlpha(INK, 0.22f), 2.2f))
        canvas.drawCircle(cx, cy, r * 0.72f, paintStroke(withAlpha(INK, 0.12f), 1.4f))
        for (i in 0 until 8) {
            val angle = Math.toRadians((i * 45).toDouble())
            val inner = if (i % 2 == 0) r * 0.78f else r * 0.86f
            canvas.drawLine(
                cx + cos(angle).toFloat() * inner,
                cy + sin(angle).toFloat() * inner,
                cx + cos(angle).toFloat() * r,
                cy + sin(angle).toFloat() * r,
                paintStroke(withAlpha(INK, 0.28f), 2f),
            )
        }
        val star = Path().apply {
            val tip = r * 0.62f
            val waist = r * 0.17f
            moveTo(cx, cy - tip)
            lineTo(cx + waist, cy - waist)
            lineTo(cx + tip, cy)
            lineTo(cx + waist, cy + waist)
            lineTo(cx, cy + tip)
            lineTo(cx - waist, cy + waist)
            lineTo(cx - tip, cy)
            lineTo(cx - waist, cy - waist)
            close()
        }
        canvas.drawPath(star, paint(withAlpha(APRICOT_DEEP, 0.58f)))
        canvas.drawCircle(cx, cy, r * 0.07f, paint(PAPER))
    }

    // ———————————————————————————— 长河长图：正文 ————————————————————————————

    private fun buildRiverBlock(
        context: Context,
        node: TimeNode,
        timing: TimeMath.Timing,
        innerW: Int,
    ): RiverBlock {
        val sortedNotes = node.notes.sortedByDescending { it.createdAt }
        val latestNote = sortedNotes.firstOrNull()
        val photoCount = node.notes.sumOf { it.photos.size }
        val coverPhoto = sortedNotes.firstNotNullOfOrNull { note -> note.photos.firstOrNull() }
        val excerptText = latestNote?.content?.replace('\n', ' ')?.trim()?.takeIf { it.isNotEmpty() }
            ?.let { text -> if (text.length > 40) "“${text.take(40)}…”" else "“$text”" }
            ?: "还没有留下随笔，点开记一笔。"
        val stats = buildList {
            if (node.notes.isNotEmpty()) add("共 ${node.notes.size} 篇随笔")
            if (photoCount > 0) add("$photoCount 张照片")
            if (node.notes.isEmpty() && node.checklist.isNotEmpty()) {
                add("准备清单 ${node.checklistDone}/${node.checklist.size}")
            }
        }.joinToString(" · ")
        val photo = coverPhoto?.let { loadBitmap(context, it, sample = 2) }
        val hasPhoto = photo != null
        val textW = (innerW - if (hasPhoto) (RIVER_PHOTO_W + RIVER_PHOTO_GAP).toInt() else 0).coerceAtLeast(120)

        val title = layout(node.title, 36f, INK, textW, maxLines = 1, bold = true)
        val active = node.kind == NodeKind.COUNTDOWN && timing.days >= 0 && !node.archived
        val status = layout(
            riverStatus(node, timing),
            27f,
            if (active) APRICOT_DEEP else INK_SECONDARY,
            textW,
            maxLines = 1,
        )
        val excerpt = layout(
            excerptText,
            29f,
            if (latestNote == null) INK_TERTIARY else INK,
            textW,
            maxLines = 2,
            lineSpacingMul = 1.4f,
        )
        val statsLayout = if (stats.isNotEmpty()) layout(stats, 24f, INK_TERTIARY, textW, maxLines = 1) else null
        val metaText = buildList {
            if (!node.category.isCustom) add(node.category.label)
            if (node.tags.isNotEmpty()) add(node.tags.take(3).joinToString(" ") { "#$it" })
        }.joinToString(" · ")
        val metaLayout = if (metaText.isNotEmpty()) {
            layout(metaText, 23f, withAlpha(APRICOT_DEEP, 0.86f), textW, maxLines = 1)
        } else {
            null
        }
        var textH = title.height + 10f
        if (metaLayout != null) textH += metaLayout.height + 8f
        textH += status.height + 14f + excerpt.height
        if (statsLayout != null) textH += 12f + statsLayout.height
        val contentH = if (hasPhoto) max(textH, RIVER_PHOTO_H) else textH
        val tileH = RIVER_TILE_PAD + contentH + RIVER_TILE_PAD
        return RiverBlock(node, timing, timing.date, title, metaLayout, status, excerpt, statsLayout, photo, textW, textH, contentH, tileH)
    }

    private fun drawRiverYear(canvas: Canvas, year: Int, count: Int, top: Float) {
        val yearPaint = paint(96f, 0xFFD9CFC4.toInt(), serif)
        val text = "$year"
        val x = RIVER_TILE_LEFT + 6f
        canvas.drawText(text, x, top + 86f, yearPaint)
        val yw = yearPaint.measureText(text)
        canvas.drawText(
            "· $count 个日子",
            x + yw + 16f,
            top + 80f,
            paint(27f, INK_SECONDARY, sans),
        )
        canvas.drawLine(
            x + 6f, top + 102f, x + 78f, top + 102f,
            paintStroke(withAlpha(APRICOT, 0.55f), 4f).apply { strokeCap = Paint.Cap.ROUND },
        )
    }

    private fun drawRiverTile(
        canvas: Canvas,
        block: RiverBlock,
        left: Float,
        top: Float,
        width: Float,
        angle: Float,
    ) {
        val cx = left + width / 2f
        val cy = top + block.tileH / 2f
        val save = canvas.save()
        canvas.rotate(angle, cx, cy)
        val rf = RectF(left, top, left + width, top + block.tileH)
        canvas.drawRoundRect(
            RectF(rf.left + 4f, rf.top + 10f, rf.right - 4f, rf.bottom + 10f),
            28f, 28f,
            paint(0x166B5B4A),
        )
        canvas.drawRoundRect(rf, 28f, 28f, paint(CARD))
        canvas.drawRoundRect(rf, 28f, 28f, paintStroke(0xFFEFE8DF.toInt(), 2f))

        val tapeAtLeft = angle < 0f
        drawWashiTape(
            canvas,
            if (tapeAtLeft) left + 96f else left + width - 96f,
            top + 2f,
            124f, 30f,
            if (tapeAtLeft) -7f else 7f,
            if (tapeAtLeft) withAlpha(APRICOT, 0.42f) else withAlpha(SAGE, 0.55f),
        )

        val innerLeft = left + RIVER_TILE_PAD
        val innerTop = top + RIVER_TILE_PAD
        val textLeft: Float
        if (block.photo != null) {
            drawArchPhoto(canvas, block.photo, innerLeft, innerTop, RIVER_PHOTO_W, RIVER_PHOTO_H)
            textLeft = innerLeft + RIVER_PHOTO_W + RIVER_PHOTO_GAP
        } else {
            textLeft = innerLeft
        }
        val textOffset = if (block.photo != null) max(0f, (block.contentH - block.textH) / 2f) else 0f
        var ty = innerTop + textOffset
        canvas.drawLayout(block.title, textLeft, ty)
        ty += block.title.height + 10f
        if (block.meta != null) {
            canvas.drawLayout(block.meta, textLeft, ty)
            ty += block.meta.height + 8f
        }
        canvas.drawLayout(block.status, textLeft, ty)
        ty += block.status.height + 14f
        canvas.drawLayout(block.excerpt, textLeft, ty)
        ty += block.excerpt.height
        if (block.stats != null) {
            ty += 12f
            canvas.drawLayout(block.stats, textLeft, ty)
        }
        canvas.restoreToCount(save)
    }

    private fun drawDateStone(canvas: Canvas, cx: Float, cy: Float, date: LocalDate) {
        canvas.drawCircle(cx, cy, 68f, paint(PAPER))
        canvas.drawCircle(cx, cy, 62f, paint(APRICOT_DEEP))
        canvas.drawCircle(
            cx, cy, 51f,
            paintStroke(withAlpha(WHITE, 0.55f), 2.2f).apply {
                pathEffect = DashPathEffect(floatArrayOf(5f, 6f), 0f)
            },
        )
        canvas.drawText(
            "%02d月".format(date.monthValue),
            cx,
            cy - 10f,
            paint(21f, withAlpha(WHITE, 0.92f), sans).apply {
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.06f
            },
        )
        canvas.drawText(
            "%02d".format(date.dayOfMonth),
            cx,
            cy + 36f,
            paint(46f, WHITE, serif).apply { textAlign = Paint.Align.CENTER },
        )
    }

    // ———————————————————————————— 页脚 ————————————————————————————

    private fun drawFooter(canvas: Canvas, top: Float, today: LocalDate) {
        drawDashedLine(canvas, PAD, top, WIDTH - PAD, top, 0xFFE4DCD2.toInt(), 2.5f, 7f, 9f)
        canvas.drawText(
            "时光节点 · TimeMark",
            WIDTH / 2f,
            top + 66f,
            paint(29f, 0xFFA39A8E.toInt(), sans).apply {
                textAlign = Paint.Align.CENTER
                letterSpacing = 0.12f
            },
        )
        canvas.drawText(
            "记录于 ${TimeMath.formatSolar(today)}",
            WIDTH / 2f,
            top + 110f,
            paint(25f, INK_TERTIARY, sans).apply { textAlign = Paint.Align.CENTER },
        )
        drawSparkle(canvas, WIDTH / 2f - 232f, top + 58f, 7f, withAlpha(APRICOT, 0.55f))
        drawSparkle(canvas, WIDTH / 2f + 232f, top + 58f, 7f, withAlpha(APRICOT, 0.55f))
    }

    // ———————————————————————————— 基础绘制工具 ————————————————————————————

    private fun paint(size: Float, color: Int, typeface: Typeface = sans, bold: Boolean = false): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            this.typeface = if (bold) sansBold else typeface
        }

    private fun paint(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun paintStroke(color: Int, width: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = width
        }

    private fun layout(
        text: String,
        size: Float,
        color: Int,
        width: Int,
        bold: Boolean = false,
        maxLines: Int = Int.MAX_VALUE,
        lineSpacingMul: Float = 1.0f,
    ): StaticLayout {
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            this.typeface = if (bold) sansBold else sans
        }
        val safeWidth = max(1, width)
        val unlimited = maxLines == Int.MAX_VALUE
        return StaticLayout.Builder.obtain(text, 0, text.length, textPaint, safeWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, lineSpacingMul)
            .setIncludePad(false)
            .setMaxLines(if (unlimited) 1000 else maxLines)
            .setEllipsize(if (unlimited) null else TextUtils.TruncateAt.END)
            .build()
    }

    private fun Canvas.drawLayout(layout: StaticLayout, x: Float, y: Float) {
        val save = save()
        translate(x, y)
        layout.draw(this)
        restoreToCount(save)
    }

    private fun fitTextSize(
        text: String,
        preferred: Float,
        min: Float,
        maxWidth: Float,
        typeface: Typeface,
        bold: Boolean = false,
    ): Float {
        var size = preferred
        while (size > min) {
            val p = paint(size, INK, typeface, bold)
            if (p.measureText(text) <= maxWidth) return size
            size -= 2f
        }
        return min
    }

    private fun withAlpha(color: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    private fun drawGlow(canvas: Canvas, cx: Float, cy: Float, radius: Float, inner: Int, outer: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(cx, cy, radius, inner, outer, Shader.TileMode.CLAMP)
        }
        canvas.drawCircle(cx, cy, radius, p)
    }

    private fun archPath(left: Float, top: Float, right: Float, bottom: Float): Path {
        val r = (right - left) / 2f
        return Path().apply {
            moveTo(left, bottom)
            lineTo(left, top + r)
            arcTo(RectF(left, top, right, top + 2f * r), 180f, 180f, false)
            lineTo(right, bottom)
            close()
        }
    }

    private fun drawArchPhoto(canvas: Canvas, bitmap: Bitmap, left: Float, top: Float, width: Float, height: Float) {
        // 长河小图也完整显示：圆角相纸 + 留白底，不裁切
        val rect = RectF(left, top, left + width, top + height)
        canvas.drawContainBitmap(bitmap, rect, 14f, 0xFFF3ECE2.toInt())
        canvas.drawRoundRect(rect, 14f, 14f, paintStroke(withAlpha(WHITE, 0.92f), 6f))
    }

    /** 完整显示（contain）：等比缩放放进 [dst]，不裁切，比例不一致时用 [bg] 铺底 */
    private fun Canvas.drawContainBitmap(bitmap: Bitmap, dst: RectF, radius: Float?, bg: Int?) {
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
        drawBitmap(bitmap, null, RectF(left, top, left + dw, top + dh), Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true })
        restoreToCount(save)
    }

    private fun drawDashedLine(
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
        val p = paintStroke(color, width).apply {
            pathEffect = DashPathEffect(floatArrayOf(dash, gap), 0f)
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(x1, y1, x2, y2, p)
    }

    private fun drawWashiTape(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        angle: Float,
        color: Int,
    ) {
        val save = canvas.save()
        canvas.rotate(angle, cx, cy)
        val rect = RectF(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
        canvas.drawRoundRect(rect, 4f, 4f, paint(color))
        val inner = canvas.save()
        canvas.clipPath(Path().apply { addRoundRect(rect, 4f, 4f, Path.Direction.CW) })
        val stripe = paintStroke(withAlpha(WHITE, 0.34f), 3f)
        var x = rect.left - h
        while (x < rect.right + h) {
            canvas.drawLine(x, rect.bottom, x + h, rect.top, stripe)
            x += 18f
        }
        canvas.restoreToCount(inner)
        canvas.restoreToCount(save)
    }

    private fun drawSparkle(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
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

    private fun drawPaperTexture(canvas: Canvas, height: Int) {
        val rnd = Random(20261215L)
        val dot = paint(withAlpha(INK, 0.028f))
        var i = 0
        while (i < 900) {
            val x = rnd.nextFloat() * WIDTH
            val y = rnd.nextFloat() * height
            canvas.drawCircle(x, y, 1.0f + rnd.nextFloat() * 1.6f, dot)
            i++
        }
        val fiber = paintStroke(withAlpha(INK, 0.022f), 1.4f)
        var j = 0
        while (j < 70) {
            val x = rnd.nextFloat() * WIDTH
            val y = rnd.nextFloat() * height
            val len = 18f + rnd.nextFloat() * 46f
            val ang = rnd.nextFloat() * (Math.PI.toFloat() * 2f)
            canvas.drawLine(x, y, x + cos(ang) * len, y + sin(ang) * len, fiber)
            j++
        }
    }

    private fun smoothPath(points: List<Pair<Float, Float>>): Path {
        val path = Path()
        if (points.isEmpty()) return path
        path.moveTo(points[0].first, points[0].second)
        if (points.size == 1) return path
        for (i in 0 until points.size - 1) {
            val p0 = points[max(0, i - 1)]
            val p1 = points[i]
            val p2 = points[i + 1]
            val p3 = points[min(points.lastIndex, i + 2)]
            val c1x = p1.first + (p2.first - p0.first) / 6f
            val c1y = p1.second + (p2.second - p0.second) / 6f
            val c2x = p2.first - (p3.first - p1.first) / 6f
            val c2y = p2.second - (p3.second - p1.second) / 6f
            path.cubicTo(c1x, c1y, c2x, c2y, p2.first, p2.second)
        }
        return path
    }

    private fun Canvas.drawBitmapCrop(bitmap: Bitmap, dst: RectF, radius: Float?) {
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
            val path = Path().apply { addRoundRect(dst, radius, radius, Path.Direction.CW) }
            val save = save()
            clipPath(path)
            drawBitmap(bitmap, src, dst, bitmapPaint)
            restoreToCount(save)
        } else {
            drawBitmap(bitmap, src, dst, bitmapPaint)
        }
    }

    private fun loadBitmap(context: Context, path: String?, sample: Int = 1): Bitmap? {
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

    private fun riverStatus(node: TimeNode, timing: TimeMath.Timing): String =
        if (node.kind == NodeKind.COUNTDOWN) {
            when {
                node.archived -> "已结束"
                timing.days < 0 -> "已结束 · 已过去 ${-timing.days} 天"
                timing.days == 0L -> "就是今天"
                node.repeat != RepeatRule.NONE -> "${node.repeat.suffix} · 还有 ${timing.days} 天"
                else -> "倒数中 · 还有 ${timing.days} 天"
            }
        } else {
            if (timing.days >= 0) "正计时 · 已过 ${timing.days} 天" else "正计时 · 还有 ${-timing.days} 天开始"
        }

    private fun savePoster(context: Context, bitmap: Bitmap, name: String): File {
        val dir = File(context.filesDir, "posters").apply { mkdirs() }
        val file = File(dir, "$name.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        bitmap.recycle()
        return file
    }
}
