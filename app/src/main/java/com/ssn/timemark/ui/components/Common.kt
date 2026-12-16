package com.ssn.timemark.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ssn.timemark.R
import com.ssn.timemark.data.ImageStore
import com.ssn.timemark.data.NodeCategory
import com.ssn.timemark.data.SampleData
import com.ssn.timemark.ui.theme.Apricot
import com.ssn.timemark.ui.theme.ApricotDeep
import com.ssn.timemark.ui.theme.ApricotLight
import com.ssn.timemark.ui.theme.ApricotSoft
import com.ssn.timemark.ui.theme.CardWhite
import com.ssn.timemark.ui.theme.Ink
import com.ssn.timemark.ui.theme.InkSecondary
import com.ssn.timemark.ui.theme.InkTertiary
import com.ssn.timemark.ui.theme.PaperWarm

/** 安静的点击反馈：去掉系统水波纹，保留手账的干净质感 */
fun Modifier.quietClickable(enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        enabled = enabled,
        onClick = onClick,
    )
}

/** 本地封面图解码（IO 线程），路径为空时返回 null */
@Composable
fun rememberCoverImage(path: String?): ImageBitmap? {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = path) {
        value = if (path.isNullOrBlank()) null else ImageStore.loadCover(path)
    }
    return bitmap
}

/**
 * 随笔照片：既支持用户导入的本地压缩照片，也支持示例随笔里的内置照片（preset 前缀）。
 * 传入的 [modifier] 会应用在图片（或占位底）本身上。
 */
@Composable
fun PhotoImage(
    path: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    contentDescription: String? = null,
) {
    val presetRes = when (path) {
        SampleData.PHOTO_PRESET_AURORA -> R.drawable.sample_photo_aurora
        SampleData.PHOTO_PRESET_NOTEBOOK -> R.drawable.sample_photo_notebook
        SampleData.PHOTO_PRESET_SUNSET -> R.drawable.sample_photo_sunset
        else -> null
    }
    when {
        presetRes != null -> Image(
            painter = painterResource(id = presetRes),
            contentDescription = contentDescription,
            contentScale = contentScale,
            modifier = modifier,
        )

        path.isNullOrBlank() -> Box(modifier = modifier.background(PaperWarm))

        else -> {
            val bitmap = rememberCoverImage(path)
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = contentDescription,
                    contentScale = contentScale,
                    modifier = modifier,
                )
            } else {
                Box(
                    modifier = modifier.background(PaperWarm),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Image,
                        contentDescription = null,
                        tint = Color(0xFFD5CEC3),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

/**
 * Hero 卡背景：
 * 1. 用户选择的本地封面图；
 * 2. 内置极光封面（示例节点）；
 * 3. 没有封面时，用柔和渐变绘制一片暖调极光。
 */
@Composable
fun CoverBackground(path: String?, preset: String?, modifier: Modifier = Modifier) {
    val bitmap = rememberCoverImage(path)
    when {
        bitmap != null -> Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )

        preset == "aurora" -> Image(
            painter = painterResource(id = R.drawable.aurora_cover),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier,
        )

        else -> AuroraBackdrop(modifier)
    }
}

/** 无封面时的内置暖调极光背景（宣纸底 + 薄荷 / 淡紫 / 粉杏光晕） */
@Composable
fun AuroraBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(Color(0xFFF8F1E8), Color(0xFFF2E9DC), Color(0xFFE4EAE5)),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        )
        val mintCenter = Offset(size.width * 0.84f, size.height * 0.28f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x99A9DFC3), Color(0x33C8EED9), Color(0x00C8EED9)),
                center = mintCenter,
                radius = size.width * 0.50f,
            ),
            radius = size.width * 0.50f,
            center = mintCenter,
        )
        val lavenderCenter = Offset(size.width * 0.56f, size.height * 0.06f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x77C9BCEB), Color(0x22C9BCEB), Color(0x00C9BCEB)),
                center = lavenderCenter,
                radius = size.width * 0.34f,
            ),
            radius = size.width * 0.34f,
            center = lavenderCenter,
        )
        val roseCenter = Offset(size.width * 0.95f, size.height * 0.80f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x66F1C8B6), Color(0x00F1C8B6)),
                center = roseCenter,
                radius = size.width * 0.28f,
            ),
            radius = size.width * 0.28f,
            center = roseCenter,
        )
    }
}

/** 圆角分段切换（倒数日 / 正计时、公历 / 农历） */
@Composable
fun PillSegmented(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    corner: Dp = 12.dp,
) {
    Row(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(corner))
            .background(Color(0xFFF1EEE8))
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            val itemShape = RoundedCornerShape(corner - 3.dp)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .then(
                        if (selected) {
                            Modifier.shadowSoft(2.dp, itemShape, Color(0x1F5B4C3C))
                        } else {
                            Modifier
                        },
                    )
                    .clip(itemShape)
                    .background(if (selected) CardWhite else Color.Transparent)
                    .quietClickable { onSelect(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option,
                    fontSize = 14.sp,
                    color = if (selected) Ink else InkSecondary,
                    fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 1,
                )
            }
        }
    }
}

/** 统一的浅暖色投影：让白色卡片从宣纸底上轻轻浮起来 */
fun Modifier.shadowSoft(elevation: Dp, shape: Shape, color: Color = Color(0x1A6B5B4A)): Modifier =
    this.shadow(
        elevation = elevation,
        shape = shape,
        clip = false,
        ambientColor = color,
        spotColor = color,
    )

/** 小型开关（用于「农历」切换） */
@Composable
fun TinySwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbOffset by animateDpAsState(
        targetValue = if (checked) 16.dp else 0.dp,
        animationSpec = tween(180),
        label = "tinyThumb",
    )
    val trackAlpha by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = tween(180),
        label = "tinyTrack",
    )
    Box(
        modifier = modifier
            .width(34.dp)
            .height(18.dp)
            .clip(CircleShape)
            .background(Color(0xFFE6E1D9))
            .background(ApricotLight.copy(alpha = trackAlpha))
            .quietClickable { onCheckedChange(!checked) }
            .padding(2.dp),
    ) {
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .size(14.dp)
                .clip(CircleShape)
                .background(Color.White),
        )
    }
}

/** 弹窗底部按钮：暖杏填充 / 浅米底；可通过 [contentColor] 调整文字颜色（如「删除」） */
@Composable
fun DialogButton(
    text: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    contentColor: Color? = null,
) {
    Box(
        modifier = modifier
            .height(46.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (filled) Apricot else Color(0xFFF3EFE9))
            .quietClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = contentColor ?: if (filled) Color.White else Ink,
            maxLines = 1,
        )
    }
}

/** 宣纸风单选弹窗：筛选、重复周期、提醒设置共用 */
@Composable
fun ChoiceDialog(
    title: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 42.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadowSoft(20.dp, RoundedCornerShape(24.dp), Color(0x336B5B4A))
                    .clip(RoundedCornerShape(24.dp))
                    .background(CardWhite)
                    .padding(horizontal = 14.dp, vertical = 18.dp),
            ) {
                Text(
                    text = title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Ink,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                options.forEachIndexed { index, option ->
                    val selected = index == selectedIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) ApricotSoft else Color.Transparent)
                            .quietClickable { onSelect(index) }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = option,
                            fontSize = 15.sp,
                            color = if (selected) ApricotDeep else Ink,
                            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = Apricot,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                    if (index != options.lastIndex) Spacer(Modifier.height(2.dp))
                }
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(10.dp))
                        .quietClickable(onClick = onDismiss)
                        .padding(horizontal = 22.dp, vertical = 9.dp),
                ) {
                    Text(text = "取消", fontSize = 14.sp, color = InkSecondary)
                }
            }
        }
    }
}

/**
 * 单列滚轮：每页固定 [itemHeight]，上下各留 [verticalPadding]，让首尾选项也能停在正中间。
 * 日期滚轮与记一笔的时间选择器共用。
 */
@Composable
fun WheelColumn(
    items: List<String>,
    selectedIndex: Int,
    onSelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
    itemHeight: Dp = 40.dp,
    verticalPadding: Dp = 80.dp,
    activeTextSize: Int = 18,
    idleTextSize: Int = 16,
) {
    val count = items.size
    if (count == 0) {
        Box(modifier = modifier)
        return
    }
    val safeSelected = selectedIndex.coerceIn(0, count - 1)
    val pagerState = rememberPagerState(initialPage = safeSelected) { count }
    val latestOnSelected by rememberUpdatedState(onSelected)

    // 外部选择变化（例如换月后日期被收敛、或切换公历/农历）时，让滚轮同步到对应位置
    LaunchedEffect(count, safeSelected) {
        if (pagerState.currentPage != safeSelected) {
            pagerState.scrollToPage(safeSelected)
        }
    }

    // 用户滚动停止后，把停稳的页面回传给上层
    LaunchedEffect(pagerState, safeSelected, count) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (page != safeSelected && page in 0 until count) {
                latestOnSelected(page)
            }
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        VerticalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            pageSize = PageSize.Fixed(itemHeight),
            contentPadding = PaddingValues(vertical = verticalPadding),
            pageSpacing = 0.dp,
        ) { page ->
            val active = page == pagerState.currentPage
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = items.getOrElse(page) { "" },
                    fontSize = if (active) activeTextSize.sp else idleTextSize.sp,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                    color = if (active) Ink else InkTertiary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** 事件类型小徽标：按类型给一个低饱和底色，自定义类型不显示 */
@Composable
fun CategoryBadge(
    category: NodeCategory,
    modifier: Modifier = Modifier,
    large: Boolean = false,
) {
    if (category.isCustom) return
    val (bg, fg) = when (category) {
        NodeCategory.BIRTHDAY -> Color(0xFFFBEEE5) to Color(0xFFB97A55)
        NodeCategory.ANNIVERSARY -> Color(0xFFF1ECF6) to Color(0xFF8B7BA6)
        NodeCategory.JOIN -> Color(0xFFF7EFE3) to Color(0xFFA9814F)
        NodeCategory.EXAM -> Color(0xFFEBF1EA) to Color(0xFF6E8A6B)
        NodeCategory.TRAVEL -> Color(0xFFEAF0F4) to Color(0xFF6F8FA6)
        NodeCategory.CUSTOM -> Color(0xFFF3EFE9) to Color(0xFF8A8177)
    }
    Box(
        modifier = modifier
            .height(if (large) 24.dp else 18.dp)
            .clip(RoundedCornerShape(if (large) 8.dp else 6.dp))
            .background(bg)
            .padding(horizontal = if (large) 9.dp else 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = category.label,
            fontSize = if (large) 12.sp else 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1,
        )
    }
}
