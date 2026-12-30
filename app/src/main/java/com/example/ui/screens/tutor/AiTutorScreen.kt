package com.example.ui.screens.tutor

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.BuildConfig
import com.example.MindForgeSubjects
import com.example.R
import com.example.data.ai.AppCheckProviderInstaller
import com.example.data.ai.AppCheckStatus
import com.example.data.ai.appCheckStatus
import com.example.data.ai.debugAppCheckFingerprint
import com.example.data.ai.refreshAppCheckToken
import com.example.data.export.DocumentExporter
import com.example.data.local.ExplanationLevel
import com.example.data.local.TutorMessage
import com.example.data.tutor.TutorAttachment
import com.example.data.tutor.TutorAttachmentKind
import com.example.data.tutor.TutorAttachmentManager
import com.example.data.tutor.decodeTutorAttachments
import com.example.ui.components.ErrorBanner
import com.example.ui.components.FormattedStudyText
import com.example.ui.components.SubjectTag
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.MindForgeTokens
import com.example.ui.theme.NeuralViolet
import com.example.ui.viewmodel.TutorViewModel
import kotlinx.coroutines.delay
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val SUPPORTED_DOCUMENT_MIMES = arrayOf(
    "application/pdf",
    "text/plain",
    "text/markdown",
    "text/csv",
    "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    "image/*",
)

private fun quickPromptsForSubject(subject: String): List<String> = when (subject.lowercase()) {
    "physics" -> listOf(
        "Derive the kinematic equation v² = u² + 2as step by step",
        "Explain Newton's 2nd Law with a worked inclined-plane problem",
        "Compare kinetic energy and momentum using clear examples",
    )
    "mathematics", "math" -> listOf(
        "Solve 2x² - 5x - 3 = 0 using the quadratic formula",
        "Give the intuition behind eigenvalues and eigenvectors",
        "Integrate ∫ x·eˣ dx step by step using integration by parts",
    )
    "chemistry" -> listOf(
        "Break down Le Chatelier's principle with an equilibrium example",
        "Balance Fe + O₂ → Fe₂O₃ and explain the oxidation states",
        "Calculate the pH of a 0.01 M HCl solution step by step",
    )
    "computer science" -> listOf(
        "Compare O(n log n) vs O(n²) sorting with practical examples",
        "Explain dynamic programming using Fibonacci memoization",
        "Walk through Dijkstra's shortest path algorithm intuitively",
    )
    else -> listOf(
        "Summarize the core principles of $subject with a concrete example",
        "Walk me through a practice problem in $subject step by step",
        "Explain the most common misconception in $subject",
    )
}

@Composable
fun AiTutorScreen(
    viewModel: TutorViewModel,
    isOnline: Boolean,
    hapticsEnabled: Boolean,
    firebaseDiagnostic: String? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val acStatus by appCheckStatus.collectAsStateWithLifecycle()
    val pendingAttachments = uiState.activePendingAttachments
    val showStreaming = uiState.isStreamingForCurrentSubject

    var showClearDialog by remember { mutableStateOf(false) }
    var debugTokenCopied by remember { mutableStateOf(false) }
    // Persist camera capture targets across Activity recreation on low/mid-RAM phones.
    var pendingCameraUriString by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingCameraFilePath by rememberSaveable { mutableStateOf<String?>(null) }
    var retakeAttachmentId by rememberSaveable { mutableStateOf<String?>(null) }

    val listState = rememberLazyListState()
    val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.tryPersistReadPermission(uris)
            viewModel.addAttachmentsFromUris(uris, fromCamera = false)
        }
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(
            maxItems = TutorAttachmentManager.MAX_ATTACHMENTS_PER_MESSAGE,
        ),
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addAttachmentsFromUris(uris, fromCamera = false)
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture(),
    ) { success ->
        val uri = pendingCameraUriString?.let(Uri::parse)
        val file = pendingCameraFilePath?.let(::File)
        val replaceId = retakeAttachmentId
        pendingCameraUriString = null
        pendingCameraFilePath = null
        retakeAttachmentId = null
        if (success && uri != null) {
            viewModel.importCameraCapture(uri = uri, tempFile = file, replaceAttachmentId = replaceId)
        } else {
            viewModel.discardTempCameraFile(file)
        }
    }

    fun launchCamera(replaceId: String? = null) {
        val target = viewModel.createCameraCaptureUri() ?: return
        pendingCameraUriString = target.first.toString()
        pendingCameraFilePath = target.second.absolutePath
        retakeAttachmentId = replaceId
        cameraLauncher.launch(target.first)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            launchCamera(retakeAttachmentId)
        } else {
            retakeAttachmentId = null
            Toast.makeText(
                context,
                "Camera permission is needed to photograph problems. You can still attach photos from your gallery.",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    fun requestCameraOrLaunch(replaceId: String? = null) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            launchCamera(replaceId)
        } else {
            retakeAttachmentId = replaceId
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(debugTokenCopied) {
        if (debugTokenCopied) {
            delay(2500)
            debugTokenCopied = false
        }
    }

    LaunchedEffect(messages.size, showStreaming, uiState.subject) {
        val totalItems = messages.size + if (showStreaming) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    val quickPrompts = remember(uiState.subject) { quickPromptsForSubject(uiState.subject) }
    val canSend = (uiState.draftText.isNotBlank() || pendingAttachments.isNotEmpty()) &&
        !uiState.isProcessingAttachment &&
        !uiState.isResponding

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .testTag("ai_tutor_screen"),
    ) {
        // Compact Header + Level & Scrollable Subject Selectors
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(ElectricBlue, NeuralViolet))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(17.dp),
                        )
                    }
                    Column {
                        Text(
                            text = "Aevyra AI Tutor",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${uiState.subject} • ${uiState.level.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (messages.isNotEmpty()) {
                    IconButton(
                        onClick = { showClearDialog = true },
                        modifier = Modifier.testTag("tutor_clear_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteSweep,
                            contentDescription = "Clear ${uiState.subject} chat history",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (firebaseDiagnostic != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Rounded.ErrorOutline,
                            contentDescription = "Firebase configuration error",
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = firebaseDiagnostic,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            } else if (!isOnline) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MindForgeTokens.colors.warningContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = MindForgeTokens.colors.warning,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "Offline — previous messages stay readable locally.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MindForgeTokens.colors.warning,
                        )
                    }
                }
            }

            // Explanation Level Selector
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(ExplanationLevel.entries) { lvl ->
                    FilterChip(
                        selected = uiState.level == lvl,
                        onClick = { viewModel.setLevel(lvl) },
                        label = { Text(lvl.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                }
            }

            // Horizontally scrollable Subject Selector (strictly isolated histories per subject)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.testTag("tutor_subject_chips"),
            ) {
                items(MindForgeSubjects.all) { subj ->
                    FilterChip(
                        selected = uiState.subject == subj,
                        onClick = { viewModel.setSubject(subj) },
                        label = { Text(subj, maxLines = 1) },
                    )
                }
            }

            if (BuildConfig.DEBUG) {
                val fingerprint = remember(acStatus, debugTokenCopied) { debugAppCheckFingerprint(context) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    OutlinedButton(
                        onClick = {
                            val token = AppCheckProviderInstaller.currentDebugToken(context)
                            if (token != null) {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText("App Check Debug Token", token))
                                debugTokenCopied = true
                                Toast.makeText(
                                    context,
                                    "App Check debug token copied! Register it in Firebase Console → App Check → Manage debug tokens.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    "Firebase is not initialized yet. Check google-services.json and restart.",
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tutor_copy_debug_token_button"),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Icon(
                            imageVector = if (debugTokenCopied) Icons.Rounded.Check else Icons.Outlined.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (debugTokenCopied) "Debug Token Copied" else "Copy App Check Debug Token",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        val statusText = when (val st = acStatus) {
                            AppCheckStatus.Initializing -> "App Check (Debug • ${fingerprint ?: "…"}): verifying…"
                            is AppCheckStatus.Ready -> "App Check (${st.provider} • ${fingerprint ?: "—"}): token ready ✓"
                            is AppCheckStatus.Failed -> "App Check (${st.provider} • ${fingerprint ?: "—"}): failed — register token"
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            color = when (acStatus) {
                                is AppCheckStatus.Ready -> CyanSpark
                                is AppCheckStatus.Failed -> MaterialTheme.colorScheme.error
                                AppCheckStatus.Initializing -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = { refreshAppCheckToken(context, forceRefresh = true) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("tutor_verify_appcheck_button"),
                        ) {
                            Text("Verify", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        if (uiState.error != null) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                ErrorBanner(
                    message = uiState.error!!,
                    onDismiss = viewModel::dismissError,
                )
                if (uiState.lastFailedQuestion != null) {
                    TextButton(
                        onClick = viewModel::retryLastFailed,
                        modifier = Modifier
                            .align(Alignment.End)
                            .testTag("tutor_retry_button"),
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Retry failed request")
                    }
                }
            }
        }

        // Conversation Area — isolated per active subject
        if (messages.isEmpty() && !showStreaming) {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item {
                    val previewPainter = if (LocalInspectionMode.current) {
                        painterResource(R.drawable.img_tutor_orb)
                    } else null
                    AsyncImage(
                        model = R.drawable.img_tutor_orb,
                        contentDescription = "AI Tutor visual",
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(156.dp)
                            .aspectRatio(4f / 3f)
                            .clip(RoundedCornerShape(20.dp)),
                    )
                }
                item {
                    Text(
                        text = "${uiState.subject} Tutor",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Ask a question, attach PDFs, notes, or DOCX files, or snap a photo of a textbook problem.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                items(quickPrompts) { prompt ->
                    Surface(
                        onClick = { viewModel.sendQuestion(prompt) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(1.dp, MindForgeTokens.colors.cardBorder.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                        )
                    }
                }
            }
        } else {
            val lastModelId = messages.lastOrNull { it.role != "user" }?.id
            val lastMsgId = messages.lastOrNull()?.id
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isTrailingUnansweredUser = msg.role == "user" && msg.id == lastMsgId && !uiState.isResponding
                    ChatBubble(
                        message = msg,
                        timestamp = timeFmt.format(Date(msg.createdAt)),
                        canRegenerate = msg.role != "user" && !uiState.isResponding && msg.id == lastModelId,
                        canRetryUser = isTrailingUnansweredUser,
                        onCopy = {
                            if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            DocumentExporter.copyToClipboard(context, "Aevyra AI Tutor", msg.content)
                        },
                        onShare = {
                            DocumentExporter.shareText(context, "Aevyra Tutor • ${msg.subject}", msg.content)
                        },
                        onRegenerate = { viewModel.regenerateLastResponse(msg) },
                        onRetryUser = { viewModel.retryUnansweredUserMessage(msg) },
                    )
                }
                if (showStreaming) {
                    item(key = "streaming_bubble") {
                        StreamingBubble(text = uiState.streamingReply)
                    }
                }
            }
        }

        // Composer Bar with Pending Attachment Previews + File / Gallery / Camera Controls
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, MindForgeTokens.colors.cardBorder.copy(alpha = 0.5f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (uiState.attachmentError != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = uiState.attachmentError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = viewModel::clearAttachmentError,
                                modifier = Modifier.testTag("tutor_dismiss_attachment_error"),
                            ) {
                                Icon(
                                    Icons.Outlined.Close,
                                    contentDescription = "Dismiss attachment error",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }

                if (uiState.isProcessingAttachment) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Preparing attachment locally (not uploaded until you tap Send)…",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (pendingAttachments.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tutor_pending_attachments"),
                    ) {
                        items(pendingAttachments, key = { it.id }) { att ->
                            PendingAttachmentChip(
                                attachment = att,
                                onRemove = { viewModel.removePendingAttachment(att.id) },
                                onRetake = if (att.fromCamera) {
                                    { requestCameraOrLaunch(replaceId = att.id) }
                                } else null,
                            )
                        }
                    }
                }

                // Compact media / file toolbar (48.dp touch targets, zero broad storage permissions)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    TextButton(
                        onClick = { filePickerLauncher.launch(SUPPORTED_DOCUMENT_MIMES) },
                        enabled = !uiState.isProcessingAttachment &&
                            pendingAttachments.size < TutorAttachmentManager.MAX_ATTACHMENTS_PER_MESSAGE,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tutor_attach_file_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AttachFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("File", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    TextButton(
                        onClick = {
                            galleryPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !uiState.isProcessingAttachment &&
                            pendingAttachments.size < TutorAttachmentManager.MAX_ATTACHMENTS_PER_MESSAGE,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tutor_gallery_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Photos", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    TextButton(
                        onClick = { requestCameraOrLaunch() },
                        enabled = !uiState.isProcessingAttachment &&
                            pendingAttachments.size < TutorAttachmentManager.MAX_ATTACHMENTS_PER_MESSAGE,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("tutor_camera_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CameraAlt,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Camera", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                    Spacer(Modifier.weight(1f))
                    if (pendingAttachments.isNotEmpty()) {
                        Text(
                            text = "${pendingAttachments.size}/${TutorAttachmentManager.MAX_ATTACHMENTS_PER_MESSAGE}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(end = 6.dp),
                        )
                    }
                }

                // Message Input & Send / Stop
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    OutlinedTextField(
                        value = uiState.draftText,
                        onValueChange = viewModel::updateDraft,
                        placeholder = {
                            Text(
                                text = if (pendingAttachments.isNotEmpty()) {
                                    "Ask about your attachment…"
                                } else {
                                    "Ask a question or paste a formula…"
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        maxLines = 4,
                        shape = RoundedCornerShape(18.dp),
                        trailingIcon = {
                            if (uiState.draftText.isNotEmpty()) {
                                IconButton(onClick = viewModel::clearDraft) {
                                    Icon(Icons.Outlined.Clear, contentDescription = "Clear draft", modifier = Modifier.size(18.dp))
                                }
                            } else {
                                IconButton(onClick = {
                                    val pasted = DocumentExporter.readFromClipboard(context)
                                    if (pasted != null) viewModel.updateDraft(pasted)
                                }) {
                                    Icon(Icons.Outlined.ContentPaste, contentDescription = "Paste from clipboard", modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("tutor_question_input"),
                    )
                    if (uiState.isResponding) {
                        IconButton(
                            onClick = viewModel::cancelResponse,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.errorContainer)
                                .testTag("tutor_stop_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop generating",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                if (canSend) {
                                    if (hapticsEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    viewModel.sendQuestion(uiState.draftText)
                                }
                            },
                            enabled = canSend,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (canSend) Brush.linearGradient(listOf(ElectricBlue, NeuralViolet))
                                    else Brush.linearGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                            MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                        )
                                    )
                                )
                                .testTag("tutor_send_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send question",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear ${uiState.subject} history?") },
            text = {
                Text("This deletes only your saved ${uiState.subject} messages and attached files. Other subjects remain untouched.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearConversation()
                        showClearDialog = false
                    }
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun PendingAttachmentChip(
    attachment: TutorAttachment,
    onRemove: () -> Unit,
    onRetake: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MindForgeTokens.colors.cardBorder.copy(alpha = 0.8f)),
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (attachment.kind == TutorAttachmentKind.IMAGE) {
                val fallbackPainter = rememberVectorPainter(Icons.Outlined.BrokenImage)
                AsyncImage(
                    model = remember(attachment.localFilePath) {
                        ImageRequest.Builder(context)
                            .data(File(attachment.localFilePath))
                            .size(160)
                            .crossfade(true)
                            .build()
                    },
                    contentDescription = attachment.displayName,
                    error = fallbackPainter,
                    fallback = fallbackPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
            } else {
                val (icon, tint) = when (attachment.kind) {
                    TutorAttachmentKind.PDF -> Icons.Outlined.PictureAsPdf to Color(0xFFEF5350)
                    TutorAttachmentKind.DOCX -> Icons.AutoMirrored.Outlined.Article to ElectricBlue
                    TutorAttachmentKind.TEXT -> Icons.Outlined.Description to CyanSpark
                    TutorAttachmentKind.IMAGE -> Icons.Outlined.PhotoLibrary to CyanSpark
                }
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
                }
            }
            Column(modifier = Modifier.widthIn(max = 140.dp)) {
                Text(
                    text = attachment.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = attachment.badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onRetake != null) {
                IconButton(
                    onClick = onRetake,
                    modifier = Modifier.testTag("tutor_retake_camera_button"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CameraAlt,
                        contentDescription = "Retake photo",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.testTag("tutor_remove_attachment_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Remove ${attachment.displayName}",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: TutorMessage,
    timestamp: String,
    canRegenerate: Boolean,
    canRetryUser: Boolean,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onRegenerate: () -> Unit,
    onRetryUser: () -> Unit,
) {
    val context = LocalContext.current
    val isUser = message.role == "user"
    val attachments = remember(message.attachmentsJson) { decodeTutorAttachments(message.attachmentsJson) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 340.dp),
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (isUser) 18.dp else 4.dp,
                bottomEnd = if (isUser) 4.dp else 18.dp,
            ),
            color = if (isUser) ElectricBlue else MaterialTheme.colorScheme.surfaceContainerHigh,
            border = if (isUser) null else BorderStroke(1.dp, MindForgeTokens.colors.cardBorder.copy(alpha = 0.65f)),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (!isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SubjectTag(
                            label = "${message.subject} • ${message.level}",
                            accent = CyanSpark,
                        )
                        Text(
                            text = timestamp,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FormattedStudyText(markdown = message.content)
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        item {
                            TextButton(
                                onClick = onCopy,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("tutor_copy_button"),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Copy", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        item {
                            TextButton(
                                onClick = onShare,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("tutor_share_button"),
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(4.dp))
                                Text("Share", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (canRegenerate) {
                            item {
                                TextButton(
                                    onClick = onRegenerate,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.testTag("tutor_regenerate_button"),
                                ) {
                                    Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("Regenerate", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                } else {
                    if (attachments.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            attachments.forEach { att ->
                                val file = remember(att.localFilePath) { File(att.localFilePath) }
                                if (att.kind == TutorAttachmentKind.IMAGE && file.exists()) {
                                    AsyncImage(
                                        model = remember(att.localFilePath) {
                                            ImageRequest.Builder(context)
                                                .data(file)
                                                .size(480)
                                                .crossfade(true)
                                                .build()
                                        },
                                        contentDescription = att.displayName,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 180.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = Color.White.copy(alpha = 0.16f),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Icon(
                                                imageVector = when (att.kind) {
                                                    TutorAttachmentKind.PDF -> Icons.Outlined.PictureAsPdf
                                                    TutorAttachmentKind.DOCX -> Icons.AutoMirrored.Outlined.Article
                                                    TutorAttachmentKind.TEXT -> Icons.Outlined.Description
                                                    TutorAttachmentKind.IMAGE -> Icons.Outlined.PhotoLibrary
                                                },
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Column {
                                                Text(
                                                    text = att.displayName,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = att.badgeText,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = Color.White.copy(alpha = 0.78f),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    SelectionContainer {
                        Text(
                            text = message.content,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White,
                        )
                    }
                    Text(
                        text = timestamp,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.align(Alignment.End),
                    )
                }
            }
        }
        if (canRetryUser) {
            TextButton(
                onClick = onRetryUser,
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.testTag("tutor_retry_user_msg"),
            ) {
                Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.size(4.dp))
                Text("Retry", style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun StreamingBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 340.dp),
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, CyanSpark.copy(alpha = 0.5f)),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = if (text.isEmpty()) "Thinking step by step…" else "Streaming reply…",
                        style = MaterialTheme.typography.labelSmall,
                        color = CyanSpark,
                    )
                }
                if (text.isNotEmpty()) {
                    FormattedStudyText(markdown = text)
                }
            }
        }
    }
}
