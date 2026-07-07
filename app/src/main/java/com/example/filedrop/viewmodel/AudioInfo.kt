package com.example.filedrop.viewmodel

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class AudioInfo(
    val id: Long,
    val name: String,
    val artist: String,
    val path: String,
    val size: String,
    val sizeBytes: Long,
    val duration: String,
    val uri: Uri,
    val albumArtUri: Uri? = null,
    val subtitle: String = ""
)
