package com.ssn.timemark.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ssn.timemark.ui.components.quietClickable
import com.ssn.timemark.ui.components.shadowSoft
import com.ssn.timemark.ui.theme.Apricot
import com.ssn.timemark.ui.theme.ApricotLight
import com.ssn.timemark.ui.theme.CardWhite
import com.ssn.timemark.ui.theme.InkSecondary

enum class HomeTab { NOW, RIVER }

/**
 * 底部悬浮胶囊导航：左侧「当下」、中间暖杏圆形「+」、右侧「长河」。
 */
@Composable
fun BottomNavBar(
    selected: HomeTab,
    onSelect: (HomeTab) -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 22.dp)
            .padding(top = 8.dp, bottom = 10.dp)
            .height(72.dp),
    ) {
        // 白色胶囊底
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(62.dp)
                .shadowSoft(14.dp, RoundedCornerShape(31.dp), Color(0x296B5B4A))
                .clip(RoundedCornerShape(31.dp))
                .background(CardWhite.copy(alpha = 0.97f))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavItem(
                selected = selected == HomeTab.NOW,
                label = "当下",
                icon = Icons.Outlined.CalendarMonth,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(HomeTab.NOW) },
            )
            Spacer(Modifier.width(70.dp))
            NavItem(
                selected = selected == HomeTab.RIVER,
                label = "长河",
                icon = Icons.Outlined.Inventory2,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(HomeTab.RIVER) },
            )
        }

        // 中间暖杏色「+」按钮
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 2.dp)
                .size(56.dp)
                .shadowSoft(12.dp, CircleShape, Color(0x66D98A63))
                .clip(CircleShape)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFFE69B77), Color(0xFFD9805A)),
                    ),
                )
                .quietClickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "新建节点",
                tint = Color.White,
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

@Composable
private fun RowScope.NavItem(
    selected: Boolean,
    label: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxHeight()
            .quietClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        // 选中指示条：胶囊顶部的一小段暖杏横线
        if (selected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 2.dp)
                    .width(26.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(ApricotLight),
            )
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(top = 7.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) Apricot else InkSecondary,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = label,
                fontSize = 11.sp,
                color = if (selected) Apricot else InkSecondary,
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            )
        }
    }
}
