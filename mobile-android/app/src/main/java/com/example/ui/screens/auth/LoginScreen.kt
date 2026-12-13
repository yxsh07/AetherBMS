package com.example.ui.screens.auth

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.remote.RemoteHospitalBmsRepository
import com.example.domain.model.UserRole
import com.example.network.BackendSettingsConfig
import com.example.ui.components.AetherCard
import com.example.ui.theme.AetherPalette
import com.example.ui.theme.AetherTelemetryType

/**
 * Unslopped RBAC startup sign-in screen strictly aligned to AetherBMS cool drafting paper palette.
 */
@Composable
fun LoginScreen(
    initialConfig: BackendSettingsConfig,
    isAuthenticating: Boolean,
    loginError: String?,
    onSignIn: (
        email: String,
        password: String,
        role: UserRole,
        baseUrl: String,
        useLiveCloudServer: Boolean
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedRole by remember { mutableStateOf(UserRole.PLANT_ENGINEER) }
    var email by remember { mutableStateOf(RemoteHospitalBmsRepository.demoEmailForRole(UserRole.PLANT_ENGINEER)) }
    var password by remember { mutableStateOf(RemoteHospitalBmsRepository.DEMO_PASSWORD) }
    var showPassword by remember { mutableStateOf(false) }
    var useLiveCloudServer by remember(initialConfig.useLiveCloudServer) {
        mutableStateOf(initialConfig.useLiveCloudServer)
    }
    var baseUrl by remember(initialConfig.baseUrl) { mutableStateOf(initialConfig.baseUrl) }
    var showServerField by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(AetherPalette.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Brand Identity Block
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    modifier = Modifier.size(44.dp),
                    shape = RoundedCornerShape(12.dp),
                    color = AetherPalette.SurfaceCard,
                    border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.aether_bms_icon_1796827436205),
                        contentDescription = "AetherBMS emblem",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Sign in to AetherBMS",
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = AetherPalette.TextPrimary
                    )
                    Text(
                        text = "Virtual Multispecialty Hospital",
                        style = MaterialTheme.typography.bodySmall,
                        color = AetherPalette.TextSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Main RBAC Sign-In Card
        AetherCard(cornerRadius = 16.dp, contentPadding = 16.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Operator role access",
                    style = MaterialTheme.typography.titleSmall,
                    color = AetherPalette.TextPrimary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = AetherPalette.PurplePrimary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "BACnet RBAC",
                        style = AetherTelemetryType.MicroCode,
                        color = AetherPalette.PurplePrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Quick RBAC Role Preset Cards
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                UserRole.entries.forEach { role ->
                    val isSelected = selectedRole == role
                    val roleSubtitle = when (role) {
                        UserRole.MECHANIC -> "Read-only equipment · Field work orders & PM"
                        UserRole.PLANT_ENGINEER -> "Bounded P8 overrides · P1–P6 interlocks locked"
                        UserRole.FACILITY_ADMIN -> "Full plant control · Audit clear & reporting"
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_role_${role.name.lowercase()}")
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                selectedRole = role
                                email = RemoteHospitalBmsRepository.demoEmailForRole(role)
                                password = RemoteHospitalBmsRepository.DEMO_PASSWORD
                            },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) AetherPalette.PurpleTint else AetherPalette.SurfaceRaised,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) AetherPalette.PurplePrimary else AetherPalette.HairlineBorder
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = role.label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = AetherPalette.TextPrimary
                                )
                                Text(
                                    text = roleSubtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AetherPalette.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isSelected) {
                                Text(
                                    text = "Selected",
                                    style = AetherTelemetryType.MicroCode,
                                    color = AetherPalette.PurplePrimary
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = email,
                onValueChange = { email = it },
                label = { Text("Operator email", style = MaterialTheme.typography.labelMedium) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("login_email_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = AetherPalette.SurfaceCard,
                    unfocusedContainerColor = AetherPalette.SurfaceCard,
                    focusedBorderColor = AetherPalette.PurplePrimary,
                    unfocusedBorderColor = AetherPalette.HairlineBorder
                )
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Password (demo: demo-pass)", style = MaterialTheme.typography.labelMedium) },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "Toggle password visibility",
                            tint = AetherPalette.TextSecondary
                        )
                    }
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("login_password_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = AetherPalette.SurfaceCard,
                    unfocusedContainerColor = AetherPalette.SurfaceCard,
                    focusedBorderColor = AetherPalette.PurplePrimary,
                    unfocusedBorderColor = AetherPalette.HairlineBorder
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Server / Demo Mode Toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { useLiveCloudServer = true },
                    shape = RoundedCornerShape(8.dp),
                    color = if (useLiveCloudServer) AetherPalette.PillActiveDark else AetherPalette.SurfaceRaised,
                    border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Live Cloud Server",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (useLiveCloudServer) AetherPalette.PillActiveText else AetherPalette.TextSecondary
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { useLiveCloudServer = false },
                    shape = RoundedCornerShape(8.dp),
                    color = if (!useLiveCloudServer) AetherPalette.PillActiveDark else AetherPalette.SurfaceRaised,
                    border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Mock Demo",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (!useLiveCloudServer) AetherPalette.PillActiveText else AetherPalette.TextSecondary
                        )
                    }
                }
                Surface(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showServerField = !showServerField },
                    shape = RoundedCornerShape(8.dp),
                    color = AetherPalette.SurfaceRaised,
                    border = BorderStroke(1.dp, AetherPalette.HairlineBorder)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Dns,
                            contentDescription = "Edit backend URL",
                            tint = AetherPalette.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            if (showServerField) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = { Text("FastAPI URL", style = MaterialTheme.typography.labelMedium) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = AetherPalette.SurfaceCard,
                        unfocusedContainerColor = AetherPalette.SurfaceCard,
                        focusedBorderColor = AetherPalette.PurplePrimary,
                        unfocusedBorderColor = AetherPalette.HairlineBorder
                    )
                )
            }

            if (!loginError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AetherPalette.AlarmP1Tint,
                    border = BorderStroke(1.dp, AetherPalette.AlarmP1Critical.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = loginError,
                        style = MaterialTheme.typography.bodySmall,
                        color = AetherPalette.AlarmP1Text,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = { onSignIn(email, password, selectedRole, baseUrl, useLiveCloudServer) },
                enabled = !isAuthenticating && email.isNotBlank() && password.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .testTag("login_submit_button"),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = AetherPalette.PillActiveDark,
                    contentColor = AetherPalette.PillActiveText
                )
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isAuthenticating) "Signing in" else "Sign in",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "Priorities 1–6 remain strictly read-only. Every sign-in and override is audited.",
            style = MaterialTheme.typography.labelSmall,
            color = AetherPalette.TextMuted
        )
    }
}
