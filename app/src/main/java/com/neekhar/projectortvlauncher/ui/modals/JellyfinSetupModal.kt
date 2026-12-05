package com.neekhar.projectortvlauncher.ui.modals

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.neekhar.projectortvlauncher.core.storage.JellyfinConnection
import com.neekhar.projectortvlauncher.core.theme.ArcColors
import com.neekhar.projectortvlauncher.core.theme.ArcMetrics
import com.neekhar.projectortvlauncher.core.theme.MonoCodeStyle
import com.neekhar.projectortvlauncher.core.ui.GlassActionButton
import com.neekhar.projectortvlauncher.core.ui.GlassButtonTone
import com.neekhar.projectortvlauncher.core.ui.GlassDivider
import com.neekhar.projectortvlauncher.core.ui.RequestInitialFocus
import com.neekhar.projectortvlauncher.core.ui.specularBorderBrush

/**
 * Clean frosted modal to link/manage Jellyfin Top Shelf Continue Watching.
 * Supports 1-click Quick Connect (zero remote typing!) and optional Username/Password sign-in.
 */
@Composable
fun JellyfinSetupModal(
    connection: JellyfinConnection,
    quickConnectCode: String?,
    quickConnectStatus: String?,
    isAuthenticating: Boolean,
    errorMessage: String?,
    onStartQuickConnect: (serverUrl: String) -> Unit,
    onCancelQuickConnect: () -> Unit,
    onSignInWithPassword: (serverUrl: String, username: String, password: String) -> Unit,
    onRefreshNow: () -> Unit,
    onDisconnect: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val primaryFocusRequester = remember { FocusRequester() }
    RequestInitialFocus(focusRequester = primaryFocusRequester, key1 = connection.isConnected)

    var serverUrl by remember(connection.serverUrl) { mutableStateOf(connection.serverUrl) }
    var usePasswordForm by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    val modalShape = remember { RoundedCornerShape(ArcMetrics.ModalCornerRadius) }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = ArcColors.accent,
        unfocusedBorderColor = ArcColors.hairline,
        focusedTextColor = ArcColors.textPrimary,
        unfocusedTextColor = ArcColors.textPrimary,
        focusedLabelColor = ArcColors.accent,
        unfocusedLabelColor = ArcColors.textSecondary,
        cursorColor = ArcColors.accent,
        focusedContainerColor = ArcColors.surface,
        unfocusedContainerColor = ArcColors.surface,
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ArcColors.scrimHeavy),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .width(480.dp)
                .clip(modalShape)
                .background(ArcColors.glassModal)
                .border(
                    width = 1.dp,
                    brush = specularBorderBrush(focused = true),
                    shape = modalShape,
                )
                .padding(24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (connection.isConnected) ArcColors.accent else ArcColors.textFaint),
                )
                Text(
                    text = "Jellyfin Top Shelf",
                    color = ArcColors.textPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (connection.isConnected) {
                Text(
                    text = "Linked to ${connection.serverName.ifBlank { "Jellyfin" }} as ${connection.username.ifBlank { "User" }}",
                    color = ArcColors.textSecondary,
                    fontSize = 14.sp,
                )
                Text(
                    text = connection.serverUrl,
                    color = ArcColors.textFaint,
                    fontSize = 12.5.sp,
                )
                GlassDivider()

                GlassActionButton(
                    label = "Refresh Continue Watching",
                    icon = Icons.Rounded.Refresh,
                    tone = GlassButtonTone.PRIMARY,
                    onClick = {
                        onRefreshNow()
                        onClose()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(primaryFocusRequester),
                )
                GlassActionButton(
                    label = "Disconnect Jellyfin",
                    subtitle = "Remove saved token & clear Top Shelf",
                    icon = Icons.Rounded.LinkOff,
                    tone = GlassButtonTone.DANGER,
                    onClick = onDisconnect,
                    modifier = Modifier.fillMaxWidth(),
                )
                GlassActionButton(
                    label = "Close",
                    icon = Icons.Rounded.Close,
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Text(
                    text = "Connect once to display live Continue Watching & Up Next cards on the Top Shelf whenever Jellyfin is focused.",
                    color = ArcColors.textSecondary,
                    fontSize = 13.5.sp,
                )

                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it },
                    label = { Text("Jellyfin Server URL") },
                    singleLine = true,
                    colors = fieldColors,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                )

                if (!quickConnectCode.isNullOrBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(ArcColors.surfaceRaised)
                            .border(1.dp, ArcColors.accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "QUICK CONNECT CODE",
                            color = ArcColors.accent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.4.sp,
                        )
                        Text(
                            text = quickConnectCode.chunked(3).joinToString(" "),
                            color = ArcColors.textPrimary,
                            style = MonoCodeStyle.copy(
                                fontSize = 36.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 4.sp,
                            ),
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CircularProgressIndicator(
                                color = ArcColors.accent,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = quickConnectStatus ?: "Waiting for approval…",
                                color = ArcColors.textSecondary,
                                fontSize = 12.5.sp,
                            )
                        }
                    }

                    GlassActionButton(
                        label = "Cancel Quick Connect",
                        onClick = onCancelQuickConnect,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(primaryFocusRequester),
                    )
                } else {
                    if (usePasswordForm) {
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it },
                            label = { Text("Username") },
                            singleLine = true,
                            colors = fieldColors,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = password,
                            onValueChange = { password = it },
                            label = { Text("Password (optional)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            colors = fieldColors,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        GlassActionButton(
                            label = if (isAuthenticating) "Signing in…" else "Sign In",
                            icon = Icons.Rounded.Link,
                            tone = GlassButtonTone.PRIMARY,
                            enabled = !isAuthenticating,
                            onClick = { onSignInWithPassword(serverUrl, username, password) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(primaryFocusRequester),
                        )
                        GlassActionButton(
                            label = "Use Quick Connect Instead",
                            onClick = { usePasswordForm = false },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        GlassActionButton(
                            label = if (isAuthenticating) "Starting Quick Connect…" else "Link with Quick Connect",
                            subtitle = "Approve a 6-digit code from your phone",
                            icon = Icons.Rounded.Link,
                            tone = GlassButtonTone.PRIMARY,
                            enabled = !isAuthenticating,
                            onClick = { onStartQuickConnect(serverUrl) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(primaryFocusRequester),
                        )
                        GlassActionButton(
                            label = "Sign In with Username & Password",
                            onClick = { usePasswordForm = true },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = ArcColors.danger,
                        fontSize = 12.5.sp,
                    )
                }

                Spacer(Modifier.height(2.dp))
                GlassActionButton(
                    label = "Close",
                    icon = Icons.Rounded.Close,
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
