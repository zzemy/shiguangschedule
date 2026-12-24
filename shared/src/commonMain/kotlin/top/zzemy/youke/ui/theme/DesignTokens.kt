package top.zzemy.youke.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

/**
 * 统一间距令牌（4 / 8 / 12 / 16 / 24 尺度）。
 */
object YouKeSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp

    val pageHorizontal = 16.dp
    val cardPadding = 16.dp
    val cardCompactPadding = 12.dp
    val sectionGap = 16.dp
    val itemGap = 12.dp
    val floatingNavBarClearance = 88.dp
}

/**
 * 统一圆角令牌。
 */
object YouKeRadius {
    val chip = 10.dp
    val control = 12.dp
    val button = 14.dp
    val card = 16.dp
    val cardLarge = 18.dp
    val sheet = 24.dp
    val dialog = 24.dp
}

val YouKeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(YouKeRadius.control),
    medium = RoundedCornerShape(YouKeRadius.card),
    large = RoundedCornerShape(YouKeRadius.sheet),
    extraLarge = RoundedCornerShape(28.dp)
)
