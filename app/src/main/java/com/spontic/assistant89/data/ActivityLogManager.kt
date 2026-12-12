package com.spontic.assistant89.data

import com.spontic.assistant89.model.ActivityLogEntry
import com.spontic.assistant89.model.LogType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

object ActivityLogManager {

    private const val MAX_LOGS = 150

    private val _logs = MutableStateFlow<List<ActivityLogEntry>>(emptyList())
    val logs: StateFlow<List<ActivityLogEntry>> = _logs.asStateFlow()

    fun log(
        title: String,
        detail: String,
        type: LogType = LogType.INFO
    ) {
        val entry = ActivityLogEntry(
            id = UUID.randomUUID().toString(),
            timestamp = System.currentTimeMillis(),
            title = title,
            detail = detail,
            type = type
        )
        _logs.update { current ->
            (listOf(entry) + current).take(MAX_LOGS)
        }
    }

    fun clear() {
        _logs.value = emptyList()
    }
}
