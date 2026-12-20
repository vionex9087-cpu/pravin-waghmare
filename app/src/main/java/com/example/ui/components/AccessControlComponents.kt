package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import com.example.ui.icons.AdminPanelSettings
import com.example.ui.icons.Badge
import com.example.ui.icons.Security
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AccessPermissionResolver
import com.example.data.DesignationCatalog
import com.example.ui.model.DashboardModule
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.TargetBlue
import com.example.ui.theme.UserFormGreen

@Composable
fun DesignationDropdownSelector(
    designation: String,
    onDesignationChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    val isPreset = DesignationCatalog.isPreset(designation)
    var customMode by remember(designation) {
        mutableStateOf(
            designation.equals(DesignationCatalog.OTHER_OPTION, ignoreCase = true) ||
                (designation.isNotBlank() && !isPreset)
        )
    }

    val dropdownDisplay = when {
        customMode -> DesignationCatalog.OTHER_OPTION
        designation.isBlank() -> "Select Designation"
        else -> designation
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { expanded = true }
                    .testTag("designation_dropdown_trigger")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Badge,
                        contentDescription = null,
                        tint = BrandCrimson,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.um_designation_label),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = dropdownDisplay,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.heightIn(max = 340.dp)
            ) {
                DesignationCatalog.options.forEach { option ->
                    val isSelected = if (option == DesignationCatalog.OTHER_OPTION) {
                        customMode
                    } else {
                        !customMode && designation.equals(option, ignoreCase = true)
                    }
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = option,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                    color = if (isSelected) BrandCrimson else MaterialTheme.colorScheme.onSurface
                                )
                                if (option == DesignationCatalog.OWNER) {
                                    Surface(
                                        shape = RoundedCornerShape(99.dp),
                                        color = BrandCrimson.copy(alpha = 0.12f)
                                    ) {
                                        Text(
                                            text = "ADMIN",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = BrandCrimsonDark,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        },
                        onClick = {
                            expanded = false
                            if (option == DesignationCatalog.OTHER_OPTION) {
                                customMode = true
                                if (DesignationCatalog.isPreset(designation)) {
                                    onDesignationChange("")
                                }
                            } else {
                                customMode = false
                                onDesignationChange(option)
                            }
                        }
                    )
                }
            }
        }

        if (customMode) {
            OutlinedTextField(
                value = if (designation == DesignationCatalog.OTHER_OPTION) "" else designation,
                onValueChange = { onDesignationChange(it) },
                label = { Text(stringResource(R.string.um_custom_designation_label)) },
                placeholder = { Text("Type custom designation (e.g. Territory Manager)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("custom_designation_input")
            )
        }
    }
}

@Composable
fun DynamicAccessModePermissionPanel(
    selectedModuleIds: Set<String>,
    isOwnerAdmin: Boolean,
    onSelectionChange: (Set<String>) -> Unit,
    modifier: Modifier = Modifier
) {
    val allModules = remember { AccessPermissionResolver.allAvailableModules() }
    val allIds = remember(allModules) { allModules.map { it.id }.toSet() }
    val effectiveSelection = if (isOwnerAdmin) allIds else selectedModuleIds.intersect(allIds)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Security,
                    contentDescription = null,
                    tint = BrandCrimson,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.um_access_mode_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isOwnerAdmin) {
                            "Owner designation has full access to all ${allModules.size} modules"
                        } else {
                            "${effectiveSelection.size} of ${allModules.size} modules enabled (updates dynamically)"
                        },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isOwnerAdmin) BrandCrimsonDark else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (isOwnerAdmin) BrandCrimson.copy(alpha = 0.12f) else UserFormGreen.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = "${effectiveSelection.size}/${allModules.size}",
                        color = if (isOwnerAdmin) BrandCrimsonDark else UserFormGreen,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (!isOwnerAdmin) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { onSelectionChange(allIds) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("access_select_all_button")
                    ) {
                        Text(
                            text = stringResource(R.string.um_select_all),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    TextButton(
                        onClick = { onSelectionChange(emptySet()) },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                            .testTag("access_clear_all_button")
                    ) {
                        Text(
                            text = stringResource(R.string.um_clear_all),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = BrandCrimson
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(BrandCrimson.copy(alpha = 0.08f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AdminPanelSettings,
                        contentDescription = null,
                        tint = BrandCrimsonDark,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Primary Owner Admin — Full System Control",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = BrandCrimsonDark
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Dynamically render every module from DashboardModule.entries in a responsive 1 or 2 column layout
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val twoColumns = maxWidth >= 460.dp
                if (twoColumns) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        allModules.chunked(2).forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { module ->
                                    ModulePermissionCheckboxRow(
                                        module = module,
                                        checked = module.id in effectiveSelection,
                                        enabled = !isOwnerAdmin,
                                        onToggle = { isChecked ->
                                            val updated = if (isChecked) {
                                                effectiveSelection + module.id
                                            } else {
                                                effectiveSelection - module.id
                                            }
                                            onSelectionChange(updated)
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        allModules.forEach { module ->
                            ModulePermissionCheckboxRow(
                                module = module,
                                checked = module.id in effectiveSelection,
                                enabled = !isOwnerAdmin,
                                onToggle = { isChecked ->
                                    val updated = if (isChecked) {
                                        effectiveSelection + module.id
                                    } else {
                                        effectiveSelection - module.id
                                    }
                                    onSelectionChange(updated)
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ModulePermissionCheckboxRow(
    module: DashboardModule,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val label = stringResource(module.titleRes)
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled) { onToggle(!checked) }
            .testTag("perm_checkbox_${module.id}"),
        shape = RoundedCornerShape(10.dp),
        color = if (checked) module.badgeBgColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        border = BorderStroke(
            width = if (checked) 1.2.dp else 0.7.dp,
            color = if (checked) module.iconColor.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                onCheckedChange = if (enabled) { v -> onToggle(v) } else null,
                enabled = enabled,
                colors = CheckboxDefaults.colors(
                    checkedColor = TargetBlue,
                    checkmarkColor = Color.White
                )
            )
            ModuleIcon(
                module = module,
                tint = module.iconColor,
                size = 20.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                fontSize = 13.5.sp,
                fontWeight = if (checked) FontWeight.ExtraBold else FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (checked) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = UserFormGreen,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
            }
        }
    }
}
