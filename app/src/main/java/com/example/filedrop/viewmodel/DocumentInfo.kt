package com.example.filedrop.viewmodel

import android.net.Uri
import androidx.compose.runtime.Immutable

@Immutable
data class DocumentInfo(
    val id: Long,
    val name: String,
    val path: String,
    val extension: String,
    val size: String,
    val sizeBytes: Long,
    val uri: Uri,
    val dateAdded: Long,
    val formattedDate: String
)
