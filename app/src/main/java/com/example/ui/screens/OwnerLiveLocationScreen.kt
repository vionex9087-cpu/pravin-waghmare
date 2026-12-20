package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.DailyPunchLogRecord
import com.example.data.IndependentLocationPinRecord
import com.example.data.OperationsAccessHelper
import com.example.data.UserFormRecord
import com.example.data.UserLiveLocationRecord
import com.example.data.UserProfile
import com.example.ui.icons.LocationOn
import com.example.ui.icons.MyLocation
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.CollectionsEmerald
import com.example.ui.theme.LocationOrange
import com.example.ui.theme.TargetBlue
import com.example.ui.theme.TravelingAmber
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class OfficerTimelineEntry(
    val id: String,
    val label: String,
    val detail: String,
    val latitude: Double,
    val longitude: Double,
    val timestampMillis: Long,
    val badgeColor: Color
)

private data class OfficerLocationSummary(
    val key: String,
    val fullName: String,
    val designation: String,
    val mobile: String,
    val currentLocation: OfficerTimelineEntry?,
    val timeline: List<OfficerTimelineEntry>
)

private fun isValidGps(lat: Double, lng: Double): Boolean =
    lat != 0.0 && lng != 0.0 && lat in -90.0..90.0 && lng in -180.0..180.0

private fun matchesOfficer(
    targetId: String,
    targetName: String,
    recordUserId: String,
    recordName: String
): Boolean {
    if (targetId.isNotBlank() && recordUserId.isNotBlank() && targetId == recordUserId) return true
    val normTarget = OperationsAccessHelper.normalizeNameForMatch(targetName)
    val normRecord = OperationsAccessHelper.normalizeNameForMatch(recordName)
    return normTarget.isNotBlank() && normTarget == normRecord
}

@Composable
fun OwnerLiveLocationScreen(
    userProfile: UserProfile,
    liveLocations: List<UserLiveLocationRecord>,
    onRefreshMyLocation: () -> Unit,
    onBack: () -> Unit,
    officers: List<UserFormRecord> = emptyList(),
    punchLogs: List<DailyPunchLogRecord> = emptyList(),
    locationPins: List<IndependentLocationPinRecord> = emptyList()
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val expandedKeys = remember { mutableStateMapOf<String, Boolean>() }
    val timeFormatter = remember { SimpleDateFormat("dd MMM, hh:mm a", Locale.US) }

    if (!OperationsAccessHelper.isHiddenLocationOwner(userProfile)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = BrandCrimson, modifier = Modifier.size(44.dp))
                Text("Access Restricted", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                Button(onClick = onBack, colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson)) {
                    Text("Back")
                }
            }
        }
        return
    }

    val summaries = remember(officers, liveLocations, punchLogs, locationPins) {
        val result = mutableListOf<OfficerLocationSummary>()
        val matchedLiveIds = mutableSetOf<String>()

        val fieldOfficers = officers.filter { !OperationsAccessHelper.isOwnerRecord(it) }
        fieldOfficers.forEach { officer ->
            val timeline = mutableListOf<OfficerTimelineEntry>()

            liveLocations.filter {
                matchesOfficer(officer.id, officer.fullName, it.userId, it.fullName)
            }.forEach { live ->
                matchedLiveIds.add(live.userId)
                if (isValidGps(live.latitude, live.longitude)) {
                    timeline.add(
                        OfficerTimelineEntry(
                            id = "live_${live.userId}_${live.updatedAtMillis}",
                            label = "Live Ping",
                            detail = live.addressHint.ifBlank { "Device GPS update" },
                            latitude = live.latitude,
                            longitude = live.longitude,
                            timestampMillis = live.updatedAtMillis,
                            badgeColor = CollectionsEmerald
                        )
                    )
                }
            }

            punchLogs.filter {
                matchesOfficer(officer.id, officer.fullName, it.userId, it.officerName)
            }.forEach { punch ->
                if (isValidGps(punch.openingLat, punch.openingLng)) {
                    timeline.add(
                        OfficerTimelineEntry(
                            id = "pin_${punch.id}",
                            label = "Punch In",
                            detail = punch.routePlaces.ifBlank { punch.dateLabel.ifBlank { "Opening KM ${punch.openingKm}" } },
                            latitude = punch.openingLat,
                            longitude = punch.openingLng,
                            timestampMillis = punch.openingTimeMillis.takeIf { it > 0L } ?: punch.createdAtMillis,
                            badgeColor = TargetBlue
                        )
                    )
                }
                if (isValidGps(punch.closingLat, punch.closingLng)) {
                    timeline.add(
                        OfficerTimelineEntry(
                            id = "pout_${punch.id}",
                            label = "Punch Out",
                            detail = punch.routePlaces.ifBlank { punch.dateLabel.ifBlank { "Closing KM ${punch.closingKm}" } },
                            latitude = punch.closingLat,
                            longitude = punch.closingLng,
                            timestampMillis = punch.closingTimeMillis.takeIf { it > 0L } ?: punch.updatedAtMillis,
                            badgeColor = BrandCrimson
                        )
                    )
                }
            }

            locationPins.filter {
                matchesOfficer(officer.id, officer.fullName, it.userId, it.capturedByName)
            }.forEach { pin ->
                if (isValidGps(pin.latitude, pin.longitude)) {
                    val place = listOfNotNull(
                        pin.shopName.takeIf { it.isNotBlank() },
                        pin.village.takeIf { it.isNotBlank() },
                        pin.taluka.takeIf { it.isNotBlank() }
                    ).joinToString(" • ").ifBlank { "Visit Location Pin" }
                    timeline.add(
                        OfficerTimelineEntry(
                            id = "visit_${pin.id}",
                            label = "Visit Pin",
                            detail = place,
                            latitude = pin.latitude,
                            longitude = pin.longitude,
                            timestampMillis = pin.updatedAtMillis.takeIf { it > 0L } ?: pin.createdAtMillis,
                            badgeColor = LocationOrange
                        )
                    )
                }
            }

            val sorted = timeline.sortedByDescending { it.timestampMillis }
            result.add(
                OfficerLocationSummary(
                    key = "off_${officer.id.ifBlank { officer.fullName }}",
                    fullName = officer.fullName.ifBlank { "Officer" },
                    designation = officer.designation.ifBlank { "Field Officer" },
                    mobile = officer.mobileNo.ifBlank { officer.altWhatsapp },
                    currentLocation = sorted.firstOrNull(),
                    timeline = sorted
                )
            )
        }

        // Include any live GPS records whose userId didn't match an officer form row
        liveLocations.filter { it.userId !in matchedLiveIds }.forEach { live ->
            val current = if (isValidGps(live.latitude, live.longitude)) {
                OfficerTimelineEntry(
                    id = "live_${live.userId}_${live.updatedAtMillis}",
                    label = "Live Ping",
                    detail = live.addressHint.ifBlank { "Device GPS update" },
                    latitude = live.latitude,
                    longitude = live.longitude,
                    timestampMillis = live.updatedAtMillis,
                    badgeColor = CollectionsEmerald
                )
            } else null
            result.add(
                OfficerLocationSummary(
                    key = "live_${live.userId}",
                    fullName = live.fullName.ifBlank { "Officer" },
                    designation = live.designation.ifBlank { "Officer" },
                    mobile = "",
                    currentLocation = current,
                    timeline = listOfNotNull(current)
                )
            )
        }

        result.sortedWith(
            compareByDescending<OfficerLocationSummary> { it.currentLocation?.timestampMillis ?: 0L }
                .thenBy { it.fullName.lowercase(Locale.ROOT) }
        )
    }

    val activePoints = remember(summaries) {
        summaries.mapNotNull { s ->
            s.currentLocation?.let { Triple(it.latitude, it.longitude, s.fullName) }
        }
    }

    fun formatFreshness(millis: Long): String {
        if (millis <= 0L) return "Unknown time"
        val diffMin = ((System.currentTimeMillis() - millis) / 60_000L).coerceAtLeast(0L)
        return when {
            diffMin <= 2L -> "Active now"
            diffMin < 60L -> "${diffMin}m ago"
            diffMin < 1440L -> "${diffMin / 60L}h ago"
            else -> timeFormatter.format(Date(millis))
        }
    }

    fun openInMaps(lat: Double, lng: Double, label: String) {
        val uri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(label)})")
        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("owner_live_location_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("owner_loc_back_button")) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Team Live Locations", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                            Text(
                                "${summaries.size} Officers • ${activePoints.size} with synced GPS",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                onRefreshMyLocation()
                                scope.launch { snackbarHostState.showSnackbar("Refreshing GPS & syncing team locations") }
                            }
                        ) {
                            Icon(Icons.Outlined.MyLocation, contentDescription = "Refresh Location", tint = TargetBlue)
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
        ) {
            if (activePoints.isNotEmpty()) {
                CoordinateRadarPlotCard(
                    points = activePoints,
                    pinColor = TargetBlue,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }

            if (summaries.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No officers or GPS pings synced yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items = summaries, key = { it.key }) { summary ->
                        val isExpanded = expandedKeys[summary.key] == true
                        val current = summary.currentLocation
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("officer_loc_card_${summary.key}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (current != null) CollectionsEmerald.copy(alpha = 0.14f)
                                                else MaterialTheme.colorScheme.surfaceVariant
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.LocationOn,
                                            contentDescription = null,
                                            tint = if (current != null) CollectionsEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${summary.fullName} (${summary.designation})",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 13.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (summary.mobile.isNotBlank()) {
                                            Text(
                                                text = summary.mobile,
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (current != null) {
                                            if (current.detail.isNotBlank()) {
                                                Text(
                                                    text = "${current.label}: ${current.detail}",
                                                    fontSize = 11.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = "${String.format(Locale.US, "%.4f, %.4f", current.latitude, current.longitude)} • ${formatFreshness(current.timestampMillis)}",
                                                fontSize = 11.sp,
                                                color = CollectionsEmerald,
                                                fontWeight = FontWeight.Bold
                                            )
                                        } else {
                                            Text(
                                                text = "No GPS ping synced yet",
                                                fontSize = 11.sp,
                                                color = TravelingAmber,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    if (current != null) {
                                        TextButton(
                                            onClick = { openInMaps(current.latitude, current.longitude, summary.fullName) },
                                            modifier = Modifier.minimumInteractiveComponentSize()
                                        ) {
                                            Text("Open Maps", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }

                                if (summary.timeline.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { expandedKeys[summary.key] = !isExpanded }
                                            .padding(horizontal = 4.dp, vertical = 4.dp)
                                            .testTag("officer_timeline_toggle_${summary.key}"),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Timeline (${summary.timeline.size})",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = TargetBlue
                                        )
                                        Icon(
                                            imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                            contentDescription = if (isExpanded) "Collapse timeline" else "Expand timeline",
                                            tint = TargetBlue
                                        )
                                    }

                                    AnimatedVisibility(visible = isExpanded) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            summary.timeline.take(25).forEach { entry ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(10.dp)
                                                            .clip(CircleShape)
                                                            .background(entry.badgeColor)
                                                    )
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                        ) {
                                                            Text(
                                                                text = entry.label,
                                                                fontSize = 11.5.sp,
                                                                fontWeight = FontWeight.ExtraBold,
                                                                color = entry.badgeColor
                                                            )
                                                            Text(
                                                                text = timeFormatter.format(Date(entry.timestampMillis)),
                                                                fontSize = 10.5.sp,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                        if (entry.detail.isNotBlank()) {
                                                            Text(
                                                                text = entry.detail,
                                                                fontSize = 11.sp,
                                                                color = MaterialTheme.colorScheme.onSurface,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        Text(
                                                            text = String.format(Locale.US, "%.4f, %.4f", entry.latitude, entry.longitude),
                                                            fontSize = 10.sp,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    TextButton(
                                                        onClick = { openInMaps(entry.latitude, entry.longitude, "${summary.fullName} - ${entry.label}") },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                        modifier = Modifier.minimumInteractiveComponentSize()
                                                    ) {
                                                        Text("Maps", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
