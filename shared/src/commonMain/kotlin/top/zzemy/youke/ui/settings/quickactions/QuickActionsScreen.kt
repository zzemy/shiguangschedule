package top.zzemy.youke.ui.settings.quickactions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import top.zzemy.youke.Destination
import top.zzemy.youke.ui.components.InfoCard
import top.zzemy.youke.ui.components.SectionHeader
import top.zzemy.youke.ui.theme.YouKeRadius
import top.zzemy.youke.ui.theme.YouKeSpacing
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.chevron_right_24px
import youke.shared.generated.resources.delete_24px
import youke.shared.generated.resources.desc_schedule_tweak
import youke.shared.generated.resources.item_quick_actions
import youke.shared.generated.resources.item_quick_delete
import youke.shared.generated.resources.item_schedule_tweak
import youke.shared.generated.resources.label_quick_action_category_schedule
import youke.shared.generated.resources.quick_delete_subtitle
import youke.shared.generated.resources.swap_horiz_24px

/**
 * 快捷操作二级页面
 * 用于收纳高频使用的工具类功能，如调课、临时改动等
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickActionsScreen(
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.item_quick_actions),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.arrow_back_24px),
                            contentDescription = stringResource(Res.string.a11y_back)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = YouKeSpacing.pageHorizontal, vertical = YouKeSpacing.md),
            verticalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
        ) {
            SectionHeader(title = stringResource(Res.string.label_quick_action_category_schedule))

            InfoCard(contentPadding = PaddingValues(vertical = YouKeSpacing.xs)) {
                QuickActionItem(
                    icon = vectorResource(Res.drawable.swap_horiz_24px),
                    title = stringResource(Res.string.item_schedule_tweak),
                    subtitle = stringResource(Res.string.desc_schedule_tweak),
                    onClick = { onNavigate(Destination.TweakSchedule) }
                )

                HorizontalDivider(
                    modifier = Modifier.padding(start = 64.dp, end = 16.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                )

                QuickActionItem(
                    icon = vectorResource(Res.drawable.delete_24px),
                    iconTint = MaterialTheme.colorScheme.error,
                    iconContainerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.6f),
                    title = stringResource(Res.string.item_quick_delete),
                    subtitle = stringResource(Res.string.quick_delete_subtitle),
                    onClick = { onNavigate(Destination.QuickDelete) }
                )
            }
        }
    }
}

/**
 * 快捷操作单项组件
 */
@Composable
private fun QuickActionItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    iconContainerColor: Color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clickable { onClick() }
            .padding(horizontal = YouKeSpacing.cardPadding, vertical = YouKeSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(YouKeSpacing.md)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(YouKeRadius.chip))
                .background(iconContainerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = vectorResource(Res.drawable.chevron_right_24px),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.size(20.dp)
        )
    }
}