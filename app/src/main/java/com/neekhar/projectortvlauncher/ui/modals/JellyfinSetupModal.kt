package com.neekhar.projectortvlauncher.ui.modals

import android.view.KeyEvent as AndroidKeyEvent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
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

    val serverUrlState = remember(connection.serverUrl) { TextFieldState(connection.serverUrl) }
    var usePasswordForm by remember { mutableStateOf(false) }
    val usernameState = remember { TextFieldState() }
    val passwordState = remember { TextFieldState() }

    // Re-anchor focus whenever the visible form changes (the clicked button is removed from
    // composition, which would otherwise leave D-pad focus stranded on nothing).
    RequestInitialFocus(
        focusRequester = primaryFocusRequester,
        key1 = connection.isConnected,
        key2 = usePasswordForm,
        key3 = quickConnectCode.isNullOrBlank(),
    )

    val modalShape = remember { RoundedCornerShape(ArcMetrics.ModalCornerRadius) }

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

                TvGlassTextField(
                    state = serverUrlState,
                    label = "Jellyfin Server URL",
                    placeholder = "http://192.168.0.10:8096",
                    keyboardType = KeyboardType.Uri,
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
                        TvGlassTextField(
                            state = usernameState,
                            label = "Username",
                            keyboardType = KeyboardType.Text,
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(primaryFocusRequester),
                        )
                        TvGlassTextField(
                            state = passwordState,
                            label = "Password (optional)",
                            keyboardType = KeyboardType.Password,
                            isSecure = true,
                            imeAction = ImeAction.Done,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        GlassActionButton(
                            label = if (isAuthenticating) "Signing in…" else "Sign In",
                            icon = Icons.Rounded.Link,
                            tone = GlassButtonTone.PRIMARY,
                            enabled = !isAuthenticating,
                            onClick = {
                                onSignInWithPassword(
                                    serverUrlState.text.toString(),
                                    usernameState.text.toString(),
                                    passwordState.text.toString(),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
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
                            onClick = { onStartQuickConnect(serverUrlState.text.toString()) },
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

/**
 * D-pad first glass text input for Android TV.
 *
 * - Clear focus state: mint 2dp rim, raised fill and mint label while focused.
 * - D-pad Up/Down always leaves the field (Compose's built-in escape only triggers for
 *   InputDevice.SOURCE_DPAD, so some BT/IR remotes were trapped moving the text cursor).
 * - The on-screen keyboard opens on OK / Enter (or tap), not merely on focus, so moving
 *   through the form never pops the IME over the modal.
 */
@Composable
private fun TvGlassTextField(
    state: TextFieldState,
    label: String,
    keyboardType: KeyboardType,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    isSecure: Boolean = false,
    imeAction: ImeAction = ImeAction.Next,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    val fieldShape = remember { RoundedCornerShape(12.dp) }
    val borderColor by animateColorAsState(
        targetValue = if (focused) ArcColors.accent else ArcColors.textFaint.copy(alpha = 0.45f),
        animationSpec = tween(durationMillis = 140),
        label = "tvFieldBorder",
    )
    val fillColor by animateColorAsState(
        targetValue = if (focused) ArcColors.surfaceFocused else ArcColors.surface,
        animationSpec = tween(durationMillis = 140),
        label = "tvFieldFill",
    )

    val keyboardOptions = KeyboardOptions(
        keyboardType = keyboardType,
        imeAction = imeAction,
        showKeyboardOnFocus = false,
    )
    val keyboardAction = KeyboardActionHandler { focusManager.moveFocus(FocusDirection.Down) }
    val textStyle = TextStyle(color = ArcColors.textPrimary, fontSize = 15.sp)
    val cursorBrush = SolidColor(ArcColors.accent)

    val fieldModifier = Modifier
        .fillMaxWidth()
        .onPreviewKeyEvent { keyEvent ->
            when (keyEvent.nativeKeyEvent.keyCode) {
                AndroidKeyEvent.KEYCODE_DPAD_UP -> {
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        focusManager.moveFocus(FocusDirection.Up)
                    }
                    true
                }
                AndroidKeyEvent.KEYCODE_DPAD_DOWN -> {
                    if (keyEvent.type == KeyEventType.KeyDown) {
                        focusManager.moveFocus(FocusDirection.Down)
                    }
                    true
                }
                AndroidKeyEvent.KEYCODE_DPAD_CENTER,
                AndroidKeyEvent.KEYCODE_ENTER,
                AndroidKeyEvent.KEYCODE_NUMPAD_ENTER,
                -> {
                    if (keyEvent.type == KeyEventType.KeyUp) {
                        keyboardController?.show()
                    }
                    true
                }
                else -> false
            }
        }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = label,
            color = if (focused) ArcColors.accent else ArcColors.textSecondary,
            fontSize = 12.sp,
            fontWeight = if (focused) FontWeight.SemiBold else FontWeight.Medium,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(fieldShape)
                .background(fillColor)
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = borderColor,
                    shape = fieldShape,
                )
                .padding(horizontal = 14.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (!placeholder.isNullOrBlank() && state.text.isEmpty()) {
                Text(
                    text = placeholder,
                    color = ArcColors.textFaint,
                    fontSize = 15.sp,
                    maxLines = 1,
                )
            }
            if (isSecure) {
                BasicSecureTextField(
                    state = state,
                    modifier = fieldModifier,
                    textStyle = textStyle,
                    keyboardOptions = keyboardOptions,
                    onKeyboardAction = keyboardAction,
                    interactionSource = interactionSource,
                    cursorBrush = cursorBrush,
                )
            } else {
                BasicTextField(
                    state = state,
                    modifier = fieldModifier,
                    textStyle = textStyle,
                    keyboardOptions = keyboardOptions,
                    onKeyboardAction = keyboardAction,
                    lineLimits = TextFieldLineLimits.SingleLine,
                    interactionSource = interactionSource,
                    cursorBrush = cursorBrush,
                )
            }
        }
    }
}
