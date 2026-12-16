package com.ekhtiari.smsorganizer.ui.inbox

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ekhtiari.smsorganizer.SmsOrganizerApp
import com.ekhtiari.smsorganizer.domain.Conversation
import com.ekhtiari.smsorganizer.domain.MessageCategory
import com.ekhtiari.smsorganizer.domain.SimInfo
import com.ekhtiari.smsorganizer.ui.DeleteNotice
import com.ekhtiari.smsorganizer.ui.DeleteViewModelLogic
import com.ekhtiari.smsorganizer.util.SmsPermissions
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class InboxTab(
    val label: String,
    val category: MessageCategory?,
    val isSpam: Boolean = false,
) {
    ALL("All", null),
    PERSONAL("Personal", MessageCategory.PERSONAL),
    TRANSACTIONS("Transactions", MessageCategory.TRANSACTIONS),
    OFFERS("Offers", MessageCategory.OFFERS),
    OTP("OTP", MessageCategory.OTP),
    SPAM("Spam", null, isSpam = true),
}

data class InboxUiState(
    val tab: InboxTab = InboxTab.ALL,
    val searchQuery: String = "",
    val isDefaultSms: Boolean = false,
    val hasPermissions: Boolean = false,
    val smsRoleAvailable: Boolean = true,
    val defaultSmsRequestDenied: Boolean = false,
    val permissionBannerDismissed: Boolean = false,
    val defaultSmsBannerDismissed: Boolean = false,
    val sims: List<SimInfo> = emptyList(),
    val confirmDeleteThreadId: Long? = null,
    val deleteNotice: DeleteNotice? = null,
    val loading: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class InboxViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as SmsOrganizerApp

    private val _ui = MutableStateFlow(InboxUiState())
    private val _loading = MutableStateFlow(true)
    private val deletion = DeleteViewModelLogic(app.smsRepository)
    val ui: StateFlow<InboxUiState> = combine(_ui, _loading, deletion.state) { state, loading, delete ->
        state.copy(
            loading = loading,
            confirmDeleteThreadId = delete.confirmThreadId,
            deleteNotice = delete.notice,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InboxUiState(loading = true))

    private val selectedTab = MutableStateFlow(InboxTab.ALL)
    private val searchQuery = MutableStateFlow("")

    val conversations: StateFlow<List<Conversation>> =
        combine(selectedTab, searchQuery) { tab, query -> tab to query }
            .flatMapLatest { (tab, query) ->
                when {
                    query.isNotBlank() -> app.smsRepository.search(query)
                    tab.isSpam -> app.smsRepository.observeSpamConversations()
                    else -> app.smsRepository.observeConversations(tab.category)
                }
            }
            .onEach { _loading.value = false }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val archivedConversations: StateFlow<List<Conversation>> =
        app.smsRepository.observeArchivedConversations()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        refreshStatus()
    }

    fun refreshStatus() {
        val ctx = getApplication<Application>()
        val isDefault = SmsPermissions.isDefaultSmsApp(ctx)
        val hasPermissions = SmsPermissions.hasAll(ctx)
        _ui.value = _ui.value.copy(
            isDefaultSms = isDefault,
            hasPermissions = hasPermissions,
            smsRoleAvailable = SmsPermissions.isSmsRoleAvailable(ctx),
            defaultSmsRequestDenied = if (isDefault) false else _ui.value.defaultSmsRequestDenied,
            permissionBannerDismissed = if (hasPermissions) false else _ui.value.permissionBannerDismissed,
            defaultSmsBannerDismissed = if (isDefault) false else _ui.value.defaultSmsBannerDismissed,
            sims = app.simManager.getActiveSims(),
            tab = selectedTab.value,
            searchQuery = searchQuery.value,
        )
    }

    fun markDefaultSmsRequestDenied() {
        if (!_ui.value.isDefaultSms) {
            _ui.value = _ui.value.copy(defaultSmsRequestDenied = true)
        }
    }

    fun dismissPermissionBanner() {
        _ui.value = _ui.value.copy(permissionBannerDismissed = true)
    }

    fun dismissDefaultSmsBanner() {
        _ui.value = _ui.value.copy(defaultSmsBannerDismissed = true)
    }

    fun setTab(tab: InboxTab) {
        selectedTab.value = tab
        _ui.value = _ui.value.copy(tab = tab)
    }

    fun setSearch(query: String) {
        searchQuery.value = query
        _ui.value = _ui.value.copy(searchQuery = query)
    }

    fun requestDeleteConversation(threadId: Long) = deletion.requestDeleteThread(threadId)

    fun cancelDeleteConversation() = deletion.cancel()

    fun confirmDeleteConversation() {
        viewModelScope.launch { deletion.confirmThread() }
    }

    fun undoDelete() {
        viewModelScope.launch { deletion.undo() }
    }

    fun dismissDeleteNotice(id: Long) = deletion.dismiss(id)

    fun archiveConversation(threadId: Long) {
        viewModelScope.launch {
            app.smsRepository.archiveThread(threadId)
        }
    }

    fun unarchiveConversation(threadId: Long) {
        viewModelScope.launch {
            app.smsRepository.unarchiveThread(threadId)
        }
    }

    fun blockConversation(threadId: Long) {
        viewModelScope.launch {
            app.smsRepository.setThreadBlocked(threadId, true)
        }
    }

    fun unblockConversation(threadId: Long) {
        viewModelScope.launch {
            app.smsRepository.setThreadBlocked(threadId, false)
        }
    }

    fun markAllRead() {
        app.smsRepository.markAllRead()
    }

    fun reclassify() {
        viewModelScope.launch {
            app.smsRepository.classifyMissingMessages(1000)
        }
    }
}
