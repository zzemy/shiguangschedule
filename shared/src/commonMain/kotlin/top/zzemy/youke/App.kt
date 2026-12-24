package top.zzemy.youke

import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.material3.Surface
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.metadata
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import top.zzemy.youke.data.model.StartScreen
import top.zzemy.youke.tool.ExternalFileManager
import top.zzemy.youke.ui.ai.AiAssistantScreen
import top.zzemy.youke.ui.ai.AiAssistantViewModel
import top.zzemy.youke.ui.components.AdaptiveNavigationScaffold
import top.zzemy.youke.ui.exam.ExamCenterScreen
import top.zzemy.youke.ui.exam.ExamCenterViewModel
import top.zzemy.youke.ui.jwglxt.WebVpnScreen
import top.zzemy.youke.ui.schedule.WeeklyScheduleScreen
import top.zzemy.youke.ui.schoolselection.list.AdapterSelectionScreen
import top.zzemy.youke.ui.schoolselection.list.SchoolSelectionListScreen
import top.zzemy.youke.ui.schoolselection.web.WebViewScreen
import top.zzemy.youke.ui.settings.SettingsScreen
import top.zzemy.youke.ui.settings.SettingsViewModel
import top.zzemy.youke.ui.settings.additional.LanguageSettingScreen
import top.zzemy.youke.ui.settings.additional.MoreOptionsScreen
import top.zzemy.youke.ui.settings.additional.OpenSourceLicensesScreen
import top.zzemy.youke.ui.settings.ai.AiSettingsScreen
import top.zzemy.youke.ui.settings.backup.BackupScreen
import top.zzemy.youke.ui.settings.contribution.ContributionScreen
import top.zzemy.youke.ui.settings.conversion.CourseTableConversionScreen
import top.zzemy.youke.ui.settings.course.AddEditCourseScreen
import top.zzemy.youke.ui.settings.coursemanagement.CourseInstanceListScreen
import top.zzemy.youke.ui.settings.coursemanagement.CourseNameListScreen
import top.zzemy.youke.ui.settings.coursetables.ManageCourseTablesScreen
import top.zzemy.youke.ui.settings.holiday.HolidayManagementScreen
import top.zzemy.youke.ui.settings.notification.NotificationSettingsScreen
import top.zzemy.youke.ui.settings.quickactions.QuickActionsScreen
import top.zzemy.youke.ui.settings.quickactions.delete.QuickDeleteScreen
import top.zzemy.youke.ui.settings.quickactions.tweaks.TweakScheduleScreen
import top.zzemy.youke.ui.settings.style.StyleSettingsScreen
import top.zzemy.youke.ui.settings.style.widget.WidgetStyleSettingsScreen
import top.zzemy.youke.ui.settings.themesettings.ThemeSettingsScreen
import top.zzemy.youke.ui.settings.time.ComboScheduleEditScreen
import top.zzemy.youke.ui.settings.time.SingleScheduleEditScreen
import top.zzemy.youke.ui.settings.time.TimeScheduleManagementScreen
import top.zzemy.youke.ui.settings.update.UpdateRepoScreen
import top.zzemy.youke.ui.theme.YouKeTheme
import top.zzemy.youke.ui.today.TodayScheduleScreen
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun App() {
    val viewModel: SettingsViewModel = koinViewModel()
    val state by viewModel.uiState.collectAsState()

    if (state.isReady) {
        YouKeTheme(settings = state.appSettings) {
            val startDest = remember(state.appSettings.startScreen) {
                when (state.appSettings.startScreen) {
                    StartScreen.COURSE_SCHEDULE -> Destination.CourseSchedule
                    StartScreen.TODAY_SCHEDULE -> Destination.TodaySchedule
                    StartScreen.AI_ASSISTANT -> Destination.AiAssistant
                }
            }
            AppNavigation(startDestination = startDest)
        }
    } else {
        Surface(modifier = Modifier.fillMaxSize()) {}
    }
}

@Composable
fun AppNavigation(startDestination: Destination) {
    val backStack = rememberNavBackStack(
        configuration = navSavedStateConfig,
        startDestination
    )

    val currentDestination = backStack.lastOrNull() as? Destination ?: startDestination

    var navHideFraction by remember { mutableFloatStateOf(0f) }
    val examCenterViewModel: ExamCenterViewModel = koinViewModel()
    val aiAssistantViewModel: AiAssistantViewModel = koinViewModel()

    val pendingFile by ExternalFileManager.pendingFile.collectAsState()

    val onNavigate: (Destination) -> Unit = remember(backStack) {
        { dest ->
            if (dest.isMainScreen) {
                if (backStack.lastOrNull() != dest) {
                    backStack.clear()
                    backStack.add(dest)
                }
            } else {
                if (backStack.lastOrNull() != dest) {
                    backStack.add(dest)
                }
            }
        }
    }

    LaunchedEffect(pendingFile) {
        val target = pendingFile?.targetDestination
        if (target != null && backStack.lastOrNull() != target) {
            onNavigate(target)
        }
    }

    val onBack: () -> Unit = remember(backStack) {
        {
            if (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            }
        }
    }

    // 判断当前是否为移动端窄屏（NavigationBar 模式）
    val layoutType = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfoV2())
    val isCompact = layoutType == NavigationSuiteType.NavigationBar
    val isImeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    val showNavigation = (!isCompact || currentDestination.isMainScreen) && !(isCompact && isImeVisible)

    // 动画规格定义
    val slideAnimSpec = tween<IntOffset>(300)

    val transitionSpec = remember(isCompact) {
        if (isCompact) {
            slideInHorizontally(initialOffsetX = { it }, animationSpec = slideAnimSpec) togetherWith
                    slideOutHorizontally(targetOffsetX = { -it / 3 }, animationSpec = slideAnimSpec) + fadeOut()
        } else {
            fadeIn(animationSpec = tween(150)) togetherWith ExitTransition.None
        }
    }

    val popTransitionSpec = remember(isCompact) {
        if (isCompact) {
            slideInHorizontally(initialOffsetX = { -it / 3 }, animationSpec = slideAnimSpec) + fadeIn() togetherWith
                    slideOutHorizontally(targetOffsetX = { it }, animationSpec = slideAnimSpec)
        } else {
            fadeIn(animationSpec = tween(150)) togetherWith ExitTransition.None
        }
    }

    val predictivePopTransitionSpec = remember(isCompact) {
        if (isCompact) {
            slideInHorizontally(initialOffsetX = { -it / 3 }, animationSpec = slideAnimSpec) + fadeIn() togetherWith
                    slideOutHorizontally(targetOffsetX = { it }, animationSpec = slideAnimSpec)
        } else {
            fadeIn(animationSpec = tween(150)) togetherWith ExitTransition.None
        }
    }

    AdaptiveNavigationScaffold(
        currentDestination = currentDestination,
        onTabSelected = onNavigate,
        showNavigation = showNavigation,
        navHideFractionProvider = { navHideFraction }
    ) { _ ->
        NavDisplay(
            backStack = backStack,
            onBack = onBack,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = { transitionSpec },
            popTransitionSpec = { popTransitionSpec },
            predictivePopTransitionSpec = { predictivePopTransitionSpec },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator()
            )
        ) { key ->
            val destination = key as Destination

            NavEntry(
                key = key,
                metadata = metadata {
                    put(YouKeNavMetadata.IsMainScreenKey, destination.isMainScreen)
                }
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    ScreenContent(
                        targetDest = destination,
                        onNavigate = onNavigate,
                        onBack = onBack,
                        onAiAssistantBack = {
                            if (backStack.size > 1) {
                                onBack()
                            } else {
                                onNavigate(Destination.CourseSchedule)
                            }
                        },
                        onNavHideFractionChanged = { navHideFraction = it },
                        examCenterViewModel = examCenterViewModel,
                        aiAssistantViewModel = aiAssistantViewModel,
                        onWebVpnSyncCompleted = {
                            if (backStack.lastOrNull() == Destination.JwglxtWebVpn) {
                                onBack()
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * 跨平台路由分发接口
 */
expect object PlatformScreenRouter {
    @Composable
    fun Content(
        destination: Destination,
        onNavigate: (Destination) -> Unit,
        onBack: () -> Unit
    ): Boolean
}

@Composable
fun ScreenContent(
    targetDest: Destination,
    onNavigate: (Destination) -> Unit,
    onBack: () -> Unit,
    onAiAssistantBack: () -> Unit = onBack,
    onNavHideFractionChanged: (Float) -> Unit,
    examCenterViewModel: ExamCenterViewModel,
    aiAssistantViewModel: AiAssistantViewModel,
    onWebVpnSyncCompleted: () -> Unit = {}
) {
    when (targetDest) {
        Destination.CourseSchedule -> WeeklyScheduleScreen(
            onNavigate = onNavigate,
            onBack = onBack,
            onNavHideFractionChanged = onNavHideFractionChanged
        )
        Destination.Settings -> SettingsScreen(onNavigate, onBack)
        Destination.TodaySchedule -> TodayScheduleScreen(onNavigate, onBack)
        Destination.AiAssistant -> AiAssistantScreen(
            onNavigate = onNavigate,
            onBack = onAiAssistantBack,
            viewModel = aiAssistantViewModel
        )
        Destination.ExamCenter -> ExamCenterScreen(
            onNavigate = onNavigate,
            onBack = onBack,
            viewModel = examCenterViewModel
        )
        Destination.ManageCourseTables -> ManageCourseTablesScreen(onBack)
        Destination.SchoolSelectionListScreen -> SchoolSelectionListScreen(onNavigate, onBack)
        Destination.CourseTableConversion -> CourseTableConversionScreen(onNavigate, onBack)
        Destination.NotificationSettings -> NotificationSettingsScreen(onBack)
        Destination.MoreOptions -> MoreOptionsScreen(onNavigate, onBack)
        Destination.OpenSourceLicenses -> OpenSourceLicensesScreen(onBack)
        Destination.UpdateRepo -> UpdateRepoScreen(onBack)
        Destination.QuickActions -> QuickActionsScreen(onNavigate, onBack)
        Destination.TweakSchedule -> TweakScheduleScreen(onBack)
        Destination.ContributionList -> ContributionScreen(onBack)
        Destination.CourseManagementList -> CourseNameListScreen(onNavigate, onBack)
        Destination.StyleSettings -> StyleSettingsScreen(onNavigate,onBack)
        Destination.QuickDelete -> QuickDeleteScreen(onBack)
        Destination.ThemeSettings -> ThemeSettingsScreen(onBack)
        Destination.BackupAndRestore -> BackupScreen(onBack)
        Destination.LanguageSettings -> LanguageSettingScreen(onBack)
        Destination.WidgetStyleSettings -> WidgetStyleSettingsScreen(onBack)
        Destination.HolidayManagement -> HolidayManagementScreen(onBack = onBack)
        Destination.AiSettings -> AiSettingsScreen(
            onBack = onBack,
            onOpenAssistant = { onNavigate(Destination.AiAssistant) }
        )
        Destination.JwglxtWebVpn -> WebVpnScreen(
            onBack = onBack,
            onSyncCompleted = onWebVpnSyncCompleted,
            onApplyWebVpnSync = { examMsg, gradeMsgs, url, cookies, studentId ->
                examCenterViewModel.applyWebVpnSync(
                    examMessage = examMsg,
                    gradeMessages = gradeMsgs,
                    currentUrl = url,
                    cookies = cookies,
                    studentId = studentId
                )
            }
        )

        Destination.TimeScheduleManagement -> TimeScheduleManagementScreen(
            onBack = onBack,
            onEditSingleSchedule = { tableId, isPublic, copyFromId ->
                onNavigate(Destination.SingleScheduleEdit(tableId, isPublic, copyFromId))
            },
            onEditComboSchedule = { comboId, copyFromId ->
                onNavigate(Destination.ComboScheduleEdit(comboId, copyFromId))
            }
        )

        // 单一/公共作息编辑页面路由
        is Destination.SingleScheduleEdit -> SingleScheduleEditScreen(
            tableId = targetDest.tableId,
            isPublic = targetDest.isPublic,
            copyFromId = targetDest.copyFromId,
            onBack = onBack
        )

        // 组合作息编辑页面路由
        is Destination.ComboScheduleEdit -> ComboScheduleEditScreen(
            comboId = targetDest.comboId,
            copyFromId = targetDest.copyFromId,
            onBack = onBack
        )

        is Destination.AdapterSelection -> AdapterSelectionScreen(
            onNavigate, onBack, targetDest.schoolId, targetDest.schoolName, targetDest.categoryNumber, targetDest.resourceFolder
        )
        is Destination.WebView -> WebViewScreen(
            onNavigate, onBack, targetDest.initialUrl, targetDest.assetJsPath
        )
        is Destination.AddEditCourse -> AddEditCourseScreen(
            onBack, targetDest.courseId
        )
        is Destination.CourseManagementDetail -> CourseInstanceListScreen(
            targetDest.courseName, onBack, onNavigate
        )

        is Destination.AndroidDestination,
        is Destination.IosDestination,
        is Destination.DesktopDestination -> {
            val handled = PlatformScreenRouter.Content(
                destination = targetDest,
                onNavigate = onNavigate,
                onBack = onBack
            )
            if (!handled) {
                LaunchedEffect(targetDest) {
                    onBack()
                }
            }
        }
    }
}