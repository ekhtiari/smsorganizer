package com.ekhtiari.smsorganizer.ui.conversation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Done
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButtonShapes
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ekhtiari.smsorganizer.R
import com.ekhtiari.smsorganizer.domain.MessageCategory
import com.ekhtiari.smsorganizer.domain.SimInfo
import com.ekhtiari.smsorganizer.domain.SmsMessage
import com.ekhtiari.smsorganizer.ui.DeleteSnackbarEffect
import com.ekhtiari.smsorganizer.ui.components.AvatarCircle
import com.ekhtiari.smsorganizer.ui.components.CopyCodeChip
import com.ekhtiari.smsorganizer.ui.components.ExpressiveDialogIcon
import com.ekhtiari.smsorganizer.ui.components.LoadingState
import com.ekhtiari.smsorganizer.ui.components.ScheduleDialog
import com.ekhtiari.smsorganizer.ui.components.filledFieldColors
import com.ekhtiari.smsorganizer.ui.components.formatMessageTime
import com.ekhtiari.smsorganizer.ui.components.rememberUiHaptics
import com.ekhtiari.smsorganizer.ui.theme.LocalReducedMotion
import com.ekhtiari.smsorganizer.ui.theme.SoftMotion
import com.ekhtiari.smsorganizer.ui.theme.sharedWith
import com.ekhtiari.smsorganizer.ui.theme.withMessageFont

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConversationScreen(
    viewModel: ConversationViewModel,
    threadId: Long,
    address: String,
    onBack: () -> Unit,
    onRequestDefaultSms: () -> Unit,
    sharedScope: AnimatedVisibilityScope? = null,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showScheduleDialog by remember { mutableStateOf(false) }
    var actionMessage by remember { mutableStateOf<SmsMessage?>(null) }
    var reminderMessage by remember { mutableStateOf<SmsMessage?>(null) }

    LaunchedEffect(threadId, address) {
        viewModel.load(threadId, address)
    }

    if (ui.confirmDeleteMessageId != null) {
        AlertDialog(
            onDismissRequest = viewModel::cancelDeleteMessage,
            icon = {
                ExpressiveDialogIcon(
                    icon = Icons.Outlined.Delete,
                    container = MaterialTheme.colorScheme.errorContainer,
                    content = MaterialTheme.colorScheme.onErrorContainer,
                )
            },
            title = {
                Text(
                    stringResource(R.string.delete_message),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                )
            },
            text = { Text(stringResource(R.string.delete_message_confirm)) },
            shape = MaterialTheme.shapes.extraExtraLarge,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            confirmButton = {
                Button(
                    onClick = viewModel::confirmDeleteMessage,
                    shapes = ButtonDefaults.shapes(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelDeleteMessage) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    if (showScheduleDialog) {
        ScheduleDialog(
            title = stringResource(R.string.schedule_message),
            onDismiss = { showScheduleDialog = false },
            onConfirm = { sendAt ->
                showScheduleDialog = false
                viewModel.scheduleDraft(sendAt)
                Toast.makeText(context, R.string.message_scheduled, Toast.LENGTH_SHORT).show()
            },
        )
    }

    actionMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { actionMessage = null },
            title = { Text(stringResource(R.string.message_options)) },
            text = {
                Column {
                    TextButton(
                        onClick = {
                            val clipboard =
                                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Message", message.body))
                            Toast.makeText(context, R.string.message_copied, Toast.LENGTH_SHORT).show()
                            actionMessage = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.copy_text))
                    }
                    TextButton(
                        onClick = {
                            reminderMessage = message
                            actionMessage = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.set_reminder))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { actionMessage = null }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    reminderMessage?.let { message ->
        ScheduleDialog(
            title = stringResource(R.string.remind_me),
            onDismiss = { reminderMessage = null },
            onConfirm = { remindAt ->
                reminderMessage = null
                viewModel.addReminder(message, remindAt)
                Toast.makeText(context, R.string.reminder_set, Toast.LENGTH_SHORT).show()
            },
        )
    }

    ConversationContent(
        ui = ui,
        messages = if (ui.loading) emptyList() else messages,
        onBack = onBack,
        onDraftChange = viewModel::updateDraft,
        onSelectSim = viewModel::selectSim,
        onSend = viewModel::send,
        onDelete = viewModel::requestDeleteMessage,
        onUndoDelete = viewModel::undoDelete,
        onDismissDeleteNotice = viewModel::dismissDeleteNotice,
        onRequestDefaultSms = onRequestDefaultSms,
        onCopyOtp = { code ->
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("OTP", code))
            Toast.makeText(context, R.string.otp_copied, Toast.LENGTH_SHORT).show()
        },
        onLongPressMessage = { actionMessage = it },
        onScheduleClick = { showScheduleDialog = true },
        onMarkUnread = {
            viewModel.markUnread()
            onBack()
        },
        onArchive = { viewModel.archive(onBack) },
        onToggleBlocked = viewModel::toggleBlocked,
        sharedScope = sharedScope,
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ConversationContent(
    ui: ConversationUiState,
    messages: List<SmsMessage>,
    onBack: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSelectSim: (Int) -> Unit,
    onSend: () -> Unit,
    onDelete: (Long) -> Unit,
    onUndoDelete: () -> Unit = {},
    onDismissDeleteNotice: (Long) -> Unit = {},
    onRequestDefaultSms: () -> Unit = {},
    onCopyOtp: (String) -> Unit,
    onLongPressMessage: (SmsMessage) -> Unit = {},
    onScheduleClick: () -> Unit = {},
    onMarkUnread: () -> Unit = {},
    onArchive: () -> Unit = {},
    onToggleBlocked: () -> Unit = {},
    sharedScope: AnimatedVisibilityScope? = null,
) {
    val listState = rememberLazyListState()
    val haptics = rememberUiHaptics()
    val reduce = LocalReducedMotion.current
    val title = ui.displayName.ifBlank { ui.address }
    val snackbarHostState = remember { SnackbarHostState() }
    var menuExpanded by remember { mutableStateOf(false) }
    DeleteSnackbarEffect(
        notice = ui.deleteNotice,
        snackbarHostState = snackbarHostState,
        onUndo = onUndoDelete,
        onRequestDefaultSms = onRequestDefaultSms,
        onDismiss = onDismissDeleteNotice,
    )

    LaunchedEffect(messages.size, ui.loading) {
        if (!ui.loading && messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarCircle(
                            name = title.ifBlank { "?" },
                            size = 44.dp,
                            modifier = Modifier.sharedWith("avatar-${ui.threadId}", sharedScope),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLargeEmphasized.withMessageFont().copy(
                                    textDirection = TextDirection.Content,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.sharedWith(
                                    "title-${ui.threadId}",
                                    sharedScope,
                                    bounds = true,
                                ),
                            )
                            if (ui.address.isNotBlank() && ui.displayName != ui.address) {
                                Text(
                                    text = ui.address,
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        textDirection = TextDirection.Ltr,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        if (ui.blocked) {
                            Text(
                                text = stringResource(R.string.blocked),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        shapes = IconButtonShapes(
                            shape = CircleShape,
                            pressedShape = MaterialTheme.shapes.small,
                        ),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more))
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.mark_as_unread)) },
                            onClick = {
                                menuExpanded = false
                                onMarkUnread()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.archive)) },
                            onClick = {
                                menuExpanded = false
                                onArchive()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (ui.blocked) R.string.unblock_sender
                                        else R.string.block_sender,
                                    ),
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onToggleBlocked()
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                ),
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                // Scaffold padding already includes the nav bar. Consuming it lets the
                // IME inset replace that padding instead of stacking a gap above the keyboard.
                // With the keyboard closed, navigationBars still pads the composer.
                .consumeWindowInsets(padding)
                .windowInsetsPadding(WindowInsets.ime.union(WindowInsets.navigationBars)),
        ) {
            if (ui.loading && messages.isEmpty()) {
                LoadingState(modifier = Modifier.weight(1f))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                ) {
                    itemsIndexed(messages, key = { _, message -> message.id }) { index, message ->
                        val group = bubbleGrouping(messages, index)
                        val simLabel = ui.sims
                            .firstOrNull { it.subscriptionId == message.subscriptionId }
                            ?.let { "SIM ${it.slotIndex + 1}" }
                            ?: if (message.subscriptionId >= 0) "SIM" else null
                        MessageBubble(
                            message = message,
                            simLabel = simLabel,
                            firstInGroup = group.first,
                            lastInGroup = group.second,
                            onCopyOtp = onCopyOtp,
                            onLongPress = { onLongPressMessage(message) },
                            onDelete = { onDelete(message.id) },
                            modifier = Modifier
                                .padding(top = if (group.first && index > 0) 12.dp else 3.dp)
                                .animateItem(
                                    fadeInSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                    fadeOutSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                    placementSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                                ),
                        )
                    }
                }
            }

            AnimatedVisibility(
                visible = ui.sims.size > 1,
                enter = SoftMotion.fadeSlideUp(reduce),
                exit = SoftMotion.fadeSlideDown(reduce),
            ) {
                SimPicker(
                    sims = ui.sims,
                    selectedId = ui.selectedSimId,
                    onSelect = { id ->
                        haptics.tick()
                        onSelectSim(id)
                    },
                )
            }

            AnimatedVisibility(
                visible = ui.error != null,
                enter = SoftMotion.fadeSlideUp(reduce),
                exit = SoftMotion.fadeSlideDown(reduce),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Outlined.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = ui.error.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Surface(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .animateContentSize(animationSpec = SoftMotion.spatial(reduce, fast = true)),
                shape = MaterialTheme.shapes.extraLargeIncreased,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    TextField(
                        value = ui.draft,
                        onValueChange = onDraftChange,
                        modifier = Modifier.weight(1f),
                        placeholder = { Text(stringResource(R.string.type_message)) },
                        maxLines = 4,
                        textStyle = MaterialTheme.typography.bodyLarge.withMessageFont().copy(
                            textDirection = TextDirection.Content,
                        ),
                        colors = filledFieldColors(),
                        shape = MaterialTheme.shapes.extraLarge,
                    )
                    IconButton(
                        onClick = onScheduleClick,
                        enabled = ui.draft.isNotBlank() && !ui.sending,
                    ) {
                        Icon(
                            Icons.Outlined.Schedule,
                            contentDescription = stringResource(R.string.schedule_message),
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    FilledIconButton(
                        onClick = {
                            if (!ui.sending) {
                                haptics.confirm()
                                onSend()
                            }
                        },
                        enabled = ui.draft.isNotBlank(),
                        shapes = IconButtonShapes(
                            shape = CircleShape,
                            pressedShape = RoundedCornerShape(16.dp),
                        ),
                        modifier = Modifier.size(56.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                    ) {
                        if (ui.sending) {
                            LoadingIndicator(
                                modifier = Modifier.size(28.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            Icon(
                                Icons.AutoMirrored.Filled.Send,
                                contentDescription = stringResource(R.string.send),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SimPicker(
    sims: List<SimInfo>,
    selectedId: Int?,
    onSelect: (Int) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        ButtonGroup(
            overflowIndicator = { menuState ->
                ButtonGroupDefaults.OverflowIndicator(menuState = menuState)
            },
        ) {
            sims.forEach { sim ->
                toggleableItem(
                    checked = selectedId == sim.subscriptionId,
                    label = sim.label,
                    onCheckedChange = { checked ->
                        if (checked) onSelect(sim.subscriptionId)
                    },
                    icon = {
                        Icon(
                            Icons.Outlined.SimCard,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                )
            }
        }
    }
}

private fun bubbleGrouping(messages: List<SmsMessage>, index: Int): Pair<Boolean, Boolean> {
    val message = messages[index]
    val previous = messages.getOrNull(index - 1)
    val next = messages.getOrNull(index + 1)
    val gapMs = 5 * 60_000L
    val first = previous == null ||
        previous.isOutgoing != message.isOutgoing ||
        message.date - previous.date > gapMs
    val last = next == null ||
        next.isOutgoing != message.isOutgoing ||
        next.date - message.date > gapMs
    return first to last
}

private fun chatBubbleShape(outgoing: Boolean, first: Boolean, last: Boolean): RoundedCornerShape {
    val large = 26.dp
    val tight = 10.dp
    val tail = 8.dp
    return RoundedCornerShape(
        topStart = if (!outgoing && !first) tight else large,
        topEnd = if (outgoing && !first) tight else large,
        bottomStart = when {
            !outgoing && last -> tail
            !outgoing -> tight
            else -> large
        },
        bottomEnd = when {
            outgoing && last -> tail
            outgoing -> tight
            else -> large
        },
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: SmsMessage,
    simLabel: String?,
    firstInGroup: Boolean,
    lastInGroup: Boolean,
    onCopyOtp: (String) -> Unit,
    onLongPress: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val outgoing = message.isOutgoing
    val bubbleColor = if (outgoing) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val onBubble = if (outgoing) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val shape = chatBubbleShape(outgoing, firstInGroup, lastInGroup)
    val meta = onBubble.copy(alpha = 0.78f)
    val reduce = LocalReducedMotion.current

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom,
    ) {
        if (outgoing) {
            DeleteMessageButton(onDelete)
        }
        Column(
            modifier = Modifier
                .widthIn(max = 300.dp)
                .animateContentSize(animationSpec = SoftMotion.spatial(reduce, fast = true))
                .clip(shape)
                .background(bubbleColor)
                .combinedClickable(
                    onClick = {},
                    onLongClick = onLongPress,
                )
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Text(
                text = message.body,
                color = onBubble,
                style = MaterialTheme.typography.bodyLarge.withMessageFont().copy(
                    textDirection = TextDirection.Content,
                ),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = formatMessageTime(message.date),
                    style = MaterialTheme.typography.labelSmall.copy(
                        textDirection = TextDirection.Ltr,
                    ),
                    color = meta,
                )
                StatusIcon(message.type, tint = meta)
                if (!simLabel.isNullOrBlank()) {
                    Icon(
                        Icons.Outlined.SimCard,
                        contentDescription = null,
                        tint = meta,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = simLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = meta,
                    )
                }
            }
            AnimatedVisibility(
                visible = message.category == MessageCategory.OTP && message.otpCode != null,
                enter = fadeIn(SoftMotion.effects(reduce, fast = true)) +
                    scaleIn(
                        animationSpec = SoftMotion.spatial(reduce, fast = true),
                        initialScale = 0.92f,
                    ),
                exit = fadeOut(SoftMotion.effects(reduce, fast = true)),
            ) {
                CopyCodeChip(
                    code = message.otpCode.orEmpty(),
                    onClick = { message.otpCode?.let(onCopyOtp) },
                    containerColor = if (outgoing) {
                        onBubble.copy(alpha = 0.18f)
                    } else {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    },
                    contentColor = if (outgoing) onBubble else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        if (!outgoing) {
            DeleteMessageButton(onDelete)
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DeleteMessageButton(onDelete: () -> Unit) {
    IconButton(
        onClick = onDelete,
        modifier = Modifier.size(36.dp),
        shapes = IconButtonShapes(
            shape = CircleShape,
            pressedShape = RoundedCornerShape(8.dp),
        ),
    ) {
        Icon(
            Icons.Outlined.Delete,
            contentDescription = stringResource(R.string.delete_message),
            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun StatusIcon(type: Int, tint: androidx.compose.ui.graphics.Color) {
    val icon: ImageVector? = when (type) {
        SmsMessage.TYPE_SENT -> Icons.Outlined.Done
        SmsMessage.TYPE_OUTBOX, SmsMessage.TYPE_QUEUED -> Icons.Outlined.Schedule
        SmsMessage.TYPE_FAILED -> Icons.Outlined.ErrorOutline
        else -> null
    }
    if (icon != null) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(14.dp),
        )
    }
}
