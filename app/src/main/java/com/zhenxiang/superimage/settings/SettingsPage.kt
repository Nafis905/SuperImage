package com.zhenxiang.superimage.settings

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.arkivanov.decompose.router.stack.StackNavigation
import com.arkivanov.decompose.router.stack.pop
import com.zhenxiang.superimage.BuildConfig
import com.zhenxiang.superimage.R
import com.zhenxiang.superimage.common.Identifiable
import com.zhenxiang.superimage.navigation.RootComponent
import com.zhenxiang.superimage.ui.daynight.DayNightMode
import com.zhenxiang.superimage.ui.mono.*
import com.zhenxiang.superimage.ui.theme.MonoTheme
import com.zhenxiang.superimage.ui.theme.border
import com.zhenxiang.superimage.ui.theme.spacing
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPage(component: SettingsPageComponent) = Scaffold(
    topBar = { TopBar(component.navigation) },
    contentWindowInsets = WindowInsets.safeDrawing
) { padding ->
    val waveColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, size.height * 0.18f)
            cubicTo(
                size.width * 0.35f, size.height * 0.05f,
                size.width * 0.55f, size.height * 0.30f,
                size.width, size.height * 0.28f
            )
            lineTo(size.width, 0f)
            lineTo(0f, 0f)
            close()
        }
        drawPath(path, waveColor)
        val path2 = androidx.compose.ui.graphics.Path().apply {
            moveTo(0f, size.height)
            cubicTo(
                size.width * 0.30f, size.height * 0.86f,
                size.width * 0.65f, size.height * 0.95f,
                size.width, size.height * 0.82f
            )
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path2, waveColor.copy(alpha = 0.18f))
    }
    LazyColumn(
        modifier = Modifier.padding(padding),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        item {
            SelectionPreferenceItem(
                state = component.viewModel.themeMode,
                mapToString = { stringResource(id = (DayNightMode.fromId(it) ?: DayNightMode.AUTO).stringRes) },
                values = DayNightMode.VALUES.toList(),
                valueToString = { stringResource(id = it.stringRes) },
                leadingIcon = {
                    if ((DayNightMode.fromId(it) ?: DayNightMode.AUTO).lightMode) {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_sun_24),
                            contentDescription = stringResource(id = R.string.light_label)
                        )
                    } else {
                        Icon(
                            painter = painterResource(id = R.drawable.ic_moon_stars_24),
                            contentDescription = stringResource(id = R.string.dark_label)
                        )
                    }
                },
                label = { Text(stringResource(id = R.string.theme_title)) }
            )
        }
        item {
            val context = LocalContext.current
            ListItem(
                leadingIcon = {
                    Icon(painterResource(id = R.drawable.ic_telegram_24), contentDescription = null)
                },
                label = { Text(stringResource(id = R.string.telegram_group_title)) },
                content = { Text(stringResource(id = R.string.telegram_group_desc)) }
            ) {
                SettingsPageComponent.openTelegramGroup(context)
            }
        }
        item {
            val context = LocalContext.current
            ListItem(
                leadingIcon = {
                    Icon(painterResource(id = R.drawable.ic_patreon_24), contentDescription = null)
                },
                label = { Text(stringResource(id = R.string.patreon_title)) },
                content = { Text(stringResource(id = R.string.patreon_desc)) }
            ) {
                SettingsPageComponent.openPatreonPage(context)
            }
        }
        item {
            val context = LocalContext.current
            ListItem(
                leadingIcon = {
                    Icon(painterResource(id = R.drawable.ic_github_24), contentDescription = null)
                },
                label = { Text(stringResource(id = R.string.project_page_title)) },
                content = { Text(stringResource(id = R.string.project_page_desc)) }
            ) {
                SettingsPageComponent.openGithubPage(context)
            }
        }
        item {
            ListItem(
                leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                label = { Text(stringResource(id = R.string.version_title)) },
                content = { Text(BuildConfig.VERSION_NAME) }
            )
        }
    }
}

@Composable
private fun TopBar(navigation: StackNavigation<RootComponent.Config>) = Row(
    modifier = Modifier
        .fillMaxWidth()
        .statusBarsPadding()
        .padding(horizontal = 8.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically
) {
    IconButton(onClick = { navigation.pop() }) {
        Icon(
            painter = painterResource(id = R.drawable.ic_arrow_back_24),
            contentDescription = stringResource(id = R.string.back),
            tint = MaterialTheme.colorScheme.onSurface
        )
    }
    Text(
        text = stringResource(id = R.string.settings),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun ListItem(
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable () -> Unit)? = null,
    label: @Composable () -> Unit,
    content: @Composable () -> Unit,
    onClick: () -> Unit = {}
) = Card(
    modifier = modifier
        .fillMaxWidth()
        .clip(MaterialTheme.shapes.large)
        .clickable(onClick = onClick),
    shape = MaterialTheme.shapes.large,
    colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surface
    )
) {
    Row(
        modifier = Modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) { leadingIcon() }
            Spacer(Modifier.width(12.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            ProvideTextStyle(
                value = MaterialTheme.typography.titleMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface
                ),
                content = label
            )
            ProvideTextStyle(
                value = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                content = content
            )
        }
        Text(
            text = "›",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun <T: Identifiable<Int>> SelectionPreferenceDialog(
    onDismissRequest: () -> Unit,
    title: @Composable () -> Unit,
    state: IntPreferenceState,
    values: List<T>,
    valueToString: @Composable (T) -> String,
) {
    val coroutineScope = rememberCoroutineScope()
    val selectedValue by state.state

    AlertDialog(
        onDismissRequest = onDismissRequest,
        title = title,
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                values.forEach { value ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.large)
                            .clickable {
                                coroutineScope.launch { state.setValue(value.id) }
                                onDismissRequest()
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = valueToString(value),
                            modifier = Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        RadioButton(
                            selected = selectedValue == value.id,
                            onClick = {
                                coroutineScope.launch { state.setValue(value.id) }
                                onDismissRequest()
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Button(
                onClick = onDismissRequest,
                shape = androidx.compose.foundation.shape.CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Text(stringResource(id = R.string.cancel))
            }
        }
    )
}

@Composable
private fun <T: Identifiable<Int>> SelectionPreferenceItem(
    state: IntPreferenceState,
    mapToString: @Composable (Int) -> String,
    values: List<T>,
    valueToString: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    leadingIcon: (@Composable (Int) -> Unit)? = null,
    label: @Composable () -> Unit,
) {

    val value by state.state
    var dialogOpen by remember { mutableStateOf(false) }

    ListItem(
        modifier = modifier,
        leadingIcon = { leadingIcon?.invoke(value) },
        label = label,
        content = {
            Text(mapToString(value))
        }
    ) {
        dialogOpen = true
    }

    if (dialogOpen) {
        SelectionPreferenceDialog(
            onDismissRequest = { dialogOpen = false },
            title = label,
            state = state,
            values = values,
            valueToString = valueToString
        )
    }
}

@Composable
@Preview(showBackground = true)
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
private fun ListItemPreview() = MonoTheme {
    Surface {
        ListItem(
            leadingIcon = { Icon(Icons.Default.List, contentDescription = null) },
            label = { Text("Item label") },
            content = { Text("Item content") }
        )
    }
}
