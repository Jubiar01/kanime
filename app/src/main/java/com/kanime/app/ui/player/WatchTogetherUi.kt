package com.kanime.app.ui.player

import com.kanime.app.ui.components.KanimeChoiceGroup
import com.kanime.app.ui.components.KanimeFilledButton
import com.kanime.app.ui.components.KanimeOutlinedButton
import com.kanime.app.ui.components.KanimeSlider
import com.kanime.app.ui.components.KanimeTextButton
import com.kanime.app.ui.components.KanimeTonalButton
import com.kanime.app.ui.components.KanimeTonalIconButton
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.rounded.AddReaction
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NotificationImportant
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.kanime.app.R
import com.kanime.app.data.watchtogether.WatchTogetherChatMessage
import com.kanime.app.data.watchtogether.WatchTogetherClient
import com.kanime.app.data.watchtogether.WatchTogetherCodes
import com.kanime.app.data.watchtogether.WatchTogetherConnectionState
import com.kanime.app.data.watchtogether.WatchTogetherMember
import com.kanime.app.data.watchtogether.WatchTogetherPendingEpisodeRequest
import com.kanime.app.data.watchtogether.WatchTogetherPhase
import com.kanime.app.data.watchtogether.WatchTogetherProtocol
import com.kanime.app.data.watchtogether.WatchTogetherReactionEvent
import com.kanime.app.data.watchtogether.WatchTogetherRoomState
import com.kanime.app.data.watchtogether.WatchTogetherUiState
import com.kanime.app.data.watchtogether.WatchTogetherVolumes
import com.kanime.app.data.watchtogether.voice.WatchTogetherRttBucket
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoicePeerLink
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoicePhase
import com.kanime.app.data.watchtogether.voice.WatchTogetherVoiceState
import com.kanime.app.ui.theme.GeistFontFamily
import com.kanime.app.ui.theme.IconTint
import com.kanime.app.ui.theme.LocalReducedMotion
import com.kanime.app.ui.theme.PillShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sin

private val BINARY_OPTIONS = listOf(false, true)

@Composable
internal fun WatchTogetherSheetContent(
    isWide: Boolean,
    uiState: WatchTogetherUiState,
    onCreateRoom: (nickname: String, relayUrl: String) -> Unit,
    onJoinRoom: (code: String, nickname: String, relayUrl: String) -> Unit,
    onLeaveRoom: () -> Unit,
    onCopyCode: (String) -> Unit,
    onShareCode: (String) -> Unit,
    onClearError: () -> Unit,
    // --- v1.5 callbacks (all optional so callers can opt in per surface) ---
    onSendChat: (String) -> Boolean = { false },
    onSetChatPanelOpen: (Boolean) -> Unit = {},
    onVoicePanelVisible: (Boolean) -> Unit = {},
    volumeControls: @Composable (showVoice: Boolean) -> Unit = {},
    onToggleDnd: () -> Unit = {},
    onConnectAudio: () -> Unit = {},
    onDisconnectAudio: () -> Unit = {},
    onToggleMicMuted: () -> Unit = {},
    onSetPttActive: (Boolean) -> Unit = {},
    onToggleSpeaker: () -> Unit = {},
    onSetPushToTalk: (Boolean) -> Unit = {},
    onRequestEpisodeChange: () -> Unit = {},
    onApproveEpisodeRequest: () -> Unit = {},
    onDismissEpisodeRequest: () -> Unit = {},
) {
    val activeRoom = uiState.activeRoom
    if (activeRoom != null) {
        val roomCode = activeRoom.code
        var chatSelected by rememberSaveable(roomCode) { mutableStateOf(false) }
        val roomScroll = rememberScrollState()
        // Keep unsent text in memory only, including while switching between room and chat.
        val draft = remember(roomCode) { mutableStateOf("") }
        val panelVisibility by rememberUpdatedState(onSetChatPanelOpen)
        val voiceVisibility by rememberUpdatedState(onVoicePanelVisible)
        val reconnecting = uiState.phase is WatchTogetherPhase.Reconnecting ||
            uiState.connectionState != WatchTogetherConnectionState.CONNECTED
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val split = isWide && maxWidth >= 584.dp && LocalDensity.current.fontScale < 1.3f
            val showChat = !uiState.dndMode && (split || chatSelected)
            if (showChat) {
                DisposableEffect(roomCode) {
                    panelVisibility(true)
                    onDispose { panelVisibility(false) }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!split && !uiState.dndMode) {
                    KanimeChoiceGroup(
                        options = BINARY_OPTIONS,
                        selectedOption = chatSelected,
                        onSelect = { chatSelected = it },
                        modifier = Modifier.fillMaxWidth(),
                        equalWidths = true,
                        icon = { if (it) Icons.Rounded.ChatBubble else Icons.Rounded.Group },
                    ) { chat ->
                        when {
                            !chat -> stringResource(R.string.watch_together_room_tab)
                            uiState.unreadChatCount > 0 -> stringResource(
                                R.string.watch_together_chat_unread, uiState.unreadChatCount,
                            )
                            else -> stringResource(R.string.watch_together_chat_tab)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!showChat || split) {
                        DisposableEffect(roomCode) {
                            voiceVisibility(true)
                            onDispose { voiceVisibility(false) }
                        }
                        ActiveWatchTogetherPanel(
                            modifier = Modifier.weight(1f).verticalScroll(roomScroll),
                            room = activeRoom,
                            connectionState = uiState.connectionState,
                            isReconnecting = uiState.phase is WatchTogetherPhase.Reconnecting,
                            reconnectAttempt = (uiState.phase as? WatchTogetherPhase.Reconnecting)?.attempt ?: 0,
                            dndMode = uiState.dndMode,
                            voice = uiState.voice,
                            voiceParticipantCount = uiState.voiceParticipantCount,
                            volumeControls = volumeControls,
                            pendingEpisodeRequest = uiState.pendingEpisodeRequest,
                            onToggleDnd = onToggleDnd,
                            onConnectAudio = onConnectAudio,
                            onDisconnectAudio = onDisconnectAudio,
                            onToggleMicMuted = onToggleMicMuted,
                            onSetPttActive = onSetPttActive,
                            onToggleSpeaker = onToggleSpeaker,
                            onSetPushToTalk = onSetPushToTalk,
                            onRequestEpisodeChange = onRequestEpisodeChange,
                            onApproveEpisodeRequest = onApproveEpisodeRequest,
                            onDismissEpisodeRequest = onDismissEpisodeRequest,
                            onCopyCode = { onCopyCode(roomCode) },
                            onShareCode = { onShareCode(roomCode) },
                            onLeaveRoom = onLeaveRoom,
                        )
                    }
                    if (showChat) {
                        WatchTogetherChatPanel(
                            messages = uiState.chatMessages,
                            inputEnabled = !reconnecting,
                            draft = draft,
                            onSend = onSendChat,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    } else {
        LobbyWatchTogetherPanel(
            uiState = uiState,
            onCreateRoom = onCreateRoom,
            onJoinRoom = onJoinRoom,
            onClearError = onClearError,
        )
    }
}

@Composable
private fun LobbyWatchTogetherPanel(
    uiState: WatchTogetherUiState,
    onCreateRoom: (nickname: String, relayUrl: String) -> Unit,
    onJoinRoom: (code: String, nickname: String, relayUrl: String) -> Unit,
    onClearError: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val isJoining = uiState.phase is WatchTogetherPhase.Joining
    var joiningExisting by rememberSaveable { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    var nickname by rememberSaveable(uiState.nickname) { mutableStateOf(uiState.nickname) }
    var joinCode by rememberSaveable(uiState.lastJoinCode) { mutableStateOf(uiState.lastJoinCode) }
    var relayUrl by rememberSaveable(uiState.relayUrl) { mutableStateOf(uiState.relayUrl) }
    var showServerField by rememberSaveable { mutableStateOf(false) }

    val canSubmit = !isJoining && (!joiningExisting || joinCode.length == WatchTogetherProtocol.ROOM_CODE_LENGTH)
    fun submit() {
        if (!canSubmit) return
        focus.clearFocus()
        if (joiningExisting) onJoinRoom(joinCode, nickname, relayUrl) else onCreateRoom(nickname, relayUrl)
    }

    Column(
        modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        KanimeChoiceGroup(
            options = BINARY_OPTIONS,
            selectedOption = joiningExisting,
            onSelect = {
                if (!isJoining) {
                    joiningExisting = it
                    onClearError()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            equalWidths = true,
        ) { join ->
            stringResource(if (join) R.string.watch_together_join_tab else R.string.watch_together_create_tab)
        }
        Text(
            text = stringResource(
                if (joiningExisting) R.string.watch_together_join_help else R.string.watch_together_create_help,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = nickname,
            onValueChange = { next ->
                nickname = next.filter { it.code >= 0x20 && it.code != 0x7F }
                    .take(WatchTogetherProtocol.MAX_NICKNAME_LENGTH)
                onClearError()
            },
            label = { Text(stringResource(R.string.watch_together_nickname_label)) },
            placeholder = { Text(stringResource(R.string.watch_together_nickname_hint)) },
            singleLine = true,
            enabled = !isJoining,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                imeAction = if (joiningExisting) ImeAction.Next else ImeAction.Done,
            ),
            keyboardActions = KeyboardActions(onDone = { submit() }),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth(),
        )

        if (joiningExisting) {
            OutlinedTextField(
                value = joinCode,
                onValueChange = { raw ->
                    joinCode = WatchTogetherCodes.filterCodeInput(raw)
                    onClearError()
                },
                label = { Text(stringResource(R.string.watch_together_code_label)) },
                placeholder = { Text(stringResource(R.string.watch_together_code_hint)) },
                supportingText = {
                    Text(
                        stringResource(
                            if (joinCode.length == WatchTogetherProtocol.ROOM_CODE_LENGTH) {
                                R.string.watch_together_code_ready
                            } else {
                                R.string.watch_together_code_supporting
                            },
                        ),
                    )
                },
                singleLine = true,
                enabled = !isJoining,
                textStyle = TextStyle(
                    fontFamily = GeistFontFamily,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp,
                ),
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(enabled = !isJoining) { showServerField = !showServerField }
                .heightIn(min = 44.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.watch_together_relay_label),
                color = colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = relayUrl.removePrefix("wss://").removePrefix("ws://").take(26),
                    color = colorScheme.primary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Icon(
                    imageVector = if (showServerField) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = IconTint.INDIGO.color,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        if (showServerField) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = relayUrl,
                    onValueChange = {
                        relayUrl = it.trim()
                        onClearError()
                    },
                    label = { Text(stringResource(R.string.watch_together_relay_url_label)) },
                    placeholder = { Text(WatchTogetherClient.DEFAULT_RELAY_URL) },
                    singleLine = true,
                    enabled = !isJoining,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (relayUrl != WatchTogetherClient.DEFAULT_RELAY_URL) {
                    KanimeTextButton(
                        onClick = {
                            relayUrl = WatchTogetherClient.DEFAULT_RELAY_URL
                            onClearError()
                        },
                        enabled = !isJoining,
                        modifier = Modifier.align(Alignment.End),
                    ) {
                        Text(stringResource(R.string.watch_together_relay_reset))
                    }
                }
            }
        }

        if (!uiState.errorMessage.isNullOrBlank()) {
            Surface(
                color = colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = uiState.errorMessage,
                    color = colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }

        KanimeFilledButton(
            onClick = { submit() },
            enabled = canSubmit,
            shape = PillShape,
            contentPadding = PaddingValues(vertical = 13.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isJoining) {
                CircularProgressIndicator(
                    strokeWidth = 2.dp,
                    color = colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.watch_together_connecting))
            } else {
                Icon(
                    imageVector = Icons.Rounded.Group,
                    contentDescription = null,
                    tint = IconTint.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (!joiningExisting) {
                        stringResource(R.string.watch_together_create_cta)
                    } else {
                        stringResource(R.string.watch_together_join_cta)
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        Text(
            text = stringResource(R.string.watch_together_privacy_note),
            color = colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun ActiveWatchTogetherPanel(
    modifier: Modifier,
    room: WatchTogetherRoomState,
    connectionState: WatchTogetherConnectionState,
    isReconnecting: Boolean,
    reconnectAttempt: Int,
    dndMode: Boolean,
    voice: WatchTogetherVoiceState,
    voiceParticipantCount: Int,
    volumeControls: @Composable (showVoice: Boolean) -> Unit,
    pendingEpisodeRequest: WatchTogetherPendingEpisodeRequest?,
    onToggleDnd: () -> Unit,
    onConnectAudio: () -> Unit,
    onDisconnectAudio: () -> Unit,
    onToggleMicMuted: () -> Unit,
    onSetPttActive: (Boolean) -> Unit,
    onToggleSpeaker: () -> Unit,
    onSetPushToTalk: (Boolean) -> Unit,
    onRequestEpisodeChange: () -> Unit,
    onApproveEpisodeRequest: () -> Unit,
    onDismissEpisodeRequest: () -> Unit,
    onCopyCode: () -> Unit,
    onShareCode: () -> Unit,
    onLeaveRoom: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val columns = if (LocalDensity.current.fontScale >= 1.3f) 1 else 2
    val memberRows = remember(room.members, columns) { room.members.chunked(columns) }
    val voiceActive = voice.isJoined

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            color = colorScheme.surfaceContainer,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(0.8.dp, colorScheme.outlineVariant.copy(alpha = 0.25f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ConnectionStatusBadge(
                            connectionState = connectionState,
                            isReconnecting = isReconnecting,
                            attempt = reconnectAttempt,
                        )
                        if (voiceActive && voice.worstRtt != WatchTogetherRttBucket.UNKNOWN) {
                            RttIndicatorDot(bucket = voice.worstRtt)
                        }
                    }
                    Surface(
                        color = if (room.isHost) colorScheme.primaryContainer else colorScheme.secondaryContainer,
                        shape = PillShape,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            if (room.isHost) {
                                WatchTogetherCrownIcon(
                                    color = IconTint.AMBER.color,
                                    size = 13.dp,
                                )
                            }
                            Text(
                                text = if (room.isHost) {
                                    stringResource(R.string.watch_together_role_host)
                                } else {
                                    stringResource(R.string.watch_together_role_viewer)
                                },
                                color = if (room.isHost) colorScheme.onPrimaryContainer else colorScheme.onSecondaryContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.watch_together_room_code_heading),
                        color = colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        text = remember(room.code) { room.code.toCharArray().joinToString(" ") },
                        color = colorScheme.onSurface,
                        fontFamily = GeistFontFamily,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    KanimeTonalButton(
                        onClick = onCopyCode,
                        shape = PillShape,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = null,
                            tint = IconTint.BLUE.color,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.watch_together_copy))
                    }
                    KanimeFilledButton(
                        onClick = onShareCode,
                        shape = PillShape,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = IconTint.onPrimary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_share))
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(
                    R.string.watch_together_members_count,
                    room.members.size,
                    WatchTogetherProtocol.MAX_MEMBERS,
                ),
                color = colorScheme.primary,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = stringResource(R.string.watch_together_ep_indicator, room.episodeNumber),
                color = colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            memberRows.forEach { rowMembers ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    rowMembers.forEach { member ->
                        WatchTogetherMemberChip(
                            member = member,
                            isHost = member.id == room.hostId,
                            isLocal = member.id == room.localMemberId,
                            micMuted = if (member.id == room.localMemberId) !voice.micEnabled else voice.peers[member.id]?.micMuted,
                            speaking = voice.peers[member.id]?.speaking == true,
                            voiceActive = voiceActive,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(columns - rowMembers.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        if (!isReconnecting && connectionState == WatchTogetherConnectionState.CONNECTED) {
            EpisodeRequestSection(
                room = room,
                pendingEpisodeRequest = pendingEpisodeRequest,
                onRequestEpisodeChange = onRequestEpisodeChange,
                onApproveEpisodeRequest = onApproveEpisodeRequest,
                onDismissEpisodeRequest = onDismissEpisodeRequest,
            )
        }

        if (dndMode) {
            // "Just watching": chat + voice UI hidden, one tap to restore.
            Surface(
                onClick = onToggleDnd,
                color = colorScheme.secondaryContainer,
                shape = PillShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DoNotDisturbOn,
                        contentDescription = null,
                        tint = IconTint.CORAL.color,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.watch_together_dnd_active),
                        color = colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            VoiceControlsSection(
                canConnect = connectionState == WatchTogetherConnectionState.CONNECTED && !isReconnecting,
                voice = voice,
                participantCount = voiceParticipantCount,
                onToggleDnd = onToggleDnd,
                onConnectAudio = onConnectAudio,
                onDisconnectAudio = onDisconnectAudio,
                onToggleMicMuted = onToggleMicMuted,
                onSetPttActive = onSetPttActive,
                onToggleSpeaker = onToggleSpeaker,
                onSetPushToTalk = onSetPushToTalk,
            )
        }

        volumeControls(!dndMode)

        HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.25f))

        KanimeOutlinedButton(
            onClick = onLeaveRoom,
            shape = PillShape,
            border = BorderStroke(1.dp, colorScheme.error.copy(alpha = 0.55f)),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = colorScheme.error),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Logout,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.watch_together_leave),
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun ConnectionStatusBadge(
    connectionState: WatchTogetherConnectionState,
    isReconnecting: Boolean,
    attempt: Int,
) {
    val colorScheme = MaterialTheme.colorScheme
    val (dotColor, label) = when {
        isReconnecting || connectionState == WatchTogetherConnectionState.RECONNECTING -> {
            colorScheme.tertiary to if (attempt > 0) {
                stringResource(R.string.watch_together_reconnecting_attempt, attempt)
            } else {
                stringResource(R.string.watch_together_reconnecting)
            }
        }
        connectionState == WatchTogetherConnectionState.CONNECTED -> {
            Color(0xFF4ADE80) to stringResource(R.string.watch_together_connected)
        }
        connectionState == WatchTogetherConnectionState.CONNECTING -> {
            colorScheme.primary to stringResource(R.string.watch_together_connecting)
        }
        else -> {
            colorScheme.error to stringResource(R.string.watch_together_disconnected)
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor),
        )
        Text(
            text = label,
            color = colorScheme.onSurface,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun WatchTogetherMemberChip(
    member: WatchTogetherMember,
    isHost: Boolean,
    isLocal: Boolean,
    modifier: Modifier = Modifier,
    micMuted: Boolean? = null,
    speaking: Boolean = false,
    voiceActive: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val showSpeakingRing = voiceActive && speaking && member.connected

    Surface(
        color = if (isHost) colorScheme.primaryContainer.copy(alpha = 0.65f) else colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = 0.8.dp,
            color = if (isHost) colorScheme.primary.copy(alpha = 0.4f) else colorScheme.outlineVariant.copy(alpha = 0.25f),
        ),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(if (isHost) colorScheme.primary else colorScheme.surfaceContainerHighest)
                        .border(
                            width = 2.dp,
                            color = if (showSpeakingRing) {
                                colorScheme.tertiary
                            } else {
                                Color.Transparent
                            },
                            shape = CircleShape,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = remember(member.nickname) { member.initials },
                        color = if (isHost) colorScheme.onPrimary else colorScheme.onSurface,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                // Mic-off badge (only meaningful while voice is active).
                if (voiceActive && micMuted == true) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHighest,
                        border = BorderStroke(0.7.dp, colorScheme.outlineVariant.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(13.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.MicOff,
                                contentDescription = stringResource(R.string.watch_together_mic_muted_badge),
                                tint = colorScheme.error,
                                modifier = Modifier.size(9.dp),
                            )
                        }
                    }
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = member.nickname,
                        color = colorScheme.onSurface,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isHost) {
                        WatchTogetherCrownIcon(
                            color = IconTint.AMBER.color,
                            size = 13.dp,
                        )
                    }
                }
                if (isLocal || !member.connected) {
                    Text(
                        text = if (!member.connected) {
                            stringResource(R.string.watch_together_member_offline)
                        } else {
                            stringResource(R.string.watch_together_member_you)
                        },
                        color = if (!member.connected) colorScheme.tertiary else colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
    }
}

/** Small worst-RTT indicator: colored dot only, never numeric readouts. */
@Composable
private fun RttIndicatorDot(bucket: WatchTogetherRttBucket) {
    val color = when (bucket) {
        WatchTogetherRttBucket.GOOD -> Color(0xFF4ADE80)
        WatchTogetherRttBucket.OK -> Color(0xFFFBBF24)
        WatchTogetherRttBucket.POOR -> MaterialTheme.colorScheme.error
        WatchTogetherRttBucket.UNKNOWN -> MaterialTheme.colorScheme.outlineVariant
    }
    val description = stringResource(
        when (bucket) {
            WatchTogetherRttBucket.GOOD -> R.string.watch_together_connection_good
            WatchTogetherRttBucket.OK -> R.string.watch_together_connection_ok
            WatchTogetherRttBucket.POOR -> R.string.watch_together_connection_poor
            WatchTogetherRttBucket.UNKNOWN -> R.string.watch_together_connection_unknown
        },
    )
    Box(
        modifier = Modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(color)
            .semantics { contentDescription = description },
    )
}

/** Follower request entry point + host approval chip (non-blocking). */
@Composable
private fun EpisodeRequestSection(
    room: WatchTogetherRoomState,
    pendingEpisodeRequest: WatchTogetherPendingEpisodeRequest?,
    onRequestEpisodeChange: () -> Unit,
    onApproveEpisodeRequest: () -> Unit,
    onDismissEpisodeRequest: () -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    if (room.isHost) {
        if (pendingEpisodeRequest != null) {
            Surface(
                color = colorScheme.tertiaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(
                            R.string.watch_together_episode_request_pending,
                            pendingEpisodeRequest.requesterNickname,
                            pendingEpisodeRequest.episodeNumber,
                        ),
                        color = colorScheme.onTertiaryContainer,
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        KanimeTextButton(onClick = onDismissEpisodeRequest) {
                            Text(stringResource(R.string.watch_together_episode_request_dismiss))
                        }
                        KanimeFilledButton(onClick = onApproveEpisodeRequest) {
                            Text(stringResource(R.string.watch_together_episode_request_approve))
                        }
                    }
                }
            }
        }
    } else {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            KanimeTextButton(
                onClick = onRequestEpisodeChange,
                enabled = pendingEpisodeRequest == null,
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationImportant,
                    contentDescription = null,
                    tint = if (pendingEpisodeRequest == null) IconTint.AMBER.color else LocalContentColor.current,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.watch_together_episode_request))
            }
        }
    }
}

@Composable
internal fun WatchTogetherVolumeControls(
    levels: WatchTogetherVolumes,
    showVoice: Boolean,
    onAnimeChange: (Int) -> Unit,
    onVoiceChange: (Int) -> Unit,
    onFinished: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        color = colors.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    stringResource(R.string.watch_together_volume_heading),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                )
                KanimeTextButton(
                    enabled = levels.anime != 100 || (showVoice && levels.voice != 100),
                    onClick = {
                        onAnimeChange(100)
                        if (showVoice) onVoiceChange(100)
                        onFinished()
                    },
                ) {
                    Text(stringResource(R.string.watch_together_volume_reset))
                }
            }
            WatchTogetherVolumeSlider(
                label = stringResource(R.string.watch_together_anime_volume),
                percent = levels.anime,
                onChange = onAnimeChange,
                onFinished = onFinished,
            )
            if (showVoice) {
                WatchTogetherVolumeSlider(
                    label = stringResource(R.string.watch_together_voice_volume),
                    percent = levels.voice,
                    onChange = onVoiceChange,
                    onFinished = onFinished,
                )
            }
        }
    }
}

@Composable
private fun WatchTogetherVolumeSlider(
    label: String,
    percent: Int,
    onChange: (Int) -> Unit,
    onFinished: () -> Unit,
) {
    val valueLabel = stringResource(R.string.watch_together_volume_percent, percent)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(
            text = valueLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    KanimeSlider(
        value = percent.toFloat(),
        valueRange = 0f..100f,
        onValueChange = { onChange(it.roundToInt()) },
        onValueChangeFinished = onFinished,
        modifier = Modifier.fillMaxWidth().semantics {
            contentDescription = label
            stateDescription = valueLabel
        },
    )
}

@Composable
internal fun VoiceInviteBanner(
    sender: WatchTogetherMember,
    onJoin: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier.widthIn(max = 480.dp).fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = RoundedCornerShape(20.dp),
        color = colors.surfaceContainerHighest,
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.36f)),
        shadowElevation = 3.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(Icons.Rounded.Headphones, contentDescription = null, tint = colors.primary)
            Column(Modifier.weight(1f)) {
                Text(
                    text = sender.nickname,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.watch_together_voice_invite),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
            KanimeFilledButton(
                onClick = onJoin,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(stringResource(R.string.watch_together_voice_join))
            }
            KanimeTonalIconButton(onClick = onDismiss, modifier = Modifier.size(44.dp)) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.watch_together_voice_invite_dismiss),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/** Voice opt-in / controls row: connect audio, mic, PTT, speaker, disconnect. */
@Composable
private fun VoiceControlsSection(
    canConnect: Boolean,
    voice: WatchTogetherVoiceState,
    participantCount: Int,
    onToggleDnd: () -> Unit,
    onConnectAudio: () -> Unit,
    onDisconnectAudio: () -> Unit,
    onToggleMicMuted: () -> Unit,
    onSetPttActive: (Boolean) -> Unit,
    onToggleSpeaker: () -> Unit,
    onSetPushToTalk: (Boolean) -> Unit,
) {
    val colorScheme = MaterialTheme.colorScheme
    val voiceActive = voice.isJoined

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.watch_together_voice_heading),
                color = colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier.weight(1f),
            )
            KanimeTextButton(onClick = onToggleDnd) {
                Icon(Icons.Rounded.DoNotDisturbOn, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(
                    if (voiceActive) R.string.watch_together_dnd_leave_voice else R.string.watch_together_dnd_enable,
                ))
            }
        }

        if (!voiceActive) {
            KanimeTonalButton(
                onClick = onConnectAudio,
                enabled = canConnect,
                shape = PillShape,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Headphones,
                    contentDescription = null,
                    tint = IconTint.VIOLET.color,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = when {
                        voice.phase == WatchTogetherVoicePhase.FAILED -> stringResource(R.string.watch_together_voice_retry)
                        participantCount > 0 -> stringResource(R.string.watch_together_voice_join_count, participantCount)
                        else -> stringResource(R.string.watch_together_voice_connect)
                    },
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Text(
                text = stringResource(
                    if (participantCount == 0) R.string.watch_together_voice_opt_in_note
                    else R.string.watch_together_voice_echo_hint,
                ),
                color = colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall,
            )
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!voice.listenOnly && !voice.pushToTalk) {
                    KanimeTonalIconButton(
                        onClick = onToggleMicMuted,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (voice.micMuted) colorScheme.errorContainer else colorScheme.primaryContainer,
                            contentColor = if (voice.micMuted) colorScheme.onErrorContainer else colorScheme.onPrimaryContainer,
                        ),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = if (voice.micMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            contentDescription = stringResource(
                                if (voice.micMuted) R.string.watch_together_mic_unmute else R.string.watch_together_mic_mute,
                            ),
                            tint = if (voice.micMuted) colorScheme.error else IconTint.GREEN.color,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                // Speaker / earpiece routing toggle.
                KanimeTonalIconButton(
                    onClick = onToggleSpeaker,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = if (voice.speakerOn) Icons.Rounded.VolumeUp else Icons.Rounded.Headphones,
                        contentDescription = stringResource(
                            if (voice.speakerOn) R.string.watch_together_speaker_off else R.string.watch_together_speaker_on,
                        ),
                        tint = if (voice.speakerOn) IconTint.BLUE.color else IconTint.CORAL.color,
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                KanimeTextButton(onClick = onDisconnectAudio) {
                    Text(stringResource(R.string.watch_together_voice_disconnect))
                }
            }
            Text(
                text = stringResource(
                    when {
                        voice.peers.isEmpty() -> R.string.watch_together_voice_waiting
                        voice.peers.values.all { it.link == WatchTogetherVoicePeerLink.UNAVAILABLE } ->
                            R.string.watch_together_voice_unavailable
                        voice.listenOnly -> R.string.watch_together_voice_listen_only
                        voice.phase == WatchTogetherVoicePhase.CONNECTING -> R.string.watch_together_voice_connecting
                        else -> R.string.watch_together_voice_connected
                    },
                ),
                color = colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
            if (voice.speakerOn && !voice.listenOnly) {
                Text(
                    text = stringResource(R.string.watch_together_voice_echo_hint),
                    color = colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (!voice.listenOnly) {
                KanimeChoiceGroup(
                    options = BINARY_OPTIONS,
                    selectedOption = voice.pushToTalk,
                    onSelect = onSetPushToTalk,
                    modifier = Modifier.fillMaxWidth(),
                    equalWidths = true,
                ) { ptt ->
                    stringResource(if (ptt) R.string.watch_together_ptt else R.string.watch_together_open_mic)
                }
                if (voice.pushToTalk) {
                    val setPressed by rememberUpdatedState(onSetPttActive)
                    Surface(
                        shape = PillShape,
                        color = if (voice.pttActive) colorScheme.primary else colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .pointerInput(Unit) {
                                detectTapGestures(onPress = {
                                    try {
                                        setPressed(true)
                                        tryAwaitRelease()
                                    } finally {
                                        setPressed(false)
                                    }
                                })
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(
                                if (voice.pttActive) R.string.watch_together_talking else R.string.watch_together_hold,
                            ))
                        }
                    }
                }
            }
        }
    }
}

/** Index zero is the newest entry, even after the in-memory history reaches its cap. */
@Composable
private fun WatchTogetherChatPanel(
    messages: List<WatchTogetherChatMessage>,
    inputEnabled: Boolean,
    draft: MutableState<String>,
    onSend: (String) -> Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val awayFromLatest by remember(listState) {
        derivedStateOf { listState.canScrollBackward }
    }
    var followLatest by remember { mutableStateOf(true) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
            if (!scrolling) followLatest = !listState.canScrollBackward
        }
    }
    val newest = messages.lastOrNull()
    LaunchedEffect(newest?.id) {
        if (newest != null && !listState.isScrollInProgress && (followLatest || newest.isLocal)) {
            listState.scrollToItem(0)
        }
    }

    Surface(
        color = colors.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (messages.isEmpty()) {
                    Text(
                        text = stringResource(R.string.watch_together_chat_empty),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        reverseLayout = true,
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.Bottom),
                    ) {
                        items(
                            count = messages.size,
                            key = { messages[messages.lastIndex - it].id },
                            contentType = { messages[messages.lastIndex - it].isReaction },
                        ) { index ->
                            val message = messages[messages.lastIndex - index]
                            if (message.isReaction) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(text = message.emoji.orEmpty(), fontSize = 16.sp)
                                    Text(
                                        text = message.senderNickname,
                                        color = colors.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            } else {
                                WatchTogetherChatBubble(message)
                            }
                        }
                    }
                    if (awayFromLatest && !listState.isScrollInProgress) {
                        KanimeTonalButton(
                            onClick = {
                                followLatest = true
                                scope.launch { listState.scrollToItem(0) }
                            },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        ) {
                            Icon(Icons.Rounded.ExpandMore, contentDescription = null)
                            Text(stringResource(R.string.watch_together_latest))
                        }
                    }
                }
            }
            WatchTogetherComposer(draft, inputEnabled, onSend)
        }
    }
}

@Composable
private fun WatchTogetherComposer(
    draft: MutableState<String>,
    inputEnabled: Boolean,
    onSend: (String) -> Boolean,
) {
    var failed by remember { mutableStateOf(false) }
    val limit = WatchTogetherProtocol.MAX_CHAT_LENGTH
    val canSend = inputEnabled && draft.value.isNotBlank()
    fun submit() {
        if (!canSend) return
        failed = !onSend(draft.value)
        if (!failed) draft.value = ""
    }

    if (!inputEnabled || failed) {
        Text(
            text = stringResource(
                if (inputEnabled) R.string.watch_together_send_failed else R.string.watch_together_reconnecting,
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = draft.value,
            onValueChange = { next ->
                draft.value = next.filter { it.code >= 0x20 && it.code != 0x7F }.take(limit)
                failed = false
            },
            placeholder = { Text(stringResource(R.string.watch_together_chat_hint), maxLines = 1) },
            isError = failed,
            maxLines = 2,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Send,
            ),
            keyboardActions = KeyboardActions(onSend = { submit() }),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.weight(1f),
        )
        KanimeFilledButton(
            onClick = { submit() },
            enabled = canSend,
            shape = CircleShape,
            contentPadding = PaddingValues(8.dp),
            modifier = Modifier.size(48.dp),
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = stringResource(R.string.watch_together_chat_send),
                modifier = Modifier.size(20.dp),
            )
        }
    }
    if (draft.value.length >= limit - 50) {
        Text(
            text = stringResource(R.string.watch_together_chat_counter, draft.value.length, limit),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun WatchTogetherChatBubble(message: WatchTogetherChatMessage) {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isLocal) Arrangement.End else Arrangement.Start,
    ) {
        Surface(
            color = if (message.isLocal) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
            shape = RoundedCornerShape(
                topStart = if (message.isLocal) 14.dp else 4.dp,
                topEnd = if (message.isLocal) 4.dp else 14.dp,
                bottomStart = 14.dp,
                bottomEnd = 14.dp,
            ),
        ) {
            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = message.senderNickname,
                        color = if (message.isLocal) colorScheme.onPrimaryContainer else colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = formatRelativeTime(message.sentAtEpochMs),
                        color = (if (message.isLocal) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant)
                            .copy(alpha = 0.7f),
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
                Text(
                    text = message.text,
                    color = if (message.isLocal) colorScheme.onPrimaryContainer else colorScheme.onSurface,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

private fun formatRelativeTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    val deltaMinutes = ((System.currentTimeMillis() - epochMs) / 60_000L).coerceAtLeast(0L)
    return when {
        deltaMinutes < 1L -> "<1m"
        deltaMinutes < 60L -> "${deltaMinutes}m"
        else -> {
            val hours = deltaMinutes / 60L
            "${hours}h"
        }
    }
}

@Composable
internal fun WatchTogetherCrownIcon(
    color: Color,
    size: Dp = 14.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.10f, h * 0.80f)
            lineTo(w * 0.14f, h * 0.30f)
            lineTo(w * 0.34f, h * 0.56f)
            lineTo(w * 0.50f, h * 0.18f)
            lineTo(w * 0.66f, h * 0.56f)
            lineTo(w * 0.86f, h * 0.30f)
            lineTo(w * 0.90f, h * 0.80f)
            close()
        }
        drawPath(path = path, color = color)
    }
}

/** The video overlay never needs playback positions, chat history or voice statistics. */
@Immutable
internal data class WatchTogetherOverlayState(
    val code: String,
    val hostId: String,
    val members: List<WatchTogetherMember>,
    val reconnecting: Boolean,
    val dndMode: Boolean,
    val micLive: Boolean?,
    val unreadChatCount: Int,
    val reactions: List<WatchTogetherReactionEvent>,
)

internal fun WatchTogetherUiState.videoOverlayState(): WatchTogetherOverlayState? {
    val room = activeRoom ?: return null
    return WatchTogetherOverlayState(
        code = room.code,
        hostId = room.hostId,
        members = room.members,
        reconnecting = phase is WatchTogetherPhase.Reconnecting ||
            connectionState != WatchTogetherConnectionState.CONNECTED,
        dndMode = dndMode,
        micLive = if (voice.connectedPeerCount > 0) voice.micEnabled else null,
        unreadChatCount = if (dndMode) 0 else unreadChatCount,
        reactions = if (dndMode) emptyList() else activeReactions,
    )
}

/**
 * Non-blocking in-player Watch Together overlays:
 * - Compact presence row (up to 4 initial chips + "+N"), dismissible without blocking video controls
 * - Floating 6-emoji reaction trigger + horizontal picker
 * - 2-second floating & fading emoji reactions over the video surface
 */
@Composable
internal fun BoxScope.WatchTogetherVideoOverlay(
    room: WatchTogetherOverlayState?,
    controlsVisible: Boolean,
    controlsLocked: Boolean,
    compact: Boolean,
    onOpenSheet: () -> Unit,
    onSendReaction: (String) -> Unit,
) {
    if (room == null) return

    var hudDismissed by remember(room.code) { mutableStateOf(false) }
    var pickerExpanded by remember(room.code) { mutableStateOf(false) }

    LaunchedEffect(pickerExpanded) {
        if (pickerExpanded) {
            delay(4500L)
            pickerExpanded = false
        }
    }

    if (!hudDismissed) {
        WatchTogetherReactionsOverlay(reactions = room.reactions, compact = compact)
    }
    if (controlsLocked) return

    // 2. Compact presence row (up to 4 chips + "+N"), positioned clear of top bar chrome.
    val topPadding = when {
        compact && controlsVisible -> 48.dp
        compact -> 8.dp
        controlsVisible -> 68.dp
        else -> 14.dp
    }
    val endPadding = if (compact) 10.dp else 20.dp

    if (!hudDismissed) {
        WatchTogetherPresencePill(
            members = room.members,
            hostId = room.hostId,
            isReconnecting = room.reconnecting,
            micLive = room.micLive,
            compact = compact,
            unreadChatCount = room.unreadChatCount,
            onOpenSheet = onOpenSheet,
            onDismissHud = {
                hudDismissed = true
                pickerExpanded = false
            },
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = topPadding, end = endPadding)
                .zIndex(7f),
        )

        if (room.dndMode || room.reconnecting) return
        // 3. Reaction trigger + 6-emoji bar at BottomStart (never collides with SkipSegmentOverlay at BottomEnd).
        val bottomPadding = when {
            compact && controlsVisible -> 52.dp
            compact -> 10.dp
            controlsVisible -> 118.dp
            else -> 20.dp
        }
        val startPadding = if (compact) 10.dp else 20.dp

        WatchTogetherReactionBar(
            expanded = pickerExpanded,
            compact = compact,
            onToggleExpanded = { pickerExpanded = !pickerExpanded },
            onSelectEmoji = { emoji ->
                onSendReaction(emoji)
                pickerExpanded = false
            },
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = startPadding, bottom = bottomPadding)
                .zIndex(7f),
        )
    } else if (controlsVisible) {
        // Tiny non-intrusive restore pill only when controls are shown.
        Surface(
            onClick = { hudDismissed = false },
            shape = PillShape,
            color = Color.Black.copy(alpha = 0.56f),
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = topPadding, end = endPadding)
                .zIndex(7f),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Group,
                    contentDescription = stringResource(R.string.watch_together_show_hud),
                    tint = IconTint.ROSE.onVideo,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "${room.members.size}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun WatchTogetherPresencePill(
    members: List<WatchTogetherMember>,
    hostId: String,
    isReconnecting: Boolean,
    micLive: Boolean?,
    compact: Boolean,
    unreadChatCount: Int,
    onOpenSheet: () -> Unit,
    onDismissHud: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visibleMembers = remember(members) { members.take(4) }
    val overflowCount = members.size - visibleMembers.size
    val chipSize = if (compact) 22.dp else 26.dp

    Surface(
        onClick = onOpenSheet,
        shape = PillShape,
        color = Color.Black.copy(alpha = 0.62f),
        border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.18f)),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(
                start = if (compact) 6.dp else 8.dp,
                end = if (compact) 4.dp else 6.dp,
                top = 4.dp,
                bottom = 4.dp,
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (isReconnecting) {
                Icon(
                    imageVector = Icons.Rounded.WifiOff,
                    contentDescription = stringResource(R.string.watch_together_reconnecting),
                    tint = IconTint.AMBER.onVideo,
                    modifier = Modifier.size(13.dp),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF4ADE80)),
                )
            }

            if (micLive != null) {
                Icon(
                    imageVector = if (micLive) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                    contentDescription = stringResource(
                        if (micLive) R.string.watch_together_mic_live else R.string.watch_together_mic_muted_badge,
                    ),
                    tint = if (micLive) Color(0xFF4ADE80) else Color.White,
                    modifier = Modifier.size(16.dp),
                )
            }
            visibleMembers.forEach { member ->
                val isHost = member.id == hostId
                Box(
                    modifier = Modifier
                        .size(chipSize)
                        .clip(CircleShape)
                        .background(
                            if (isHost) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.White.copy(alpha = 0.22f)
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = remember(member.nickname) { member.initials },
                        color = if (isHost) MaterialTheme.colorScheme.onPrimary else Color.White,
                        fontSize = if (compact) 9.sp else 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }

            if (overflowCount > 0) {
                Surface(
                    shape = PillShape,
                    color = Color.White.copy(alpha = 0.18f),
                ) {
                    Text(
                        text = "+$overflowCount",
                        color = Color.White,
                        fontSize = if (compact) 9.sp else 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                    )
                }
            }

            // Unread chat badge on the presence pill while the chat panel is collapsed.
            if (unreadChatCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFEF4444),
                ) {
                    Text(
                        text = if (unreadChatCount > 99) "99+" else unreadChatCount.toString(),
                        color = Color.White,
                        fontSize = if (compact) 8.sp else 9.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onDismissHud),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.VisibilityOff,
                    contentDescription = stringResource(R.string.watch_together_hide_hud),
                    tint = IconTint.BLUE.onVideo.copy(alpha = 0.82f),
                    modifier = Modifier.size(12.dp),
                )
            }
        }
    }
}

@Composable
private fun WatchTogetherReactionBar(
    expanded: Boolean,
    compact: Boolean,
    onToggleExpanded: () -> Unit,
    onSelectEmoji: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            onClick = onToggleExpanded,
            shape = CircleShape,
            color = Color.Black.copy(alpha = 0.62f),
            border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.18f)),
            modifier = Modifier.size(if (compact) 34.dp else 40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.Close else Icons.Rounded.AddReaction,
                    contentDescription = stringResource(R.string.watch_together_react),
                    tint = if (expanded) IconTint.CORAL.onVideo else IconTint.AMBER.onVideo,
                    modifier = Modifier.size(if (compact) 18.dp else 20.dp),
                )
            }
        }

        val reducedMotion = LocalReducedMotion.current
        AnimatedVisibility(
            visible = expanded,
            enter = if (reducedMotion) fadeIn(snap()) else fadeIn(tween(140)) + scaleIn(initialScale = 0.9f, animationSpec = tween(140)),
            exit = if (reducedMotion) fadeOut(snap()) else fadeOut(tween(120)) + scaleOut(targetScale = 0.92f, animationSpec = tween(120)),
        ) {
            Surface(
                shape = PillShape,
                color = Color.Black.copy(alpha = 0.72f),
                border = BorderStroke(0.7.dp, Color.White.copy(alpha = 0.18f)),
            ) {
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WatchTogetherProtocol.ALLOWED_REACTIONS.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .size(if (compact) 36.dp else 42.dp)
                                .clip(CircleShape)
                                .clickable { onSelectEmoji(emoji) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = emoji,
                                fontSize = if (compact) 17.sp else 20.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WatchTogetherReactionsOverlay(
    reactions: List<WatchTogetherReactionEvent>,
    compact: Boolean,
) {
    if (reactions.isEmpty()) return
    val reducedMotion = LocalReducedMotion.current
    if (reducedMotion) {
        // Static, non-overlapping reactions, with no frame clock or offscreen layers.
        Column(
            modifier = Modifier.fillMaxSize().zIndex(6f).padding(start = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        ) {
            reactions.takeLast(if (compact) 2 else 3).forEach { reaction ->
                key(reaction.id) {
                    Text(
                        text = "${reaction.emoji}  ${reaction.senderNickname}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 120.dp)
                            .background(Color.Black.copy(alpha = 0.68f), PillShape)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
        }
        return
    }

    BoxWithConstraints(Modifier.fillMaxSize().zIndex(6f)) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        reactions.forEach { reaction ->
            key(reaction.id) {
                val progress = remember { Animatable(0f) }
                LaunchedEffect(Unit) {
                    progress.animateTo(1f, tween(durationMillis = 2000, easing = LinearOutSlowInEasing))
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.widthIn(max = 112.dp).graphicsLayer {
                        // Only update layer properties per frame. Text is measured once.
                        val p = progress.value
                        val sway = sin(p * 6.283f) * (if (compact) 10f else 18f)
                        translationX = (widthPx * reaction.laneFraction - size.width / 2f + sway)
                            .coerceIn(0f, (widthPx - size.width).coerceAtLeast(0f))
                        translationY = (heightPx - size.height) * (0.86f - 0.60f * p)
                        alpha = ((1f - p) / 0.55f).coerceIn(0f, 1f)
                    },
                ) {
                    Text(
                        text = reaction.emoji,
                        fontSize = if (compact) 24.sp else 30.sp,
                    )
                    Surface(
                        shape = PillShape,
                        color = Color.Black.copy(alpha = 0.55f),
                    ) {
                        Text(
                            text = reaction.senderNickname,
                            color = Color.White,
                            fontSize = if (compact) 9.sp else 10.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }
}
