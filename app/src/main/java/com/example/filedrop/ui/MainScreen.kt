package com.example.filedrop.ui

import android.provider.Settings
import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.pulltorefresh.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import com.example.filedrop.R
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.request.videoFrameMillis
import com.example.filedrop.server.FileServer
import com.example.filedrop.server.SendingMode
import com.example.filedrop.viewmodel.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MainScreen(viewModel: MainViewModel) {
    val context = LocalContext.current
    val isDarkMode = com.example.filedrop.ui.theme.LocalIsDarkMode.current
    val scope = rememberCoroutineScope()

    val videoPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) viewModel.loadVideos() }
    val imagePermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) viewModel.loadImages() }
    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) viewModel.loadAudio() }
    val docPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) viewModel.loadDocuments() }

    // New launcher for selecting a folder
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let { viewModel.loadDocumentsFromUri(it) }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (isGranted) {
            viewModel.onOpenHotspotSettings()
        } else {
            Toast.makeText(context, "Location permission is required to start a hotspot.", Toast.LENGTH_LONG).show()
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let { viewModel.onFilePicked(it) } }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showStopDialog by remember { mutableStateOf(false) }
    var showExitDialog by remember { mutableStateOf(false) }
    var isTerminating by remember { mutableStateOf(false) }

    // Intercept Back Button
    BackHandler(enabled = true) {
        when {
            uiState.showAppList -> viewModel.hideAppList()
            uiState.showVideoList -> viewModel.hideVideoList()
            uiState.showImageList -> viewModel.hideImageList()
            uiState.showAudioList -> viewModel.hideAudioList()
            uiState.showDocumentList -> viewModel.hideDocumentList()
            uiState.viewingImage != null -> viewModel.closeImageViewer()
            uiState.playingVideo != null -> viewModel.stopPlayback()
            uiState.playingAudio != null -> viewModel.stopAudioPlayback()
            uiState.isServerRunning -> showStopDialog = true
            else -> showExitDialog = true
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // --- BASE SCREEN LAYER ---
        when {
            uiState.showVideoList -> {
                BackHandler { viewModel.hideVideoList() }
                VideoListScreen(
                    searchQuery = uiState.searchQuery,
                    groupedVideos = uiState.groupedVideos,
                    selectedVideos = uiState.selectedVideos,
                    totalGlobalSelectedCount = uiState.totalGlobalSelectedCount,
                    totalGlobalSelectedSize = uiState.totalGlobalSelectedSize,
                    isLoadingVideos = uiState.isLoadingVideos,
                    onVideoClick = remember { { viewModel.playVideo(it) } },
                    onSelectClick = remember { { viewModel.toggleVideoSelection(it.id) } },
                    onBack = remember { viewModel::hideVideoList },
                    onSearchQueryChange = remember { viewModel::updateSearchQuery },
                    onSendClick = remember { viewModel::toggleReviewDialog },
                    onRefresh = remember { viewModel::refreshVideos }
                )
            }
            uiState.showImageList -> {
                BackHandler { viewModel.hideImageList() }
                ImageListScreen(
                    searchQuery = uiState.searchQuery,
                    groupedImages = uiState.groupedImages,
                    selectedImages = uiState.selectedImages,
                    totalGlobalSelectedCount = uiState.totalGlobalSelectedCount,
                    totalGlobalSelectedSize = uiState.totalGlobalSelectedSize,
                    isLoadingImages = uiState.isLoadingImages,
                    onImageClick = remember { { viewModel.viewImage(it) } },
                    onSelectClick = remember { { viewModel.toggleImageSelection(it.id) } },
                    onBack = remember { viewModel::hideImageList },
                    onSearchQueryChange = remember { viewModel::updateSearchQuery },
                    onSendClick = remember { viewModel::toggleReviewDialog },
                    onRefresh = remember { viewModel::refreshImages }
                )
            }
            uiState.showAudioList -> {
                BackHandler { viewModel.hideAudioList() }
                AudioListScreen(
                    searchQuery = uiState.searchQuery,
                    filteredAudio = uiState.filteredAudio,
                    selectedAudio = uiState.selectedAudio,
                    totalGlobalSelectedCount = uiState.totalGlobalSelectedCount,
                    totalGlobalSelectedSize = uiState.totalGlobalSelectedSize,
                    isLoadingAudio = uiState.isLoadingAudio,
                    onPlayClick = remember { { viewModel.playAudio(it) } },
                    onSelectClick = remember { { viewModel.toggleAudioSelection(it.id) } },
                    onBack = remember { viewModel::hideAudioList },
                    onSearchQueryChange = remember { viewModel::updateSearchQuery },
                    onSendClick = remember { viewModel::toggleReviewDialog },
                    onRefresh = remember { viewModel::refreshAudio }
                )
            }
            uiState.showAppList -> {
                BackHandler { viewModel.hideAppList() }
                AppListScreen(
                    searchQuery = uiState.searchQuery,
                    filteredApps = uiState.filteredApps,
                    selectedApps = uiState.selectedApps,
                    totalGlobalSelectedCount = uiState.totalGlobalSelectedCount,
                    totalGlobalSelectedSize = uiState.totalGlobalSelectedSize,
                    isLoadingApps = uiState.isLoadingApps,
                    onAppClick = remember { { viewModel.toggleAppSelection(it.packageName) } },
                    onBack = remember { viewModel::hideAppList },
                    onSearchQueryChange = remember { viewModel::updateSearchQuery },
                    onSendClick = remember { viewModel::toggleReviewDialog },
                    onRefresh = remember { { viewModel.loadInstalledApps(forceRefresh = true) } }
                )
            }
            uiState.showDocumentList -> {
                BackHandler { viewModel.hideDocumentList() }
                DocumentListScreen(
                    searchQuery = uiState.searchQuery,
                    filteredDocuments = uiState.filteredDocuments,
                    selectedDocuments = uiState.selectedDocuments,
                    totalGlobalSelectedCount = uiState.totalGlobalSelectedCount,
                    totalGlobalSelectedSize = uiState.totalGlobalSelectedSize,
                    isLoadingDocuments = uiState.isLoadingDocuments,
                    onSelectClick = remember { { viewModel.toggleDocumentSelection(it.id) } },
                    onBack = remember { viewModel::hideDocumentList },
                    onSearchQueryChange = remember { viewModel::updateSearchQuery },
                    onSendClick = remember { viewModel::toggleReviewDialog },
                    onRefresh = remember { viewModel::refreshDocuments }
                )
            }
            else -> {
                Scaffold(
                    modifier = Modifier.fillMaxSize(),
                    containerColor = MaterialTheme.colorScheme.background,
                    bottomBar = {
                        SendButton(
                            visible = uiState.totalGlobalSelectedCount > 0,
                            count = uiState.totalGlobalSelectedCount,
                            size = uiState.totalGlobalSelectedSize,
                            onClick = { viewModel.toggleReviewDialog() },
                            containerColor = Color(0xFF008080),
                            onClear = { viewModel.clearGlobalSelection() }
                        )
                    },
                    floatingActionButton = {
                        if (uiState.isAddingMoreFiles && uiState.isServerRunning) {
                            ExtendedFloatingActionButton(
                                onClick = { viewModel.exitSelectionMode() },
                                containerColor = Color(0xFF008080),
                                contentColor = Color.White,
                                icon = { Icon(Icons.Default.QrCode, contentDescription = null) },
                                text = { Text("Back to Transfer") }
                            )
                        }
                    }
                ) { padding ->
                    Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                        AnimatedContent(
                            targetState = when {
                                isTerminating -> "terminating"
                                uiState.isPreparingServer -> "preparing"
                                uiState.isServerRunning && !uiState.isAddingMoreFiles -> "sharing"
                                else -> "categories"
                            },
                            transitionSpec = {
                                if (targetState == "categories" && initialState == "terminating") {
                                    slideInVertically { height -> -height } + fadeIn() togetherWith
                                            slideOutVertically { height -> height } + fadeOut()
                                } else {
                                    slideInVertically { height -> height } + fadeIn() togetherWith
                                            slideOutVertically { height -> -height } + fadeOut()
                                }
                            },
                            label = "MainContentTransition"
                        ) { targetState ->
                            when (targetState) {
                                "terminating" -> TerminatingScreen()
                                "preparing" -> PreparingServerScreen(uiState)
                                "sharing" -> SharingCard(
                                    uiState = uiState,
                                    viewModel = viewModel,
                                    onStop = { showStopDialog = true }
                                )
                                else -> Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                                    ProfessionalHeader()
                                    CategoryGrid(
                                        onCategoryClick = { category ->
                                            when (category) {
                                                "Apps" -> viewModel.loadInstalledApps()
                                                "Videos" -> {
                                                    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_VIDEO else Manifest.permission.READ_EXTERNAL_STORAGE
                                                    if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) viewModel.loadVideos() else videoPermissionLauncher.launch(perm)
                                                }
                                                "Images" -> {
                                                    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_IMAGES else Manifest.permission.READ_EXTERNAL_STORAGE
                                                    if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) viewModel.loadImages() else imagePermissionLauncher.launch(perm)
                                                }
                                                "Audio" -> {
                                                    val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
                                                    if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) viewModel.loadAudio() else audioPermissionLauncher.launch(perm)
                                                }
                                                "Documents" -> {
                                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                                        if (android.os.Environment.isExternalStorageManager()) {
                                                            viewModel.loadDocuments()
                                                        } else {
                                                            try {
                                                                val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                                                                intent.addCategory("android.intent.category.DEFAULT")
                                                                intent.data = Uri.parse("package:${context.packageName}")
                                                                context.startActivity(intent)
                                                            } catch (e: Exception) {
                                                                val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                                                                context.startActivity(intent)
                                                            }
                                                        }
                                                    } else {
                                                        val perm = Manifest.permission.READ_EXTERNAL_STORAGE
                                                        if (ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED) {
                                                            viewModel.loadDocuments()
                                                        } else {
                                                            docPermissionLauncher.launch(perm)
                                                        }
                                                    }
                                                }
                                                else -> filePicker.launch("*/*")
                                            }
                                        },
                                        viewModel = viewModel
                                    )
                                    Spacer(modifier = Modifier.height(80.dp)) // Extra space to prevent bottom cutoff
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- FULL SCREEN OVERLAYS (Highest Priority) ---
        AnimatedVisibility(visible = uiState.viewingImage != null, enter = fadeIn(), exit = fadeOut()) {
            uiState.viewingImage?.let { image ->
                BackHandler { viewModel.closeImageViewer() }
                ImageViewerScreen(
                    uiState = uiState,
                    initialImage = image,
                    onSelectClick = { id -> viewModel.toggleImageSelection(id) },
                    onSendClick = { viewModel.toggleReviewDialog() },
                    onBack = remember { viewModel::closeImageViewer }
                )
            }
        }

        AnimatedVisibility(visible = uiState.playingVideo != null, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            uiState.playingVideo?.let { video ->
                BackHandler { viewModel.stopPlayback() }
                VideoPlayerScreen(video = video, onBack = viewModel::stopPlayback)
            }
        }

        AnimatedVisibility(visible = uiState.playingAudio != null, enter = slideInVertically { it }, exit = slideOutVertically { it }) {
            uiState.playingAudio?.let { audio ->
                BackHandler { viewModel.stopAudioPlayback() }
                AudioPlayerScreen(
                    audio = audio,
                    viewModel = viewModel,
                    onBack = viewModel::stopAudioPlayback
                )
            }
        }

        if (uiState.showTransferModeDialog) {
            TransferModeDialog(
                onStayOnWifi = { viewModel.onStayOnWifi() },
                onOpenHotspot = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                        viewModel.onOpenHotspotSettings()
                    } else {
                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                    }
                },
                onDismiss = { viewModel.dismissTransferModeDialog() }
            )
        }

        if (uiState.showSendingModeDialog) {
            SendingModeDialog(
                pendingShare = uiState.pendingShare!!,
                securePin = uiState.securePin,
                onTogglePin = { viewModel.toggleSecurePin() },
                onModeSelected = { mode, customName -> viewModel.startSharingWithMode(mode, customName) },
                onDismiss = { viewModel.dismissSendingModeDialog() }
            )
        }

        if (uiState.showReviewDialog) {
            SelectionReviewDialog(
                uiState = uiState,
                onDismiss = { viewModel.toggleReviewDialog() },
                onRemoveApp = { viewModel.toggleAppSelection(it) },
                onRemoveVideo = { viewModel.toggleVideoSelection(it) },
                onRemoveImage = { viewModel.toggleImageSelection(it) },
                onRemoveAudio = { viewModel.toggleAudioSelection(it) },
                onRemoveDocument = { viewModel.toggleDocumentSelection(it) },
                onClearAll = { viewModel.clearGlobalSelection() },
                onSend = { viewModel.onSendAllSelected() }
            )
        }

        if (showStopDialog) {
            AlertDialog(
                onDismissRequest = { showStopDialog = false },
                title = { Text("Stop Transfer?") },
                text = { Text("Are you sure you want to terminate the active sharing session? All connected devices will be disconnected.") },
                confirmButton = {
                    Button(
                        onClick = {
                            showStopDialog = false
                            isTerminating = true
                            scope.launch {
                                delay(1500) // Termination animation duration
                                viewModel.stopServer()
                                isTerminating = false
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252))
                    ) {
                        Text("Stop", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showStopDialog = false }) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface
            )
        }

        if (showExitDialog) {
            AlertDialog(
                onDismissRequest = { showExitDialog = false },
                title = { Text("Exit Elite Drop?") },
                text = { Text("Do you want to close the app?") },
                confirmButton = {
                    Button(
                        onClick = { (context as? android.app.Activity)?.finish() },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF008080))
                    ) {
                        Text("Exit", color = Color.White)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showExitDialog = false }) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                shape = RoundedCornerShape(24.dp),
                containerColor = MaterialTheme.colorScheme.surface
            )
        }
    }
}

@Composable
private fun TerminatingScreen() {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator(color = Color(0xFFFF5252))
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            text = "Closing Session...",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun PreparingServerScreen(uiState: MainUiState) {
    val infiniteTransition = rememberInfiniteTransition(label = "PreparingAnimation")
    
    val laserY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1500, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "LaserMovement"
    )

    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier.size(240.dp).clip(RoundedCornerShape(32.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            // Static QR Outline
            Icon(
                imageVector = Icons.Default.QrCode,
                contentDescription = null,
                tint = Color(0xFF008080).copy(alpha = 0.2f),
                modifier = Modifier.fillMaxSize().padding(32.dp)
            )

            // Laser Line
            Canvas(modifier = Modifier.fillMaxSize().padding(32.dp)) {
                val y = size.height * laserY
                drawLine(
                    color = Color(0xFF008080),
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )
                
                // Glow effect for the laser
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xFF008080).copy(alpha = 0.3f), Color.Transparent),
                        startY = y - 20.dp.toPx(),
                        endY = y + 20.dp.toPx()
                    ),
                    topLeft = Offset(0f, y - 20.dp.toPx()),
                    size = Size(size.width, 40.dp.toPx())
                )
            }
        }

        Spacer(modifier = Modifier.height(48.dp))
        Text(
            text = "Preparing Transfer...",
            fontSize = 20.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = uiState.statusMessage,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(24.dp))
        CircularProgressIndicator(
            modifier = Modifier.size(24.dp),
            color = Color(0xFF008080),
            strokeWidth = 2.dp
        )
    }
}

@Composable
private fun SharingCard(uiState: MainUiState, viewModel: MainViewModel, onStop: () -> Unit) {
    val context = LocalContext.current
    var isGalleryExpanded by remember { mutableStateOf(false) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let { viewModel.onFilePicked(it) } }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Spacer(modifier = Modifier.height(24.dp))
        if (uiState.hotspotSSID != null) {
            HotspotInfoCard(uiState)
            Spacer(modifier = Modifier.height(24.dp))
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(32.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(
                modifier = Modifier.padding(32.dp).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(text = "Scan to Download", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                Text(text = uiState.selectedFileName ?: "Unknown", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 24.dp), textAlign = TextAlign.Center)

                Box(
                    modifier = Modifier.size(180.dp).clip(RoundedCornerShape(24.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    uiState.qrBitmap?.let { bmp ->
                        Image(bitmap = bmp.asImageBitmap(), contentDescription = "QR Code", modifier = Modifier.fillMaxSize().padding(16.dp), contentScale = ContentScale.Fit)
                    } ?: CircularProgressIndicator(color = Color(0xFF008080))
                }
                
                Spacer(modifier = Modifier.height(24.dp))

                // --- SHARED ITEMS GALLERY DROPDOWN ---
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF008080).copy(alpha = 0.05f))
                        .clickable { isGalleryExpanded = !isGalleryExpanded }
                        .padding(16.dp)
                        .animateContentSize()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color(0xFF008080), modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Shared Items", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)
                            Text("Total: ${formatSizeHelper(uiState.totalSharedSize)}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(
                            imageVector = if (isGalleryExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = Color.Gray,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    if (isGalleryExpanded) {
                        Spacer(modifier = Modifier.height(16.dp))
                        
                        // Horizontal scroll of items
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                                    // Add Button
                                    Box(
                                        modifier = Modifier
                                            .size(80.dp, 100.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(Color(0xFF008080).copy(alpha = 0.1f))
                                            .clickable { viewModel.enterSelectionMode() },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = "Add Files", tint = Color(0xFF008080))
                                    }

                                    uiState.sharedItems.forEach { item ->
                                Column(
                                    modifier = Modifier
                                        .width(80.dp)
                                        .clickable { 
                                            // Handle Preview
                                            when {
                                                item.mimeType.startsWith("image/") -> viewModel.viewImage(ImageInfo(0, item.name, "", item.size, item.sizeBytes, item.uri, 0, ""))
                                                item.mimeType.startsWith("video/") -> viewModel.playVideo(VideoInfo(0, item.name, "", "", item.size, item.sizeBytes, "", item.uri, 0, ""))
                                                item.mimeType.startsWith("audio/") -> viewModel.playAudio(AudioInfo(0, item.name, "", "", item.size, item.sizeBytes, "", item.uri, item.uri, ""))
                                            }
                                        },
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(80.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val placeholder = when {
                                            item.mimeType.startsWith("image/") -> Icons.Default.Image
                                            item.mimeType.startsWith("video/") -> Icons.Default.Videocam
                                            item.mimeType.startsWith("audio/") -> Icons.Default.MusicNote
                                            item.mimeType.contains("android.package-archive") -> Icons.Default.Android
                                            else -> Icons.Default.Description
                                        }

                                        AsyncImage(
                                            model = when {
                                                item.mimeType.contains("android.package-archive") -> AppIconData(getPackageFromApkUri(item.uri, context))
                                                item.mimeType.startsWith("audio/") -> item.uri // Coil handles audio thumbnails
                                                else -> item.uri
                                            },
                                            contentDescription = null,
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop,
                                            placeholder = rememberVectorPainter(placeholder),
                                            error = rememberVectorPainter(placeholder)
                                        )
                                        
                                        if (item.mimeType.startsWith("video/")) {
                                            Icon(Icons.Default.PlayCircleOutline, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(item.name, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurface)
                                    Text(item.size, fontSize = 8.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                if (uiState.hotspotSSID != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(text = "SSID: ${uiState.hotspotSSID}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(text = "Password: ${uiState.hotspotPassword}", fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Device Identity
                if (uiState.connectedDevicesInfo.isNotEmpty()) {
                    Text(
                        text = "ACTIVE CONNECTIONS",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        letterSpacing = 1.5.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    
                    uiState.connectedDevicesInfo.forEach { device ->
                        var isExpanded by remember { mutableStateOf(false) }
                        
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFF008080).copy(alpha = 0.05f))
                                .clickable { isExpanded = !isExpanded }
                                .padding(12.dp)
                                .animateContentSize()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val icon = when {
                                    device.name.contains("Android") -> Icons.Default.Smartphone
                                    device.name.contains("iPhone") || device.name.contains("iOS") -> Icons.Default.Smartphone
                                    device.name.contains("PC") || device.name.contains("Windows") || device.name.contains("Mac") || device.name.contains("Linux") -> Icons.Default.Computer
                                    else -> Icons.Default.Devices
                                }
                                Icon(icon, contentDescription = null, tint = Color(0xFF008080), modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(text = device.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                                    val activeCount = device.downloads.values.count { it.status == FileServer.DownloadStatus.DOWNLOADING }
                                    val totalCount = device.downloads.size
                                    val subtitle = if (activeCount > 0) "Downloading $activeCount of $totalCount files" else if (totalCount > 0) "$totalCount files completed" else device.ip
                                    Text(text = subtitle, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(text = "${(device.totalProgress * 100).toInt()}%", fontSize = 13.sp, color = Color(0xFF008080), fontWeight = FontWeight.ExtraBold)
                                Icon(
                                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                                    contentDescription = null,
                                    tint = Color.Gray,
                                    modifier = Modifier.size(16.dp).padding(start = 4.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = device.totalProgress,
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                color = Color(0xFF008080),
                                trackColor = Color(0xFF008080).copy(alpha = 0.1f)
                            )

                            // Dropdown Content
                            if (isExpanded && device.downloads.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                HorizontalDivider(color = Color(0xFF008080).copy(alpha = 0.1f), thickness = 0.5.dp)
                                Spacer(modifier = Modifier.height(8.dp))
                                
                                device.downloads.values.forEach { download ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val statusIcon = when(download.status) {
                                            FileServer.DownloadStatus.COMPLETED -> Icons.Default.CheckCircle
                                            FileServer.DownloadStatus.CANCELED -> Icons.Default.Cancel
                                            else -> Icons.Default.Description
                                        }
                                        val statusColor = when(download.status) {
                                            FileServer.DownloadStatus.COMPLETED -> Color(0xFF4CAF50)
                                            FileServer.DownloadStatus.CANCELED -> Color(0xFFFF5252)
                                            else -> Color(0xFF008080)
                                        }
                                        
                                        Icon(statusIcon, contentDescription = null, tint = statusColor, modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(10.dp))
                                        
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(text = download.fileName, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                Text(
                                                    text = if (download.status == FileServer.DownloadStatus.CANCELED) "CANCELED" else "${(download.progress * 100).toInt()}%",
                                                    fontSize = 10.sp,
                                                    color = statusColor,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            if (download.status == FileServer.DownloadStatus.DOWNLOADING) {
                                                Spacer(modifier = Modifier.height(4.dp))
                                                LinearProgressIndicator(
                                                    progress = download.progress,
                                                    modifier = Modifier.fillMaxWidth().height(2.dp).clip(RoundedCornerShape(1.dp)),
                                                    color = statusColor,
                                                    trackColor = statusColor.copy(alpha = 0.1f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    val devices = uiState.connectedDevices.joinToString(", ").ifEmpty { "Waiting for devices..." }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.People, contentDescription = null, tint = Color(0xFF008080), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = devices, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    }
                }

                if (uiState.activeConnections > 0) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(color = Color(0xFF008080).copy(alpha = 0.1f), shape = RoundedCornerShape(12.dp)) {
                        Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Speed, contentDescription = null, tint = Color(0xFF008080), modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = uiState.transferSpeed, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF008080))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(text = "OR OPEN IN BROWSER", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = 1.sp)
                Row(
                    modifier = Modifier.padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(text = uiState.serverUrl ?: "...", fontSize = 15.sp, color = Color(0xFF008080), fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Elite Drop URL", uiState.serverUrl)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "URL Copied!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = Color(0xFF008080), modifier = Modifier.size(20.dp))
                    }
                }

                if (uiState.timeRemaining != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Text("Auto-stop in: ${uiState.timeRemaining}", color = Color(0xFFFF5252), fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                if (uiState.securePin != null) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(color = Color(0xFF008080).copy(alpha = 0.1f), shape = RoundedCornerShape(8.dp)) {
                        Text("PIN: ${uiState.securePin}", modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), color = Color(0xFF008080), fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Control Panel
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Auto-Stop Timer", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(bottom = 8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(null, 10, 30).forEach { mins ->
                        val isSelected = !uiState.isCustomTimerSelected && uiState.autoStopMinutes == mins
                        Button(
                            onClick = { viewModel.setAutoStopTimer(mins) },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(0.dp),
                            shape = RoundedCornerShape(8.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isSelected) Color(0xFF008080) else MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            Text(if (mins == null) "Off" else "$mins m", fontSize = 12.sp)
                        }
                    }

                    // Custom Field
                    OutlinedTextField(
                        value = uiState.customTimerInput,
                        onValueChange = { if (it.length <= 3 && it.all { char -> char.isDigit() }) viewModel.setCustomAutoStopTimer(it) },
                        modifier = Modifier.weight(1.5f).height(48.dp),
                        placeholder = { Text("Custom", fontSize = 12.sp, color = Color.Gray) },
                        suffix = { if (uiState.customTimerInput.isNotEmpty()) Text("m", fontSize = 10.sp, color = Color.Gray) },
                        singleLine = true,
                        shape = RoundedCornerShape(8.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = if (uiState.isCustomTimerSelected) Color(0xFF008080).copy(alpha = 0.1f) else Color.Transparent,
                            unfocusedContainerColor = if (uiState.isCustomTimerSelected) Color(0xFF008080).copy(alpha = 0.1f) else Color.Transparent,
                            focusedBorderColor = Color(0xFF008080),
                            unfocusedBorderColor = if (uiState.isCustomTimerSelected) Color(0xFF008080) else Color.Gray.copy(alpha = 0.3f),
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                        ),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, textAlign = TextAlign.Center)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onStop,
            modifier = Modifier.fillMaxWidth().height(60.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFF5252))
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Stop, contentDescription = null)
                Spacer(modifier = Modifier.width(10.dp))
                Text("Stop Sharing", fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun HotspotInfoCard(uiState: MainUiState) {
    val context = LocalContext.current

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(32.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)),
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    ) {
        Column(
            modifier = Modifier.padding(24.dp).fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = "Step 1: Connect to Hotspot", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier.size(160.dp).clip(RoundedCornerShape(16.dp)).background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                uiState.hotspotQrBitmap?.let { bmp ->
                    Image(bitmap = bmp.asImageBitmap(), contentDescription = "Hotspot QR", modifier = Modifier.fillMaxSize().padding(12.dp))
                } ?: CircularProgressIndicator()
            }

            Spacer(modifier = Modifier.height(20.dp))

            Column(horizontalAlignment = Alignment.Start, modifier = Modifier.fillMaxWidth()) {
                // SSID Row
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Name: ", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                    Text(
                        uiState.hotspotSSID ?: "...",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                }
                
                Spacer(modifier = Modifier.height(12.dp))

                // Password Row
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Password: ", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                    Text(
                        uiState.hotspotPassword ?: "...",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Hotspot Password", uiState.hotspotPassword)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "Password Copied!", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
                
                Spacer(modifier = Modifier.height(16.dp))
                
                Surface(
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "PC users: Look for this network in your Wi-Fi settings and type the password above.",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(12.dp),
                        textAlign = TextAlign.Center,
                        lineHeight = 16.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun TransferModeDialog(onStayOnWifi: () -> Unit, onOpenHotspot: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Default.WifiTethering, contentDescription = null, tint = Color(0xFF008080), modifier = Modifier.size(48.dp))
                Spacer(modifier = Modifier.height(16.dp))
                Text("Transfer Mode", color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("For fastest speeds, we recommend using Local Hotspot.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, textAlign = TextAlign.Center)
                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = onOpenHotspot,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF008080))
                ) {
                    Text("Share via Hotspot", fontWeight = FontWeight.Bold)
                }

                Spacer(modifier = Modifier.height(12.dp))

                TextButton(
                    onClick = onStayOnWifi,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Share via Current Wi-Fi", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// --- Image Screens ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ImageListScreen(
    searchQuery: String,
    groupedImages: Map<String, List<ImageInfo>>,
    selectedImages: Set<Long>,
    totalGlobalSelectedCount: Int,
    totalGlobalSelectedSize: String,
    isLoadingImages: Boolean,
    onImageClick: (ImageInfo) -> Unit,
    onSelectClick: (ImageInfo) -> Unit,
    onBack: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onRefresh: () -> Unit
) {
    val pullToRefreshState = rememberPullToRefreshState()

    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
                Row(modifier = Modifier.fillMaxWidth().padding(8.dp).statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface) }
                    SearchTextField(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        placeholder = "Search photos",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        bottomBar = {
            SendButton(
                visible = totalGlobalSelectedCount > 0,
                count = totalGlobalSelectedCount,
                size = totalGlobalSelectedSize,
                onClick = onSendClick
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        val gridState = rememberLazyGridState()
        
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .nestedScroll(pullToRefreshState.nestedScrollConnection)
        ) {
            if (isLoadingImages && groupedImages.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF008080))
                }
            } else {
                LazyVerticalGrid(
                    state = gridState,
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .fillMaxSize()
                        .drawVerticalScrollbar(gridState),
                    contentPadding = PaddingValues(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    groupedImages.forEach { (date, images) ->
                        item(span = { GridItemSpan(maxLineSpan) }, contentType = "header", key = "header_$date") {
                            Text(text = date, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                        }
                        items(
                            items = images,
                            key = { it.id },
                            contentType = { "image" }
                        ) { image ->
                            ImageGridItem(
                                image = image,
                                isSelected = selectedImages.contains(image.id),
                                onImageClick = onImageClick,
                                onSelectClick = onSelectClick
                            )
                        }
                    }
                }
            }

            if (pullToRefreshState.isRefreshing) {
                LaunchedEffect(true) {
                    onRefresh()
                }
            }

            LaunchedEffect(isLoadingImages) {
                if (isLoadingImages) pullToRefreshState.startRefresh()
                else pullToRefreshState.endRefresh()
            }

            PullToRefreshContainer(
                state = pullToRefreshState,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = Color(0xFF008080)
            )
        }
    }
}

@Composable
private fun ImageGridItem(
    image: ImageInfo,
    isSelected: Boolean,
    onImageClick: (ImageInfo) -> Unit,
    onSelectClick: (ImageInfo) -> Unit
) {
    val context = LocalContext.current
    val placeholder = rememberVectorPainter(Icons.Default.Image)
    val imageRequest = remember(image.uri) {
        ImageRequest.Builder(context)
            .data(image.uri)
            .size(300, 300)
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .build()
    }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant) // Added background color
    ) {
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .clickable { onImageClick(image) },
            contentScale = ContentScale.Crop,
            placeholder = placeholder,
            error = placeholder,
            fallback = placeholder
        )
        Surface(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(24.dp)
                .clickable { onSelectClick(image) },
            shape = CircleShape,
            color = if (isSelected) Color(0xFF008080) else Color.Gray.copy(alpha = 0.5f),
            border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface)
        ) {
            if (isSelected) {
                Icon(
                    Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.padding(4.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ImageViewerScreen(
    uiState: MainUiState,
    initialImage: ImageInfo,
    onSelectClick: (Long) -> Unit,
    onSendClick: () -> Unit,
    onBack: () -> Unit
) {
    val images = uiState.filteredImages
    val initialPage = remember { images.indexOfFirst { it.id == initialImage.id }.coerceAtLeast(0) }
    val pagerState = rememberPagerState(initialPage = initialPage) { images.size }
    var currentScale by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(pagerState.currentPage) {
        currentScale = 1f
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.fillMaxSize(),
            pageSpacing = 16.dp,
            userScrollEnabled = currentScale < 1.05f
        ) { page ->
            val image = images[page]
            ZoomableImage(
                uri = image.uri,
                isCurrentPage = pagerState.currentPage == page,
                onScaleChanged = { if (pagerState.currentPage == page) currentScale = it }
            )
        }

        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.background(Color.Black.copy(alpha = 0.3f), CircleShape)
            ) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Spacer(modifier = Modifier.weight(1f))
        }

        // Bottom Menu
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 24.dp, vertical = 32.dp)
                .navigationBarsPadding(),
            color = Color(0xFF1A1A1A).copy(alpha = 0.9f),
            shape = RoundedCornerShape(32.dp),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f))
        ) {
            Row(
                modifier = Modifier.padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val currentImage = images[pagerState.currentPage]
                val isSelected = uiState.selectedImages.contains(currentImage.id)

                IconButton(
                    onClick = { onSelectClick(currentImage.id) },
                    modifier = Modifier
                        .size(48.dp)
                        .background(if (isSelected) Color(0xFF008080) else Color.White.copy(alpha = 0.1f), CircleShape)
                ) {
                    Icon(
                        imageVector = if (isSelected) Icons.Default.Check else Icons.Default.Add,
                        contentDescription = "Select",
                        tint = Color.White
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                val selectedCount = uiState.selectedImages.size
                Text(
                    text = if (selectedCount > 0) "$selectedCount selected" else "Tap to select",
                    color = Color.White,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )

                Button(
                    onClick = onSendClick,
                    enabled = selectedCount > 0,
                    modifier = Modifier.height(48.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF008080),
                        disabledContainerColor = Color.White.copy(alpha = 0.1f)
                    ),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Send", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImage(uri: android.net.Uri, isCurrentPage: Boolean, onScaleChanged: (Float) -> Unit) {
    val context = LocalContext.current
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    // Reset scale when not the current page
    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) {
            scale = 1f
            offset = Offset.Zero
            onScaleChanged(1f)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context).data(uri).build(),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown()
                        do {
                            val event = awaitPointerEvent()
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()

                            val newScale = (scale * zoom).coerceIn(1f, 5f)

                            // Only consume if we are significantly zoomed in or currently zooming in
                            // This allows the Pager to handle horizontal swipes at scale 1.0
                            if (scale > 1.01f || zoom > 1.01f) {
                                event.changes.forEach { it.consume() }
                            }

                            if (newScale != scale) {
                                scale = newScale
                                onScaleChanged(newScale)
                            }

                            if (scale > 1.01f) {
                                offset += pan
                            } else {
                                offset = Offset.Zero
                            }
                        } while (event.changes.any { it.pressed })
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        val newScale = if (scale > 1f) 1f else 3f
                        scale = newScale
                        offset = Offset.Zero
                        onScaleChanged(newScale)
                    })
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
            contentScale = ContentScale.Fit
        )
    }
}

// --- Audio Screens ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AudioListScreen(
    searchQuery: String,
    filteredAudio: List<AudioInfo>,
    selectedAudio: Set<Long>,
    totalGlobalSelectedCount: Int,
    totalGlobalSelectedSize: String,
    isLoadingAudio: Boolean,
    onPlayClick: (AudioInfo) -> Unit,
    onSelectClick: (AudioInfo) -> Unit,
    onBack: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onRefresh: () -> Unit
) {
    val pullToRefreshState = rememberPullToRefreshState()

    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
                Row(modifier = Modifier.fillMaxWidth().padding(8.dp).statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface) }
                    SearchTextField(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        placeholder = "Search local files",
                        modifier = Modifier.weight(1f),
                        trailingIcon = { 
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.FormatListBulleted, 
                                contentDescription = null, 
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            ) 
                        }
                    )
                }
            }
        },
        bottomBar = {
            SendButton(
                visible = totalGlobalSelectedCount > 0,
                count = totalGlobalSelectedCount,
                size = totalGlobalSelectedSize,
                onClick = onSendClick
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        val listState = rememberLazyListState()
        
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .nestedScroll(pullToRefreshState.nestedScrollConnection)
        ) {
            if (isLoadingAudio && filteredAudio.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF008080))
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawVerticalScrollbar(listState)
                ) {
                    items(
                        items = filteredAudio,
                        key = { it.id },
                        contentType = { "audio" }
                    ) { audio ->
                        AudioItem(
                            audio = audio,
                            isSelected = selectedAudio.contains(audio.id),
                            onPlayClick = onPlayClick,
                            onSelectClick = onSelectClick
                        )
                    }
                }
            }

            if (pullToRefreshState.isRefreshing) {
                LaunchedEffect(true) {
                    onRefresh()
                }
            }

            LaunchedEffect(isLoadingAudio) {
                if (isLoadingAudio) pullToRefreshState.startRefresh()
                else pullToRefreshState.endRefresh()
            }

            PullToRefreshContainer(
                state = pullToRefreshState,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = Color(0xFF008080)
            )
        }
    }
}

@Composable
private fun AudioItem(
    audio: AudioInfo,
    isSelected: Boolean,
    onPlayClick: (AudioInfo) -> Unit,
    onSelectClick: (AudioInfo) -> Unit
) {
    val context = LocalContext.current
    val placeholder = rememberVectorPainter(Icons.Default.MusicNote)
    val albumArtRequest = remember(audio.albumArtUri) {
        ImageRequest.Builder(context)
            .data(audio.albumArtUri)
            .size(168, 168)
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .build()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { onPlayClick(audio) },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = albumArtRequest,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                fallback = placeholder,
                error = placeholder,
                placeholder = placeholder
            )
            Icon(
                Icons.Default.PlayArrow,
                contentDescription = "Play",
                tint = Color.White.copy(alpha = 0.8f),
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier
            .weight(1f)
            .clickable { onSelectClick(audio) }) {
            Text(
                text = audio.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = audio.subtitle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            Icons.Default.FavoriteBorder,
            contentDescription = null,
            tint = Color(0xFFFF9800),
            modifier = Modifier.padding(horizontal = 8.dp)
        )
        RadioButton(
            selected = isSelected,
            onClick = { onSelectClick(audio) },
            colors = RadioButtonDefaults.colors(
                selectedColor = Color(0xFF008080),
                unselectedColor = Color.Gray
            )
        )
    }
}

@Composable
private fun AudioPlayerScreen(audio: AudioInfo, viewModel: MainViewModel, onBack: () -> Unit) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val progressState by viewModel.playbackProgress.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var backgroundColor by remember { mutableStateOf(Color(0xFF212121)) }

    LaunchedEffect(audio.albumArtUri) {
        withContext(Dispatchers.IO) {
            val loader = context.imageLoader
            val request = ImageRequest.Builder(context).data(audio.albumArtUri).allowHardware(false).build()
            val result = loader.execute(request)
            if (result is SuccessResult) {
                val bitmap = (result.drawable as? BitmapDrawable)?.bitmap
                bitmap?.let { b ->
                    Palette.from(b).generate().let { palette ->
                        val swatch = palette.vibrantSwatch ?: palette.dominantSwatch ?: palette.mutedSwatch
                        swatch?.let { backgroundColor = Color(it.rgb) }
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFF121212)).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }) {
        Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(backgroundColor.copy(alpha = 0.8f), Color(0xFF121212))))) {
            Column(modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(modifier = Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(32.dp)) }
                    Text("NOW PLAYING", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                    Spacer(modifier = Modifier.size(32.dp))
                }
                Spacer(modifier = Modifier.weight(1f))
                Card(modifier = Modifier.fillMaxWidth().aspectRatio(1f), shape = RoundedCornerShape(24.dp), elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)) {
                    AsyncImage(model = audio.albumArtUri, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, fallback = painterResource(id = android.R.drawable.ic_menu_report_image))
                }
                Spacer(modifier = Modifier.height(48.dp))
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(text = audio.name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(text = audio.artist, color = Color.White.copy(alpha = 0.6f), fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(modifier = Modifier.height(32.dp))
                Slider(value = progressState.progress, onValueChange = { viewModel.seekAudio(it) }, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.2f)))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(progressState.currentTime, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                    Text(progressState.duration, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                }
                Spacer(modifier = Modifier.height(24.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { viewModel.toggleRepeatMode() }) {
                        Icon(
                            imageVector = when(uiState.repeatMode) {
                                Player.REPEAT_MODE_ONE -> Icons.Default.RepeatOne
                                Player.REPEAT_MODE_ALL -> Icons.Default.Repeat
                                else -> Icons.Default.Repeat
                            },
                            contentDescription = "Repeat",
                            tint = if (uiState.repeatMode == Player.REPEAT_MODE_OFF) Color.White.copy(alpha = 0.4f) else Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    IconButton(onClick = { viewModel.skipToPreviousAudio() }) { Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(44.dp)) }
                    FloatingActionButton(onClick = { viewModel.toggleAudioPlayPause() }, containerColor = Color.White, contentColor = Color.Black, shape = CircleShape, modifier = Modifier.size(72.dp)) {
                        Icon(if (uiState.isAudioPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause", modifier = Modifier.size(40.dp))
                    }
                    IconButton(onClick = { viewModel.skipToNextAudio() }) { Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(44.dp)) }
                    Spacer(modifier = Modifier.size(28.dp))
                }
                Spacer(modifier = Modifier.weight(1.2f))
            }
        }
    }
}

// --- Video Screens ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoListScreen(
    searchQuery: String,
    groupedVideos: Map<String, List<VideoInfo>>,
    selectedVideos: Set<Long>,
    totalGlobalSelectedCount: Int,
    totalGlobalSelectedSize: String,
    isLoadingVideos: Boolean,
    onVideoClick: (VideoInfo) -> Unit,
    onSelectClick: (VideoInfo) -> Unit,
    onBack: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onRefresh: () -> Unit
) {
    val pullToRefreshState = rememberPullToRefreshState()
    
    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
                Row(modifier = Modifier.fillMaxWidth().padding(8.dp).statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface) }
                    SearchTextField(
                        query = searchQuery,
                        onQueryChange = onSearchQueryChange,
                        placeholder = "Search local files",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        bottomBar = {
            SendButton(
                visible = totalGlobalSelectedCount > 0,
                count = totalGlobalSelectedCount,
                size = totalGlobalSelectedSize,
                onClick = onSendClick
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        val listState = rememberLazyListState()
        
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .nestedScroll(pullToRefreshState.nestedScrollConnection)
        ) {
            if (isLoadingVideos && groupedVideos.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF008080))
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawVerticalScrollbar(listState)
                ) {
                    groupedVideos.forEach { (date, videos) ->
                        item(contentType = "header", key = "header_$date") {
                            Text(text = date, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp, modifier = Modifier.padding(16.dp))
                        }
                        items(
                            items = videos,
                            key = { it.id },
                            contentType = { "video" }
                        ) { video ->
                            VideoItem(
                                video = video,
                                isSelected = selectedVideos.contains(video.id),
                                onVideoClick = onVideoClick,
                                onSelectClick = onSelectClick
                            )
                        }
                    }
                }
            }

            if (pullToRefreshState.isRefreshing) {
                LaunchedEffect(true) {
                    onRefresh()
                }
            }

            LaunchedEffect(isLoadingVideos) {
                if (isLoadingVideos) pullToRefreshState.startRefresh()
                else pullToRefreshState.endRefresh()
            }

            PullToRefreshContainer(
                state = pullToRefreshState,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = Color(0xFF008080)
            )
        }
    }
}

@Composable
private fun VideoItem(
    video: VideoInfo,
    isSelected: Boolean,
    onVideoClick: (VideoInfo) -> Unit,
    onSelectClick: (VideoInfo) -> Unit
) {
    val context = LocalContext.current
    val placeholder = rememberVectorPainter(Icons.Default.Videocam)
    val videoThumbnailRequest = remember(video.uri) {
        ImageRequest.Builder(context)
            .data(video.uri)
            .videoFrameMillis(0)
            .size(300, 180)
            .memoryCachePolicy(coil.request.CachePolicy.ENABLED)
            .diskCachePolicy(coil.request.CachePolicy.ENABLED)
            .build()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(100.dp, 60.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable { onVideoClick(video) },
            contentAlignment = Alignment.BottomEnd
        ) {
            AsyncImage(
                model = videoThumbnailRequest,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                fallback = placeholder,
                error = placeholder,
                placeholder = placeholder
            )
            Box(
                modifier = Modifier
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Text(text = video.duration, color = Color.White, fontSize = 10.sp)
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier
            .weight(1f)
            .clickable { onSelectClick(video) }) {
            Text(
                text = video.name,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = video.folder,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(text = video.size, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
        RadioButton(
            selected = isSelected,
            onClick = { onSelectClick(video) },
            colors = RadioButtonDefaults.colors(
                selectedColor = Color(0xFF008080),
                unselectedColor = Color.Gray
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppListScreen(
    searchQuery: String,
    filteredApps: List<AppInfo>,
    selectedApps: Set<String>,
    totalGlobalSelectedCount: Int,
    totalGlobalSelectedSize: String,
    isLoadingApps: Boolean,
    onAppClick: (AppInfo) -> Unit,
    onBack: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onRefresh: () -> Unit
) {
    val pullToRefreshState = rememberPullToRefreshState()
    
    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(modifier = Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface) }
                        SearchTextField(
                            query = searchQuery,
                            onQueryChange = onSearchQueryChange,
                            placeholder = "Search apps",
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onBack) { Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Local Apps", fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(modifier = Modifier.size(20.dp).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
                    }
                }
            }
        },
        bottomBar = {
            SendButton(
                visible = totalGlobalSelectedCount > 0,
                count = totalGlobalSelectedCount,
                size = totalGlobalSelectedSize,
                onClick = onSendClick,
                containerColor = Color(0xFF008080)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        val listState = rememberLazyListState()
        
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .nestedScroll(pullToRefreshState.nestedScrollConnection)
        ) {
            if (isLoadingApps && filteredApps.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = Color(0xFF008080))
                    Spacer(modifier = Modifier.height(16.dp))
                    Text(
                        text = "Scanning your phone apps...",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawVerticalScrollbar(listState)
                ) {
                    items(
                        items = filteredApps,
                        key = { it.packageName },
                        contentType = { "app" }
                    ) { app ->
                        AppListItem(
                            app = app,
                            isSelected = selectedApps.contains(app.packageName),
                            onClick = onAppClick
                        )
                    }
                }
            }

            if (pullToRefreshState.isRefreshing) {
                LaunchedEffect(true) {
                    onRefresh()
                }
            }

            LaunchedEffect(isLoadingApps) {
                if (isLoadingApps) pullToRefreshState.startRefresh()
                else pullToRefreshState.endRefresh()
            }

            PullToRefreshContainer(
                state = pullToRefreshState,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = Color(0xFF008080)
            )
        }
    }
}

@Composable
private fun AppListItem(app: AppInfo, isSelected: Boolean, onClick: (AppInfo) -> Unit) {
    val context = LocalContext.current
    
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick(app) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(AppIconData(app.packageName))
                .crossfade(true)
                .build(),
            contentDescription = null,
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentScale = ContentScale.Fit,
            error = rememberVectorPainter(Icons.Default.Android),
            placeholder = rememberVectorPainter(Icons.Default.Android)
        )

        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.name,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(text = app.size, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RadioButton(
            selected = isSelected,
            onClick = { onClick(app) },
            colors = RadioButtonDefaults.colors(
                selectedColor = Color(0xFF008080),
                unselectedColor = Color.Gray
            )
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DocumentListScreen(
    searchQuery: String,
    filteredDocuments: List<DocumentInfo>,
    selectedDocuments: Set<Long>,
    totalGlobalSelectedCount: Int,
    totalGlobalSelectedSize: String,
    isLoadingDocuments: Boolean,
    onSelectClick: (DocumentInfo) -> Unit,
    onBack: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSendClick: () -> Unit,
    onRefresh: () -> Unit
) {
    val pullToRefreshState = rememberPullToRefreshState()

    Scaffold(
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 2.dp) {
                Column {
                    Row(modifier = Modifier.fillMaxWidth().padding(8.dp).statusBarsPadding(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onSurface) }
                        SearchTextField(
                            query = searchQuery,
                            onQueryChange = onSearchQueryChange,
                            placeholder = "Search documents",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (filteredDocuments.isEmpty() && !isLoadingDocuments) {
                        Box(modifier = Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                            Text(
                                text = "No documents found on this device.",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            SendButton(
                visible = totalGlobalSelectedCount > 0,
                count = totalGlobalSelectedCount,
                size = totalGlobalSelectedSize,
                onClick = onSendClick,
                containerColor = Color(0xFF008080)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        val listState = rememberLazyListState()
        
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .nestedScroll(pullToRefreshState.nestedScrollConnection)
        ) {
            if (isLoadingDocuments && filteredDocuments.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color(0xFF008080))
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .drawVerticalScrollbar(listState)
                ) {
                    items(
                        items = filteredDocuments,
                        key = { it.id },
                        contentType = { "document" }
                    ) { doc ->
                        DocumentListItem(
                            doc = doc,
                            isSelected = selectedDocuments.contains(doc.id),
                            onClick = onSelectClick
                        )
                    }
                }
            }

            if (pullToRefreshState.isRefreshing) {
                LaunchedEffect(true) {
                    onRefresh()
                }
            }

            LaunchedEffect(isLoadingDocuments) {
                if (isLoadingDocuments) pullToRefreshState.startRefresh()
                else pullToRefreshState.endRefresh()
            }

            PullToRefreshContainer(
                state = pullToRefreshState,
                modifier = Modifier.align(Alignment.TopCenter),
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = Color(0xFF008080)
            )
        }
    }
}

@Composable
private fun DocumentListItem(doc: DocumentInfo, isSelected: Boolean, onClick: (DocumentInfo) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick(doc) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val iconColor = when (doc.extension) {
            "pdf" -> Color(0xFFE53935)
            "doc", "docx" -> Color(0xFF1E88E5)
            "xls", "xlsx" -> Color(0xFF43A047)
            "ppt", "pptx" -> Color(0xFFFB8C00)
            else -> Color(0xFF757575)
        }

        val icon = when (doc.extension) {
            "pdf" -> Icons.Default.PictureAsPdf
            "xls", "xlsx" -> Icons.Default.TableChart
            "ppt", "pptx" -> Icons.Default.PresentToAll
            else -> Icons.Default.Description
        }

        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(iconColor.copy(alpha = 0.1f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = iconColor)
        }

        Spacer(modifier = Modifier.width(16.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = doc.name,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(text = "${doc.extension.uppercase()} • ${doc.size}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RadioButton(
            selected = isSelected,
            onClick = { onClick(doc) },
            colors = RadioButtonDefaults.colors(
                selectedColor = Color(0xFF008080),
                unselectedColor = Color.Gray
            )
        )
    }
}

@Composable
private fun ProfessionalHeader() {
    Box(modifier = Modifier.fillMaxWidth().height(200.dp).clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp)).background(Brush.verticalGradient(colors = listOf(Color(0xFF008080), Color(0xFF005F5F)))), contentAlignment = Alignment.Center) {
        Column(modifier = Modifier.statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(imageVector = Icons.Default.CloudUpload, contentDescription = null, tint = Color(0xFFFFFFFF), modifier = Modifier.size(48.dp))
            Spacer(modifier = Modifier.height(8.dp))
            Text(text = "Transfer Data Easily", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(text = "Fast, Secure & Local", fontSize = 14.sp, color = Color.White.copy(alpha = 0.8f))
        }
    }
}

@Composable
private fun CategoryGrid(onCategoryClick: (String) -> Unit, viewModel: MainViewModel) {
    val uiState by viewModel.uiState.collectAsState()
    val isDarkMode = com.example.filedrop.ui.theme.LocalIsDarkMode.current
    val haptic = LocalHapticFeedback.current

    val appsCategory = remember { Category("Apps", Icons.Default.Apps, Color(0xFFFFD54F)) }
    val otherCategories = remember {
        listOf(
            Category("Images", Icons.Default.Image, Color(0xFF4FC3F7)),
            Category("Videos", Icons.Default.Videocam, Color(0xFFFF8A65)),
            Category("Audio", Icons.Default.Audiotrack, Color(0xFF81C784)),
            Category("Documents", Icons.Default.Description, Color(0xFF9575CD))
        )
    }

    Column(modifier = Modifier.padding(24.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Categories",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )

            ThemeToggleButton(
                isDarkMode = isDarkMode,
                onToggle = { viewModel.toggleTheme() }
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            // Apps Category at the Top (Full Width)
            // Aspect ratio calculation:
            // Standard cards are 1.2f. For 2 columns + 16dp gap,
            // a single card width is ~ (FullWidth - 16)/2.
            // FullWidth card with same height needs ~ 2.5f aspect ratio.
            CategoryCard(
                category = appsCategory,
                modifier = Modifier.fillMaxWidth(),
                aspectRatio = 2.5f,
                onClick = { onCategoryClick(appsCategory.name) }
            )

            // Remaining Categories in 2-column grid
            for (i in otherCategories.indices step 2) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    CategoryCard(otherCategories[i], modifier = Modifier.weight(1f), onClick = { onCategoryClick(otherCategories[i].name) })
                    if (i + 1 < otherCategories.size) {
                        CategoryCard(otherCategories[i+1], modifier = Modifier.weight(1f), onClick = { onCategoryClick(otherCategories[i+1].name) })
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeToggleButton(isDarkMode: Boolean, onToggle: () -> Unit) {
    val haptic = LocalHapticFeedback.current

    IconButton(onClick = {
        onToggle()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }) {
        AnimatedContent(
            targetState = isDarkMode,
            transitionSpec = {
                // The new icon falls in from top (-fullHeight) to center (0)
                // The old icon falls out from center (0) to bottom (+fullHeight)
                (slideInVertically { height -> -height } + fadeIn(animationSpec = tween(300)))
                    .togetherWith(slideOutVertically { height -> height } + fadeOut(animationSpec = tween(300)))
            },
            label = "ThemeIconAnimation"
        ) { targetDarkMode ->
            Icon(
                painter = painterResource(
                    id = if (targetDarkMode) R.drawable.light_mode_24 else R.drawable.dark_mode_24
                ),
                contentDescription = "Toggle Theme",
                modifier = Modifier.size(24.dp),
                tint = if (isDarkMode) Color.White else Color.Black
            )
        }
    }
}

@Composable
private fun CategoryCard(category: Category, modifier: Modifier = Modifier, aspectRatio: Float = 1.2f, onClick: () -> Unit) {
    Card(
        modifier = modifier.aspectRatio(aspectRatio).clickable { onClick() },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Surface(modifier = Modifier.size(48.dp), shape = RoundedCornerShape(12.dp), color = category.color.copy(alpha = 0.2f)) {
                Icon(imageVector = category.icon, contentDescription = null, tint = category.color, modifier = Modifier.padding(12.dp))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = category.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun SendingModeDialog(
    pendingShare: PendingShare,
    securePin: String?,
    onTogglePin: () -> Unit,
    onModeSelected: (SendingMode, String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedMode by remember { mutableStateOf<SendingMode?>(null) }
    var zipName by remember { mutableStateOf("EliteDrop_Files.zip") }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Select Sending Mode", color = MaterialTheme.colorScheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Text("${pendingShare.uris.size} files selected", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)

                Spacer(modifier = Modifier.height(24.dp))

                // Security PIN Toggle Section
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Transfer PIN", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                Text(
                                    text = if (securePin != null) "PIN: $securePin" else "Protect your transfer with a PIN",
                                    color = if (securePin != null) Color(0xFF008080) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp
                                )
                            }
                            Switch(
                                checked = securePin != null,
                                onCheckedChange = { onTogglePin() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color(0xFF008080),
                                    checkedTrackColor = Color(0xFF008080).copy(alpha = 0.5f)
                                )
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Mode Selection
                Button(
                    onClick = { selectedMode = SendingMode.ZIP },
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = if (selectedMode == SendingMode.ZIP) BorderStroke(2.dp, Color(0xFF008080)) else null,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.FolderZip, contentDescription = null, tint = Color(0xFF008080))
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            val originalSize = formatSizeHelper(pendingShare.totalSizeBytes)
                            val estimatedSize = formatSizeHelper(pendingShare.estimatedZipSizeBytes)
                            
                            Text("Send as a compressed File", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(
                                text = if (pendingShare.totalSizeBytes > pendingShare.estimatedZipSizeBytes) {
                                    "Compressed from $originalSize to ~$estimatedSize"
                                } else {
                                    "Compressed download: $originalSize"
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        selectedMode = SendingMode.WEBSITE
                        onModeSelected(SendingMode.WEBSITE, null)
                    },
                    modifier = Modifier.fillMaxWidth().height(64.dp),
                    shape = RoundedCornerShape(16.dp),
                    border = if (selectedMode == SendingMode.WEBSITE) BorderStroke(2.dp, Color(0xFF008080)) else null,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Language, contentDescription = null, tint = Color(0xFF008080))
                        Spacer(modifier = Modifier.width(18.dp))
                        Column {
                            Text("Share via Browser Link", color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text("Total size: ${formatSizeHelper(pendingShare.totalSizeBytes)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
                        }
                    }
                }

                // ZIP Name Customization - Only visible when ZIP is selected
                AnimatedVisibility(visible = selectedMode == SendingMode.ZIP) {
                    Column(modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
                        Text("ZIP Filename", color = MaterialTheme.colorScheme.onSurface, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 4.dp, bottom = 4.dp))
                        TextField(
                            value = zipName,
                            onValueChange = { zipName = it },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = TextFieldDefaults.colors(
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                cursorColor = Color(0xFF008080)
                            ),
                            placeholder = { Text("Filename...", color = MaterialTheme.colorScheme.onSurfaceVariant) },
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(16.dp))

                        Button(
                            onClick = {
                                val finalName = if (zipName.isBlank()) "EliteDrop_Files.zip" else if (!zipName.endsWith(".zip")) "$zipName.zip" else zipName
                                onModeSelected(SendingMode.ZIP, finalName)
                            },
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF008080))
                        ) {
                            Text("Confirm & Start ZIP Transfer", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                TextButton(onClick = onDismiss) { Text("Cancel", color = Color(0xFFFF5252)) }
            }
        }
    }
}

@Composable
private fun SendButton(
    visible: Boolean,
    count: Int,
    size: String,
    onClick: () -> Unit,
    containerColor: Color = Color(0xFF008080),
    onClear: (() -> Unit)? = null
) {
    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .navigationBarsPadding(),
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onClear != null) {
                    IconButton(
                        onClick = onClear,
                        modifier = Modifier
                            .size(40.dp)
                            .background(MaterialTheme.colorScheme.surface, CircleShape)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Clear All", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                }

                Button(
                    onClick = onClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = containerColor)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null)
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("Send $count files", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                        Text(size, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Color.White.copy(alpha = 0.8f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectionReviewDialog(
    uiState: MainUiState,
    onDismiss: () -> Unit,
    onRemoveApp: (String) -> Unit,
    onRemoveVideo: (Long) -> Unit,
    onRemoveImage: (Long) -> Unit,
    onRemoveAudio: (Long) -> Unit,
    onRemoveDocument: (Long) -> Unit,
    onClearAll: () -> Unit,
    onSend: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.8f),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Review Selection", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface)
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // List
                val listState = rememberLazyListState()
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .drawVerticalScrollbar(listState),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Apps
                    if (uiState.selectedApps.isNotEmpty()) {
                        item { Text("Apps (${uiState.selectedApps.size})", color = Color(0xFF4CAF50), fontWeight = FontWeight.Bold, fontSize = 14.sp) }
                        items(uiState.installedApps.filter { uiState.selectedApps.contains(it.packageName) }) { app ->
                            ReviewItem(name = app.name, type = "App", onRemove = { onRemoveApp(app.packageName) })
                        }
                    }

                    // Videos
                    if (uiState.selectedVideos.isNotEmpty()) {
                        item { Text("Videos (${uiState.selectedVideos.size})", color = Color(0xFFFF9800), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
                        items(uiState.videoList.filter { uiState.selectedVideos.contains(it.id) }) { video ->
                            ReviewItem(name = video.name, type = "Video", onRemove = { onRemoveVideo(video.id) })
                        }
                    }

                    // Images
                    if (uiState.selectedImages.isNotEmpty()) {
                        item { Text("Photos (${uiState.selectedImages.size})", color = Color(0xFF2196F3), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
                        items(uiState.imageList.filter { uiState.selectedImages.contains(it.id) }) { image ->
                            ReviewItem(name = image.name, type = "Photo", onRemove = { onRemoveImage(image.id) })
                        }
                    }

                    // Audio
                    if (uiState.selectedAudio.isNotEmpty()) {
                        item { Text("Audio (${uiState.selectedAudio.size})", color = Color(0xFFE91E63), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
                        items(uiState.audioList.filter { uiState.selectedAudio.contains(it.id) }) { audio ->
                            ReviewItem(name = audio.name, type = "Audio", onRemove = { onRemoveAudio(audio.id) })
                        }
                    }

                    // Documents
                    if (uiState.selectedDocuments.isNotEmpty()) {
                        item { Text("Documents (${uiState.selectedDocuments.size})", color = Color(0xFF9C27B0), fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp)) }
                        items(uiState.documentList.filter { uiState.selectedDocuments.contains(it.id) }) { doc ->
                            ReviewItem(name = doc.name, type = "Document", onRemove = { onRemoveDocument(doc.id) })
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Footer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onClearAll,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFFF5252)),
                        border = BorderStroke(1.dp, Color(0xFFFF5252))
                    ) {
                        Text("Clear All")
                    }
                    Button(
                        onClick = onSend,
                        modifier = Modifier.weight(1.5f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF008080))
                    ) {
                        Text("Send Now")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewItem(name: String, type: String, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val icon = when(type) {
            "App" -> Icons.Default.Apps
            "Video" -> Icons.Default.Videocam
            "Photo" -> Icons.Default.Image
            "Document" -> Icons.Default.Description
            else -> Icons.Default.MusicNote
        }
        Icon(icon, contentDescription = null, tint = Color.Gray, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = name, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = type, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
        }
        IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
            Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Remove", tint = Color(0xFFFF5252).copy(alpha = 0.7f), modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun VideoPlayerScreen(video: VideoInfo, onBack: () -> Unit) {
    val context = LocalContext.current
    val exoPlayer = remember {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(video.uri))
            prepare()
            playWhenReady = true
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        IconButton(
            onClick = onBack,
            modifier = Modifier
                .statusBarsPadding()
                .padding(16.dp)
                .align(Alignment.TopStart)
                .background(Color.Black.copy(alpha = 0.5f), CircleShape)
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
        }
    }
}

private fun formatSizeHelper(bytes: Long): String = when {
    bytes <= 0          -> "0 B"
    bytes < 1_024       -> "$bytes B"
    bytes < 1_048_576   -> "%.1f KB".format(bytes / 1_024.0)
    bytes < 1_048_576 * 1024 -> "%.1f MB".format(bytes / (1_048_576.0))
    else                -> "%.2f GB".format(bytes / (1_048_576.0 * 1024))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchTextField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    leadingIcon: @Composable (() -> Unit)? = { Icon(Icons.Default.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
    trailingIcon: @Composable (() -> Unit)? = null
) {
    var textFieldValue by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }

    // Sync with external changes/resets
    LaunchedEffect(query) {
        if (query != textFieldValue.text) {
            textFieldValue = textFieldValue.copy(text = query, selection = TextRange(query.length))
        }
    }

    TextField(
        value = textFieldValue,
        onValueChange = {
            textFieldValue = it
            onQueryChange(it.text)
        },
        placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        modifier = modifier
            .height(50.dp)
            .clip(RoundedCornerShape(25.dp)),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = containerColor,
            unfocusedContainerColor = containerColor,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = MaterialTheme.colorScheme.onSurface,
            unfocusedTextColor = MaterialTheme.colorScheme.onSurface
        ),
        singleLine = true,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon
    )
}

private fun getPackageFromApkUri(uri: Uri, context: Context): String {
    return try {
        val path = if (uri.scheme == "content") {
            // For FileProvider URIs, we need the actual file path or use PackageManager differently
            // Simplification: if we stored the packageName in SharedItem it would be better.
            // But let's try to query it.
            val pm = context.packageManager
            val info = pm.getPackageArchiveInfo(uri.path ?: "", 0)
            info?.packageName ?: ""
        } else {
            val pm = context.packageManager
            val info = pm.getPackageArchiveInfo(uri.path ?: "", 0)
            info?.packageName ?: ""
        }
        path
    } catch (e: Exception) {
        ""
    }
}

private data class Category(
    val name: String,
    val icon: ImageVector,
    val color: Color
)
