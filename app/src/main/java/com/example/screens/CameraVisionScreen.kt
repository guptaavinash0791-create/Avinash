package com.example.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.components.MikasaAvatar
import com.example.services.CameraVisionService
import com.example.services.CameraVisionState
import com.example.types.AssistantStatus
import com.example.types.VoiceRuntimeState
import com.example.types.VoiceSessionState
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.StatusRose
import com.example.utils.MikasaLogger

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraVisionScreen(
    cameraState: CameraVisionState,
    assistantStatus: AssistantStatus,
    voiceRuntimeState: VoiceRuntimeState,
    animationsEnabled: Boolean,
    isSpeaking: Boolean,
    cameraVisionService: CameraVisionService,
    onBack: () -> Unit,
    onToggleCamera: (Boolean) -> Unit,
    onFlipLens: () -> Unit,
    onToggleLiveObserve: (Boolean) -> Unit,
    onCaptureAndAsk: (ImageCapture?, String) -> Unit,
    onAutoFrameCaptured: (ByteArray, Int, String) -> Unit,
    onVoiceAskQuestion: ((String) -> Unit) -> Unit,
    onSpeakResponse: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onRefreshCapability: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var questionText by remember {
        mutableStateOf(
            cameraState.pendingQuestion.ifBlank { "Is camera me kya dikh raha hai?" }
        )
    }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var boundProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var isPausedByLifecycle by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        onRefreshCapability()
        if (granted) {
            onToggleCamera(true)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onVoiceAskQuestion { spoken ->
                questionText = spoken
                onCaptureAndAsk(imageCapture, spoken)
            }
        }
    }

    LaunchedEffect(cameraState.pendingQuestion) {
        if (cameraState.pendingQuestion.isNotBlank()) {
            questionText = cameraState.pendingQuestion
            if (cameraState.hasCameraPermission && cameraState.isHardwareAvailable && !cameraState.isCameraActive) {
                onToggleCamera(true)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isPausedByLifecycle = false
                    onRefreshCapability()
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isPausedByLifecycle = true
                    runCatching { boundProvider?.unbindAll() }
                    imageCapture = null
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching { boundProvider?.unbindAll() }
            imageCapture = null
            cameraVisionService.releaseResources()
        }
    }

    LaunchedEffect(
        cameraState.isCameraActive,
        cameraState.isBackCamera,
        cameraState.liveObserveEnabled,
        cameraState.hasCameraPermission,
        cameraState.isHardwareAvailable,
        previewView,
        isPausedByLifecycle
    ) {
        val currentPreviewView = previewView ?: return@LaunchedEffect
        if (isPausedByLifecycle ||
            !cameraState.isCameraActive ||
            !cameraState.hasCameraPermission ||
            !cameraState.isHardwareAvailable
        ) {
            runCatching { boundProvider?.unbindAll() }
            imageCapture = null
            return@LaunchedEffect
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener(
            {
                runCatching {
                    val provider = providerFuture.get()
                    boundProvider = provider
                    provider.unbindAll()

                    val selector = if (cameraState.isBackCamera) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    }

                    val preview = Preview.Builder().build().apply {
                        setSurfaceProvider(currentPreviewView.surfaceProvider)
                    }
                    val captureUseCase = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .build()

                    if (cameraState.liveObserveEnabled) {
                        val analyzerExecutor = cameraVisionService.getOrCreateExecutor()
                        val analysisUseCase = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                        analysisUseCase.setAnalyzer(analyzerExecutor) { proxy ->
                            try {
                                if (cameraVisionService.throttler.tryBeginAnalysis(ignoreThrottle = false)) {
                                    val bytes = CameraVisionService.extractJpegBytesFromProxy(proxy)
                                    val rotation = proxy.imageInfo.rotationDegrees
                                    if (bytes.isNotEmpty()) {
                                        onAutoFrameCaptured(bytes, rotation, questionText)
                                    } else {
                                        cameraVisionService.throttler.finishAnalysis()
                                    }
                                }
                            } catch (t: Throwable) {
                                MikasaLogger.e("CameraVisionScreen", "Live analysis frame error", t)
                                cameraVisionService.throttler.finishAnalysis()
                            } finally {
                                proxy.close()
                            }
                        }
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            captureUseCase,
                            analysisUseCase
                        )
                    } else {
                        provider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            captureUseCase
                        )
                    }
                    imageCapture = captureUseCase
                }.onFailure { err ->
                    MikasaLogger.e("CameraVisionScreen", "CameraX bindToLifecycle failed", err)
                    imageCapture = null
                    cameraVisionService.recordCameraBindError(err)
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        MikasaAvatar(
                            status = assistantStatus,
                            size = 34.dp,
                            animationsEnabled = animationsEnabled,
                            wakeMicState = voiceRuntimeState.wakeMicState,
                            isCameraActive = cameraState.isCameraActive,
                            hasError = cameraState.error != null
                        )
                        Column {
                            Text(
                                text = stringResource(id = R.string.camera_vision_title),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = when {
                                    cameraState.isAnalyzing -> "Analyzing scene…"
                                    cameraState.liveObserveEnabled && cameraState.isCameraActive -> "Live Observe Active (Throttled)"
                                    cameraState.isCameraActive -> "Camera Preview Active"
                                    else -> "Camera Idle"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("camera_vision_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(id = R.string.cd_back)
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onFlipLens,
                        enabled = cameraState.isCameraActive,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("camera_flip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Cameraswitch,
                            contentDescription = stringResource(id = R.string.cd_flip_camera)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Camera Preview Surface
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    width = 1.5.dp,
                    color = if (cameraState.isCameraActive) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
                    .height(270.dp)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (cameraState.isHardwareAvailable && cameraState.hasCameraPermission && cameraState.isCameraActive) {
                        AndroidView(
                            factory = { ctx ->
                                PreviewView(ctx).apply {
                                    scaleType = PreviewView.ScaleType.FILL_CENTER
                                }.also { previewView = it }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(22.dp))
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(20.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = if (cameraState.isHardwareAvailable) Icons.Rounded.CameraAlt else Icons.Rounded.VideocamOff,
                                contentDescription = stringResource(id = R.string.cd_camera_preview),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = when {
                                    !cameraState.isHardwareAvailable ->
                                        "Is device par camera hardware available nahi hai."
                                    !cameraState.hasCameraPermission ->
                                        "Live camera preview ke liye Camera permission allow karo."
                                    else ->
                                        "Start Camera tap karke preview shuru karo."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (cameraState.isHardwareAvailable && !cameraState.hasCameraPermission) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("camera_grant_permission_button")
                                    ) {
                                        Text("Allow Camera")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                        data = Uri.fromParts("package", context.packageName, null)
                                                    }
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("camera_open_settings_button")
                                    ) {
                                        Text("Open Settings")
                                    }
                                }
                            }
                        }
                    }

                    // Top-right status pill inside preview card
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            cameraState.isAnalyzing -> StatusAmber
                                            cameraState.isCameraActive -> StatusEmerald
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                            )
                            Text(
                                text = if (cameraState.isBackCamera) "Rear" else "Front",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Primary Camera Controls Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        if (!cameraState.hasCameraPermission) {
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        } else {
                            onToggleCamera(!cameraState.isCameraActive)
                        }
                    },
                    enabled = cameraState.isHardwareAvailable,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("camera_toggle_button")
                ) {
                    Icon(
                        imageVector = if (cameraState.isCameraActive) Icons.Rounded.VideocamOff else Icons.Rounded.Videocam,
                        contentDescription = stringResource(id = R.string.cd_toggle_camera),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (cameraState.isCameraActive) "Stop Camera" else "Start Camera")
                }

                Button(
                    onClick = { onCaptureAndAsk(imageCapture, questionText) },
                    enabled = cameraState.isCameraActive && imageCapture != null && !cameraState.isAnalyzing,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .minimumInteractiveComponentSize()
                        .testTag("camera_capture_ask_button")
                ) {
                    if (cameraState.isAnalyzing) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = stringResource(id = R.string.cd_capture_and_ask),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (cameraState.isAnalyzing) "Looking…" else "Capture & Ask")
                }
            }

            // Live Observe Toggle Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Live Observe Mode",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Throttled frame check every ~2.5s (1 active Gemini call at a time)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = cameraState.liveObserveEnabled,
                        onCheckedChange = onToggleLiveObserve,
                        enabled = cameraState.isCameraActive,
                        modifier = Modifier.testTag("camera_live_observe_switch")
                    )
                }
            }

            // Question Input & Voice Mic Row
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 680.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val prompts = listOf(
                            "What do you see?" to "What do you see?",
                            "Read text" to "Is image me likha hua text clearly padh ke batao.",
                            "Explain this" to "Is scene ya object ko simple Hinglish me samjhao.",
                            "Solve / Help" to "Is page ya screen ke sawaal ko solve karne me madad karo."
                        )
                        prompts.forEach { (label, fullPrompt) ->
                            AssistChip(
                                onClick = { questionText = fullPrompt },
                                label = { Text(label) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = questionText,
                            onValueChange = { questionText = it },
                            label = { Text("Ask Mikasa about this camera view") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("camera_question_input")
                        )

                        IconButton(
                            onClick = {
                                val hasMic = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasMic) {
                                    onVoiceAskQuestion { spoken ->
                                        questionText = spoken
                                        onCaptureAndAsk(imageCapture, spoken)
                                    }
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .testTag("camera_mic_button")
                        ) {
                            Icon(
                                imageVector = if (voiceRuntimeState.sessionState == VoiceSessionState.LISTENING) {
                                    Icons.Rounded.Stop
                                } else {
                                    Icons.Rounded.Mic
                                },
                                contentDescription = "Ask with voice",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Honest Error Card
            if (cameraState.error != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StatusRose.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, StatusRose.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .testTag("camera_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = StatusRose
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = cameraState.error.category.displayName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = StatusRose
                            )
                            Text(
                                text = cameraState.error.userMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = onRefreshCapability) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh camera status")
                        }
                    }
                }
            }

            // Mikasa Vision Observation Card
            if (cameraState.lastResponse.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 680.dp)
                        .testTag("camera_vision_response_card")
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Mikasa Observation",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            if (cameraState.lastFrameDimensions.isNotBlank()) {
                                Text(
                                    text = cameraState.lastFrameDimensions,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Text(
                            text = cameraState.lastResponse,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    if (isSpeaking) onStopSpeaking() else onSpeakResponse(cameraState.lastResponse)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("camera_tts_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isSpeaking) "Stop Voice" else "Speak Reply")
                            }
                        }
                    }
                }
            }
        }
    }
}
