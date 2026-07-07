package com.example.filedrop.viewmodel

import androidx.compose.runtime.Immutable

@Immutable
data class AppInfo(
    val name: String,
    val packageName: String,
    val apkPath: String,
    val size: String,
    val sizeBytes: Long
)
