package com.example.ui

import android.app.Application
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: PhotoRepository

    init {
        val database = AppDatabase.getDatabase(application)
        repository = PhotoRepository(database.photoDao())
    }

    // List of all loaded photos (real media + demo photos)
    private val _allPhotos = MutableStateFlow<List<GalleryPhoto>>(emptyList())
    val allPhotos: StateFlow<List<GalleryPhoto>> = _allPhotos.asStateFlow()

    // Flag indicating if device photos are loaded or if sandbox demo is active
    private val _isShowingDemo = MutableStateFlow(true)
    val isShowingDemo: StateFlow<Boolean> = _isShowingDemo.asStateFlow()

    // Loading indicator
    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // State of Room database swiped items
    val swipedPhotos: StateFlow<List<SwipedPhoto>> = repository.swipedPhotos
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    // Derived active remaining photos to swipe
    val swipeStack: StateFlow<List<GalleryPhoto>> = combine(_allPhotos, swipedPhotos) { all, swiped ->
        val swipedUris = swiped.map { it.uri }.toSet()
        all.filter { it.uri !in swipedUris }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    // Current permanent delete intent sender flow for API 29+
    private val _deleteRequestIntentSender = MutableStateFlow<android.app.PendingIntent?>(null)
    val deleteRequestIntentSender: StateFlow<android.app.PendingIntent?> = _deleteRequestIntentSender.asStateFlow()

    // Preset High Quality Sandbox Demo Photos
    private val demoPhotos = listOf(
        GalleryPhoto(
            uri = "https://images.unsplash.com/photo-1506744038136-46273834b3fb?auto=format&fit=crop&q=80&w=1200",
            displayName = "Yosemite Valley Sunset.jpg",
            size = "4.2 MB",
            isMock = true,
            category = "Nature"
        ),
        GalleryPhoto(
            uri = "https://images.unsplash.com/photo-1477959858617-67f85cf4f1df?auto=format&fit=crop&q=80&w=1200",
            displayName = "Chicago Skyline Night.jpg",
            size = "3.8 MB",
            isMock = true,
            category = "Cityscape"
        ),
        GalleryPhoto(
            uri = "https://images.unsplash.com/photo-1543466835-00a7907e9de1?auto=format&fit=crop&q=80&w=1200",
            displayName = "Golden Retriever Park.jpg",
            size = "2.1 MB",
            isMock = true,
            category = "Animals"
        ),
        GalleryPhoto(
            uri = "https://images.unsplash.com/photo-1498837167922-ddd27525d352?auto=format&fit=crop&q=80&w=1200",
            displayName = "Morning Work Coffee.jpg",
            size = "1.9 MB",
            isMock = true,
            category = "Lifestyle"
        ),
        GalleryPhoto(
            uri = "https://images.unsplash.com/photo-1488646953014-85cb44e25828?auto=format&fit=crop&q=80&w=1200",
            displayName = "Europe Travel Map Diary.jpg",
            size = "5.4 MB",
            isMock = true,
            category = "Travel"
        ),
        GalleryPhoto(
            uri = "https://images.unsplash.com/photo-1507525428034-b723cf961d3e?auto=format&fit=crop&q=80&w=1200",
            displayName = "Tropical Maldives Beach.jpg",
            size = "3.1 MB",
            isMock = true,
            category = "Beach"
        ),
        GalleryPhoto(
            uri = "https://images.unsplash.com/photo-1510798831971-661eb04b3739?auto=format&fit=crop&q=80&w=1200",
            displayName = "Winters Snowy Cabin.jpg",
            size = "2.6 MB",
            isMock = true,
            category = "Landscapes"
        ),
        GalleryPhoto(
            uri = "https://images.unsplash.com/photo-1504674900247-0877df9cc836?auto=format&fit=crop&q=80&w=1200",
            displayName = "Crispy Roast Duck Platter.jpg",
            size = "1.5 MB",
            isMock = true,
            category = "Food"
        ),
        GalleryPhoto(
            uri = "https://images.unsplash.com/photo-1550745165-9bc0b252726f?auto=format&fit=crop&q=80&w=1200",
            displayName = "Neon Cyberpunk Gaming Rig.jpg",
            size = "6.1 MB",
            isMock = true,
            category = "Tech"
        ),
        GalleryPhoto(
            uri = "https://images.unsplash.com/photo-1516035069371-29a1b244cc32?auto=format&fit=crop&q=80&w=1200",
            displayName = "Analogue Vintage Lens.jpg",
            size = "3.4 MB",
            isMock = true,
            category = "Photography"
        )
    )

    init {
        // Load default demo photos initially
        _allPhotos.value = demoPhotos
    }

    // Scan device gallery content using ContentResolver, falling back gracefully if empty or no permissions
    fun loadGallery(context: Context) {
        viewModelScope.launch {
            _isLoading.value = true
            val hasPermission = checkStoragePermission(context)
            if (!hasPermission) {
                Log.d("MainViewModel", "Storage permissions not granted. Showing Sandbox Demo mode.")
                _allPhotos.value = demoPhotos
                _isShowingDemo.value = true
                _isLoading.value = false
                return@launch
            }

            val deviceImages = queryDeviceGallery(context)
            if (deviceImages.isEmpty()) {
                Log.d("MainViewModel", "Gallery returned 0 media files. Providing demo imagery.")
                _allPhotos.value = demoPhotos
                _isShowingDemo.value = true
            } else {
                Log.d("MainViewModel", "Loaded ${deviceImages.size} real images from device library.")
                _allPhotos.value = deviceImages
                _isShowingDemo.value = false
            }
            _isLoading.value = false
        }
    }

    // Force load demo sandbox assets regardless of device storage (handy for browser emulator testing)
    fun activateDemoMode() {
        _allPhotos.value = demoPhotos
        _isShowingDemo.value = true
    }

    // Perform Tinder Swipe Left/Right operation
    fun swipePhoto(photo: GalleryPhoto, isKeep: Boolean) {
        viewModelScope.launch {
            val dbEntity = SwipedPhoto(
                uri = photo.uri,
                swipeState = if (isKeep) "KEEP" else "TRASH",
                timestamp = System.currentTimeMillis(),
                isMock = photo.isMock,
                filePath = photo.filePath,
                displayName = photo.displayName,
                size = photo.size
            )
            repository.insertSwipe(dbEntity)
        }
    }

    // Restore a single swiped item back into active rotational stack
    fun restoreSwipedPhoto(photo: SwipedPhoto) {
        viewModelScope.launch {
            repository.deleteSwipeByUri(photo.uri)
        }
    }

    // Clear all action records in database to re-swipe all items
    fun resetAllSwipes() {
        viewModelScope.launch {
            repository.clearAllSwipes()
        }
    }

    // Helper: Perform physical deletion of selected photos
    fun permanentlyDeletePhoto(context: Context, photo: SwipedPhoto, onIntentRequest: (android.app.PendingIntent) -> Unit = {}) {
        viewModelScope.launch {
            if (photo.isMock) {
                // If it is mock sandbox data, we keep it hidden by saving a deletion status or delete swipe records altogether
                // Here, since they deleted permanently from trash, we just delete its swipe entry, which makes it disappear from Trash Can.
                // But wait, to prevent mock photo from getting back onto the active stack, we can keep its swipe status of 'DELETED_MOCK'
                // or just remove it from our loaded list!
                withContext(Dispatchers.Main) {
                    _allPhotos.value = _allPhotos.value.filter { it.uri != photo.uri }
                    repository.deleteSwipeByUri(photo.uri) // removes it from trash too
                }
            } else {
                // Real device media deletion logic
                val imageUri = Uri.parse(photo.uri)
                val isDeleted = executeRealMediaDeletion(context, imageUri) { intentSender ->
                    onIntentRequest(intentSender)
                }
                if (isDeleted) {
                    // Remove from database and active memory list
                    withContext(Dispatchers.Main) {
                        _allPhotos.value = _allPhotos.value.filter { it.uri != photo.uri }
                        repository.deleteSwipeByUri(photo.uri)
                    }
                }
            }
        }
    }

    // Permanently purge all swiped-left items at once
    fun emptyTrash(context: Context, trashList: List<SwipedPhoto>, onIntentRequest: (android.app.PendingIntent) -> Unit = {}) {
        viewModelScope.launch {
            val realUris = mutableListOf<Uri>()
            val mockUris = mutableListOf<String>()

            trashList.forEach { photo ->
                if (photo.isMock) {
                    mockUris.add(photo.uri)
                } else {
                    realUris.add(Uri.parse(photo.uri))
                }
            }

            // Remove all mock photos from database and active list
            if (mockUris.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    _allPhotos.value = _allPhotos.value.filter { it.uri !in mockUris }
                    mockUris.forEach { uri ->
                        repository.deleteSwipeByUri(uri)
                    }
                }
            }

            // Batch delete real items using Android's MediaStore on API 29+
            if (realUris.isNotEmpty()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    try {
                        val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, realUris)
                        onIntentRequest(pendingIntent)
                    } catch (e: Exception) {
                        Log.e("MainViewModel", "Failed to create delete request for batch size ${realUris.size}", e)
                    }
                } else {
                    // For older devices, delete files sequentially
                    realUris.forEach { uri ->
                        executeRealMediaDeletion(context, uri) {}
                    }
                    withContext(Dispatchers.Main) {
                        val realUriStrings = realUris.map { it.toString() }.toSet()
                        _allPhotos.value = _allPhotos.value.filter { it.uri !in realUriStrings }
                        realUriStrings.forEach { uriStr ->
                            repository.deleteSwipeByUri(uriStr)
                        }
                    }
                }
            }
        }
    }

    // Complete deletion confirmation callback (after Activity gains successful consent permission from user)
    fun confirmDeletionsCompleted(completedUris: List<String>) {
        viewModelScope.launch {
            withContext(Dispatchers.Main) {
                _allPhotos.value = _allPhotos.value.filter { it.uri !in completedUris }
                completedUris.forEach { uriStr ->
                    repository.deleteSwipeByUri(uriStr)
                }
            }
        }
    }

    // Query device MediaStore for images
    private suspend fun queryDeviceGallery(context: Context): List<GalleryPhoto> = withContext(Dispatchers.IO) {
        val photos = mutableListOf<GalleryPhoto>()
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATA
        )

        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"

        try {
            val cursor: Cursor? = context.contentResolver.query(
                collection,
                projection,
                null,
                null,
                sortOrder
            )

            cursor?.use { c ->
                val idColumn = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val displayNameColumn = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val sizeColumn = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val dataColumn = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATA)

                while (c.moveToNext()) {
                    val id = c.getLong(idColumn)
                    val name = c.getString(displayNameColumn) ?: "IMG_$id.jpg"
                    val rawSize = c.getLong(sizeColumn)
                    val filePath = c.getString(dataColumn)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)

                    photos.add(
                        GalleryPhoto(
                            uri = contentUri.toString(),
                            displayName = name,
                            size = formatSize(rawSize),
                            filePath = filePath,
                            isMock = false
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.e("MainViewModel", "Error querying MediaStore", e)
        }

        photos
    }

    private fun formatSize(bytes: Long): String {
        if (bytes <= 0) return "0 Bytes"
        val units = arrayOf("Bytes", "KB", "MB", "GB")
        val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt()
        val formattedValue = String.format("%.1f", bytes / Math.pow(1024.0, digitGroups.toDouble()))
        return "$formattedValue ${units[digitGroups]}"
    }

    private suspend fun executeRealMediaDeletion(
        context: Context,
        imageUri: Uri,
        onIntentRequest: (android.app.PendingIntent) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // On Android 11+, we must request permission to delete files using MediaStore.createDeleteRequest
                val pendingIntent = MediaStore.createDeleteRequest(context.contentResolver, listOf(imageUri))
                withContext(Dispatchers.Main) {
                    onIntentRequest(pendingIntent)
                }
                return@withContext false // System prompts dialog, deletion happens asynchronously via onActivityResult callback
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // On Android 10, handle RecoverableSecurityException if thrown
                try {
                    context.contentResolver.delete(imageUri, null, null)
                    return@withContext true
                } catch (securityException: SecurityException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val recoverableSecurityException = securityException as? android.app.RecoverableSecurityException
                        if (recoverableSecurityException != null) {
                            withContext(Dispatchers.Main) {
                                onIntentRequest(recoverableSecurityException.userAction.actionIntent)
                            }
                        }
                    }
                    return@withContext false
                }
            } else {
                // Ancient systems (API 28 and under) delete directly
                val rowsDeleted = context.contentResolver.delete(imageUri, null, null)
                return@withContext rowsDeleted > 0
            }
        } catch (e: Exception) {
            Log.e("MainViewModel", "Failed to delete real image URI: $imageUri", e)
            return@withContext false
        }
    }

    private fun checkStoragePermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
    }
}
