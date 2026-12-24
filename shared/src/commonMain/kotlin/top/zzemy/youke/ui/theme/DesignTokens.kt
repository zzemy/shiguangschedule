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
    val chip = 8.dp
    val control = 12.dp
    val button = 14.dp
    val card = 16.dp
    val cardLarge = 18.dp
    val sheet = 24.dp
    val dialog = 24.dp
}

/**
 * 统一克制视觉令牌：零投影卡片、极细描边、无底板单色图标。
 */
object YouKeElevation {
    val none = 0.dp
    val subtle = 1.dp
    val navCapsule = 2.dp
    val dialog = 6.dp
}

object YouKeStroke {
    val hairline = 0.5.dp
    val subtle = 0.75.dp
    val borderAlpha = 0.35f
}

object YouKeIconSize {
    val inline = 14.dp
    val action = 20.dp
    val listLeading = 22.dp
}

val YouKeShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(YouKeRadius.control),
    medium = RoundedCornerShape(YouKeRadius.card),
    large = RoundedCornerShape(YouKeRadius.sheet),
    extraLarge = RoundedCornerShape(28.dp)
)
