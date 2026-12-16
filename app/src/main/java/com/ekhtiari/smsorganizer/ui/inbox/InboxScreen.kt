package com.ekhtiari.smsorganizer.ui.inbox

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ScheduleSend
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ekhtiari.smsorganizer.R
import com.ekhtiari.smsorganizer.ui.components.ConversationRow
import com.ekhtiari.smsorganizer.ui.theme.SoftMotion

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    viewModel: InboxViewModel,
    onOpenThread: (threadId: Long, address: String) -> Unit,
    onCompose: () -> Unit,
    onOpenArchived: () -> Unit,
    onOpenScheduled: () -> Unit,
    onSettings: () -> Unit,
    onRequestDefaultSms: () -> Unit,
    onRequestPermissions: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onOpenDefaultApps: () -> Unit,
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { viewModel.refreshStatus() }

    if (ui.confirmDeleteThreadId != null) {
        AlertDialog(
            onDismissRequest = viewModel::cancelDeleteConversation,
            title = { Text(stringResource(R.string.delete_conversation)) },
            text = { Text(stringResource(R.string.delete_conversation_confirm)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDeleteConversation) {
                    Text(stringResource(R.string.delete))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelDeleteConversation) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = onOpenArchived) {
                        Icon(Icons.Default.Archive, contentDescription = stringResource(R.string.archived))
                    }
                    IconButton(onClick = onOpenScheduled) {
                        Icon(
                            Icons.AutoMirrored.Filled.ScheduleSend,
                            contentDescription = stringResource(R.string.scheduled_messages),
                        )
                    }
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(R.string.more))
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.mark_all_read)) },
                            onClick = {
                                menuExpanded = false
                                viewModel.markAllRead()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.settings)) },
                            onClick = {
                                menuExpanded = false
                                onSettings()
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onCompose,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                elevation = FloatingActionButtonDefaults.elevation(
                    defaultElevation = 4.dp,
                    pressedElevation = 8.dp,
                ),
            ) {
                Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.new_message))
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            AnimatedVisibility(
                visible = !ui.hasPermissions && !ui.permissionBannerDismissed,
                enter = SoftMotion.fadeSlideUp(),
                exit = SoftMotion.fadeSlideDown(),
            ) {
                Banner(
                    text = stringResource(R.string.permission_required),
                    action = "Grant",
                    onAction = onRequestPermissions,
                    onClose = viewModel::dismissPermissionBanner,
                )
            }

            AnimatedVisibility(
                visible = ui.hasPermissions && !ui.isDefaultSms && !ui.defaultSmsBannerDismissed,
                enter = SoftMotion.fadeSlideUp(),
                exit = SoftMotion.fadeSlideDown(),
            ) {
                Banner(
                    text = if (ui.defaultSmsRequestDenied || !ui.smsRoleAvailable) {
                        stringResource(R.string.default_sms_denied_help)
                    } else {
                        stringResource(R.string.default_sms_prompt)
                    },
                    action = stringResource(R.string.set_default_sms),
                    onAction = onRequestDefaultSms,
                    secondaryAction = stringResource(R.string.open_app_info),
                    onSecondaryAction = onOpenAppInfo,
                    tertiaryAction = stringResource(R.string.open_default_apps),
                    onTertiaryAction = onOpenDefaultApps,
                    onClose = viewModel::dismissDefaultSmsBanner,
                )
            }

            AnimatedVisibility(visible = ui.sims.size > 1) {
                Text(
                    text = ui.sims.joinToString("  ·  ") { it.label },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }

            TextField(
                value = ui.searchQuery,
                onValueChange = viewModel::setSearch,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .animateContentSize(animationSpec = SoftMotion.tweenSoft()),
                placeholder = { Text(stringResource(R.string.search)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                shape = MaterialTheme.shapes.large,
            )

            CategoryTabs(
                selected = ui.tab,
                onSelect = viewModel::setTab,
            )

            AnimatedContent(
                targetState = ui.tab,
                transitionSpec = SoftMotion.tabContentTransform(),
                label = "inboxTabContent",
                modifier = Modifier.weight(1f),
            ) { tab ->
                if (conversations.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = when {
                                ui.searchQuery.isNotBlank() -> stringResource(R.string.no_search_results)
                                tab.isSpam -> stringResource(R.string.no_spam)
                                else -> stringResource(R.string.no_conversations)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 88.dp),
                    ) {
                        itemsIndexed(
                            items = conversations,
                            key = { _, item -> item.threadId },
                        ) { index, conversation ->
                            val simLabel = ui.sims
                                .firstOrNull { it.subscriptionId == conversation.subscriptionId }
                                ?.let { "SIM ${it.slotIndex + 1}" }
                            ConversationRow(
                                conversation = conversation,
                                onClick = { onOpenThread(conversation.threadId, conversation.address) },
                                onPrimaryAction = {
                                    if (tab.isSpam) {
                                        viewModel.unblockConversation(conversation.threadId)
                                    } else {
                                        viewModel.archiveConversation(conversation.threadId)
                                    }
                                },
                                primaryActionIcon = if (tab.isSpam) {
                                    Icons.Default.LockOpen
                                } else {
                                    Icons.Default.Archive
                                },
                                primaryActionDescription = if (tab.isSpam) {
                                    stringResource(R.string.not_spam)
                                } else {
                                    stringResource(R.string.archive)
                                },
                                onDelete = { viewModel.requestDeleteConversation(conversation.threadId) },
                                onCopyOtp = { code ->
                                    val clipboard =
                                        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("OTP", code))
                                    Toast.makeText(context, R.string.otp_copied, Toast.LENGTH_SHORT).show()
                                },
                                simLabel = simLabel,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = SoftMotion.tweenSoft(
                                        SoftMotion.FastMs + index.coerceAtMost(8) * SoftMotion.StaggerMs,
                                    ),
                                    fadeOutSpec = SoftMotion.tweenSoft(SoftMotion.FastMs),
                                    placementSpec = SoftMotion.tweenSoft(),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Banner(
    text: String,
    action: String,
    onAction: () -> Unit,
    secondaryAction: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    tertiaryAction: String? = null,
    onTertiaryAction: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .animateContentSize(animationSpec = SoftMotion.tweenSoft()),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ),
        shape = MaterialTheme.shapes.large,
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .weight(1f)
                        .padding(top = 8.dp, end = 4.dp),
                )
                if (onClose != null) {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
            TextButton(onClick = onAction) { Text(action) }
            if (secondaryAction != null && onSecondaryAction != null) {
                TextButton(onClick = onSecondaryAction) { Text(secondaryAction) }
            }
            if (tertiaryAction != null && onTertiaryAction != null) {
                TextButton(onClick = onTertiaryAction) { Text(tertiaryAction) }
            }
        }
    }
}

@Composable
private fun CategoryTabs(
    selected: InboxTab,
    onSelect: (InboxTab) -> Unit,
) {
    val tabs = InboxTab.entries
    val selectedIndex = tabs.indexOf(selected).coerceAtLeast(0)

    ScrollableTabRow(
        selectedTabIndex = selectedIndex,
        edgePadding = 12.dp,
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        tabs.forEachIndexed { index, tab ->
            Tab(
                selected = selectedIndex == index,
                onClick = { onSelect(tab) },
                text = {
                    Text(
                        text = tab.label,
                        fontWeight = if (selectedIndex == index) FontWeight.SemiBold else FontWeight.Normal,
                    )
                },
            )
        }
    }
}
