package com.teamtokito.tokito.ui.screens

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.teamtokito.tokito.TokitoApp
import com.teamtokito.tokito.automation.AssistantIntentDispatcher
import com.teamtokito.tokito.db.AppDatabase
import com.teamtokito.tokito.db.CapturedEvent
import com.teamtokito.tokito.db.entities.ChatHistoryEntity
import com.teamtokito.tokito.db.entities.Memory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Authoritative state owner for Ask conversations, backed by Room and SavedStateHandle. */
@OptIn(ExperimentalCoroutinesApi::class)
class AskViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle
) : AndroidViewModel(application) {

    private val app = application as? TokitoApp
    private val db = AppDatabase.getDatabase(application)

    private val historyLimit = MutableStateFlow(100)
    private val unsavedMessages = MutableStateFlow<List<ChatMessage>>(emptyList())

    val threadCutoffTimestamp: StateFlow<Long> = savedStateHandle.getStateFlow("thread_cutoff", 0L)

    val chatHistory: StateFlow<List<ChatHistoryEntity>?> = historyLimit
        .flatMapLatest { limit -> db.chatHistoryDao().recent(limit) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val totalCount: StateFlow<Int> = db.chatHistoryDao().observeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val hasOlder: StateFlow<Boolean> = combine(totalCount, historyLimit) { total, limit ->
        total > limit
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val messages: StateFlow<List<ChatMessage>> = combine(
        chatHistory,
        threadCutoffTimestamp,
        unsavedMessages
    ) { history, cutoff, unsaved ->
        val persisted = history.orEmpty()
            .filter { it.timestamp >= cutoff }
            .map {
                ChatMessage(
                    text = it.message,
                    isUser = it.role == "user",
                    actionLabel = it.actionLabel,
                    failed = it.failed,
                    routedModelBadge = it.routedModelBadge,
                    key = "saved-${it.id}"
                )
            }
        persisted + unsaved
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _thinking = MutableStateFlow(false)
    val thinking: StateFlow<Boolean> = _thinking.asStateFlow()

    private val _lastAnimatedKey = MutableStateFlow<String?>(null)
    val lastAnimatedKey: StateFlow<String?> = _lastAnimatedKey.asStateFlow()

    private val _saveError = MutableStateFlow<String?>(null)
    val saveError: StateFlow<String?> = _saveError.asStateFlow()

    private var queryJob: Job? = null

    fun markRevealed(key: String) {
        if (_lastAnimatedKey.value == key) {
            _lastAnimatedKey.value = null
        }
    }

    fun loadOlder() {
        historyLimit.value += 100
    }

    fun startNewChat() {
        if (_thinking.value) return
        savedStateHandle["thread_cutoff"] = System.currentTimeMillis()
        unsavedMessages.value = emptyList()
        _lastAnimatedKey.value = null
        _saveError.value = null
    }

    fun cancelQuery() {
        queryJob?.cancel()
        queryJob = null
        _thinking.value = false
    }

    fun clearHistory() {
        viewModelScope.launch {
            val active = queryJob
            cancelQuery()
            active?.join()
            unsavedMessages.value = emptyList()
            _lastAnimatedKey.value = null
            _saveError.value = null
            savedStateHandle["thread_cutoff"] = 0L
            if (app != null) {
                app.clearChatHistorySync()
            } else {
                db.chatHistoryDao().deleteAllMessages()
            }
        }
    }

    fun send(
        rawQuery: String,
        dispatcher: AssistantIntentDispatcher,
        events: List<CapturedEvent>,
        memories: List<Memory>,
        onActionFeedback: (actionLabel: String?, success: Boolean) -> Unit
    ) {
        val query = rawQuery.trim()
        if (query.isEmpty() || _thinking.value) return

        _thinking.value = true
        _saveError.value = null

        queryJob = viewModelScope.launch {
            try {
                val userEntity = ChatHistoryEntity(role = "user", message = query)
                val userId = persist(userEntity)
                if (userId == null) {
                    unsavedMessages.value = unsavedMessages.value + ChatMessage(text = query, isUser = true)
                    _saveError.value = "Could not save message to history."
                }

                val response = dispatcher.processQuery(query, events, memories, shouldSpeak = false)
                val assistantEntity = ChatHistoryEntity(
                    role = "assistant",
                    message = response.message,
                    actionLabel = response.actionLabel,
                    failed = !response.actionSuccess,
                    routedModelBadge = response.routedModelBadge
                )
                val assistantId = persist(assistantEntity)
                val key = if (assistantId != null) {
                    "saved-$assistantId"
                } else {
                    val fallbackMsg = ChatMessage(
                        text = response.message,
                        isUser = false,
                        actionLabel = response.actionLabel,
                        failed = !response.actionSuccess,
                        routedModelBadge = response.routedModelBadge
                    )
                    unsavedMessages.value = unsavedMessages.value + fallbackMsg
                    _saveError.value = "Could not save reply to history."
                    fallbackMsg.key
                }
                _lastAnimatedKey.value = key
                onActionFeedback(response.actionLabel, response.actionSuccess)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                val failureText = "I couldn’t finish that request. Please try again."
                val failedEntity = ChatHistoryEntity(
                    role = "assistant",
                    message = failureText,
                    failed = true
                )
                val failedId = persist(failedEntity)
                if (failedId == null) {
                    unsavedMessages.value = unsavedMessages.value + ChatMessage(text = failureText, isUser = false, failed = true)
                } else {
                    _lastAnimatedKey.value = "saved-$failedId"
                }
                onActionFeedback("Error", false)
            } finally {
                _thinking.value = false
            }
        }
    }

    private suspend fun persist(entity: ChatHistoryEntity): Long? {
        return if (app != null) {
            app.writeMessageSync(entity)
        } else {
            runCatching { db.chatHistoryDao().insertMessage(entity) }.getOrNull()
        }
    }
}
