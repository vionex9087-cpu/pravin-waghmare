package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.ProfileUpdateRequest
import com.example.data.ProfileUpdateStatus
import com.example.data.UserFormRecord
import com.example.data.UserProfile
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.CollectionsEmerald
import com.example.ui.theme.LogoutRed
import com.example.ui.theme.TravelingAmber

/**
 * Dashboard Profile Form dialog for non-admin users.
 * Allows updating personal, address, ID, and bank details (login/access fields excluded).
 * Submitted changes apply only after approval by ASM or Admin.
 */
@Composable
fun ProfileFormDialog(
    userProfile: UserProfile,
    currentUserRecord: UserFormRecord?,
    latestRequest: ProfileUpdateRequest?,
    onSubmit: (ProfileUpdateRequest, (Result<Unit>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var fullName by remember(currentUserRecord?.id, userProfile.fullName) {
        mutableStateOf(currentUserRecord?.fullName?.ifBlank { userProfile.fullName } ?: userProfile.fullName)
    }
    var mobile by remember(currentUserRecord?.id) { mutableStateOf(currentUserRecord?.mobileNo.orEmpty()) }
    var altWhatsapp by remember(currentUserRecord?.id) { mutableStateOf(currentUserRecord?.altWhatsapp.orEmpty()) }
    var email by remember(currentUserRecord?.id) { mutableStateOf(currentUserRecord?.emailId.orEmpty()) }
    var dob by remember(currentUserRecord?.id) { mutableStateOf(currentUserRecord?.dateOfBirth.orEmpty()) }
    var address by remember(currentUserRecord?.id) { mutableStateOf(currentUserRecord?.fullAddress.orEmpty()) }
    var village by remember(currentUserRecord?.id) { mutableStateOf(currentUserRecord?.villageCity.orEmpty()) }
    var district by remember(currentUserRecord?.id) { mutableStateOf(currentUserRecord?.district.orEmpty()) }
    var pin by remember(currentUserRecord?.id) { mutableStateOf(currentUserRecord?.pinCode.orEmpty()) }
    var bankName by remember(currentUserRecord?.id) { mutableStateOf(currentUserRecord?.bankName.orEmpty()) }
    var accountNo by remember(currentUserRecord?.id) { mutableStateOf(currentUserRecord?.accountNo.orEmpty()) }
    var ifsc by remember(currentUserRecord?.id) { mutableStateOf(currentUserRecord?.ifscCode.orEmpty()) }
    var errorMsg by remember { mutableStateOf("") }
    var successMsg by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
                .testTag("dashboard_profile_form_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 8.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BrandCrimson.copy(alpha = 0.08f))
                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Profile Form",
                            fontSize = 16.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = BrandCrimson
                        )
                        Text(
                            text = "Sent to ASM / Admin for approval",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close Profile Form")
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (latestRequest != null && latestRequest.status == ProfileUpdateStatus.PENDING) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = TravelingAmber.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, TravelingAmber.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Pending Approval: ${latestRequest.summaryLine()}",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = TravelingAmber,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    } else if (latestRequest != null && latestRequest.status == ProfileUpdateStatus.APPROVED) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = CollectionsEmerald.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, CollectionsEmerald.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Last Update Approved",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = CollectionsEmerald,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    if (errorMsg.isNotBlank()) {
                        Text(errorMsg, fontSize = 12.sp, color = LogoutRed, fontWeight = FontWeight.Bold)
                    }
                    if (successMsg.isNotBlank()) {
                        Text(successMsg, fontSize = 12.sp, color = CollectionsEmerald, fontWeight = FontWeight.Bold)
                    }

                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text("Full Name *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_req_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = mobile,
                            onValueChange = { mobile = it.filter { ch -> ch.isDigit() }.take(10) },
                            label = { Text("Mobile *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("profile_req_mobile_input")
                        )
                        OutlinedTextField(
                            value = altWhatsapp,
                            onValueChange = { altWhatsapp = it.filter { ch -> ch.isDigit() }.take(10) },
                            label = { Text("WhatsApp") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = email,
                            onValueChange = { email = it },
                            label = { Text("Email ID") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dob,
                            onValueChange = { dob = it },
                            label = { Text("DOB") },
                            singleLine = true,
                            modifier = Modifier.weight(0.75f)
                        )
                    }
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Full Address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = village,
                            onValueChange = { village = it },
                            label = { Text("City / Village") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = district,
                            onValueChange = { district = it },
                            label = { Text("District") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = pin,
                            onValueChange = { pin = it.filter { ch -> ch.isDigit() }.take(6) },
                            label = { Text("PIN") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))
                    Text("Bank Details", fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = BrandCrimson)
                    OutlinedTextField(
                        value = bankName,
                        onValueChange = { bankName = it },
                        label = { Text("Bank Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = accountNo,
                            onValueChange = { accountNo = it.filter { ch -> ch.isDigit() }.take(18) },
                            label = { Text("Account No.") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = ifsc,
                            onValueChange = { ifsc = it.uppercase() },
                            label = { Text("IFSC") },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = {
                            errorMsg = ""
                            if (fullName.isBlank()) {
                                errorMsg = "Full Name is required"
                                return@Button
                            }
                            if (mobile.length < 10) {
                                errorMsg = "Enter a valid 10-digit mobile number"
                                return@Button
                            }
                            val req = ProfileUpdateRequest(
                                userId = currentUserRecord?.id?.ifBlank { userProfile.loggedInUserId } ?: userProfile.loggedInUserId,
                                requesterName = userProfile.fullName.ifBlank { fullName.trim() },
                                fullName = fullName.trim(),
                                mobileNo = mobile.trim(),
                                altWhatsapp = altWhatsapp.trim(),
                                emailId = email.trim(),
                                dateOfBirth = dob.trim(),
                                state = currentUserRecord?.state.orEmpty(),
                                fullAddress = address.trim(),
                                villageCity = village.trim(),
                                talukaTehsil = currentUserRecord?.talukaTehsil.orEmpty(),
                                district = district.trim(),
                                pinCode = pin.trim(),
                                aadhaarNo = currentUserRecord?.aadhaarNo.orEmpty(),
                                panCardNo = currentUserRecord?.panCardNo.orEmpty(),
                                bankName = bankName.trim(),
                                bankAddress = currentUserRecord?.bankAddress.orEmpty(),
                                accountNo = accountNo.trim(),
                                ifscCode = ifsc.trim().uppercase()
                            )
                            onSubmit(req) { res ->
                                if (res.isSuccess) {
                                    successMsg = "Submitted for ASM / Admin approval."
                                    onDismiss()
                                } else {
                                    errorMsg = res.exceptionOrNull()?.localizedMessage ?: "Failed to submit"
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("profile_req_submit_button")
                    ) {
                        Text("Submit for Approval", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
