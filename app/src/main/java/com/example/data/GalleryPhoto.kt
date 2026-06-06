package com.example.data

data class GalleryPhoto(
    val uri: String,
    val displayName: String,
    val size: String,
    val filePath: String? = null,
    val isMock: Boolean = false,
    val category: String = "Gallery"
)
