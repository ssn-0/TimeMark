package com.ssn.timemark.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.ssn.timemark.data.NodeTags
import com.ssn.timemark.ui.components.DialogButton
import com.ssn.timemark.ui.components.quietClickable
import com.ssn.timemark.ui.components.shadowSoft
import com.ssn.timemark.ui.theme.Apricot
import com.ssn.timemark.ui.theme.ApricotDeep
import com.ssn.timemark.ui.theme.ApricotSoft
import com.ssn.timemark.ui.theme.CardWhite
import com.ssn.timemark.ui.theme.Ink
import com.ssn.timemark.ui.theme.InkSecondary
import com.ssn.timemark.ui.theme.InkTertiary

/**
 * 标签选择弹窗：预设 + 已有标签 + 自定义新增。
 * 点选即时生效（多选，最多 [NodeTags.MAX_COUNT] 个，每个不超过 [NodeTags.MAX_LENGTH] 字），点「完成」收起。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TagPickerDialog(
    selected: List<String>,
    candidates: List<String>,
    onChange: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var input by remember { mutableStateOf("") }
    val cleanInput = input.trim().take(NodeTags.MAX_LENGTH)
    val full = selected.size >= NodeTags.MAX_COUNT
    val canAdd = cleanInput.isNotEmpty() && cleanInput !in selected && !full

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 26.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadowSoft(20.dp, RoundedCornerShape(24.dp), Color(0x336B5B4A))
                    .clip(RoundedCornerShape(24.dp))
                    .background(CardWhite)
                    .padding(horizontal = 20.dp, vertical = 20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "标签",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "已选 ${selected.size}/${NodeTags.MAX_COUNT}",
                        fontSize = 11.sp,
                        color = InkTertiary,
                    )
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    text = "标签用来分组与筛选，和事件类型互不影响；最多 ${NodeTags.MAX_COUNT} 个，每个不超过 ${NodeTags.MAX_LENGTH} 个字。",
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                    color = InkSecondary,
                )
                Spacer(Modifier.height(14.dp))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    candidates.forEach { tag ->
                        val isSelected = tag in selected
                        val disabled = full && !isSelected
                        Box(
                            modifier = Modifier
                                .height(34.dp)
                                .clip(RoundedCornerShape(17.dp))
                                .background(if (isSelected) Apricot else Color(0xFFF5F1EB))
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) Apricot else Color(0xFFEDE6DC),
                                    shape = RoundedCornerShape(17.dp),
                                )
                                .quietClickable(enabled = !disabled) { onChange(NodeTags.toggle(selected, tag)) }
                                .padding(horizontal = 13.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "#$tag",
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                color = when {
                                    isSelected -> Color.White
                                    disabled -> InkTertiary.copy(alpha = 0.5f)
                                    else -> Ink
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFF7F4EF))
                            .border(1.dp, Color(0xFFEFE8DF), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (input.isEmpty()) {
                            Text(
                                text = "自定义标签，最多 ${NodeTags.MAX_LENGTH} 个字",
                                fontSize = 12.5.sp,
                                color = InkTertiary,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            value = input,
                            onValueChange = { if (it.length <= NodeTags.MAX_LENGTH) input = it },
                            singleLine = true,
                            textStyle = TextStyle(fontSize = 13.sp, color = Ink),
                            cursorBrush = SolidColor(Apricot),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .height(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (canAdd) ApricotSoft else Color(0xFFF3EFE9))
                            .quietClickable(enabled = canAdd) {
                                onChange(NodeTags.toggle(selected, cleanInput))
                                input = ""
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "添加",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = if (canAdd) ApricotDeep else InkTertiary,
                        )
                    }
                }
                if (full) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "已选满 ${NodeTags.MAX_COUNT} 个标签，点一下已选的标签可以取消",
                        fontSize = 11.sp,
                        color = InkTertiary,
                    )
                }

                Spacer(Modifier.height(16.dp))
                DialogButton(
                    text = "完成",
                    filled = true,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onDismiss,
                )
            }
        }
    }
}
