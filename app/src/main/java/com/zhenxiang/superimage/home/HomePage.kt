package com.zhenxiang.superimage.home

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import com.arkivanov.decompose.router.stack.push
import com.arkivanov.essenty.lifecycle.ext.collectAsStateWithLifecycle
import com.zhenxiang.realesrgan.UpscalingModel
import com.zhenxiang.superimage.BuildConfig
import com.zhenxiang.superimage.R
import com.zhenxiang.superimage.navigation.RootComponent
import com.zhenxiang.superimage.shared.model.Changelog
import com.zhenxiang.superimage.shared.model.InputImage
import com.zhenxiang.superimage.shared.model.OutputFormat
import com.zhenxiang.superimage.ui.mono.EllipsisText
import com.zhenxiang.superimage.utils.IntentUtils
import com.zhenxiang.superimage.utils.TimeUtils
import kotlin.math.roundToInt

private typealias QueueItem = HomePageComponent.QueueItem
private typealias QueueStatus = HomePageComponent.QueueStatus

@Composable
fun HomePage(component: HomePageComponent) = component.viewModel.let { viewModel ->
    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris -> viewModel.loadImages(uris) }
    val requestPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val context = LocalContext.current
        LaunchedEffect(Unit) {
            if (ContextCompat.checkSelfPermission(
                    context, Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                requestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val activity = LocalContext.current as Activity
    val pending by viewModel.pendingImagesFlow.collectAsStateWithLifecycle()
    val queue by viewModel.queueFlow.collectAsStateWithLifecycle()
    val paused by viewModel.pausedFlow.collectAsStateWithLifecycle()
    val loading by viewModel.loadingImagesFlow.collectAsStateWithLifecycle()
    val selectedModel by viewModel.selectedUpscalingModelFlow.collectAsStateWithLifecycle()
    val selectedFormat by viewModel.selectedOutputFormatFlow.collectAsStateWithLifecycle()

    val pickImages = { imagePicker.launch(arrayOf("image/*")) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val wide = maxWidth >= 600.dp
        when {
            pending.isNotEmpty() || loading -> SelectModelScreen(
                wide = wide,
                pending = pending,
                loading = loading,
                selectedModel = selectedModel,
                selectedFormat = selectedFormat,
                onModelSelected = { viewModel.selectedUpscalingModelFlow.tryEmit(it) },
                onFormatSelected = { viewModel.selectedOutputFormatFlow.tryEmit(it) },
                onAddMore = pickImages,
                onRemovePending = { viewModel.removePending(it) },
                onBack = { viewModel.cancelPending() },
                onAddToQueue = {
                    viewModel.addPendingToQueue()
                    viewModel.showReviewFlowConditionally(activity)
                }
            )
            queue.isEmpty() -> StartScreen(
                wide = wide,
                selectedModel = selectedModel,
                onModelSelected = { viewModel.selectedUpscalingModelFlow.tryEmit(it) },
                onSelectImages = pickImages,
                onSettings = { component.navigation.push(RootComponent.Config.Settings) }
            )
            else -> QueueScreen(
                wide = wide,
                queue = queue,
                paused = paused,
                onAddImages = pickImages,
                onTogglePaused = { viewModel.togglePaused() },
                onClearFinished = { viewModel.clearFinished() },
                onRemoveItem = { viewModel.removeItem(it) },
                onRetryItem = { viewModel.retryItem(it) },
                onSettings = { component.navigation.push(RootComponent.Config.Settings) }
            )
        }
    }

    val changelog by viewModel.showChangelogFlow.collectAsStateWithLifecycle()
    if (changelog is Changelog.Show) {
        AlertDialog(
            onDismissRequest = { viewModel.showChangelogFlow.tryEmit(Changelog.Hide) },
            title = { Text(stringResource(R.string.changelog_dialog_title)) },
            text = {
                LazyColumn {
                    item {
                        Text(
                            stringResource(R.string.version_template, BuildConfig.VERSION_NAME),
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }
                    items((changelog as Changelog.Show).items) {
                        Text(stringResource(R.string.changelog_item_template, it))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.showChangelogFlow.tryEmit(Changelog.Hide) }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }
}


@Composable
private fun Modifier.bounceScroll(): Modifier {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val connection = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource
            ): Offset {
                if (available.y != 0f) {
                    scope.launch {
                        offset.snapTo((offset.value + available.y * 0.35f).coerceIn(-90f, 90f))
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: androidx.compose.ui.unit.Velocity, available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                offset.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 220f))
                return super.onPostFling(consumed, available)
            }
        }
    }
    LaunchedEffect(offset.value) {
        if (offset.value != 0f) {
            kotlinx.coroutines.delay(90)
            offset.animateTo(0f, spring(dampingRatio = 0.45f, stiffness = 220f))
        }
    }
    return this
        .nestedScroll(connection)
        .graphicsLayer { translationY = offset.value }
}

@Composable
private fun BlurBar(
    modifier: Modifier = Modifier,
    centered: Boolean = false,
    content: @Composable RowScope.() -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Color.Transparent)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center
        else Arrangement.Start,
        content = content
    )
}

@Composable
private fun TopBlurBar(
    title: String,
    onBack: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null
) {
    BlurBar(
        modifier = Modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
        )
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back_24),
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        } else {
            Icon(
                painter = painterResource(R.drawable.outline_auto_awesome_24),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        if (onSettings != null) {
            IconButton(onClick = onSettings) {
                Icon(
                    painter = painterResource(R.drawable.ic_gear_24),
                    contentDescription = stringResource(R.string.settings),
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    enabled: Boolean = true
) {
    if (filled) {
        Button(
            onClick = onClick,
            modifier = modifier.height(48.dp),
            enabled = enabled,
            shape = CircleShape
        ) { Text(text, maxLines = 1, softWrap = false) }
    } else {
        Button(
            onClick = onClick,
            modifier = modifier.height(48.dp),
            enabled = enabled,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        ) { Text(text, maxLines = 1, softWrap = false) }
    }
}

@Composable
private fun modelContainerColor(model: UpscalingModel): Color = when (model) {
    UpscalingModel.X2_PLUS -> MaterialTheme.colorScheme.secondaryContainer
    UpscalingModel.X4_PLUS -> MaterialTheme.colorScheme.primaryContainer
    UpscalingModel.X4_PLUS_ANIME -> MaterialTheme.colorScheme.tertiaryContainer
}

@Composable
private fun ModelCard(
    model: UpscalingModel,
    selected: Boolean,
    subtitle: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable { onClick() },
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) modelContainerColor(model)
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.outline_auto_awesome_24),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(model.labelRes),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "✓",
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}



@Composable
private fun WaveBackground() {
    val color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.20f)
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
        drawPath(path, color)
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
        drawPath(path2, color.copy(alpha = 0.18f))
    }
}

@Composable
private fun BottomCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content
        )
    }
}

@Composable
private fun ModelTiles(
    selectedModel: UpscalingModel,
    onModelSelected: (UpscalingModel) -> Unit
) {
    Text(
        text = "Model",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        UpscalingModel.VALUES.forEach { model ->
            val selected = model == selectedModel
            Card(
                modifier = Modifier
                    .weight(1f)
                    .height(80.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .then(
                        if (selected) Modifier.border(
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary),
                            RoundedCornerShape(18.dp)
                        ) else Modifier
                    )
                    .clickable { onModelSelected(model) },
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    }
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        painter = painterResource(R.drawable.outline_auto_awesome_24),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = stringResource(model.labelRes),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun StartScreen(
    wide: Boolean,
    selectedModel: UpscalingModel,
    onModelSelected: (UpscalingModel) -> Unit,
    onSelectImages: () -> Unit,
    onSettings: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        WaveBackground()
        if (wide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 24.dp, end = 24.dp, top = 132.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                SelectImagesCard(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    onSelectImages = onSelectImages
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Bottom
                ) {
                    BottomCard {
                        ModelTiles(selectedModel, onModelSelected)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 132.dp)
            ) {
                SelectImagesCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp),
                    onSelectImages = onSelectImages
                )
                Spacer(Modifier.weight(1f))
                BottomCard {
                    ModelTiles(selectedModel, onModelSelected)
                }
            }
        }
        TopBlurBar(
            title = stringResource(R.string.app_name),
            onSettings = onSettings
        )
    }
}

@Composable
private fun SelectImagesCard(
    modifier: Modifier = Modifier,
    onSelectImages: () -> Unit
) {
    Card(
        modifier = modifier,
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = Color.Transparent
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_image_24),
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.select_images_label),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "JPG, PNG up to 20 MB",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
            PillButton(
                text = stringResource(R.string.select_label) + "  +",
                onClick = onSelectImages,
                modifier = Modifier.fillMaxWidth(0.62f)
            )
        }
    }
}

@Composable
private fun SelectModelScreen(
    wide: Boolean,
    pending: List<InputImage>,
    loading: Boolean,
    selectedModel: UpscalingModel,
    selectedFormat: OutputFormat,
    onModelSelected: (UpscalingModel) -> Unit,
    onFormatSelected: (OutputFormat) -> Unit,
    onAddMore: () -> Unit,
    onRemovePending: (InputImage) -> Unit,
    onBack: () -> Unit,
    onAddToQueue: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        WaveBackground()
        val first = pending.firstOrNull()
        val modelCards: @Composable ColumnScope.() -> Unit = {
            BottomCard {
                Text(
                    text = "Format",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutputFormat.VALUES.forEach { format ->
                        Button(
                            onClick = { onFormatSelected(format) },
                            modifier = Modifier.weight(1f).height(44.dp),
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (format == selectedFormat) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    Color.Transparent
                                },
                                contentColor = if (format == selectedFormat) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        ) {
                            Text(
                                if (format == OutputFormat.JPEG) "JPEG" else format.formatName,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                ModelTiles(selectedModel, onModelSelected)
                first?.let {
                    Text(
                        text = stringResource(
                            R.string.resolution_template,
                            it.width, it.height,
                            it.width * selectedModel.scale,
                            it.height * selectedModel.scale
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                PillButton(
                    text = "✦  " + stringResource(R.string.add_to_queue_label),
                    onClick = onAddToQueue,
                    enabled = pending.isNotEmpty() && !loading,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (wide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 24.dp, end = 24.dp, top = 132.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    PendingThumbnails(
                        pending = pending,
                        loading = loading,
                        onAddMore = onAddMore,
                        onRemovePending = onRemovePending
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    content = modelCards
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = 132.dp)
            ) {
                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                    PendingThumbnails(
                    pending = pending,
                    loading = loading,
                    onAddMore = onAddMore,
                        onRemovePending = onRemovePending
                    )
                }
                Spacer(Modifier.weight(1f))
                Column(
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    content = modelCards
                )
            }
        }

        TopBlurBar(
            title = stringResource(R.string.select_model_title),
            onBack = onBack
        )
    }
}

@Composable
private fun PendingThumbnails(
    pending: List<InputImage>,
    loading: Boolean,
    onAddMore: () -> Unit,
    onRemovePending: (InputImage) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        pending.firstOrNull()?.let { image ->
            AsyncImage(
                model = image.tempFile,
                contentDescription = image.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(20.dp))
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(pending) { image ->
                Box {
                    AsyncImage(
                        model = image.tempFile,
                        contentDescription = image.fileName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                    IconButton(
                        onClick = { onRemovePending(image) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.baseline_close_24),
                            contentDescription = stringResource(R.string.close),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            item {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { onAddMore() },
                    contentAlignment = Alignment.Center
                ) {
                    Text("+", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        if (loading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Text(
            text = stringResource(R.string.images_selected_template, pending.size),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun QueueScreen(
    wide: Boolean,
    queue: List<QueueItem>,
    paused: Boolean,
    onAddImages: () -> Unit,
    onTogglePaused: () -> Unit,
    onClearFinished: () -> Unit,
    onRemoveItem: (Long) -> Unit,
    onRetryItem: (Long) -> Unit,
    onSettings: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        WaveBackground()
        if (wide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = 24.dp, end = 24.dp, top = 132.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .width(320.dp)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(
                        16.dp, Alignment.CenterVertically
                    )
                ) {
                    QueueSummary(queue)
                    QueueCounts(queue)
                }
                Spacer(modifier = Modifier.width(24.dp))
                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .widthIn(max = 640.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(queue, key = { it.id }) { item ->
                        QueueItemCard(item, onRemoveItem, onRetryItem)
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().bounceScroll(),
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = 132.dp, bottom = 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item { QueueSummary(queue) }
                items(queue, key = { it.id }) { item ->
                    QueueItemCard(item, onRemoveItem, onRetryItem)
                }
            }
        }

        TopBlurBar(
            title = stringResource(R.string.app_name),
            onSettings = onSettings
        )
        Box(modifier = Modifier.align(Alignment.BottomCenter)) {
            BottomCard {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(
                text = stringResource(R.string.add_label),
                onClick = onAddImages,
                filled = false,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(12.dp))
            if (queue.any {
                    it.status == QueueStatus.Done ||
                        it.status == QueueStatus.Failed ||
                        it.status == QueueStatus.Cancelled
                }
            ) {
                PillButton(
                    text = stringResource(R.string.clear_label),
                    onClick = onClearFinished,
                    filled = false,
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(12.dp))
            }
            PillButton(
                text = stringResource(
                    if (paused) R.string.resume_label else R.string.pause_label
                ),
                onClick = onTogglePaused,
                    modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueSummary(queue: List<QueueItem>) {
    val done = queue.count { it.status == QueueStatus.Done }
    val running = queue.firstOrNull { it.status == QueueStatus.Running }
    val fraction = if (queue.isEmpty()) 0f else {
        (done + (running?.progress?.coerceIn(0f, 100f)?.div(100f) ?: 0f)) / queue.size
    }
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(R.string.queue_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${(fraction * 100).roundToInt()}%",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = stringResource(R.string.queue_done_template, done, queue.size),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            LinearProgressIndicator(
                progress = fraction.coerceIn(0f, 1f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(CircleShape)
            )
        }
    }
}

@Composable
private fun QueueCounts(queue: List<QueueItem>) {
    val rows = listOf(
        R.string.status_done to queue.count { it.status == QueueStatus.Done },
        R.string.status_upscaling to queue.count { it.status == QueueStatus.Running },
        R.string.status_waiting to queue.count { it.status == QueueStatus.Waiting }
    )
    val containers = listOf(
        MaterialTheme.colorScheme.secondaryContainer,
        MaterialTheme.colorScheme.primaryContainer,
        MaterialTheme.colorScheme.tertiaryContainer
    )
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        rows.forEachIndexed { index, (labelRes, count) ->
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.weight(1f)
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = stringResource(labelRes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = count.toString(),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun QueueItemCard(
    item: QueueItem,
    onRemoveItem: (Long) -> Unit,
    onRetryItem: (Long) -> Unit
) {
    val context = LocalContext.current
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AsyncImage(
                model = item.image.tempFile,
                contentDescription = item.image.fileName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(72.dp)
                    .clip(RoundedCornerShape(16.dp))
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    EllipsisText(
                        text = item.image.fileName,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    if (item.status == QueueStatus.Done) {
                        Text(
                            text = "✓",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = { onRemoveItem(item.id) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.baseline_close_24),
                            contentDescription = stringResource(R.string.close),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = statusText(item) + " · " + stringResource(item.model.labelRes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (item.status == QueueStatus.Failed) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Text(
                    text = stringResource(
                        R.string.resolution_template,
                        item.image.width, item.image.height,
                        item.image.width * item.model.scale,
                        item.image.height * item.model.scale
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (item.status == QueueStatus.Running && item.progress < 0f) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                    )
                } else {
                    LinearProgressIndicator(
                        progress = when (item.status) {
                            QueueStatus.Done -> 1f
                            QueueStatus.Running -> (item.progress / 100f).coerceIn(0f, 1f)
                            else -> 0f
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (item.status == QueueStatus.Done && item.outputUri != null) {
                        Button(
                            onClick = {
                                context.startActivity(
                                    IntentUtils.viewImageIntent(item.outputUri)
                                )
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Text(stringResource(R.string.open))
                        }
                    }
                    if (item.status == QueueStatus.Failed ||
                        item.status == QueueStatus.Cancelled
                    ) {
                        Button(
                            onClick = { onRetryItem(item.id) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        ) {
                            Text(stringResource(R.string.retry))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun statusText(item: QueueItem): String {
    val context = LocalContext.current
    return when (item.status) {
        QueueStatus.Waiting -> stringResource(R.string.status_waiting)
        QueueStatus.Done -> stringResource(R.string.status_done)
        QueueStatus.Failed -> stringResource(R.string.status_failed)
        QueueStatus.Cancelled -> stringResource(R.string.status_cancelled)
        QueueStatus.Running -> {
            val base = stringResource(R.string.status_upscaling)
            if (item.progress < 0f) {
                base
            } else if (item.estimatedMillisLeft > 0L) {
                stringResource(
                    R.string.progress_and_estimated_time_template,
                    item.progress.roundToInt(),
                    TimeUtils.periodToString(context, item.estimatedMillisLeft)
                ).let { "$base $it" }
            } else {
                "$base ${item.progress.roundToInt()}%"
            }
        }
    }
}
