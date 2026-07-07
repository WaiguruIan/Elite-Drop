package com.example.filedrop.viewmodel

import android.app.Application
import android.content.ContentUris
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.annotation.OptIn
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.filedrop.server.FileServer
import com.example.filedrop.server.SendingMode
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.example.filedrop.data.OnboardingRepository
import com.example.filedrop.server.FileSharingService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.util.Log
import android.content.ServiceConnection
import android.content.ComponentName
import android.os.IBinder
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

/**
 * Playback progress state, separated to avoid global UI recompositions.
 */
@Immutable
data class PlaybackProgress(
    val progress: Float = 0f,
    val currentTime: String = "00:00",
    val duration: String = "00:00"
)

data class PendingShare(
    val uris: List<Uri>,
    val names: List<String>,
    val totalSizeBytes: Long,
    val estimatedZipSizeBytes: Long = totalSizeBytes
)

data class SharedItem(
    val uri: Uri,
    val name: String,
    val size: String,
    val sizeBytes: Long,
    val mimeType: String,
    val packageName: String? = null
)

/**
 * Immutable UI state for the main screen.
 */
@Immutable
data class MainUiState(
    val selectedFileUri: Uri? = null,
    val selectedFileName: String? = null,
    val selectedFileSize: String? = null,
    val selectedFileMimeType: String? = null,
    val serverUrl: String? = null,
    val qrBitmap: Bitmap? = null,
    val hotspotQrBitmap: Bitmap? = null,
    val isServerRunning: Boolean = false,
    val isPreparingServer: Boolean = false,
    val statusMessage: String = "Select a file to share it over your local network.",
    val isFirstTimeUser: Boolean = false,
    
    val sharedItems: List<SharedItem> = emptyList(),
    val totalSharedSize: Long = 0L,

    // Apps State
    val installedApps: List<AppInfo> = emptyList(),
    val filteredApps: List<AppInfo> = emptyList(),
    val selectedApps: Set<String> = emptySet(),
    val showAppList: Boolean = false,
    val isLoadingApps: Boolean = false,
    val totalSelectedAppSize: String = "0 B",

    // Videos State
    val videoList: List<VideoInfo> = emptyList(),
    val filteredVideos: List<VideoInfo> = emptyList(),
    val groupedVideos: Map<String, List<VideoInfo>> = emptyMap(),
    val selectedVideos: Set<Long> = emptySet(),
    val showVideoList: Boolean = false,
    val isLoadingVideos: Boolean = false,
    val totalSelectedVideoSize: String = "0 B",
    val playingVideo: VideoInfo? = null,

    // Images State
    val imageList: List<ImageInfo> = emptyList(),
    val filteredImages: List<ImageInfo> = emptyList(),
    val groupedImages: Map<String, List<ImageInfo>> = emptyMap(),
    val selectedImages: Set<Long> = emptySet(),
    val showImageList: Boolean = false,
    val isLoadingImages: Boolean = false,
    val totalSelectedImageSize: String = "0 B",
    val viewingImage: ImageInfo? = null,

    // Documents State
    val documentList: List<DocumentInfo> = emptyList(),
    val filteredDocuments: List<DocumentInfo> = emptyList(),
    val selectedDocuments: Set<Long> = emptySet(),
    val showDocumentList: Boolean = false,
    val isLoadingDocuments: Boolean = false,
    val totalSelectedDocumentSize: String = "0 B",

    // Audio State
    val audioList: List<AudioInfo> = emptyList(),
    val filteredAudio: List<AudioInfo> = emptyList(),
    val selectedAudio: Set<Long> = emptySet(),
    val showAudioList: Boolean = false,
    val isLoadingAudio: Boolean = false,
    val totalSelectedAudioSize: String = "0 B",
    val playingAudio: AudioInfo? = null,
    val isAudioPlaying: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,

    val searchQuery: String = "",

    // Dialogs
    val pendingShare: PendingShare? = null,
    val showSendingModeDialog: Boolean = false,
    val showTransferModeDialog: Boolean = false,
    val useHotspotForPending: Boolean = false,

    // Server State
    val activeConnections: Int = 0,
    val transferSpeed: String = "0 B/s",
    val transferProgress: Float = 0f,
    val totalBytesSent: Long = 0L,
    val connectedDevices: Set<String> = emptySet(),
    val connectedDevicesInfo: List<FileServer.DeviceInfo> = emptyList(),
    val autoStopMinutes: Int? = null,
    val customTimerInput: String = "",
    val isCustomTimerSelected: Boolean = false,
    val timeRemaining: String? = null,
    val securePin: String? = null,
    val isDarkMode: Boolean = true,

    val totalGlobalSelectedCount: Int = 0,
    val totalGlobalSelectedSize: String = "0 B",
    val showReviewDialog: Boolean = false,
    val isAddingMoreFiles: Boolean = false,

    // Hotspot State
    val hotspotSSID: String? = null,
    val hotspotPassword: String? = null
)

@OptIn(UnstableApi::class)
class MainViewModel(application: Application) : AndroidViewModel(application), DefaultLifecycleObserver {

    private val onboardingRepository = OnboardingRepository(application)
    private var fileServer: FileServer? = null
    private var progressJob: Job? = null
    private var timerJob: Job? = null

    private var sharingService: FileSharingService? = null
    private var isBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as FileSharingService.LocalBinder
            val srv = binder.getService()
            sharingService = srv
            fileServer = srv.fileServer
            isBound = true
            
            observeServerFlows(srv.fileServer)
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            sharingService = null
            fileServer = null
            isBound = false
        }
    }

    private fun observeServerFlows(server: FileServer) {
        viewModelScope.launch {
            server.connectionCount.collect { count ->
                _uiState.update { it.copy(activeConnections = count) }
            }
        }
        viewModelScope.launch {
            server.transferSpeed.collect { speed ->
                _uiState.update { it.copy(transferSpeed = speed) }
            }
        }
        viewModelScope.launch {
            server.transferProgress.collect { progress ->
                _uiState.update { it.copy(transferProgress = progress) }
            }
        }
        viewModelScope.launch {
            server.totalBytesSentFlow.collect { totalSent ->
                _uiState.update { it.copy(totalBytesSent = totalSent) }
            }
        }
        viewModelScope.launch {
            server.connectedDevices.collect { devices ->
                _uiState.update { it.copy(connectedDevices = devices) }
            }
        }
        viewModelScope.launch {
            server.deviceInfoList.collect { infoList ->
                _uiState.update { it.copy(connectedDevicesInfo = infoList) }
            }
        }
        viewModelScope.launch {
            server.hotspotInfo.collect { info ->
                if (info != null) {
                    val qrString = "WIFI:S:${info.ssid};T:WPA;P:${info.password};;"
                    val qrBitmap = generateQRCode(qrString)
                    _uiState.update { it.copy(
                        hotspotSSID = info.ssid,
                        hotspotPassword = info.password,
                        hotspotQrBitmap = qrBitmap
                    ) }
                } else {
                    _uiState.update { it.copy(
                        hotspotSSID = null,
                        hotspotPassword = null,
                        hotspotQrBitmap = null
                    ) }
                }
            }
        }
    }

    private val _playbackProgress = MutableStateFlow(PlaybackProgress())
    val playbackProgress: StateFlow<PlaybackProgress> = _playbackProgress.asStateFlow()

    val exoPlayer: ExoPlayer by lazy {
        ExoPlayer.Builder(application).build().apply {
            addListener(object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _uiState.update { it.copy(isAudioPlaying = isPlaying) }
                    if (isPlaying) startProgressTracker() else stopProgressTracker()
                }
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    val currentUri = mediaItem?.localConfiguration?.uri
                    if (currentUri != null) {
                        val audio = audioList.find { it.uri == currentUri }
                        if (audio != null) {
                            _uiState.update { it.copy(playingAudio = audio) }
                        }
                    }
                }
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        _playbackProgress.update { it.copy(duration = formatDuration(duration)) }
                    }
                }
                override fun onRepeatModeChanged(repeatMode: Int) {
                    _uiState.update { it.copy(repeatMode = repeatMode) }
                }
            })
        }
    }

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private var audioList: List<AudioInfo> = emptyList()
    private var currentPlaylist: List<AudioInfo> = emptyList()

    init {
        // Start and Bind to service immediately to keep server alive
        val intent = Intent(application, FileSharingService::class.java)
        application.startForegroundService(intent) // Ensure service is running
        application.bindService(intent, serviceConnection, android.content.Context.BIND_AUTO_CREATE)

        prefetchApps()
        checkOnboardingStatus()
    }

    private fun checkOnboardingStatus() {
        _uiState.update { it.copy(isFirstTimeUser = onboardingRepository.isFirstTimeUser()) }
    }

    fun completeOnboarding() {
        onboardingRepository.setOnboardingComplete()
        _uiState.update { it.copy(isFirstTimeUser = false) }
    }

    fun toggleTheme() {
        _uiState.update { it.copy(isDarkMode = !it.isDarkMode) }
    }

    fun enterSelectionMode() {
        _uiState.update { it.copy(isAddingMoreFiles = true) }
    }

    fun exitSelectionMode() {
        _uiState.update { it.copy(isAddingMoreFiles = false, showAppList = false, showVideoList = false, showImageList = false, showAudioList = false, showDocumentList = false) }
    }

    fun setAutoStopTimer(minutes: Int?) {
        _uiState.update { it.copy(
            autoStopMinutes = minutes,
            isCustomTimerSelected = false,
            timeRemaining = if (minutes == null) null else it.timeRemaining
        ) }
        if (minutes == null) {
            timerJob?.cancel()
            _uiState.update { it.copy(timeRemaining = null) }
            sharingService?.updateNotification(null)
            fileServer?.setTimer(null)
        } else {
            startAutoStopTimer()
        }
    }

    fun setCustomAutoStopTimer(input: String) {
        val mins = input.toIntOrNull()
        _uiState.update { it.copy(
            customTimerInput = input,
            isCustomTimerSelected = true,
            autoStopMinutes = mins
        ) }
        if (mins != null && mins > 0) {
            startAutoStopTimer()
        } else {
            timerJob?.cancel()
            _uiState.update { it.copy(timeRemaining = null) }
            sharingService?.updateNotification(null)
            fileServer?.setTimer(null)
        }
    }

    fun toggleSecurePin() {
        _uiState.update {
            val newPin = if (it.securePin == null) {
                (1000..9999).random().toString()
            } else {
                null
            }
            it.copy(securePin = newPin)
        }
    }

    private fun startAutoStopTimer() {
        timerJob?.cancel()
        val minutes = _uiState.value.autoStopMinutes ?: return

        timerJob = viewModelScope.launch {
            var secondsRemaining = minutes * 60
            while (secondsRemaining > 0) {
                val mins = secondsRemaining / 60
                val secs = secondsRemaining % 60
                val timeStr = "%02d:%02d".format(mins, secs)
                _uiState.update { it.copy(timeRemaining = timeStr) }
                sharingService?.updateNotification(timeStr)
                fileServer?.setTimer(timeStr)
                delay(1000)
                secondsRemaining--
            }
            stopServer()
        }
    }

    private fun startProgressTracker() {
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            while (true) {
                val current = exoPlayer.currentPosition
                val total = exoPlayer.duration
                if (total > 0) {
                    _playbackProgress.update {
                        it.copy(
                            progress = current.toFloat() / total.toFloat(),
                            currentTime = formatDuration(current)
                        )
                    }
                }
                delay(1000)
            }
        }
    }

    private fun stopProgressTracker() {
        progressJob?.cancel()
        progressJob = null
    }

    fun seekAudio(position: Float) {
        val total = exoPlayer.duration
        if (total > 0) {
            exoPlayer.seekTo((position * total).toLong())
        }
    }

    fun onFilePicked(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val (fileName, _) = resolveFileInfo(uri)
            val sizeBytes = getFileSizeFromUri(uri)
            val estimatedZip = estimateZipSize(listOf(uri), sizeBytes)
            
            if (_uiState.value.isServerRunning) {
                // Directly add to active transfer
                fileServer?.addFiles(listOf(uri), listOf(fileName))
                val newItem = SharedItem(uri, fileName, formatFileSize(sizeBytes), sizeBytes, getApplication<Application>().contentResolver.getType(uri) ?: "application/octet-stream")
                _uiState.update { it.copy(
                    sharedItems = it.sharedItems + newItem,
                    totalSharedSize = it.totalSharedSize + sizeBytes
                ) }
            } else {
                _uiState.update { it.copy(pendingShare = PendingShare(listOf(uri), listOf(fileName), sizeBytes, estimatedZip), showTransferModeDialog = true) }
            }
        }
    }

    private fun getFileSizeFromUri(uri: Uri): Long {
        var size = 0L
        getApplication<Application>().contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) {
                val idx = it.getColumnIndex(OpenableColumns.SIZE)
                if (idx != -1) size = it.getLong(idx)
            }
        }
        return size
    }

    // --- Apps Logic ---

    private var searchJob: Job? = null

    private fun prefetchApps() {
        viewModelScope.launch(Dispatchers.IO) {
            val apps = getAppsList()
            _uiState.update { it.copy(installedApps = apps, filteredApps = apps) }
        }
    }

    fun loadInstalledApps(forceRefresh: Boolean = false) {
        if (!forceRefresh && _uiState.value.installedApps.isNotEmpty()) {
            _uiState.update { it.copy(showAppList = true, showVideoList = false, showImageList = false, showAudioList = false, showDocumentList = false) }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoadingApps = true, showAppList = true, showVideoList = false, showImageList = false, showAudioList = false, showDocumentList = false) }
            val apps = getAppsList()
            _uiState.update { it.copy(installedApps = apps, filteredApps = apps, isLoadingApps = false) }
        }
    }

    private fun getAppsList(): List<AppInfo> {
        val pm = getApplication<Application>().packageManager
        val packages = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        return packages.filter {
            (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 || (it.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
        }.map { app ->
            val file = File(app.publicSourceDir ?: "")
            AppInfo(
                name = app.loadLabel(pm).toString(),
                packageName = app.packageName,
                apkPath = app.publicSourceDir ?: "",
                size = formatFileSize(file.length()),
                sizeBytes = if (app.publicSourceDir != null) file.length() else 0L
            )
        }.sortedBy { it.name }
    }


    fun toggleAppSelection(packageName: String) {
        _uiState.update { state ->
            val newSelection = if (state.selectedApps.contains(packageName)) {
                state.selectedApps - packageName
            } else {
                state.selectedApps + packageName
            }

            val totalBytes = state.installedApps
                .filter { newSelection.contains(it.packageName) }
                .sumOf { it.sizeBytes }

            state.copy(
                selectedApps = newSelection,
                totalSelectedAppSize = formatFileSize(totalBytes)
            )
        }
        updateGlobalTotals()
    }

    fun onSendSelectedApps() {
        val selectedPackageNames = _uiState.value.selectedApps
        if (selectedPackageNames.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            val selectedAppsList = _uiState.value.installedApps.filter {
                selectedPackageNames.contains(it.packageName)
            }

            val uris = selectedAppsList.map { app ->
                FileProvider.getUriForFile(
                    getApplication(),
                    "${getApplication<Application>().packageName}.provider",
                    File(app.apkPath)
                )
            }
            val names = selectedAppsList.map { "${it.name}.apk" }
            val totalBytes = selectedAppsList.sumOf { it.sizeBytes }
            val estimatedZip = estimateZipSize(uris, totalBytes)

            if (_uiState.value.isServerRunning) {
                fileServer?.addFiles(uris, names)
                val newItems = selectedAppsList.mapIndexed { i, app ->
                    SharedItem(uris[i], names[i], formatFileSize(app.sizeBytes), app.sizeBytes, "application/vnd.android.package-archive", app.packageName)
                }
                _uiState.update { it.copy(
                    sharedItems = it.sharedItems + newItems,
                    totalSharedSize = it.totalSharedSize + totalBytes,
                    showAppList = false,
                    selectedApps = emptySet(),
                    totalSelectedAppSize = "0 B"
                ) }
                updateGlobalTotals()
            } else {
                _uiState.update { it.copy(pendingShare = PendingShare(uris, names, totalBytes, estimatedZip), showTransferModeDialog = true, showAppList = false) }
            }
        }
    }

    // --- Videos Logic ---

    fun refreshVideos() = loadVideos()
    fun refreshImages() = loadImages()
    fun refreshAudio() = loadAudio()
    fun refreshDocuments() = loadDocuments()

    fun loadVideos() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoadingVideos = true, showVideoList = true, showAppList = false, showImageList = false, showAudioList = false, showDocumentList = false) }
            val videos = mutableListOf<VideoInfo>()
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.DATE_ADDED
            )

            val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

            getApplication<Application>().contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
                val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

                val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val name = cursor.getString(nameColumn)
                    val path = cursor.getString(pathColumn)
                    val sizeBytes = cursor.getLong(sizeColumn)
                    val durationMs = cursor.getLong(durationColumn)
                    val dateAdded = cursor.getLong(dateColumn)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)

                    videos.add(
                        VideoInfo(
                            id = id,
                            name = name,
                            path = path,
                            folder = path.substringBeforeLast("/", "Internal Storage").substringAfterLast("/"),
                            size = formatFileSize(sizeBytes),
                            sizeBytes = sizeBytes,
                            duration = formatDuration(durationMs),
                            uri = contentUri,
                            dateAdded = dateAdded,
                            formattedDate = dateFormat.format(Date(dateAdded * 1000L))
                        )
                    )
                }
            }
            val grouped = videos.groupBy { it.formattedDate }
            _uiState.update { it.copy(videoList = videos, filteredVideos = videos, groupedVideos = grouped, isLoadingVideos = false) }
        }
    }

    fun toggleVideoSelection(videoId: Long) {
        _uiState.update { state ->
            val newSelection = if (state.selectedVideos.contains(videoId)) {
                state.selectedVideos - videoId
            } else {
                state.selectedVideos + videoId
            }

            val totalBytes = state.videoList
                .filter { newSelection.contains(it.id) }
                .sumOf { it.sizeBytes }

            state.copy(
                selectedVideos = newSelection,
                totalSelectedVideoSize = formatFileSize(totalBytes)
            )
        }
        updateGlobalTotals()
    }

    fun playVideo(video: VideoInfo) {
        _uiState.update { it.copy(playingVideo = video) }
    }

    fun stopPlayback() {
        _uiState.update { it.copy(playingVideo = null) }
    }

    fun onSendSelectedVideos() {
        val selectedIds = _uiState.value.selectedVideos
        if (selectedIds.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            val selectedVideoList = _uiState.value.videoList.filter {
                selectedIds.contains(it.id)
            }

            val uris = selectedVideoList.map { it.uri }
            val names = selectedVideoList.map { it.name }
            val totalBytes = selectedVideoList.sumOf { it.sizeBytes }
            val estimatedZip = estimateZipSize(uris, totalBytes)

            _uiState.update { it.copy(pendingShare = PendingShare(uris, names, totalBytes, estimatedZip), showTransferModeDialog = true, showVideoList = false) }
        }
    }

    // --- Images Logic ---

    fun loadImages() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoadingImages = true, showImageList = true, showAppList = false, showVideoList = false, showAudioList = false, showDocumentList = false) }
            val images = mutableListOf<ImageInfo>()
            val projection = arrayOf(
                MediaStore.Images.Media._ID,
                MediaStore.Images.Media.DISPLAY_NAME,
                MediaStore.Images.Media.DATA,
                MediaStore.Images.Media.SIZE,
                MediaStore.Images.Media.DATE_ADDED
            )

            val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

            getApplication<Application>().contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)
                val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)

                val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val name = cursor.getString(nameColumn)
                    val path = cursor.getString(pathColumn)
                    val sizeBytes = cursor.getLong(sizeColumn)
                    val dateAdded = cursor.getLong(dateColumn)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

                    images.add(
                        ImageInfo(
                            id = id,
                            name = name,
                            path = path,
                            size = formatFileSize(sizeBytes),
                            sizeBytes = sizeBytes,
                            uri = contentUri,
                            dateAdded = dateAdded,
                            formattedDate = dateFormat.format(Date(dateAdded * 1000L))
                        )
                    )
                }
            }
            val grouped = images.groupBy { it.formattedDate }
            _uiState.update { it.copy(imageList = images, filteredImages = images, groupedImages = grouped, isLoadingImages = false) }
        }
    }

    fun toggleImageSelection(imageId: Long) {
        _uiState.update { state ->
            val newSelection = if (state.selectedImages.contains(imageId)) {
                state.selectedImages - imageId
            } else {
                state.selectedImages + imageId
            }

            val totalBytes = state.imageList
                .filter { newSelection.contains(it.id) }
                .sumOf { it.sizeBytes }

            state.copy(
                selectedImages = newSelection,
                totalSelectedImageSize = formatFileSize(totalBytes)
            )
        }
        updateGlobalTotals()
    }

    fun viewImage(image: ImageInfo) {
        _uiState.update { it.copy(viewingImage = image) }
    }

    fun closeImageViewer() {
        _uiState.update { it.copy(viewingImage = null) }
    }

    fun onSendSelectedImages() {
        val selectedIds = _uiState.value.selectedImages
        if (selectedIds.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            val selectedImageList = _uiState.value.imageList.filter {
                selectedIds.contains(it.id)
            }

            val uris = selectedImageList.map { it.uri }
            val names = selectedImageList.map { it.name }
            val totalBytes = selectedImageList.sumOf { it.sizeBytes }
            val estimatedZip = estimateZipSize(uris, totalBytes)

            _uiState.update { it.copy(pendingShare = PendingShare(uris, names, totalBytes, estimatedZip), showTransferModeDialog = true, showImageList = false) }
        }
    }

    // --- Audio Logic ---

    fun loadAudio() {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isLoadingAudio = true, showAudioList = true, showAppList = false, showVideoList = false, showImageList = false, showDocumentList = false) }
            val list = mutableListOf<AudioInfo>()
            val projection = arrayOf(
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.DISPLAY_NAME,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DATA,
                MediaStore.Audio.Media.SIZE,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.ALBUM_ID
            )

            val sortOrder = "${MediaStore.Audio.Media.DISPLAY_NAME} ASC"

            getApplication<Application>().contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                sortOrder
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
                val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idColumn)
                    val name = cursor.getString(nameColumn)
                    val artist = cursor.getString(artistColumn)
                    val path = cursor.getString(pathColumn)
                    val sizeBytes = cursor.getLong(sizeColumn)
                    val durationMs = cursor.getLong(durationColumn)
                    val albumId = cursor.getLong(albumIdColumn)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)

                    val albumArtUri = ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    )

                    val formattedSize = formatFileSize(sizeBytes)
                    list.add(
                        AudioInfo(
                            id = id,
                            name = name,
                            artist = artist,
                            path = path,
                            size = formattedSize,
                            sizeBytes = sizeBytes,
                            duration = formatDuration(durationMs),
                            uri = contentUri,
                            albumArtUri = albumArtUri,
                            subtitle = "$artist \u2022 $formattedSize"
                        )
                    )
                }
            }
            audioList = list
            _uiState.update { it.copy(audioList = list, filteredAudio = list, isLoadingAudio = false) }
        }
    }

    fun toggleAudioSelection(audioId: Long) {
        _uiState.update { state ->
            val newSelection = if (state.selectedAudio.contains(audioId)) {
                state.selectedAudio - audioId
            } else {
                state.selectedAudio + audioId
            }

            val totalBytes = state.audioList
                .filter { newSelection.contains(it.id) }
                .sumOf { it.sizeBytes }

            state.copy(
                selectedAudio = newSelection,
                totalSelectedAudioSize = formatFileSize(totalBytes)
            )
        }
        updateGlobalTotals()
    }

    fun playAudio(audio: AudioInfo) {
        currentPlaylist = _uiState.value.filteredAudio
        _uiState.update { it.copy(playingAudio = audio) }

        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        exoPlayer.setMediaItem(MediaItem.fromUri(audio.uri))
        exoPlayer.prepare()
        exoPlayer.play()
    }

    fun toggleAudioPlayPause() {
        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
    }

    fun stopAudioPlayback() {
        exoPlayer.pause()
        _uiState.update { it.copy(playingAudio = null) }
    }

    fun skipToNextAudio() {
        val current = _uiState.value.playingAudio ?: return
        val list = currentPlaylist.ifEmpty { _uiState.value.filteredAudio }
        val index = list.indexOfFirst { it.id == current.id }
        if (index != -1 && index < list.size - 1) {
            playAudio(list[index + 1])
        }
    }

    fun skipToPreviousAudio() {
        val current = _uiState.value.playingAudio ?: return
        val list = currentPlaylist.ifEmpty { _uiState.value.filteredAudio }
        val index = list.indexOfFirst { it.id == current.id }
        if (index > 0) {
            playAudio(list[index - 1])
        }
    }

    fun toggleRepeatMode() {
        val nextMode = when (exoPlayer.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        exoPlayer.repeatMode = nextMode
    }

    fun onSendSelectedAudio() {
        val selectedIds = _uiState.value.selectedAudio
        if (selectedIds.isEmpty()) return

        viewModelScope.launch(Dispatchers.IO) {
            val selectedAudioList = _uiState.value.audioList.filter {
                selectedIds.contains(it.id)
            }

            val uris = selectedAudioList.map { it.uri }
            val names = selectedAudioList.map { it.name }
            val totalBytes = selectedAudioList.sumOf { it.sizeBytes }
            val estimatedZip = estimateZipSize(uris, totalBytes)

            _uiState.update { it.copy(pendingShare = PendingShare(uris, names, totalBytes, estimatedZip), showTransferModeDialog = true, showAudioList = false) }
        }
    }

    // --- Common Logic ---

    fun updateSearchQuery(query: String) {
        // Update query state IMMEDIATELY and synchronously to fix cursor jumping
        _uiState.update { it.copy(searchQuery = query) }

        searchJob?.cancel()
        searchJob = viewModelScope.launch(Dispatchers.Default) {
            // Debounce to prevent heavy filtering on every keystroke
            delay(150)

            _uiState.update { state ->
                val filteredApps = if (query.isEmpty()) state.installedApps else state.installedApps.filter { it.name.contains(query, ignoreCase = true) || it.packageName.contains(query, ignoreCase = true) }
                val filteredVideos = if (query.isEmpty()) state.videoList else state.videoList.filter { it.name.contains(query, ignoreCase = true) || it.path.contains(query, ignoreCase = true) }
                val filteredImages = if (query.isEmpty()) state.imageList else state.imageList.filter { it.name.contains(query, ignoreCase = true) || it.path.contains(query, ignoreCase = true) }
                val filteredAudio = if (query.isEmpty()) state.audioList else state.audioList.filter { it.name.contains(query, ignoreCase = true) || it.artist.contains(query, ignoreCase = true) }
                val filteredDocuments = if (query.isEmpty()) state.documentList else state.documentList.filter { it.name.contains(query, ignoreCase = true) || it.extension.contains(query, ignoreCase = true) }

                state.copy(
                    filteredApps = filteredApps,
                    filteredVideos = filteredVideos,
                    groupedVideos = filteredVideos.groupBy { it.formattedDate },
                    filteredImages = filteredImages,
                    groupedImages = filteredImages.groupBy { it.formattedDate },
                    filteredAudio = filteredAudio,
                    filteredDocuments = filteredDocuments
                )
            }
        }
    }

    fun hideAppList() {
        _uiState.update { it.copy(showAppList = false, searchQuery = "") }
    }

    fun loadDocuments() {
        _uiState.update { it.copy(
            isLoadingDocuments = true,
            showDocumentList = true,
            showAppList = false,
            showVideoList = false,
            showImageList = false,
            showAudioList = false
        ) }

        viewModelScope.launch(Dispatchers.IO) {
            val docs = mutableListOf<DocumentInfo>()
            val extensions = listOf(
                "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
                "txt", "epub", "csv", "odt", "xml", "html", "rtf", "zip", "rar"
            )

            // Method 1: Raw File Scan (Much more reliable with MANAGE_EXTERNAL_STORAGE)
            try {
                val root = android.os.Environment.getExternalStorageDirectory()
                scanFilesRecursive(root, docs, extensions)
            } catch (e: Exception) {
                Log.e("DocumentScraper", "Raw scan failed", e)
            }

            // Method 2: MediaStore (As a backup/fallback)
            val projection = arrayOf(
                MediaStore.Files.FileColumns._ID,
                MediaStore.Files.FileColumns.DISPLAY_NAME,
                MediaStore.Files.FileColumns.DATA,
                MediaStore.Files.FileColumns.SIZE,
                MediaStore.Files.FileColumns.DATE_ADDED,
                MediaStore.Files.FileColumns.MIME_TYPE
            )
            val selection = "${MediaStore.Files.FileColumns.MEDIA_TYPE} = ${MediaStore.Files.FileColumns.MEDIA_TYPE_NONE}"

            try {
                getApplication<Application>().contentResolver.query(
                    MediaStore.Files.getContentUri("external"),
                    projection,
                    selection,
                    null,
                    null
                )?.use { cursor ->
                    val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns._ID)
                    val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DISPLAY_NAME)
                    val pathColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATA)
                    val sizeColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.SIZE)
                    val dateColumn = cursor.getColumnIndexOrThrow(MediaStore.Files.FileColumns.DATE_ADDED)

                    val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())

                    while (cursor.moveToNext()) {
                        val path = cursor.getString(pathColumn) ?: continue
                        // Skip if we already found this via raw scan
                        if (docs.any { it.path == path }) continue

                        val name = cursor.getString(nameColumn) ?: continue
                        val extension = name.substringAfterLast('.', "").lowercase()
                        if (extensions.contains(extension)) {
                            val id = cursor.getLong(idColumn)
                            val sizeBytes = cursor.getLong(sizeColumn)
                            val dateAdded = cursor.getLong(dateColumn)
                            val uri = ContentUris.withAppendedId(MediaStore.Files.getContentUri("external"), id)

                            docs.add(DocumentInfo(
                                id = id,
                                name = name,
                                path = path,
                                extension = extension,
                                size = formatFileSize(sizeBytes),
                                sizeBytes = sizeBytes,
                                uri = uri,
                                dateAdded = dateAdded,
                                formattedDate = dateFormat.format(Date(dateAdded * 1000L))
                            ))
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e("DocumentScraper", "MediaStore fallback failed", e)
            }

            // Final sort by date
            docs.sortByDescending { it.dateAdded }

            _uiState.update { it.copy(
                documentList = docs,
                filteredDocuments = docs,
                isLoadingDocuments = false
            ) }
        }
    }

    private fun scanFilesRecursive(
        directory: File,
        docs: MutableList<DocumentInfo>,
        extensions: List<String>
    ) {
        val files = directory.listFiles() ?: return
        val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())

        for (file in files) {
            if (file.isDirectory) {
                // Skip some system/hidden folders to keep it fast
                if (!file.name.startsWith(".") && file.name != "Android") {
                    scanFilesRecursive(file, docs, extensions)
                }
            } else {
                val name = file.name
                val ext = name.substringAfterLast('.', "").lowercase()
                if (extensions.contains(ext)) {
                    val uri = FileProvider.getUriForFile(
                        getApplication(),
                        "${getApplication<Application>().packageName}.provider",
                        file
                    )
                    docs.add(DocumentInfo(
                        id = file.absolutePath.hashCode().toLong(),
                        name = name,
                        path = file.absolutePath,
                        extension = ext,
                        size = formatFileSize(file.length()),
                        sizeBytes = file.length(),
                        uri = uri,
                        dateAdded = file.lastModified() / 1000,
                        formattedDate = dateFormat.format(Date(file.lastModified()))
                    ))
                }
            }
        }
    }

    fun loadDocumentsFromUri(directoryUri: Uri) {
        _uiState.update { it.copy(isLoadingDocuments = true, showDocumentList = true) }
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val docs = mutableListOf<DocumentInfo>()
            val extensions = listOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "epub", "csv", "odt", "xml", "html")

            try {
                // Use DocumentFile to traverse the directory
                val rootFile = androidx.documentfile.provider.DocumentFile.fromTreeUri(context, directoryUri)
                if (rootFile != null && rootFile.isDirectory) {
                    scanDirectoryRecursive(rootFile, docs, extensions)
                }
            } catch (e: Exception) {
                Log.e("DocumentScraper", "Error scanning directory", e)
            }

            _uiState.update { it.copy(
                documentList = docs,
                filteredDocuments = docs,
                isLoadingDocuments = false
            ) }
        }
    }

    private fun scanDirectoryRecursive(
        directory: androidx.documentfile.provider.DocumentFile,
        docs: MutableList<DocumentInfo>,
        extensions: List<String>
    ) {
        val dateFormat = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
        directory.listFiles().forEach { file ->
            if (file.isDirectory) {
                scanDirectoryRecursive(file, docs, extensions)
            } else {
                val name = file.name ?: "unknown"
                val extension = name.substringAfterLast('.', "").lowercase()
                val mime = file.type ?: ""

                if (extensions.contains(extension) || mime.contains("pdf") || mime.contains("officedocument") || mime.contains("text/")) {
                    docs.add(DocumentInfo(
                        id = name.hashCode().toLong(), // Fake ID for SAF files
                        name = name,
                        path = file.uri.toString(),
                        extension = extension,
                        size = formatFileSize(file.length()),
                        sizeBytes = file.length(),
                        uri = file.uri,
                        dateAdded = file.lastModified() / 1000,
                        formattedDate = dateFormat.format(Date(file.lastModified()))
                    ))
                }
            }
        }
    }

    fun hideDocumentList() {
        _uiState.update { it.copy(showDocumentList = false, searchQuery = "") }
    }

    fun toggleDocumentSelection(docId: Long) {
        _uiState.update { state ->
            val newSelection = if (state.selectedDocuments.contains(docId)) {
                state.selectedDocuments - docId
            } else {
                state.selectedDocuments + docId
            }

            val totalBytes = state.documentList
                .filter { newSelection.contains(it.id) }
                .sumOf { it.sizeBytes }

            state.copy(
                selectedDocuments = newSelection,
                totalSelectedDocumentSize = formatFileSize(totalBytes)
            )
        }
        updateGlobalTotals()
    }

    fun hideVideoList() {
        _uiState.update { it.copy(showVideoList = false, searchQuery = "", playingVideo = null) }
    }

    fun hideImageList() {
        _uiState.update { it.copy(showImageList = false, searchQuery = "", viewingImage = null) }
    }

    fun hideAudioList() {
        _uiState.update { it.copy(showAudioList = false, searchQuery = "", playingAudio = null) }
    }

    fun onSendAllSelected() {
        viewModelScope.launch(Dispatchers.Default) { // Changed to Default for aggregation
            val state = _uiState.value
            val allUris = mutableListOf<Uri>()
            val allNames = mutableListOf<String>()
            var totalBytes = 0L

            // Apps
            state.installedApps.filter { state.selectedApps.contains(it.packageName) }.forEach { app ->
                allUris.add(FileProvider.getUriForFile(getApplication(), "${getApplication<Application>().packageName}.provider", File(app.apkPath)))
                allNames.add("${app.name}.apk")
                totalBytes += app.sizeBytes
            }

            // Videos
            state.videoList.filter { state.selectedVideos.contains(it.id) }.forEach { video ->
                allUris.add(video.uri)
                allNames.add(video.name)
                totalBytes += video.sizeBytes
            }

            // Images
            state.imageList.filter { state.selectedImages.contains(it.id) }.forEach { image ->
                allUris.add(image.uri)
                allNames.add(image.name)
                totalBytes += image.sizeBytes
            }

            // Audio
            state.audioList.filter { state.selectedAudio.contains(it.id) }.forEach { audio ->
                allUris.add(audio.uri)
                allNames.add(audio.name)
                totalBytes += audio.sizeBytes
            }

            // Documents
            state.documentList.filter { state.selectedDocuments.contains(it.id) }.forEach { doc ->
                allUris.add(doc.uri)
                allNames.add(doc.name)
                totalBytes += doc.sizeBytes
            }

            if (allUris.isNotEmpty()) {
                val estimatedZip = estimateZipSize(allUris, totalBytes)
                
                if (_uiState.value.isServerRunning) {
                    fileServer?.addFiles(allUris, allNames)
                    val newItems = mutableListOf<SharedItem>()
                    
                    // Re-mapping for SharedItem with correct MimeTypes
                    allUris.forEachIndexed { index, uri ->
                        val size = getFileSizeFromUri(uri)
                        val mime = getApplication<Application>().contentResolver.getType(uri) ?: "application/octet-stream"
                        
                        // For apps, try to find the package name
                        var pkg: String? = null
                        if (mime.contains("android.package-archive")) {
                            pkg = state.installedApps.find { it.apkPath == uri.path || it.name == allNames[index].substringBeforeLast(".apk") }?.packageName
                        }

                        newItems.add(SharedItem(uri, allNames[index], formatFileSize(size), size, mime, pkg))
                    }

                    _uiState.update { it.copy(
                        sharedItems = it.sharedItems + newItems,
                        totalSharedSize = it.totalSharedSize + totalBytes,
                        showAppList = false,
                        showVideoList = false,
                        showImageList = false,
                        showAudioList = false,
                        showDocumentList = false,
                        showReviewDialog = false,
                        isAddingMoreFiles = false
                    ) }
                    clearAllSelections()
                } else {
                    _uiState.update { it.copy(
                        pendingShare = PendingShare(allUris, allNames, totalBytes, estimatedZip),
                        showTransferModeDialog = true,
                        showAppList = false,
                        showVideoList = false,
                        showImageList = false,
                        showAudioList = false,
                        showDocumentList = false,
                        showReviewDialog = false
                    ) }
                }
            }
        }
    }

    fun toggleReviewDialog() {
        _uiState.update { it.copy(showReviewDialog = !it.showReviewDialog) }
    }

    fun clearGlobalSelection() {
        _uiState.update { it.copy(
            selectedApps = emptySet(),
            selectedVideos = emptySet(),
            selectedImages = emptySet(),
            selectedAudio = emptySet(),
            selectedDocuments = emptySet(),
            totalGlobalSelectedCount = 0,
            totalGlobalSelectedSize = "0 B",
            showReviewDialog = false
        ) }
    }

    private fun updateGlobalTotals() {
        val state = _uiState.value
        val totalCount = state.selectedApps.size + state.selectedVideos.size + state.selectedImages.size + state.selectedAudio.size + state.selectedDocuments.size

        var totalBytes = 0L
        state.installedApps.filter { state.selectedApps.contains(it.packageName) }.forEach { totalBytes += it.sizeBytes }
        state.videoList.filter { state.selectedVideos.contains(it.id) }.forEach { totalBytes += it.sizeBytes }
        state.imageList.filter { state.selectedImages.contains(it.id) }.forEach { totalBytes += it.sizeBytes }
        state.audioList.filter { state.selectedAudio.contains(it.id) }.forEach { totalBytes += it.sizeBytes }
        state.documentList.filter { state.selectedDocuments.contains(it.id) }.forEach { totalBytes += it.sizeBytes }

        _uiState.update { it.copy(
            totalGlobalSelectedCount = totalCount,
            totalGlobalSelectedSize = formatFileSize(totalBytes)
        ) }
    }

    private fun clearAllSelections() {
        _uiState.update { it.copy(
            selectedImages = emptySet(),
            selectedVideos = emptySet(),
            selectedAudio = emptySet(),
            selectedApps = emptySet(),
            selectedDocuments = emptySet(),
            totalGlobalSelectedCount = 0,
            totalGlobalSelectedSize = "0 B",
            showImageList = false,
            showVideoList = false,
            showAudioList = false,
            showAppList = false,
            showDocumentList = false
        ) }
    }

    fun onStayOnWifi() {
        val pending = _uiState.value.pendingShare ?: return
        _uiState.update { it.copy(showTransferModeDialog = false, useHotspotForPending = false) }

        if (pending.uris.size > 1) {
            _uiState.update { it.copy(showSendingModeDialog = true) }
        } else {
            clearAllSelections()
            viewModelScope.launch(Dispatchers.IO) {
                startSharing(pending.uris, pending.names, formatFileSize(pending.totalSizeBytes), SendingMode.ZIP)
            }
        }
    }

    fun onOpenHotspotSettings() {
        val pending = _uiState.value.pendingShare ?: return
        _uiState.update { it.copy(showTransferModeDialog = false) }

        if (pending.uris.size > 1) {
            _uiState.update { it.copy(showSendingModeDialog = true, useHotspotForPending = true) }
        } else {
            clearAllSelections()
            viewModelScope.launch(Dispatchers.IO) {
                startSharing(pending.uris, pending.names, formatFileSize(pending.totalSizeBytes), SendingMode.ZIP, useHotspot = true)
            }
        }
    }

    fun startSharingWithMode(mode: SendingMode, customName: String? = null) {
        val pending = _uiState.value.pendingShare ?: return
        val useHotspot = _uiState.value.useHotspotForPending

        clearAllSelections()
        _uiState.update { it.copy(showSendingModeDialog = false, pendingShare = null, useHotspotForPending = false) }
        viewModelScope.launch(Dispatchers.IO) {
            startSharing(pending.uris, pending.names, formatFileSize(pending.totalSizeBytes), mode, useHotspot = useHotspot, customName = customName)
        }
    }

    fun dismissSendingModeDialog() {
        _uiState.update { it.copy(showSendingModeDialog = false, useHotspotForPending = false) }
    }

    fun dismissTransferModeDialog() {
        _uiState.update { it.copy(showTransferModeDialog = false, pendingShare = null, useHotspotForPending = false) }
    }

    private suspend fun startSharing(uris: List<Uri>, fileNames: List<String>, displaySize: String, mode: SendingMode, useHotspot: Boolean = false, customName: String? = null) {
        val displayName = customName ?: if (fileNames.size == 1) fileNames[0] else if (mode == SendingMode.ZIP) "EliteDrop_Files.zip" else "EliteDrop Web Portal"
        val mimeType = if (uris.size == 1) {
            getApplication<Application>().contentResolver.getType(uris[0]) ?: "application/octet-stream"
        } else if (mode == SendingMode.ZIP) {
            "application/zip"
        } else {
            "text/html"
        }

        val pin = _uiState.value.securePin

        val initialItems = uris.mapIndexed { i, uri ->
            val size = getFileSizeFromUri(uri)
            SharedItem(uri, fileNames[i], formatFileSize(size), size, getApplication<Application>().contentResolver.getType(uri) ?: "application/octet-stream")
        }

        _uiState.update {
            it.copy(
                selectedFileUri     = uris.firstOrNull(),
                selectedFileName    = displayName,
                selectedFileSize    = displaySize,
                selectedFileMimeType = mimeType,
                statusMessage       = "Waking up server...",
                qrBitmap            = null,
                serverUrl           = null,
                isServerRunning     = false,
                isPreparingServer   = true,
                sharedItems         = initialItems,
                totalSharedSize     = initialItems.sumOf { item -> item.sizeBytes }
            )
        }

        val url = fileServer?.start(uris, fileNames, mode = mode, pin = pin, useHotspot = useHotspot, customName = customName)

        if (url != null) {
            // Service is already started in init, but startForeground must be triggered
            val intent = Intent(getApplication(), FileSharingService::class.java).apply {
                putExtra("timer", _uiState.value.timeRemaining)
            }
            getApplication<Application>().startForegroundService(intent)

            val qr = generateQRCode(url)
            _uiState.update {
                it.copy(
                    serverUrl     = url,
                    qrBitmap      = qr,
                    isServerRunning = true,
                    isPreparingServer = false,
                    statusMessage = "Share the URL or scan the QR Code."
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isServerRunning = false,
                    isPreparingServer = false,
                    statusMessage   = "Failed to start server. Check Network/Hotspot."
                )
            }
        }
    }

    fun stopServer() {
        fileServer?.stop()
        fileServer?.setTimer(null)
        timerJob?.cancel()
        
        // Remove Foreground Notification but keep service bound for next use
        val intent = Intent(getApplication(), FileSharingService::class.java)
        getApplication<Application>().stopService(intent)

        _uiState.update {
            it.copy(
                isServerRunning  = false,
                serverUrl        = null,
                qrBitmap         = null,
                hotspotQrBitmap  = null,
                hotspotSSID      = null,
                hotspotPassword  = null,
                statusMessage    = "Server offline.",
                timeRemaining    = null,
                activeConnections = 0,
                connectedDevicesInfo = emptyList(),
                securePin        = null
            )
        }
    }

    private fun generateQRCode(content: String): Bitmap {
        val size = 512
        val hints = mapOf(EncodeHintType.MARGIN to 2)
        val writer = QRCodeWriter()
        val bitMatrix = writer.encode(content, BarcodeFormat.QR_CODE, size, size, hints)

        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (bitMatrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }

    private fun resolveFileInfo(uri: Uri): Pair<String, String> {
        val context = getApplication<Application>()
        var name = "shared_file"
        var sizeBytes = 0L

        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null, null, null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
            }
        }

        return Pair(name, formatFileSize(sizeBytes))
    }

    fun formatFileSize(bytes: Long): String = when {
        bytes <= 0          -> "0 B"
        bytes < 1_024       -> "$bytes B"
        bytes < 1_048_576   -> "%.1f KB".format(bytes / 1_024.0)
        bytes < 1_048_576 * 1024 -> "%.1f MB".format(bytes / (1_048_576.0))
        else                -> "%.2f GB".format(bytes / (1_048_576.0 * 1024))
    }

    private fun estimateZipSize(uris: List<Uri>, totalBytes: Long): Long {
        var estimatedSize = 0L
        val contentResolver = getApplication<Application>().contentResolver

        uris.forEach { uri ->
            val mimeType = contentResolver.getType(uri) ?: ""
            val size = getFileSizeFromUri(uri)

            val ratio = when {
                mimeType.startsWith("text/") ||
                        mimeType.contains("pdf") ||
                        mimeType.contains("document") ||
                        mimeType.contains("spreadsheet") ||
                        mimeType.contains("presentation") -> 0.6f

                mimeType.startsWith("image/") ||
                        mimeType.startsWith("video/") ||
                        mimeType.startsWith("audio/") -> 0.98f

                mimeType.contains("android.package-archive") || // APK
                        uri.toString().endsWith(".apk") -> 0.99f

                else -> 0.9f
            }
            estimatedSize += (size * ratio).toLong()
        }

        // Add small overhead for ZIP headers
        return (estimatedSize + (uris.size * 100L)).coerceAtMost(totalBytes)
    }

    private fun formatDuration(ms: Long): String {
        if (ms < 0) return "00:00"
        val seconds = (ms / 1000) % 60
        val minutes = (ms / (1000 * 60)) % 60
        val hours = (ms / (1000 * 60 * 60))
        return if (hours > 0) {
            "%02d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (isBound) {
            getApplication<Application>().unbindService(serviceConnection)
            isBound = false
        }
        stopServer()
        stopProgressTracker()
        exoPlayer.release()
    }
}
