package com.ssn.timemark.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ssn.timemark.data.PosterStyle
import com.ssn.timemark.ui.theme.Apricot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 时光长图预览弹窗：深色底上纵向浏览整张长图，
 * 底部提供四枚「长图样式」胶囊（手账 / 旧车票 / 夜航 / 素笺），切换即按新版式重新生成；
 * 最下方为「保存到相册」与「分享」。
 */
@Composable
fun PosterPreviewDialog(
    file: File,
    style: PosterStyle,
    busy: Boolean,
    onSelectStyle: (PosterStyle) -> Unit,
    onDismiss: () -> Unit,
    onSaveToGallery: () -> Unit,
    onShare: () -> Unit,
) {
    val bitmap by produceState<ImageBitmap?>(initialValue = null, key1 = file.path) {
        value = withContext(Dispatchers.IO) {
            runCatching { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }.getOrNull()
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF1B1917))
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "时光长图",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color.White.copy(alpha = 0.92f),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 6.dp),
                )
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .quietClickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭预览",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap!!,
                        contentDescription = "时光长图",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .alpha(if (busy) 0.45f else 1f),
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            color = Apricot,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = "正在展开长图…",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.6f),
                        )
                    }
                }
                if (busy) {
                    Column(
                        modifier = Modifier
                            .padding(top = 120.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xCC1B1917))
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            color = Apricot,
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "正在换一种版式…",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.7f),
                        )
                    }
                }
            }

            // 长图样式：四枚胶囊，选中态暖杏描边
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 6.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "长图样式",
                        fontSize = 12.sp,
                        letterSpacing = 1.5.sp,
                        color = Color.White.copy(alpha = 0.52f),
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "切换样式 · 版式与纸张一起换",
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.34f),
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PosterStyle.entries.forEach { item ->
                        val selected = item == style
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(
                                    if (selected) Apricot.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.03f),
                                )
                                .border(
                                    width = if (selected) 1.5.dp else 1.dp,
                                    color = if (selected) Apricot else Color.White.copy(alpha = 0.15f),
                                    shape = RoundedCornerShape(20.dp),
                                )
                                .quietClickable { onSelectStyle(item) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Brush.linearGradient(item.swatchColors())),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = item.label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.6f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DialogButton(
                    text = "保存到相册",
                    filled = false,
                    modifier = Modifier.weight(1f),
                    onClick = onSaveToGallery,
                )
                DialogButton(
                    text = "分享",
                    filled = true,
                    modifier = Modifier.weight(1f),
                    onClick = onShare,
                )
            }
        }
    }
}

/** 胶囊左侧的小圆色样：分别取自四套纸张的底色与主色 */
private fun PosterStyle.swatchColors(): List<Color> = when (this) {
    PosterStyle.HAND -> listOf(Color(0xFFFAF9F6), Color(0xFFD98A63))
    PosterStyle.KRAFT -> listOf(Color(0xFFF3E6CD), Color(0xFF8B4A32))
    PosterStyle.NIGHT -> listOf(Color(0xFF16283B), Color(0xFFD9A35F))
    PosterStyle.PLAIN -> listOf(Color(0xFFF5F3EE), Color(0xFF1E1E1C))
}
