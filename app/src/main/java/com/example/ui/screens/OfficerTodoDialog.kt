package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.data.LiveVerificationSnapshot
import com.example.data.OfficerTodoItem
import com.example.data.OfficerTodoStore
import com.example.ui.theme.AppFontFamily
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.CollectionsEmerald
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.TargetBlue
import com.example.ui.theme.TravelingAmber
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.UUID

@Composable
fun OfficerTodoScreen(
    userId: String,
    userName: String,
    liveSnapshot: LiveVerificationSnapshot,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("officer_todo_screen"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = 1.dp
            ) {
                Column(modifier = Modifier.statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("todo_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.cd_back)
                            )
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Daily Todo List",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (userName.isNotBlank()) {
                                Text(
                                    text = userName,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            OfficerTodoContent(
                userId = userId,
                liveSnapshot = liveSnapshot,
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
            )
        }
    }
}

@Composable
fun OfficerTodoDialog(
    userId: String,
    userName: String,
    liveSnapshot: LiveVerificationSnapshot,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .imePadding()
                .testTag("officer_todo_dialog"),
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BrandCrimson.copy(alpha = 0.08f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Daily Todo List",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandCrimson
                        )
                        Text(
                            text = userName.ifBlank { "Officer" },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Todo List")
                    }
                }
                OfficerTodoContent(
                    userId = userId,
                    liveSnapshot = liveSnapshot,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                )
                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Done", fontWeight = FontWeight.ExtraBold, fontSize = 13.5.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun OfficerTodoContent(
    userId: String,
    liveSnapshot: LiveVerificationSnapshot,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val dateFmt = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US) }
    val displayFmt = remember { SimpleDateFormat("dd MMM yyyy", Locale.US) }

    var selectedDayOffset by remember { mutableStateOf(0) }
    val selectedDateKey = remember(selectedDayOffset) {
        Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, selectedDayOffset) }.time.let { dateFmt.format(it) }
    }
    val selectedDateDisplay = remember(selectedDayOffset) {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, selectedDayOffset) }
        if (selectedDayOffset == 0) "Today (${displayFmt.format(cal.time)})" else displayFmt.format(cal.time)
    }

    val items = remember(userId, selectedDateKey) {
        mutableStateListOf<OfficerTodoItem>().apply {
            addAll(OfficerTodoStore.loadForDate(context, userId, selectedDateKey))
        }
    }
    var customActivityText by remember { mutableStateOf("") }

    fun persistAll() {
        OfficerTodoStore.saveForDate(context, userId, selectedDateKey, items.toList())
    }

    val score = remember(items.toList(), liveSnapshot, selectedDayOffset) {
        OfficerTodoStore.calculateVerifiedScore(
            items = items.toList(),
            snapshot = if (selectedDayOffset == 0) liveSnapshot else LiveVerificationSnapshot()
        )
    }
    val scoreColor = when {
        score.totalScorePercent >= 85 -> CollectionsEmerald
        score.totalScorePercent >= 65 -> TargetBlue
        score.totalScorePercent >= 40 -> TravelingAmber
        else -> LogoutRed
    }

    Column(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { selectedDayOffset -= 1 },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp)
                ) { Text("← Prev", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
                Text(
                    text = selectedDateDisplay,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                OutlinedButton(
                    onClick = { if (selectedDayOffset < 0) selectedDayOffset += 1 },
                    enabled = selectedDayOffset < 0,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(36.dp)
                ) { Text("Next →", fontSize = 11.5.sp, fontWeight = FontWeight.Bold) }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = scoreColor.copy(alpha = 0.1f),
                border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Verified Performance Rating",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = scoreColor
                        )
                        Text(
                            text = buildString {
                                append("Verified: ${score.verifiedCount}")
                                if (score.unverifiedYesCount > 0) {
                                    append(" • Unverified Yes: ${score.unverifiedYesCount}")
                                }
                            },
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${score.totalScorePercent}%",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = scoreColor
                        )
                        Text(
                            text = score.gradeLabel,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = scoreColor
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = customActivityText,
                    onValueChange = { customActivityText = it },
                    placeholder = { Text("Add custom activity...", fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("todo_custom_input")
                )
                Button(
                    onClick = {
                        val title = customActivityText.trim()
                        if (title.isNotEmpty()) {
                            items += OfficerTodoItem(
                                id = "custom_${UUID.randomUUID().toString().take(8)}",
                                title = title,
                                weight = 5,
                                isCustom = true,
                                updatedAtStamp = OfficerTodoStore.nowStamp()
                            )
                            customActivityText = ""
                            persistAll()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TargetBlue),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("todo_custom_add_button")
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = "Add Activity", modifier = Modifier.size(18.dp))
                }
            }
        }

        HorizontalDivider()

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(items = items, key = { _, item -> item.id }) { idx, item ->
                val appCheck = if (selectedDayOffset == 0) {
                    OfficerTodoStore.isVerifiedAgainstApp(item, liveSnapshot)
                } else null
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        when (item.completed) {
                            true -> CollectionsEmerald.copy(alpha = 0.45f)
                            false -> LogoutRed.copy(alpha = 0.35f)
                            null -> MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "${idx + 1}. ${item.title}",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        items[idx] = item.copy(
                                            completed = true,
                                            updatedAtStamp = OfficerTodoStore.nowStamp()
                                        )
                                        persistAll()
                                    }
                                    .testTag("todo_yes_${item.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (item.completed == true) CollectionsEmerald else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "Yes",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (item.completed == true) Color.White else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        items[idx] = item.copy(
                                            completed = false,
                                            updatedAtStamp = OfficerTodoStore.nowStamp()
                                        )
                                        persistAll()
                                    }
                                    .testTag("todo_no_${item.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (item.completed == false) LogoutRed else MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "No",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (item.completed == false) Color.White else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                if (item.remark.isEmpty()) {
                                    Text(
                                        text = "Add short note...",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = item.remark,
                                    onValueChange = { updated ->
                                        items[idx] = item.copy(
                                            remark = updated,
                                            updatedAtStamp = OfficerTodoStore.nowStamp()
                                        )
                                        persistAll()
                                    },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontFamily = AppFontFamily
                                    ),
                                    cursorBrush = SolidColor(BrandCrimson),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (item.completed == true && appCheck == true) {
                                Text(
                                    text = "✓ Verified",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = CollectionsEmerald
                                )
                            } else if (item.completed == true && appCheck == false) {
                                Text(
                                    text = "⚠ Pending",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = TravelingAmber
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}
