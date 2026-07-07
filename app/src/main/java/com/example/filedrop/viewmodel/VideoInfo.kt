package com.example.filedrop.viewmodel

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class VideoInfo(
    val id: Long,
    val name: String,
    val path: String,
    val folder: String,
    val size: String,
    val sizeBytes: Long,
    val duration: String,
    val uri: Uri,
    val dateAdded: Long,
    val formattedDate: String
)
