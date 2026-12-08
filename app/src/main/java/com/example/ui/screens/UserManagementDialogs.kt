package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import com.example.ui.icons.Badge
import com.example.ui.icons.Casino
import com.example.ui.icons.Description
import com.example.ui.icons.LockReset
import androidx.compose.material.icons.outlined.Person
import com.example.ui.icons.PictureAsPdf
import com.example.ui.icons.Visibility
import com.example.ui.icons.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import com.example.R
import com.example.data.AccessPermissionResolver
import com.example.data.DesignationCatalog
import com.example.data.EmployeeCodeGenerator
import com.example.data.UserFormRecord
import com.example.ui.components.DesignationDropdownSelector
import com.example.ui.components.DynamicAccessModePermissionPanel
import com.example.ui.model.DashboardModule
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.TargetBlue
import com.example.ui.theme.UserFormGreen
import com.example.ui.theme.UserFormGreenBg
import com.example.util.PasswordSecurity
import com.example.util.PhotoStorageHelper

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.ui.draw.clip
import com.example.data.FormDropdownCatalogs

@Composable
fun AddEditUserQuickDialog(
    existingRecord: UserFormRecord?,
    allUsers: List<UserFormRecord>,
    onDismiss: () -> Unit,
    onSave: (UserFormRecord) -> Unit,
    onOpenFullProfileForm: (UserFormRecord?) -> Unit
) {
    val isNew = existingRecord == null
    val otherUsers = remember(allUsers, existingRecord?.id) {
        allUsers.filter { it.id != existingRecord?.id }
    }
    val nextCodePair = remember(allUsers, existingRecord?.id) {
        if (existingRecord != null) {
            existingRecord.empCode.ifBlank { existingRecord.autoCodeLabel } to existingRecord.autoCodeLabel
        } else {
            EmployeeCodeGenerator.generateNextCodePair(allUsers)
        }
    }

    var fullName by remember { mutableStateOf(existingRecord?.fullName.orEmpty()) }
    var empCode by remember { mutableStateOf(nextCodePair.first) }
    var designation by remember {
        mutableStateOf(existingRecord?.designation?.ifBlank { DesignationCatalog.options[1] } ?: DesignationCatalog.options[1])
    }
    var centerHq by remember { mutableStateOf(existingRecord?.centerHq.orEmpty()) }
    var mobileNo by remember { mutableStateOf(existingRecord?.mobileNo.orEmpty()) }
    var emailId by remember { mutableStateOf(existingRecord?.emailId.orEmpty()) }
    var accountStatus by remember { mutableStateOf(existingRecord?.accountStatus?.ifBlank { "ACTIVE" } ?: "ACTIVE") }
    var statusDropdownExpanded by remember { mutableStateOf(false) }

    val initialLoginId = remember(existingRecord?.id) {
        existingRecord?.loginId?.takeIf { it.isNotBlank() }
            ?: EmployeeCodeGenerator.generateSimpleLoginId("", nextCodePair.first, otherUsers)
    }
    var loginId by remember { mutableStateOf(initialLoginId) }
    var loginIdManuallyEdited by remember { mutableStateOf(existingRecord != null) }

    var password by remember {
        mutableStateOf(if (isNew) PasswordSecurity.generateSimplePassword() else "")
    }
    var showPassword by remember { mutableStateOf(isNew) }

    val initialModules = remember(existingRecord?.id) {
        if (existingRecord != null) {
            AccessPermissionResolver.resolveAllowedModuleIds(existingRecord)
        } else {
            AccessPermissionResolver.defaultUserModuleIds()
        }
    }
    var selectedModules by remember { mutableStateOf(initialModules) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val isOwner = DesignationCatalog.isOwnerDesignation(designation)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isNew) stringResource(R.string.um_add_user) else stringResource(R.string.um_edit_user),
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = BrandCrimson.copy(alpha = 0.08f),
                    border = BorderStroke(1.dp, BrandCrimson.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Unique Code: ${nextCodePair.second}",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandCrimsonDark
                        )
                        if (!isNew && existingRecord != null) {
                            TextButton(
                                onClick = {
                                    onDismiss()
                                    onOpenFullProfileForm(existingRecord)
                                }
                            ) {
                                Text(stringResource(R.string.um_open_pdf_form), fontSize = 12.sp)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = fullName,
                    onValueChange = {
                        fullName = it
                        if (!loginIdManuallyEdited && isNew) {
                            loginId = EmployeeCodeGenerator.generateSimpleLoginId(it, empCode, otherUsers)
                        }
                        errorMsg = null
                    },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = empCode,
                    onValueChange = {
                        empCode = it
                        errorMsg = null
                    },
                    label = { Text("Employee Code (Unique)") },
                    leadingIcon = { Icon(Icons.Outlined.Badge, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                DesignationDropdownSelector(
                    designation = designation,
                    onDesignationChange = {
                        designation = it
                        if (DesignationCatalog.isOwnerDesignation(it)) {
                            selectedModules = AccessPermissionResolver.allModuleIds()
                        }
                    }
                )

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { statusDropdownExpanded = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(
                            text = "Account Status: $accountStatus",
                            color = if (accountStatus == "ACTIVE") UserFormGreen else BrandCrimson,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                    }
                    DropdownMenu(
                        expanded = statusDropdownExpanded,
                        onDismissRequest = { statusDropdownExpanded = false }
                    ) {
                        FormDropdownCatalogs.accountStatusOptions.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option,
                                        fontWeight = FontWeight.Bold,
                                        color = if (option == "ACTIVE") UserFormGreen else BrandCrimson
                                    )
                                },
                                onClick = {
                                    accountStatus = option
                                    statusDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = centerHq,
                        onValueChange = { centerHq = it },
                        label = { Text("Center / HQ") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = mobileNo,
                        onValueChange = { mobileNo = it.filter { c -> c.isDigit() || c == '+' }.take(14) },
                        label = { Text("Mobile") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = emailId,
                    onValueChange = { emailId = it },
                    label = { Text("Employee Gmail ID (for Cloud Sync)") },
                    placeholder = { Text("user@gmail.com") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = loginId,
                    onValueChange = {
                        loginId = it
                        loginIdManuallyEdited = true
                    },
                    label = { Text("Simple Login ID (Editable)") },
                    leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                loginId = EmployeeCodeGenerator.generateSimpleLoginId(fullName, empCode, otherUsers)
                                loginIdManuallyEdited = false
                            }
                        ) {
                            Icon(Icons.Outlined.Casino, contentDescription = "Generate simple Login ID")
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = {
                        Text(if (isNew) "Simple Password (min 4 chars)" else "New Password (leave blank to keep)")
                    },
                    trailingIcon = {
                        Row {
                            IconButton(
                                onClick = {
                                    password = PasswordSecurity.generateSimplePassword()
                                    showPassword = true
                                }
                            ) {
                                Icon(Icons.Outlined.Casino, contentDescription = "Generate simple password")
                            }
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = null
                                )
                            }
                        }
                    },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                DynamicAccessModePermissionPanel(
                    selectedModuleIds = selectedModules,
                    isOwnerAdmin = isOwner,
                    onSelectionChange = { selectedModules = it }
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = BrandCrimson,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = fullName.trim()
                    if (cleanName.isEmpty()) {
                        errorMsg = "Full Name is required"
                        return@Button
                    }
                    if (designation.trim().isEmpty()) {
                        errorMsg = "Please select or enter Designation"
                        return@Button
                    }
                    if (isNew && password.trim().length < 4) {
                        errorMsg = "Password must be at least 4 characters"
                        return@Button
                    }
                    val serializedMods = if (isOwner) {
                        AccessPermissionResolver.ALL_MARKER
                    } else {
                        AccessPermissionResolver.serializeModuleIds(selectedModules)
                    }
                    val summary = AccessPermissionResolver.formatAccessSummary(selectedModules, isOwner)
                    val record = (existingRecord ?: UserFormRecord(
                        autoCodeLabel = nextCodePair.second,
                        accountStatus = accountStatus
                    )).copy(
                        empCode = empCode.trim(),
                        fullName = cleanName,
                        designation = designation.trim(),
                        systemRole = DesignationCatalog.defaultSystemRoleFor(designation),
                        centerHq = centerHq.trim(),
                        mobileNo = mobileNo.trim(),
                        emailId = emailId.trim().lowercase(java.util.Locale.US),
                        loginId = loginId.trim().ifEmpty {
                            EmployeeCodeGenerator.generateSimpleLoginId(cleanName, empCode, otherUsers)
                        },
                        password = password.trim(),
                        accountStatus = accountStatus,
                        isOwnerAdmin = isOwner,
                        allowedModuleIds = serializedMods,
                        accessMode = summary
                    )
                    onSave(record)
                },
                colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
            ) {
                Text(stringResource(R.string.uf_save), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun ResetUserPasswordDialog(
    user: UserFormRecord,
    onDismiss: () -> Unit,
    onConfirmReset: (newPassword: String) -> Unit
) {
    var newPassword by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.LockReset, contentDescription = null, tint = BrandCrimson) },
        title = {
            Text(
                text = stringResource(R.string.um_reset_password),
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Set a new password for ${user.fullName.ifBlank { user.autoCodeLabel }} (${user.empCode.ifBlank { user.autoCodeLabel }}).",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = newPassword,
                    onValueChange = {
                        newPassword = it
                        errorMsg = null
                    },
                    label = { Text("New Password (min 4 chars)") },
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        newPassword = PasswordSecurity.generateSimplePassword()
                        errorMsg = null
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Casino, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Generate Simple Memorable Password", fontWeight = FontWeight.Bold)
                }
                if (errorMsg != null) {
                    Text(
                        text = errorMsg.orEmpty(),
                        color = BrandCrimson,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = newPassword.trim()
                    if (clean.length < 4) {
                        errorMsg = "Password must be at least 4 characters"
                    } else {
                        onConfirmReset(clean)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
            ) {
                Text("Update Password", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun ChangeDesignationDialog(
    user: UserFormRecord,
    onDismiss: () -> Unit,
    onConfirm: (newDesignation: String) -> Unit
) {
    var selected by remember(user.id) { mutableStateOf(user.designation.ifBlank { DesignationCatalog.options[1] }) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.um_change_designation),
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = user.fullName.ifBlank { user.autoCodeLabel },
                    fontWeight = FontWeight.Bold,
                    color = TargetBlue
                )
                DesignationDropdownSelector(
                    designation = selected,
                    onDesignationChange = {
                        selected = it
                        errorMsg = null
                    }
                )
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), color = BrandCrimson, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selected.trim().isEmpty()) {
                        errorMsg = "Please select or enter Designation"
                    } else {
                        onConfirm(selected.trim())
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
            ) {
                Text("Save Designation", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun ChangePermissionsDialog(
    user: UserFormRecord,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    val isOwner = user.isOwnerAdmin || DesignationCatalog.isOwnerDesignation(user.designation)
    var selectedIds by remember(user.id) {
        mutableStateOf(AccessPermissionResolver.resolveAllowedModuleIds(user))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.um_change_permissions),
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${user.fullName} (${user.designation.ifBlank { "Staff" }})",
                    fontWeight = FontWeight.Bold,
                    color = TargetBlue
                )
                DynamicAccessModePermissionPanel(
                    selectedModuleIds = selectedIds,
                    isOwnerAdmin = isOwner,
                    onSelectionChange = { selectedIds = it }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedIds) },
                colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
            ) {
                Text("Save Permissions", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

@Composable
fun ViewEmployeeDetailsDialog(
    user: UserFormRecord,
    isAdmin: Boolean = false,
    onDismiss: () -> Unit,
    onEditFullForm: () -> Unit,
    onSharePdf: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Employee Details",
                fontWeight = FontWeight.ExtraBold
            )
        },
        text = {
            EmployeeDetailContent(
                user = user,
                isAdmin = isAdmin,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 480.dp)
                    .verticalScroll(rememberScrollState()),
                onEditFullForm = {
                    onDismiss()
                    onEditFullForm()
                },
                onSharePdf = onSharePdf
            )
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)
            ) {
                Text("Close", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmployeeDetailContent(
    user: UserFormRecord,
    isAdmin: Boolean = false,
    onEditFullForm: () -> Unit,
    onSharePdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bmp = remember(user.photoPath) {
        PhotoStorageHelper.decodeScaledBitmap(user.photoPath, 200)
    }
    val allowedIds = remember(user.allowedModuleIds, user.designation, user.isOwnerAdmin, user.accessMode) {
        AccessPermissionResolver.resolveAllowedModuleIds(user)
    }
    val allowedModules = remember(allowedIds) {
        DashboardModule.entries.filter { it.id in allowedIds }
    }
    val isActive = user.accountStatus.equals("ACTIVE", ignoreCase = true)

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(UserFormGreenBg),
                contentAlignment = Alignment.Center
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = user.fullName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = UserFormGreen,
                        modifier = Modifier.size(30.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.fullName.ifBlank { "Unnamed Employee" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = "${user.designation.ifBlank { "Staff" }} • ${user.empCode.ifBlank { user.autoCodeLabel }}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = TargetBlue
                )
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (isActive) UserFormGreen.copy(alpha = 0.14f) else BrandCrimson.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = user.accountStatus,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isActive) UserFormGreen else BrandCrimsonDark,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        DetailPairRow("Auto Code", user.autoCodeLabel)
        if (isAdmin) {
            DetailPairRow("Login ID", user.loginId.ifBlank { "—" })
            val unsealedPw = remember(user.password) {
                PasswordSecurity.unsealAdminViewPassword(user.password)
            }
            var showDialogPassword by remember(user.id) { mutableStateOf(false) }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Password:",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(98.dp)
                )
                Text(
                    text = when {
                        unsealedPw.isNotBlank() && showDialogPassword -> unsealedPw
                        unsealedPw.isNotBlank() -> "••••••••"
                        else -> "Tap Profile Form to set"
                    },
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (unsealedPw.isNotBlank()) UserFormGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (unsealedPw.isNotBlank()) {
                    TextButton(onClick = { showDialogPassword = !showDialogPassword }) {
                        Text(
                            text = if (showDialogPassword) "Hide" else "Show",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
        DetailPairRow("Joining Date", user.joiningDate.ifBlank { "—" })
        DetailPairRow("Center / HQ", user.centerHq.ifBlank { user.villageCity.ifBlank { "—" } })
        DetailPairRow("Mobile / Alt", listOf(user.mobileNo, user.altWhatsapp).filter { it.isNotBlank() }.joinToString(" / ").ifBlank { "—" })
        DetailPairRow("Email", user.emailId.ifBlank { "—" })
        DetailPairRow("State", user.state.ifBlank { "—" })
        DetailPairRow("District", user.district.ifBlank { "—" })
        DetailPairRow("Tehsil", user.talukaTehsil.ifBlank { "—" })
        DetailPairRow("Village", user.villageCity.ifBlank { "—" })
        DetailPairRow("Pin Code", user.pinCode.ifBlank { "—" })
        if (user.fullAddress.isNotBlank()) {
            DetailPairRow("Full Address", user.fullAddress)
        }
        DetailPairRow("Aadhaar / PAN", "${user.aadhaarNo.ifBlank { "—" }} • ${user.panCardNo.ifBlank { "—" }}")
        DetailPairRow("Bank / IFSC", "${user.bankName.ifBlank { "—" }} (${user.ifscCode.ifBlank { "—" }})")
        DetailPairRow("Account No", user.accountNo.ifBlank { "—" })

        if (isAdmin) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "Enabled Modules (${allowedModules.size}/${DashboardModule.entries.size})",
                fontSize = 12.5.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                allowedModules.forEach { mod ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = mod.badgeBgColor.copy(alpha = 0.7f),
                        border = BorderStroke(0.8.dp, mod.iconColor.copy(alpha = 0.5f))
                    ) {
                        Text(
                            text = stringResource(mod.titleRes),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onSharePdf,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, TargetBlue),
                modifier = Modifier.weight(1f).height(46.dp)
            ) {
                Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, tint = TargetBlue, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("PDF", color = TargetBlue, fontWeight = FontWeight.Bold)
            }
            Button(
                onClick = onEditFullForm,
                colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.weight(1.3f).height(46.dp)
            ) {
                Icon(Icons.Outlined.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.um_open_pdf_form), fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun DetailPairRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "$label:",
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(98.dp)
        )
        Text(
            text = value,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}
