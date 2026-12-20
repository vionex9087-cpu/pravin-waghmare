package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.ui.icons.DeleteOutline
import com.example.ui.icons.Description
import com.example.ui.icons.FolderOpen
import com.example.ui.icons.PhotoCamera
import com.example.ui.icons.PhotoLibrary
import com.example.ui.icons.UploadFile
import com.example.ui.icons.Visibility
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.PriceListSky
import com.example.util.PhotoStorageHelper
import java.io.File

@Stable
class UniversalFilePickerState internal constructor(
    private val smartOpenAction: () -> Unit,
    private val uploadOpenAction: () -> Unit,
    private val directFilesOpenAction: () -> Unit
) {
    fun open() = smartOpenAction()
    fun openUploadSheet() = uploadOpenAction()
    fun openDirectFiles() = directFilesOpenAction()
}

/**
 * Play-Policy-compliant universal camera, photo, media & file picker (zero storage/camera permissions needed).
 * Supports direct Camera capture (`TakePicture` via FileProvider), Mobile Gallery Photos & Videos,
 * WhatsApp Documents/Media, Downloads, Drive, PDF, Excel, Word, CSV, and context-aware options when a photo
 * is already uploaded (View Full Photo / Change Photo / Remove Photo).
 */
@Composable
fun rememberUniversalFilePicker(
    title: String = "Select Photo, Video or File",
    subtitle: String = "Capture via Camera or select any Photo, Video, PDF, Excel, Word, CSV, or WPS Office file.",
    currentPhotoPath: String = "",
    enableCamera: Boolean = true,
    onRemovePhoto: (() -> Unit)? = null,
    onFilePicked: (Uri) -> Unit
): UniversalFilePickerState {
    val context = LocalContext.current
    val latestOnPicked by rememberUpdatedState(onFilePicked)
    val latestPhotoPath by rememberUpdatedState(currentPhotoPath)
    val latestOnRemove by rememberUpdatedState(onRemovePhoto)

    var showUploadChooserDialog by remember { mutableStateOf(false) }
    var showExistingPhotoOptions by remember { mutableStateOf(false) }
    var showFullPhotoPreview by remember { mutableStateOf(false) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var cameraErrorMsg by remember { mutableStateOf<String?>(null) }
    var fileValidationErrorMsg by remember { mutableStateOf<String?>(null) }

    fun deliverUri(uri: Uri?) {
        if (uri == null) return
        val validation = PhotoStorageHelper.validatePickedFile(context, uri)
        validation.onFailure { err ->
            fileValidationErrorMsg = err.message
                ?: "This file cannot be uploaded. Allowed: Photo, PDF, Excel, Word, CSV, Video (max 20 MB)."
            return
        }
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        latestOnPicked(uri)
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { captured ->
        val capturedUri = pendingCameraUri
        pendingCameraUri = null
        if (captured && capturedUri != null) {
            deliverUri(capturedUri)
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> deliverUri(uri) }

    val visualMediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> deliverUri(uri) }

    val getContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> deliverUri(uri) }

    fun launchCameraCapture() {
        runCatching {
            val camDir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
            val tempFile = File(camDir, "cam_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                tempFile
            )
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure {
            pendingCameraUri = null
            cameraErrorMsg = "Camera could not be opened on this device. Please select from Gallery or All Files."
        }
    }

    if (showUploadChooserDialog) {
        AlertDialog(
            onDismissRequest = { showUploadChooserDialog = false },
            title = {
                Text(
                    text = title,
                    fontWeight = FontWeight.ExtraBold,
                    color = BrandCrimsonDark
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_source_chooser_dialog"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Choose Camera or Gallery. Photo will auto-adjust to clear ID/Passport size.",
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (enableCamera) {
                        PickerSourceOptionCard(
                            icon = Icons.Outlined.PhotoCamera,
                            title = "Camera",
                            description = "Take a live photo using device camera",
                            tag = "picker_source_camera_button",
                            accentColor = BrandCrimsonDark,
                            onClick = {
                                showUploadChooserDialog = false
                                launchCameraCapture()
                            }
                        )
                    }
                    PickerSourceOptionCard(
                        icon = Icons.Outlined.PhotoLibrary,
                        title = "Gallery",
                        description = "Select a photo directly from mobile gallery",
                        tag = "picker_source_gallery_button",
                        accentColor = BrandCrimson,
                        onClick = {
                            showUploadChooserDialog = false
                            visualMediaLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showUploadChooserDialog = false }) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showExistingPhotoOptions && latestPhotoPath.isNotBlank()) {
        val previewBmp = remember(latestPhotoPath) {
            PhotoStorageHelper.decodeScaledBitmap(latestPhotoPath, 384)
        }
        AlertDialog(
            onDismissRequest = { showExistingPhotoOptions = false },
            title = {
                Text(
                    text = "Photo Options",
                    fontWeight = FontWeight.ExtraBold,
                    color = BrandCrimsonDark
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("photo_options_dialog"),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (previewBmp != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 110.dp, max = 160.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFF8FAFC)),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = previewBmp.asImageBitmap(),
                                contentDescription = "Uploaded Photo Preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 156.dp)
                            )
                        }
                    }

                    PickerSourceOptionCard(
                        icon = Icons.Outlined.Visibility,
                        title = "View Full Photo",
                        description = "Open enlarged photo preview",
                        tag = "photo_view_full_button",
                        onClick = {
                            showExistingPhotoOptions = false
                            showFullPhotoPreview = true
                        }
                    )

                    PickerSourceOptionCard(
                        icon = Icons.Outlined.PhotoCamera,
                        title = "Change / Upload New Photo",
                        description = "Choose from Gallery, File Manager, or Camera",
                        tag = "photo_change_button",
                        onClick = {
                            showExistingPhotoOptions = false
                            showUploadChooserDialog = true
                        }
                    )

                    if (latestOnRemove != null) {
                        PickerSourceOptionCard(
                            icon = Icons.Outlined.DeleteOutline,
                            title = "Remove Photo",
                            description = "Clear current photo from this form",
                            tag = "photo_remove_button",
                            accentColor = LogoutRed,
                            onClick = {
                                showExistingPhotoOptions = false
                                latestOnRemove?.invoke()
                            }
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showExistingPhotoOptions = false }) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (showFullPhotoPreview && latestPhotoPath.isNotBlank()) {
        val fullBmp = remember(latestPhotoPath) {
            PhotoStorageHelper.decodeScaledBitmap(latestPhotoPath, 1024)
        }
        AlertDialog(
            onDismissRequest = { showFullPhotoPreview = false },
            title = {
                Text(
                    text = "Uploaded Photo",
                    fontWeight = FontWeight.ExtraBold,
                    color = BrandCrimsonDark
                )
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp, max = 380.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0F172A).copy(alpha = 0.06f))
                        .testTag("photo_full_preview_dialog"),
                    contentAlignment = Alignment.Center
                ) {
                    if (fullBmp != null) {
                        Image(
                            bitmap = fullBmp.asImageBitmap(),
                            contentDescription = "Full Uploaded Photo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 370.dp)
                        )
                    } else {
                        Text(
                            text = "Preview unavailable",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showFullPhotoPreview = false
                        showUploadChooserDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
                ) {
                    Text("Change Photo", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showFullPhotoPreview = false }) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    if (cameraErrorMsg != null) {
        AlertDialog(
            onDismissRequest = { cameraErrorMsg = null },
            title = { Text("Camera Unavailable", fontWeight = FontWeight.Bold) },
            text = { Text(cameraErrorMsg.orEmpty()) },
            confirmButton = {
                Button(
                    onClick = {
                        cameraErrorMsg = null
                        showUploadChooserDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
                ) {
                    Text("Choose Files")
                }
            },
            dismissButton = {
                TextButton(onClick = { cameraErrorMsg = null }) {
                    Text("Close")
                }
            }
        )
    }

    if (fileValidationErrorMsg != null) {
        AlertDialog(
            onDismissRequest = { fileValidationErrorMsg = null },
            title = {
                Text(
                    text = "File Not Allowed",
                    fontWeight = FontWeight.ExtraBold,
                    color = BrandCrimsonDark
                )
            },
            text = {
                Text(
                    text = fileValidationErrorMsg.orEmpty(),
                    modifier = Modifier.testTag("file_validation_error_dialog")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        fileValidationErrorMsg = null
                        showUploadChooserDialog = true
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
                ) {
                    Text("Choose Another File", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { fileValidationErrorMsg = null }) {
                    Text("Close", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    return remember {
        UniversalFilePickerState(
            smartOpenAction = {
                if (latestPhotoPath.isNotBlank()) {
                    showExistingPhotoOptions = true
                } else {
                    showUploadChooserDialog = true
                }
            },
            uploadOpenAction = { showUploadChooserDialog = true },
            directFilesOpenAction = {
                runCatching {
                    openDocumentLauncher.launch(arrayOf("*/*"))
                }.onFailure {
                    runCatching { getContentLauncher.launch("*/*") }
                }
            }
        )
    }
}

@Composable
private fun PickerSourceOptionCard(
    icon: ImageVector,
    title: String,
    description: String,
    tag: String,
    accentColor: Color = BrandCrimson,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accentColor.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = description,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
