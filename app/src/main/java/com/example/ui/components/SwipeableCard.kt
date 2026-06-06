package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PhotoSizeSelectActual
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.GalleryPhoto
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.min

enum class SwipeDirection {
    LEFT, RIGHT
}

@Composable
fun SwipeableCard(
    photo: GalleryPhoto,
    onSwipe: (SwipeDirection) -> Unit,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    
    // Physical measurements
    val configuration = LocalConfiguration.current
    val screenWidthPx = with(LocalDensity.current) { configuration.screenWidthDp.dp.toPx() }
    val swipeThreshold = screenWidthPx * 0.35f
    
    // Positional animatables
    val offsetX = remember { Animatable(0f) }
    val offsetY = remember { Animatable(0f) }
    
    // Drag ratio (for rotation and opacity effects)
    val dragRatio = (offsetX.value / (screenWidthPx / 2f)).coerceIn(-1f, 1f)
    val rotation = dragRatio * 15f // Max 15 degree rotation
    
    Card(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = offsetX.value
                translationY = offsetY.value
                rotationZ = rotation
            }
            .pointerInput(photo.uri) {
                detectDragGestures(
                    onDrag = { change, dragAmount ->
                        change.consume()
                        coroutineScope.launch {
                            offsetX.snapTo(offsetX.value + dragAmount.x)
                            offsetY.snapTo(offsetY.value + dragAmount.y)
                        }
                    },
                    onDragEnd = {
                        coroutineScope.launch {
                            if (offsetX.value > swipeThreshold) {
                                // Swipe Right (Keep)
                                offsetX.animateTo(screenWidthPx * 1.5f, spring())
                                onSwipe(SwipeDirection.RIGHT)
                            } else if (offsetX.value < -swipeThreshold) {
                                // Swipe Left (Trash)
                                offsetX.animateTo(-screenWidthPx * 1.5f, spring())
                                onSwipe(SwipeDirection.LEFT)
                            } else {
                                // Snap back to center
                                launch { offsetX.animateTo(0f, spring()) }
                                launch { offsetY.animateTo(0f, spring()) }
                            }
                        }
                    }
                )
            },
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, Color(0xFFCAC4D0)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF201A1B))) {
            // Main Photo
            AsyncImage(
                model = photo.uri,
                contentDescription = photo.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(28.dp))
            )

            // Dark subtle vignette gradient for text readability at bottom
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f))
                        )
                    )
            )

            // Sleek info badges on top
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.4f), shape = RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = photo.size,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                
                Box(
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.4f), shape = RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = if (photo.isMock) "Demo Stock" else "Photo Gallery",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Swipe status overlays with specific text stamps
            val dragProgress = (offsetX.value / swipeThreshold).coerceIn(-2f, 2f)
            if (offsetX.value > 15f) {
                // Keep overlay (Right drag)
                val alpha = min(offsetX.value / swipeThreshold, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFF386A20).copy(alpha = alpha * 0.12f))
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 32.dp)
                            .graphicsLayer { 
                                rotationZ = 12f
                                scaleX = min(0.6f + alpha * 0.4f, 1f)
                                scaleY = min(0.6f + alpha * 0.4f, 1f)
                            }
                            .alpha(alpha)
                            .border(BorderStroke(4.dp, Color(0xFF386A20)), shape = RoundedCornerShape(12.dp))
                            .background(Color.Transparent)
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "KEEP",
                            color = Color(0xFF386A20),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            } else if (offsetX.value < -15f) {
                // Trash overlay (Left drag)
                val alpha = min(abs(offsetX.value) / swipeThreshold, 1f)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xFFB3261E).copy(alpha = alpha * 0.12f))
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 32.dp)
                            .graphicsLayer { 
                                rotationZ = -12f
                                scaleX = min(0.6f + alpha * 0.4f, 1f)
                                scaleY = min(0.6f + alpha * 0.4f, 1f)
                            }
                            .alpha(alpha)
                            .border(BorderStroke(4.dp, Color(0xFFB3261E)), shape = RoundedCornerShape(12.dp))
                            .background(Color.Transparent)
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "TRASH",
                            color = Color(0xFFB3261E),
                            fontSize = 28.sp,
                            fontWeight = FontWeight.Black
                        )
                    }
                }
            }

            // Bottom photo details overlay
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(20.dp)
            ) {
                // Display file name
                Text(
                    text = photo.displayName,
                    fontSize = 15.sp,
                    color = Color.White.copy(alpha = 0.95f),
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(2.dp))

                // Image details (Size/Dimension)
                Text(
                    text = if (photo.isMock) "Active Demo Image • Unsplash License" else "Local Media folder • ${photo.category}",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 11.sp
                )
            }
        }
    }
}
