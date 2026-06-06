package com.example.data

import kotlinx.coroutines.flow.Flow

class PhotoRepository(private val photoDao: PhotoDao) {
    val swipedPhotos: Flow<List<SwipedPhoto>> = photoDao.getAllSwipedPhotos()

    suspend fun insertSwipe(photo: SwipedPhoto) {
        photoDao.insertOrUpdate(photo)
    }

    suspend fun deleteSwipeByUri(uri: String) {
        photoDao.deleteByUri(uri)
    }

    suspend fun clearAllSwipes() {
        photoDao.clearAll()
    }
}
