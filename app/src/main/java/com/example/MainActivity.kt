package com.example

import android.Manifest
import android.app.Activity
import android.content.IntentSender
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.core.content.ContextCompat
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.GalleryPhoto
import com.example.data.SwipedPhoto
import com.example.ui.MainViewModel
import com.example.ui.components.SwipeDirection
import com.example.ui.components.SwipeableCard
import com.example.ui.components.TrashCanBottomSheet
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    PhotoSweeperScreen(
                        modifier = Modifier.padding(innerPadding)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun PhotoSweeperScreen(
    modifier: Modifier = Modifier,
    viewModel: MainViewModel = viewModel()
) {
    val context = LocalContext.current
    
    // ViewModel state collectors
    val swipeStack by viewModel.swipeStack.collectAsState()
    val swipedPhotos by viewModel.swipedPhotos.collectAsState()
    val isShowingDemo by viewModel.isShowingDemo.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()

    // Filter swipes into Keep / Trash lists
    val trashPhotos = remember(swipedPhotos) {
        swipedPhotos.filter { it.swipeState == "TRASH" }
    }
    val keepPhotosCount = remember(swipedPhotos) {
        swipedPhotos.count { it.swipeState == "KEEP" }
    }

    // UI states
    var showTrashCan by remember { mutableStateOf(false) }
    var activePendingDeletePhoto by remember { mutableStateOf<SwipedPhoto?>(null) }
    var isBatchPurging by remember { mutableStateOf(false) }

    // Required storage permission based on Android OS version
    val requiredPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    // Permission launcher contract
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            viewModel.loadGallery(context)
            Toast.makeText(context, "Storage permission granted! Loading photos...", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Permission denied. Using Sandbox Demo mock photos.", Toast.LENGTH_LONG).show()
            viewModel.activateDemoMode()
        }
    }

    // Checking of permissions on launch
    LaunchedEffect(Unit) {
        val permissionCheck = ContextCompat.checkSelfPermission(context, requiredPermission)
        if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
            viewModel.loadGallery(context)
        } else {
            // Initiate the permission call
            permissionLauncher.launch(requiredPermission)
        }
    }

    // System Delete Dialog (Consent prompt) request launcher on API 29+
    val deleteIntentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            // User confirmed removal success
            Toast.makeText(context, "Photo permanently deleted from phone!", Toast.LENGTH_SHORT).show()
            if (isBatchPurging) {
                val deletedUris = trashPhotos.map { it.uri }
                viewModel.confirmDeletionsCompleted(deletedUris)
                isBatchPurging = false
            } else {
                activePendingDeletePhoto?.let { photo ->
                    viewModel.confirmDeletionsCompleted(listOf(photo.uri))
                    activePendingDeletePhoto = null
                }
            }
        } else {
            Toast.makeText(context, "Deletion cancelled", Toast.LENGTH_SHORT).show()
            activePendingDeletePhoto = null
            isBatchPurging = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFFFEF7FF))
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // 1. Sleek Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(64.dp)
                    .padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        Toast.makeText(context, "Sleek Interface Theme • PhotoSweep active & ready", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Menu,
                        contentDescription = "Menu icon",
                        tint = Color(0xFF1D1B20),
                        modifier = Modifier.size(24.dp)
                    )
                }

                Text(
                    text = "PhotoSweep",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF6750A4),
                    textAlign = TextAlign.Center
                )

                IconButton(
                    onClick = {
                        // Toggle source modes beautifully
                        val permissionCheck = ContextCompat.checkSelfPermission(context, requiredPermission)
                        if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
                            if (isShowingDemo) {
                                viewModel.loadGallery(context)
                                Toast.makeText(context, "Switched to device Gallery!", Toast.LENGTH_SHORT).show()
                            } else {
                                viewModel.activateDemoMode()
                                Toast.makeText(context, "Switched to Demo Stock Photos!", Toast.LENGTH_SHORT).show()
                            }
                        } else {
                            permissionLauncher.launch(requiredPermission)
                        }
                    },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = if (isShowingDemo) Icons.Default.SettingsBackupRestore else Icons.Default.Settings,
                        contentDescription = "Toggle source mode",
                        tint = Color(0xFF1D1B20),
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // 2. Currently Reviewing Panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "CURRENTLY REVIEWING",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            letterSpacing = 0.5.sp,
                            color = Color(0xFF49454F)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (isShowingDemo) "Vacation Demo Stack" else "Device Gallery Roll",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF1D1B20)
                        )
                    }

                    val totalPhotos = (swipeStack.size + swipedPhotos.size).coerceAtLeast(1)
                    val swipedCount = swipedPhotos.size
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFEADDFF), shape = RoundedCornerShape(100.dp))
                            .padding(horizontal = 12.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "$swipedCount / $totalPhotos",
                            color = Color(0xFF21005D),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Sleek progress bar
                val totalPhotosF = (swipeStack.size + swipedPhotos.size).toFloat().coerceAtLeast(1f)
                val progress = (swipedPhotos.size.toFloat() / totalPhotosF).coerceIn(0f, 1f)

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(Color(0xFFE7E0EC), shape = RoundedCornerShape(100.dp))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(4.dp)
                            .background(Color(0xFF6750A4), shape = RoundedCornerShape(100.dp))
                    )
                }
            }

            // 3. Main Center Deck/State view area
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color(0xFF6750A4))
                } else if (swipeStack.isEmpty()) {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = true,
                        enter = fadeIn() + expandIn()
                    ) {
                        FinishedQueueStateView(
                            totalSwiped = swipedPhotos.size,
                            keepCount = keepPhotosCount,
                            trashCount = trashPhotos.size,
                            isDemo = isShowingDemo,
                            onReset = { viewModel.resetAllSwipes() },
                            onOpenTrash = { showTrashCan = true }
                        )
                    }
                } else {
                    // Tinder Stack with background rotated design elements precisely matching the Sleek layout
                    val stackList = remember(swipeStack) { swipeStack.take(3) }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Background Card Deco Layer 1
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .scale(0.95f)
                                .offset(y = 8.dp)
                                .graphicsLayer { rotationZ = 2f }
                                .background(Color(0xFFE6E1E5), shape = RoundedCornerShape(28.dp))
                                .border(1.dp, Color(0xFFCAC4D0), shape = RoundedCornerShape(28.dp))
                                .alpha(0.5f)
                        )

                        // Background Card Deco Layer 2
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .scale(0.97f)
                                .offset(y = 4.dp)
                                .graphicsLayer { rotationZ = -1f }
                                .background(Color(0xFFE6E1E5), shape = RoundedCornerShape(28.dp))
                                .border(1.dp, Color(0xFFCAC4D0), shape = RoundedCornerShape(28.dp))
                                .alpha(0.8f)
                        )

                        // Top interactive layer cards
                        stackList.asReversed().forEachIndexed { index, photo ->
                            val revIndex = stackList.size - 1 - index
                            if (revIndex == 0) {
                                SwipeableCard(
                                    photo = photo,
                                    onSwipe = { direction ->
                                        val isKeep = direction == SwipeDirection.RIGHT
                                        viewModel.swipePhoto(photo, isKeep)
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }
            }

            // 4. Action Tinder Button Controllers (Undo, Trash, Keep, Star)
            if (swipeStack.isNotEmpty()) {
                val topPhoto = swipeStack.first()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .padding(horizontal = 24.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Undo Button (History icon, Outline circle border)
                    IconButton(
                        onClick = {
                            if (swipedPhotos.isNotEmpty()) {
                                val previous = swipedPhotos.first()
                                viewModel.restoreSwipedPhoto(previous)
                                Toast.makeText(context, "Last swipe undone!", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "No swipes to undo yet!", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = swipedPhotos.isNotEmpty(),
                        modifier = Modifier
                            .size(56.dp)
                            .border(BorderStroke(2.dp, Color(0xFFCAC4D0)), shape = CircleShape)
                            .background(Color.White, shape = CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.History,
                            contentDescription = "Undo swipe action",
                            tint = if (swipedPhotos.isNotEmpty()) Color(0xFF49454F) else Color(0xFFCAC4D0),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(20.dp))

                    // Delete Stamp Button (FFDAD6 light red, delete symbol, 28dp rounded)
                    Button(
                        onClick = {
                            viewModel.swipePhoto(topPhoto, isKeep = false)
                        },
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFFFDAD6),
                            contentColor = Color(0xFF410002)
                        ),
                        modifier = Modifier
                            .size(80.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Swipe left trash",
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(16.dp))

                    // Keep Stamp Button (E8DEF8 light purple, check symbol, 28dp rounded)
                    Button(
                        onClick = {
                            viewModel.swipePhoto(topPhoto, isKeep = true)
                        },
                        shape = RoundedCornerShape(28.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFE8DEF8),
                            contentColor = Color(0xFF1D192B)
                        ),
                        modifier = Modifier
                            .size(80.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Swipe right keep",
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(20.dp))

                    // Star Toggle Alternate folder mode switch
                    IconButton(
                        onClick = {
                            val permissionCheck = ContextCompat.checkSelfPermission(context, requiredPermission)
                            if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
                                if (isShowingDemo) {
                                    viewModel.loadGallery(context)
                                    Toast.makeText(context, "Loaded system photos!", Toast.LENGTH_SHORT).show()
                                } else {
                                    viewModel.activateDemoMode()
                                    Toast.makeText(context, "Switched to stock demo photos!", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                permissionLauncher.launch(requiredPermission)
                            }
                        },
                        modifier = Modifier
                            .size(56.dp)
                            .border(BorderStroke(2.dp, Color(0xFFCAC4D0)), shape = CircleShape)
                            .background(Color.White, shape = CircleShape)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Star alternate mode switch",
                            tint = Color(0xFF49454F),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(16.dp))
            }

            // 5. Sleek Bottom Tab Navigation Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(80.dp)
                    .background(Color(0xFFF3EDF7))
                    .border(BorderStroke(1.dp, Color(0xFFCAC4D0)))
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Tab 1: Swipe mode (Active)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clickable {
                            Toast.makeText(context, "Already in swipe mode", Toast.LENGTH_SHORT).show()
                        }
                ) {
                    Box(
                        modifier = Modifier
                            .background(Color(0xFFE8DEF8), shape = RoundedCornerShape(100.dp))
                            .padding(horizontal = 20.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Style,
                            contentDescription = "Swipe Mode",
                            tint = Color(0xFF1D192B),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = "Swipe",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF1D192B)
                    )
                }

                // Tab 2: Trash Can (Triggers Bottom Sheet drawer)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clickable {
                            showTrashCan = true
                        }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        BadgedBox(
                            badge = {
                                if (trashPhotos.isNotEmpty()) {
                                    Badge(containerColor = Color(0xFFB3261E)) {
                                        Text(text = trashPhotos.size.toString(), color = Color.White)
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.DeleteSweep,
                                contentDescription = "View Trash",
                                tint = Color(0xFF49454F),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Text(
                        text = "Trash (${trashPhotos.size})",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF49454F)
                    )
                }

                // Tab 3: Folder/Source Switcher
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        .clickable {
                            val permissionCheck = ContextCompat.checkSelfPermission(context, requiredPermission)
                            if (permissionCheck == PackageManager.PERMISSION_GRANTED) {
                                if (isShowingDemo) {
                                    viewModel.loadGallery(context)
                                    Toast.makeText(context, "Showing Device Camera Gallery", Toast.LENGTH_SHORT).show()
                                } else {
                                    viewModel.activateDemoMode()
                                    Toast.makeText(context, "Showing Demo Stock Sandbox", Toast.LENGTH_SHORT).show()
                                }
                            } else {
                                permissionLauncher.launch(requiredPermission)
                            }
                        }
                ) {
                    Box(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Folder,
                            contentDescription = "Switch library folder",
                            tint = Color(0xFF49454F),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Text(
                        text = "Folders",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF49454F)
                    )
                }
            }
        }

        // 4. Trash can Bottom Sheet drawer
        if (showTrashCan) {
            TrashCanBottomSheet(
                trashPhotos = trashPhotos,
                onDismissRequest = { showTrashCan = false },
                onRestore = { photo ->
                    viewModel.restoreSwipedPhoto(photo)
                    Toast.makeText(context, "Restored to swipe deck!", Toast.LENGTH_SHORT).show()
                },
                onDeletePermanently = { photo ->
                    activePendingDeletePhoto = photo
                    isBatchPurging = false
                    viewModel.permanentlyDeletePhoto(context, photo) { pendingIntent ->
                        // System prompts delete approval dialog window (API 29+)
                        try {
                            deleteIntentLauncher.launch(
                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                            )
                        } catch (e: IntentSender.SendIntentException) {
                            Log.e("MainActivity", "Error launching pending delete intent", e)
                        }
                    }
                },
                onEmptyTrash = {
                    isBatchPurging = true
                    viewModel.emptyTrash(context, trashPhotos) { pendingIntent ->
                        try {
                            deleteIntentLauncher.launch(
                                IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                            )
                        } catch (e: IntentSender.SendIntentException) {
                            Log.e("MainActivity", "Error launching batch delete intent", e)
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun LargeSwipeButton(
    imageVector: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tintColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        border = BorderStroke(1.dp, tintColor.copy(alpha = 0.2f))
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = imageVector,
                contentDescription = contentDescription,
                tint = tintColor,
                modifier = Modifier.size(32.dp)
            )
        }
    }
}

@Composable
fun FinishedQueueStateView(
    totalSwiped: Int,
    keepCount: Int,
    trashCount: Int,
    isDemo: Boolean,
    onReset: () -> Unit,
    onOpenTrash: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(64.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Inbox Zero!",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "You've successfully swiped through all loaded photos. Rest easy—your desk is clean!",
                textAlign = TextAlign.Center,
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 20.sp
            )

            Spacer(modifier = Modifier.height(24.dp))

            // Action statistics
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = keepCount.toString(),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Green
                    )
                    Text("Kept", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Divider(
                    modifier = Modifier
                        .height(36.dp)
                        .width(1.dp),
                    color = MaterialTheme.colorScheme.outline
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = trashCount.toString(),
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.Red
                    )
                    Text("In Trash", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(modifier = Modifier.height(32.dp))

            // Refresh buttons
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Button(
                    onClick = onReset,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Restart Swiping",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Swipe All Over Again", fontWeight = FontWeight.Bold)
                }

                if (trashCount > 0) {
                    OutlinedButton(
                        onClick = onOpenTrash,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Review Trash",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Open Trash Can to Purge")
                    }
                }
            }
        }
    }
}
