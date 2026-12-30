package com.zhenxiang.superimage.home

import android.app.Activity
import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.documentfile.provider.DocumentFile
import com.arkivanov.decompose.ComponentContext
import com.arkivanov.decompose.router.stack.StackNavigation
import com.zhenxiang.realesrgan.UpscalingModel
import com.zhenxiang.superimage.BuildConfig
import com.zhenxiang.superimage.datastore.SETTINGS_DATA_STORE_QUALIFIER
import com.zhenxiang.superimage.datastore.writeIntIdentifiable
import com.zhenxiang.superimage.intent.InputImageIntentManager
import com.zhenxiang.superimage.shared.model.Changelog
import com.zhenxiang.superimage.shared.model.InputImage
import com.zhenxiang.superimage.shared.model.OutputFormat
import com.zhenxiang.superimage.navigation.ChildComponent
import com.zhenxiang.superimage.navigation.RootComponent
import com.zhenxiang.superimage.navigation.getViewModel
import com.zhenxiang.superimage.playstore.AppTracker
import com.zhenxiang.superimage.playstore.InAppReviewManager
import com.zhenxiang.superimage.tracking.AppReviewTracking
import com.zhenxiang.superimage.tracking.AppVersionTracking
import com.zhenxiang.superimage.work.RealESRGANWorker
import com.zhenxiang.superimage.work.RealESRGANWorkerManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject
import timber.log.Timber
import java.io.File
import java.io.InputStream
import java.util.concurrent.atomic.AtomicLong

class HomePageComponent(
    componentContext: ComponentContext,
    navigation: StackNavigation<RootComponent.Config>
): ChildComponent<HomePageComponent.ViewModel>(componentContext, navigation) {

    override val viewModel = getViewModel(::ViewModel)

    enum class QueueStatus { Waiting, Running, Done, Failed, Cancelled }

    data class QueueItem(
        val id: Long,
        val image: InputImage,
        val model: UpscalingModel,
        val format: OutputFormat,
        val status: QueueStatus = QueueStatus.Waiting,
        val progress: Float = 0f,
        val estimatedMillisLeft: Long = -1L,
        val outputUri: Uri? = null
    )

    class ViewModel: ChildComponent.ViewModel(), KoinComponent {

        private val context by inject<Context>()
        private val appReviewTracking by inject<AppReviewTracking>()
        private val inAppReviewManager = InAppReviewManager(context)
        private val appTracker by inject<AppTracker>()

        private val realESRGANWorkerManager = get<RealESRGANWorkerManager>()
        private val inputImageIntentManager by inject<InputImageIntentManager>()
        private val dataStore by inject<DataStore<Preferences>>(SETTINGS_DATA_STORE_QUALIFIER)
        private val outputFormatPrefKey = intPreferencesKey("output_format")
        private val upscalingModelPrefKey = intPreferencesKey("upscaling_model")

        private val nextId = AtomicLong(1L)
        private var cancellingId: Long? = null

        val selectedOutputFormatFlow: MutableStateFlow<OutputFormat>
        val selectedUpscalingModelFlow: MutableStateFlow<UpscalingModel>
        val pendingImagesFlow = MutableStateFlow<List<InputImage>>(emptyList())
        val loadingImagesFlow = MutableStateFlow(false)
        val queueFlow = MutableStateFlow<List<QueueItem>>(emptyList())
        val pausedFlow = MutableStateFlow(false)
        val showChangelogFlow: MutableStateFlow<Changelog>

        init {
            val prefs = runBlocking { dataStore.data.first() }
            selectedOutputFormatFlow = MutableStateFlow(
                OutputFormat.fromId(prefs[outputFormatPrefKey]) ?: OutputFormat.PNG
            )
            selectedUpscalingModelFlow = MutableStateFlow(
                UpscalingModel.fromId(prefs[upscalingModelPrefKey]) ?: UpscalingModel.X2_PLUS
            )
            viewModelScope.launch(Dispatchers.IO) {
                selectedOutputFormatFlow.collect {
                    dataStore.writeIntIdentifiable(outputFormatPrefKey, it)
                }
            }
            viewModelScope.launch(Dispatchers.IO) {
                selectedUpscalingModelFlow.collect {
                    dataStore.writeIntIdentifiable(upscalingModelPrefKey, it)
                }
            }

            viewModelScope.launch {
                realESRGANWorkerManager.workProgressFlow.collect { work ->
                    onWorkProgress(work)
                }
            }
            viewModelScope.launch {
                inputImageIntentManager.imageUriFlow.collect {
                    loadImages(listOf(it))
                }
            }

            if (runBlocking { AppVersionTracking.shouldShowChangelog(dataStore) }) {
                showChangelogFlow = MutableStateFlow(Changelog.Loading)
                viewModelScope.launch(Dispatchers.IO) {
                    AppVersionTracking.clearShowChangelog(dataStore)
                    showChangelogFlow.tryEmit(readChangelog())
                }
            } else {
                showChangelogFlow = MutableStateFlow(Changelog.Hide)
            }

            setupShowReviewTracking()
            appTracker.trackViewScreen("home_page")
        }

        private fun setupShowReviewTracking() {
            viewModelScope.launch(Dispatchers.IO) {
                if (appReviewTracking.shouldShowReviewFlow()) {
                    inAppReviewManager.prepareReviewInfo()
                } else {
                    realESRGANWorkerManager.workProgressFlow.collect {
                        if (it?.second is RealESRGANWorker.Progress.Success && appReviewTracking.shouldShowReviewFlow()) {
                            inAppReviewManager.prepareReviewInfo()
                        }
                    }
                }
            }
        }

        fun loadImages(imageUris: List<Uri>) {
            if (imageUris.isEmpty()) return
            loadingImagesFlow.tryEmit(true)
            viewModelScope.launch(Dispatchers.IO) {
                val images = imageUris.mapNotNull { createInputImage(it) }
                if (images.isNotEmpty()) {
                    pendingImagesFlow.emit(pendingImagesFlow.value + images)
                }
                loadingImagesFlow.emit(false)
            }
        }

        private fun createInputImage(imageUri: Uri): InputImage? {
            val imageFileName = DocumentFile.fromSingleUri(context, imageUri)?.name
                ?: imageUri.lastPathSegment ?: return null
            val tempImageFile = context.contentResolver.openInputStream(imageUri)?.use {
                copyToTempFile(it)
            } ?: return null
            val options = BitmapFactory.Options()
            options.inJustDecodeBounds = true
            tempImageFile.inputStream().use {
                BitmapFactory.decodeStream(it, null, options)
            }
            if (options.outWidth <= 0 || options.outHeight <= 0) {
                tempImageFile.delete()
                return null
            }
            return InputImage(imageFileName, tempImageFile, options.outWidth, options.outHeight)
        }

        private fun copyToTempFile(inputStream: InputStream): File = realESRGANWorkerManager.createTempImageFile().apply {
            outputStream().use { outputStream ->
                inputStream.copyTo(outputStream)
            }
        }

        fun addPendingToQueue() {
            val pending = pendingImagesFlow.value
            if (pending.isEmpty()) return
            pendingImagesFlow.tryEmit(emptyList())
            val items = pending.map {
                QueueItem(
                    id = nextId.getAndIncrement(),
                    image = it,
                    model = selectedUpscalingModelFlow.value,
                    format = selectedOutputFormatFlow.value
                )
            }
            queueFlow.tryEmit(queueFlow.value + items)
            startNext()
        }

        fun cancelPending() {
            val pending = pendingImagesFlow.value
            pendingImagesFlow.tryEmit(emptyList())
            viewModelScope.launch(Dispatchers.IO) {
                pending.forEach { realESRGANWorkerManager.deleteTempImageFile(it.tempFile) }
            }
        }

        fun removePending(image: InputImage) {
            pendingImagesFlow.tryEmit(pendingImagesFlow.value - image)
            viewModelScope.launch(Dispatchers.IO) {
                realESRGANWorkerManager.deleteTempImageFile(image.tempFile)
            }
        }

        fun togglePaused() {
            val paused = !pausedFlow.value
            pausedFlow.value = paused
            realESRGANWorkerManager.setPaused(paused)
            if (!paused) startNext()
        }

        fun removeItem(id: Long) {
            val item = queueFlow.value.firstOrNull { it.id == id } ?: return
            if (item.status == QueueStatus.Running) {
                cancellingId = id
                realESRGANWorkerManager.cancelWork()
                return
            }
            queueFlow.tryEmit(queueFlow.value.filterNot { it.id == id })
            viewModelScope.launch(Dispatchers.IO) {
                realESRGANWorkerManager.deleteTempImageFile(item.image.tempFile)
            }
        }

        fun retryItem(id: Long) {
            updateItem(id) {
                it.copy(status = QueueStatus.Waiting, progress = 0f, estimatedMillisLeft = -1L, outputUri = null)
            }
            startNext()
        }

        fun clearFinished() {
            val finished = queueFlow.value.filter {
                it.status == QueueStatus.Done || it.status == QueueStatus.Failed || it.status == QueueStatus.Cancelled
            }
            queueFlow.tryEmit(queueFlow.value - finished.toSet())
            viewModelScope.launch(Dispatchers.IO) {
                finished.forEach { realESRGANWorkerManager.deleteTempImageFile(it.image.tempFile) }
            }
        }

        private fun updateItem(id: Long, update: (QueueItem) -> QueueItem) {
            queueFlow.tryEmit(queueFlow.value.map { if (it.id == id) update(it) else it })
        }

        private fun startNext() {
            if (pausedFlow.value) return
            if (queueFlow.value.any { it.status == QueueStatus.Running }) return
            val next = queueFlow.value.firstOrNull { it.status == QueueStatus.Waiting } ?: return
            updateItem(next.id) { it.copy(status = QueueStatus.Running, progress = 0f) }
            realESRGANWorkerManager.beginWork(
                RealESRGANWorker.InputData(
                    next.image.fileName,
                    next.image.tempFile.name,
                    next.format,
                    next.model
                )
            )
        }

        private fun onWorkProgress(work: Pair<RealESRGANWorker.InputData, RealESRGANWorker.Progress>?) {
            val running = queueFlow.value.firstOrNull { it.status == QueueStatus.Running } ?: return
            if (work == null) {
                if (cancellingId == running.id) {
                    cancellingId = null
                    updateItem(running.id) { it.copy(status = QueueStatus.Cancelled, progress = 0f) }
                    realESRGANWorkerManager.clearCurrentWorkProgress()
                    startNext()
                }
                return
            }
            if (work.first.tempFileName != running.image.tempFile.name) return
            when (val progress = work.second) {
                is RealESRGANWorker.Progress.Running -> updateItem(running.id) {
                    it.copy(progress = progress.progress, estimatedMillisLeft = progress.estimatedMillisLeft)
                }
                is RealESRGANWorker.Progress.Success -> {
                    updateItem(running.id) {
                        it.copy(status = QueueStatus.Done, progress = 100f, outputUri = progress.outputFileUri)
                    }
                    realESRGANWorkerManager.clearCurrentWorkProgress()
                    startNext()
                }
                is RealESRGANWorker.Progress.Failed -> {
                    updateItem(running.id) { it.copy(status = QueueStatus.Failed, progress = 0f) }
                    realESRGANWorkerManager.clearCurrentWorkProgress()
                    startNext()
                }
            }
        }

        private suspend fun readChangelog(): Changelog = try {
            context.assets.open(BuildConfig.CHANGELOG_ASSET_NAME).reader().use {
                val lines = mutableListOf<String>()
                it.forEachLine { line ->
                    if (line.isNotBlank()) {
                        lines.add(line)
                    }
                }
                if (lines.isEmpty()) Changelog.Hide else Changelog.Show(lines)
            }
        } catch (e: Exception) {
            Timber.wtf(e)
            Changelog.Hide
        }

        fun showReviewFlowConditionally(activity: Activity) {
            if (inAppReviewManager.reviewFlowReady) {
                inAppReviewManager.launchReviewFlow(activity)
            }
        }
    }
}
