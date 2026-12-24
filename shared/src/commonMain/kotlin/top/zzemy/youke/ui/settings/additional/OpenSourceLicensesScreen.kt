package top.zzemy.youke.ui.settings.additional

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import com.mikepenz.aboutlibraries.Libs
import com.mikepenz.aboutlibraries.ui.compose.m3.LibrariesContainer
import top.zzemy.youke.ui.components.LoadingPlaceholder
import top.zzemy.youke.ui.components.StatusPlaceholder
import top.zzemy.youke.ui.theme.YouKeSpacing
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import youke.shared.generated.resources.Res
import youke.shared.generated.resources.a11y_back
import youke.shared.generated.resources.arrow_back_24px
import youke.shared.generated.resources.info_24px
import youke.shared.generated.resources.label_loading
import youke.shared.generated.resources.text_loading_failed
import youke.shared.generated.resources.title_open_source_licenses

private sealed interface ResourceState<out T> {
    data object Loading : ResourceState<Nothing>
    data class Success<T>(val data: T) : ResourceState<T>
    data class Error(val message: String) : ResourceState<Nothing>
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalResourceApi::class)
@Composable
fun OpenSourceLicensesScreen(onBack: () -> Unit) {

    val librariesState by produceState<ResourceState<Libs?>>(initialValue = ResourceState.Loading) {
        value = try {
            val jsonString = Res.readBytes("files/aboutlibraries.json").decodeToString()
            val libs = Libs.Builder().withJson(jsonString).build()
            ResourceState.Success(libs)
        } catch (e: Exception) {
            ResourceState.Error(e.message ?: e.toString())
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.title_open_source_licenses),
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
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    scrolledContainerColor = Color.Transparent
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            when (val state = librariesState) {
                is ResourceState.Loading -> {
                    LoadingPlaceholder(
                        message = stringResource(Res.string.label_loading),
                        modifier = Modifier.fillMaxSize()
                    )
                }
                is ResourceState.Success -> {
                    LibrariesContainer(
                        libraries = state.data,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                is ResourceState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = YouKeSpacing.pageHorizontal),
                        contentAlignment = Alignment.Center
                    ) {
                        StatusPlaceholder(
                            title = stringResource(Res.string.title_open_source_licenses),
                            message = stringResource(Res.string.text_loading_failed, state.message),
                            icon = vectorResource(Res.drawable.info_24px),
                            isError = true
                        )
                    }
                }
            }
        }
    }
}