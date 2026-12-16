package com.ekhtiari.smsorganizer.ui.compose

import android.app.Application
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.ekhtiari.smsorganizer.R
import com.ekhtiari.smsorganizer.SmsOrganizerApp
import com.ekhtiari.smsorganizer.domain.SimInfo
import com.ekhtiari.smsorganizer.ui.components.ScheduleDialog
import com.ekhtiari.smsorganizer.ui.theme.SoftMotion
import com.ekhtiari.smsorganizer.util.ContactHelper
import com.ekhtiari.smsorganizer.util.ContactSuggestion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ComposeViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SmsOrganizerApp
    var sims by mutableStateOf(emptyList<SimInfo>())
        private set
    var selectedSimId by mutableStateOf<Int?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var sent by mutableStateOf(false)
        private set
    var scheduled by mutableStateOf(false)
        private set

    fun refresh() {
        sims = app.simManager.getActiveSims()
        selectedSimId = sims.firstOrNull { it.isDefaultSms }?.subscriptionId
            ?: sims.firstOrNull()?.subscriptionId
    }

    fun selectSim(id: Int) {
        selectedSimId = id
    }

    fun send(address: String, body: String) {
        viewModelScope.launch {
            val ok = app.smsSender.sendText(address.trim(), body.trim(), selectedSimId)
            if (ok) sent = true
            else error = "Failed to send. Set this app as default SMS and grant permissions."
        }
    }

    fun schedule(address: String, body: String, sendAt: Long) {
        val to = address.trim()
        val text = body.trim()
        if (to.isEmpty() || text.isEmpty()) return
        viewModelScope.launch {
            app.smsRepository.scheduleMessage(
                address = to,
                body = text,
                sendAt = sendAt,
                subscriptionId = selectedSimId,
                threadId = null,
            )
            scheduled = true
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeScreen(
    initialAddress: String = "",
    onBack: () -> Unit,
    onSent: () -> Unit,
    viewModel: ComposeViewModel = viewModel(),
) {
    val context = LocalContext.current
    var address by remember { mutableStateOf(initialAddress) }
    var body by remember { mutableStateOf("") }
    var suggestions by remember { mutableStateOf(emptyList<ContactSuggestion>()) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    val canSend = address.isNotBlank() && body.isNotBlank()
    val sendScale by animateFloatAsState(
        targetValue = if (canSend) 1f else 0.9f,
        animationSpec = SoftMotion.tweenSoft(SoftMotion.FastMs),
        label = "composeSendScale",
    )

    val contactPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickContact(),
    ) { uri ->
        if (uri != null) {
            val picked = ContactHelper.resolvePickedContact(context, uri)
            if (picked != null) {
                address = picked.number
                suggestions = emptyList()
            }
        }
    }

    LaunchedEffect(Unit) { viewModel.refresh() }
    LaunchedEffect(viewModel.sent, viewModel.scheduled) {
        if (viewModel.sent || viewModel.scheduled) onSent()
    }
    LaunchedEffect(address) {
        suggestions = if (address.isBlank()) {
            emptyList()
        } else {
            withContext(Dispatchers.IO) {
                ContactHelper.searchContacts(context, address)
            }.filter { it.number != address && it.name != address }
        }
    }

    if (showScheduleDialog) {
        ScheduleDialog(
            title = stringResource(R.string.schedule_message),
            onDismiss = { showScheduleDialog = false },
            onConfirm = { sendAt ->
                showScheduleDialog = false
                viewModel.schedule(address, body, sendAt)
                Toast.makeText(context, R.string.message_scheduled, Toast.LENGTH_SHORT).show()
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.new_message)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showScheduleDialog = true },
                        enabled = canSend,
                    ) {
                        Icon(
                            Icons.Default.Schedule,
                            contentDescription = stringResource(R.string.schedule_message),
                            tint = if (canSend) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            },
                        )
                    }
                    IconButton(
                        onClick = { viewModel.send(address, body) },
                        enabled = canSend,
                        modifier = Modifier.scale(sendScale),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.Send,
                            contentDescription = stringResource(R.string.send),
                            tint = if (canSend) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                            },
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
        contentWindowInsets = WindowInsets.safeDrawing.exclude(WindowInsets.ime),
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .padding(16.dp)
                .animateContentSize(animationSpec = SoftMotion.tweenSoft()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextField(
                    value = address,
                    onValueChange = { address = it },
                    modifier = Modifier.weight(1f),
                    label = { Text(stringResource(R.string.to)) },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    shape = RoundedCornerShape(16.dp),
                )
                IconButton(onClick = { contactPicker.launch(null) }) {
                    Icon(
                        Icons.Default.Contacts,
                        contentDescription = stringResource(R.string.pick_contact),
                    )
                }
            }

            if (suggestions.isNotEmpty()) {
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column {
                        suggestions.forEach { suggestion ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        address = suggestion.number
                                        suggestions = emptyList()
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Default.Person,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = suggestion.name.ifBlank { suggestion.number },
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    if (suggestion.name.isNotBlank()) {
                                        Text(
                                            text = suggestion.number,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = viewModel.sims.size > 1,
                enter = SoftMotion.fadeSlideUp(),
                exit = SoftMotion.fadeSlideDown(),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.choose_sim),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        viewModel.sims.forEach { sim ->
                            FilterChip(
                                selected = viewModel.selectedSimId == sim.subscriptionId,
                                onClick = { viewModel.selectSim(sim.subscriptionId) },
                                label = { Text(sim.label) },
                            )
                        }
                    }
                }
            }

            TextField(
                value = body,
                onValueChange = { body = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                placeholder = { Text(stringResource(R.string.type_message)) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                shape = RoundedCornerShape(16.dp),
            )

            AnimatedVisibility(
                visible = viewModel.error != null,
                enter = SoftMotion.fadeSlideUp(),
                exit = SoftMotion.fadeSlideDown(),
            ) {
                Text(
                    text = viewModel.error.orEmpty(),
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
