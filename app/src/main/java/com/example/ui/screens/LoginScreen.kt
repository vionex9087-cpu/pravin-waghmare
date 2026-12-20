package com.example.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Phone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.UserProfile
import com.example.ui.components.AutoFitSingleLineText
import com.example.ui.components.BlackwormLogoMark
import com.example.ui.icons.CalendarMonth
import com.example.ui.icons.LockReset
import com.example.ui.icons.PersonAdd
import com.example.ui.icons.Storefront
import com.example.ui.icons.Visibility
import com.example.ui.icons.VisibilityOff
import com.example.ui.theme.BrandCrimson
import com.example.ui.theme.BrandCrimsonDark
import com.example.ui.theme.PriceListSky
import com.example.ui.viewmodel.GoogleSignInOutcome
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class AuthScreenStep {
    LANDING,
    REGISTER,
    LOGIN
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    userProfile: UserProfile,
    onRegister: (
        Context,
        fullName: String,
        mobileNumber: String,
        emailId: String,
        dateOfBirth: String,
        loginId: String,
        password: String,
        confirmPassword: String,
        companyName: String,
        linkGoogleCloud: Boolean,
        (Result<String>) -> Unit
    ) -> Unit,
    onLogin: (Context, loginId: String, password: String, (Result<String>) -> Unit) -> Unit,
    onForgotPassword: (
        Context,
        loginIdOrEmail: String,
        mobileNumber: String,
        dateOfBirth: String,
        newPassword: String,
        confirmPassword: String,
        verifyWithGoogle: Boolean,
        (Result<String>) -> Unit
    ) -> Unit,
    onSignInWithPhoneEmail: (Context, (Result<GoogleSignInOutcome>) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var currentStep by rememberSaveable { mutableStateOf(AuthScreenStep.LANDING) }
    var isBusy by rememberSaveable { mutableStateOf(false) }

    // Login state
    var loginId by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var showLoginPassword by rememberSaveable { mutableStateOf(false) }

    // Registration state
    var regFullName by rememberSaveable { mutableStateOf("") }
    var regMobile by rememberSaveable { mutableStateOf("") }
    var regEmail by rememberSaveable { mutableStateOf("") }
    var regDob by rememberSaveable { mutableStateOf("") }
    var regLoginId by rememberSaveable { mutableStateOf("") }
    var regPassword by rememberSaveable { mutableStateOf("") }
    var regConfirmPassword by rememberSaveable { mutableStateOf("") }
    var regCompanyName by rememberSaveable { mutableStateOf("") }
    var regLinkCloud by rememberSaveable { mutableStateOf(true) }
    var showRegPassword by rememberSaveable { mutableStateOf(false) }
    var showRegConfirmPassword by rememberSaveable { mutableStateOf(false) }
    var showRegDobPicker by remember { mutableStateOf(false) }

    // Forgot Password Dialog state
    var showForgotDialog by remember { mutableStateOf(false) }
    var forgotVerifyWithGoogle by rememberSaveable { mutableStateOf(false) }
    var forgotLoginOrEmail by rememberSaveable { mutableStateOf("") }
    var forgotMobile by rememberSaveable { mutableStateOf("") }
    var forgotDob by rememberSaveable { mutableStateOf("") }
    var forgotNewPassword by rememberSaveable { mutableStateOf("") }
    var forgotConfirmPassword by rememberSaveable { mutableStateOf("") }
    var showForgotNewPassword by rememberSaveable { mutableStateOf(false) }
    var showForgotConfirmPassword by rememberSaveable { mutableStateOf(false) }
    var showForgotDobPicker by remember { mutableStateOf(false) }
    var forgotErrorText by remember { mutableStateOf("") }

    BackHandler(enabled = currentStep != AuthScreenStep.LANDING && !isBusy) {
        currentStep = AuthScreenStep.LANDING
    }

    val companyHeaderName = if (userProfile.isRegistered) {
        userProfile.companyProfile.displayCompanyName
    } else {
        stringResource(R.string.company_name_upper)
    }
    val companyTagline = if (userProfile.isRegistered) {
        userProfile.companyProfile.displayTagline
    } else {
        stringResource(R.string.company_tagline)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
                .padding(18.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 480.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 3.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 22.dp, vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (currentStep) {
                        AuthScreenStep.LANDING -> {
                            Spacer(modifier = Modifier.height(4.dp))
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Box(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                                    BlackwormLogoMark(
                                        logoPathOverride = if (userProfile.isRegistered) userProfile.companyLogoPath else "",
                                        maxWidth = 128.dp,
                                        maxHeight = 76.dp
                                    )
                                }
                            }

                            AutoFitSingleLineText(
                                text = companyHeaderName,
                                color = BrandCrimsonDark,
                                maxFontSize = 18.sp,
                                minFontSize = 6.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("landing_company_name")
                            )

                            AutoFitSingleLineText(
                                text = companyTagline,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxFontSize = 12.sp,
                                minFontSize = 6.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )

                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
                                modifier = Modifier.padding(vertical = 4.dp)
                            )

                            Button(
                                onClick = { currentStep = AuthScreenStep.REGISTER },
                                colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("landing_new_registration_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.PersonAdd,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "New Registration",
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }

                            OutlinedButton(
                                onClick = { currentStep = AuthScreenStep.LOGIN },
                                border = BorderStroke(1.4.dp, BrandCrimson),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(54.dp)
                                    .testTag("landing_login_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = BrandCrimson,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Login",
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BrandCrimson
                                )
                            }

                            Spacer(modifier = Modifier.height(4.dp))
                        }

                        AuthScreenStep.REGISTER -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { if (!isBusy) currentStep = AuthScreenStep.LANDING },
                                    modifier = Modifier.testTag("reg_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back)
                                    )
                                }
                                Text(
                                    text = "New Registration",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BrandCrimsonDark
                                )
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                            OutlinedTextField(
                                value = regFullName,
                                onValueChange = { regFullName = it },
                                label = { Text("Full Name *") },
                                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reg_full_name_input")
                            )

                            OutlinedTextField(
                                value = regMobile,
                                onValueChange = { input ->
                                    regMobile = input.filter { it.isDigit() }.take(10)
                                },
                                label = { Text("Mobile Number *") },
                                leadingIcon = { Icon(Icons.Outlined.Phone, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reg_mobile_input")
                            )

                            OutlinedTextField(
                                value = regEmail,
                                onValueChange = { regEmail = it },
                                label = { Text("Email ID *") },
                                leadingIcon = { Icon(Icons.Outlined.Email, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reg_email_input")
                            )

                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = regDob,
                                    onValueChange = { regDob = it },
                                    label = { Text("Date of Birth (DD/MM/YYYY) *") },
                                    leadingIcon = { Icon(Icons.Outlined.CalendarMonth, contentDescription = null) },
                                    trailingIcon = {
                                        IconButton(
                                            onClick = { showRegDobPicker = true },
                                            modifier = Modifier.testTag("reg_dob_picker_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Outlined.CalendarMonth,
                                                contentDescription = "Select Date of Birth",
                                                tint = BrandCrimson
                                            )
                                        }
                                    },
                                    placeholder = { Text("DD/MM/YYYY") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("reg_dob_input")
                                )
                            }

                            OutlinedTextField(
                                value = regLoginId,
                                onValueChange = { regLoginId = it },
                                label = { Text("Login ID *") },
                                leadingIcon = { Icon(Icons.Outlined.Person, contentDescription = null) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reg_login_id_input")
                            )

                            OutlinedTextField(
                                value = regPassword,
                                onValueChange = { regPassword = it },
                                label = { Text("Password (min 4 chars) *") },
                                leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { showRegPassword = !showRegPassword }) {
                                        Icon(
                                            imageVector = if (showRegPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = if (showRegPassword) "Hide password" else "Show password"
                                        )
                                    }
                                },
                                visualTransformation = if (showRegPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reg_password_input")
                            )

                            OutlinedTextField(
                                value = regConfirmPassword,
                                onValueChange = { regConfirmPassword = it },
                                label = { Text("Confirm Password *") },
                                leadingIcon = { Icon(Icons.Outlined.Lock, contentDescription = null) },
                                trailingIcon = {
                                    IconButton(onClick = { showRegConfirmPassword = !showRegConfirmPassword }) {
                                        Icon(
                                            imageVector = if (showRegConfirmPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = if (showRegConfirmPassword) "Hide password" else "Show password"
                                        )
                                    }
                                },
                                visualTransformation = if (showRegConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reg_confirm_password_input")
                            )

                            OutlinedTextField(
                                value = regCompanyName,
                                onValueChange = { regCompanyName = it },
                                label = { Text("Company Name (Optional)") },
                                leadingIcon = { Icon(Icons.Outlined.Storefront, contentDescription = null) },
                                placeholder = { Text("BLACKWORM AGRITECH PVT LTD") },
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("reg_company_name_input")
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { regLinkCloud = !regLinkCloud }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = regLinkCloud,
                                    onCheckedChange = { regLinkCloud = it },
                                    colors = CheckboxDefaults.colors(checkedColor = BrandCrimson)
                                )
                                Text(
                                    text = "Register Company in Cloud with Real-Time Sync",
                                    fontSize = 12.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Button(
                                onClick = {
                                    val act = context.findLoginActivity() ?: context
                                    isBusy = true
                                    onRegister(
                                        act,
                                        regFullName,
                                        regMobile,
                                        regEmail,
                                        regDob,
                                        regLoginId,
                                        regPassword,
                                        regConfirmPassword,
                                        regCompanyName,
                                        regLinkCloud
                                    ) { res ->
                                        isBusy = false
                                        res.onFailure { err ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    err.localizedMessage ?: "Registration failed"
                                                )
                                            }
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(52.dp)
                                    .testTag("register_submit_button")
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = "Create Account & Sign In",
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        AuthScreenStep.LOGIN -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { if (!isBusy) currentStep = AuthScreenStep.LANDING },
                                    modifier = Modifier.testTag("login_back_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = stringResource(R.string.cd_back)
                                    )
                                }
                                Text(
                                    text = "Account Login",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = BrandCrimsonDark
                                )
                            }

                            BlackwormLogoMark(
                                logoPathOverride = if (userProfile.isRegistered) userProfile.companyLogoPath else "",
                                maxWidth = 96.dp,
                                maxHeight = 56.dp
                            )

                            AutoFitSingleLineText(
                                text = companyHeaderName,
                                color = BrandCrimsonDark,
                                maxFontSize = 15.sp,
                                minFontSize = 6.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = loginId,
                                onValueChange = { loginId = it },
                                label = { Text(stringResource(R.string.login_id_label)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Person,
                                        contentDescription = null
                                    )
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("login_id_input")
                            )

                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text(stringResource(R.string.login_password_label)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = null
                                    )
                                },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { showLoginPassword = !showLoginPassword },
                                        modifier = Modifier.testTag("login_password_visibility_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (showLoginPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = if (showLoginPassword) "Hide password" else "Show password"
                                        )
                                    }
                                },
                                visualTransformation = if (showLoginPassword) {
                                    VisualTransformation.None
                                } else {
                                    PasswordVisualTransformation()
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("login_password_input")
                            )

                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.CenterEnd
                            ) {
                                TextButton(
                                    onClick = {
                                        forgotLoginOrEmail = loginId
                                        forgotErrorText = ""
                                        showForgotDialog = true
                                    },
                                    modifier = Modifier.testTag("login_forgot_password_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LockReset,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                        tint = BrandCrimson
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Forgot Password?",
                                        fontWeight = FontWeight.Bold,
                                        color = BrandCrimson
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    val act = context.findLoginActivity() ?: context
                                    isBusy = true
                                    onLogin(act, loginId, password) { res ->
                                        isBusy = false
                                        res.onFailure { err ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    err.localizedMessage ?: "Login failed"
                                                )
                                            }
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("login_submit_button")
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text(
                                    text = "Login",
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    val act = context.findLoginActivity() ?: context
                                    isBusy = true
                                    onSignInWithPhoneEmail(act) { res ->
                                        isBusy = false
                                        res.onSuccess { outcome ->
                                            if (outcome is GoogleSignInOutcome.LoggedIn) {
                                                scope.launch {
                                                    snackbarHostState.showSnackbar(outcome.message)
                                                }
                                            }
                                        }.onFailure { err ->
                                            scope.launch {
                                                snackbarHostState.showSnackbar(
                                                    err.localizedMessage ?: "Google Sign-In failed"
                                                )
                                            }
                                        }
                                    }
                                },
                                enabled = !isBusy,
                                border = BorderStroke(1.2.dp, PriceListSky),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("login_google_signin_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AccountCircle,
                                    contentDescription = null,
                                    tint = PriceListSky,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Sign In with Google (Cloud Restore)",
                                    fontWeight = FontWeight.Bold,
                                    color = PriceListSky,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRegDobPicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showRegDobPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            regDob = formatPickerDate(millis)
                        }
                        showRegDobPicker = false
                    }
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRegDobPicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showForgotDobPicker) {
        val pickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showForgotDobPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { millis ->
                            forgotDob = formatPickerDate(millis)
                        }
                        showForgotDobPicker = false
                    }
                ) {
                    Text("OK", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showForgotDobPicker = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        ) {
            DatePicker(state = pickerState)
        }
    }

    if (showForgotDialog) {
        AlertDialog(
            onDismissRequest = { if (!isBusy) showForgotDialog = false },
            title = {
                Text(
                    text = "Reset Password",
                    fontWeight = FontWeight.ExtraBold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !forgotVerifyWithGoogle,
                            onClick = { forgotVerifyWithGoogle = false },
                            label = { Text("Mobile & DOB", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandCrimson.copy(alpha = 0.14f),
                                selectedLabelColor = BrandCrimsonDark
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = forgotVerifyWithGoogle,
                            onClick = { forgotVerifyWithGoogle = true },
                            label = { Text("Google Sign-In", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandCrimson.copy(alpha = 0.14f),
                                selectedLabelColor = BrandCrimsonDark
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = forgotLoginOrEmail,
                        onValueChange = { forgotLoginOrEmail = it },
                        label = {
                            Text(
                                if (forgotVerifyWithGoogle) "Login ID / Email (Optional)" else "Login ID or Registered Email *"
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot_login_id_input")
                    )

                    if (!forgotVerifyWithGoogle) {
                        OutlinedTextField(
                            value = forgotMobile,
                            onValueChange = { input ->
                                forgotMobile = input.filter { it.isDigit() }.take(10)
                            },
                            label = { Text("Registered Mobile Number *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("forgot_mobile_input")
                        )

                        OutlinedTextField(
                            value = forgotDob,
                            onValueChange = { forgotDob = it },
                            label = { Text("Date of Birth (DD/MM/YYYY) *") },
                            trailingIcon = {
                                IconButton(
                                    onClick = { showForgotDobPicker = true },
                                    modifier = Modifier.testTag("forgot_dob_picker_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarMonth,
                                        contentDescription = "Select DOB",
                                        tint = BrandCrimson
                                    )
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("forgot_dob_input")
                        )
                    }

                    OutlinedTextField(
                        value = forgotNewPassword,
                        onValueChange = { forgotNewPassword = it },
                        label = { Text("New Password *") },
                        trailingIcon = {
                            IconButton(onClick = { showForgotNewPassword = !showForgotNewPassword }) {
                                Icon(
                                    imageVector = if (showForgotNewPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle password"
                                )
                            }
                        },
                        visualTransformation = if (showForgotNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot_new_password_input")
                    )

                    OutlinedTextField(
                        value = forgotConfirmPassword,
                        onValueChange = { forgotConfirmPassword = it },
                        label = { Text("Confirm New Password *") },
                        trailingIcon = {
                            IconButton(onClick = { showForgotConfirmPassword = !showForgotConfirmPassword }) {
                                Icon(
                                    imageVector = if (showForgotConfirmPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                    contentDescription = "Toggle confirm password"
                                )
                            }
                        },
                        visualTransformation = if (showForgotConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot_confirm_password_input")
                    )

                    if (forgotErrorText.isNotBlank()) {
                        Text(
                            text = forgotErrorText,
                            color = MaterialTheme.colorScheme.error,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val act = context.findLoginActivity() ?: context
                        isBusy = true
                        forgotErrorText = ""
                        onForgotPassword(
                            act,
                            forgotLoginOrEmail,
                            forgotMobile,
                            forgotDob,
                            forgotNewPassword,
                            forgotConfirmPassword,
                            forgotVerifyWithGoogle
                        ) { res ->
                            isBusy = false
                            res.onSuccess { msg ->
                                showForgotDialog = false
                                forgotNewPassword = ""
                                forgotConfirmPassword = ""
                                scope.launch {
                                    snackbarHostState.showSnackbar(msg)
                                }
                            }.onFailure { err ->
                                forgotErrorText = err.localizedMessage ?: "Reset failed"
                            }
                        }
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(containerColor = BrandCrimson),
                    modifier = Modifier.testTag("forgot_password_submit_button")
                ) {
                    Text("Reset Password", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { if (!isBusy) showForgotDialog = false }
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

private fun formatPickerDate(millis: Long): String {
    val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    sdf.timeZone = TimeZone.getTimeZone("UTC")
    return sdf.format(Date(millis))
}

private tailrec fun Context.findLoginActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findLoginActivity()
    else -> null
}
