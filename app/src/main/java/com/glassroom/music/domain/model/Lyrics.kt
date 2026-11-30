package com.glassroom.music.domain.model

import androidx.compose.runtime.Immutable

@Immutable
data class LyricLine(
    val timestampMs: Long,
    val text: String
)

@Immutable
data class Lyrics(
    val trackTitle: String,
    val artistName: String,
    val plainLyrics: String? = null,
    val syncedLyrics: String? = null,
    val lines: List<LyricLine> = emptyList(),
    val isSynced: Boolean = lines.isNotEmpty()
)
