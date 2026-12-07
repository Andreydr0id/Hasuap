package com.example.core

import com.example.model.LogEntry
import com.example.model.LogLevel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

object LiveLogBuffer {
    private const val MAX_ENTRIES = 600
    private val idCounter = AtomicLong(1L)
    private val _entries = MutableStateFlow<List<LogEntry>>(emptyList())
    val entries: StateFlow<List<LogEntry>> = _entries.asStateFlow()

    fun log(level: LogLevel, source: String, message: String) {
        val entry = LogEntry(
            id = idCounter.getAndIncrement(),
            timestampMs = System.currentTimeMillis(),
            level = level,
            source = source,
            message = message
        )
        _entries.update { current ->
            if (current.size >= MAX_ENTRIES) current.drop(current.size - MAX_ENTRIES + 1) + entry
            else current + entry
        }
    }

    fun d(source: String, message: String) = log(LogLevel.DEBUG, source, message)
    fun i(source: String, message: String) = log(LogLevel.INFO, source, message)
    fun w(source: String, message: String) = log(LogLevel.WARN, source, message)
    fun e(source: String, message: String) = log(LogLevel.ERROR, source, message)

    fun clear() {
        _entries.value = emptyList()
    }

    fun formatAsText(list: List<LogEntry> = _entries.value): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)
        return list.joinToString("\n") { entry ->
            "${fmt.format(Date(entry.timestampMs))} [${entry.level.tag}] [${entry.source}] ${entry.message}"
        }
    }
}
