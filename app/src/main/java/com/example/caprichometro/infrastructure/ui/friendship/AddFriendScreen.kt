package com.example.caprichometro.infrastructure.ui.friendship

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.example.caprichometro.infrastructure.ui.components.AppIcons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import com.example.caprichometro.domain.model.UserProfile
import com.example.caprichometro.infrastructure.ui.components.UserAvatar
import com.example.caprichometro.infrastructure.ui.components.localizedUiMessage
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.caprichometro.R
import com.example.caprichometro.domain.model.InviteDeepLink
import com.google.firebase.auth.FirebaseAuth
import kotlin.math.abs

val DarkBackground = Color(0xFF0D0D0D)
val LimeGreen = Color(0xFFD8FF52)
val DarkSurface = Color(0xFF1A1A1A)
private val SubtleGray = Color(0xFF8E8E93)

private val PastelAvatarColors = listOf(
    Color(0xFFA8B8F0),
    Color(0xFFF4A9B8),
    Color(0xFF82C8A9),
    Color(0xFFF6D086),
    Color(0xFFC5A8F0)
)

internal fun friendAvatarColorFor(username: String): Color {
    if (username.isBlank()) return PastelAvatarColors[0]
    val index = abs(username.lowercase().hashCode()) % PastelAvatarColors.size
    return PastelAvatarColors[index]
}

private fun formatDisplayName(username: String): String {
    val clean = username.removePrefix("@").trim()
    if (clean.isEmpty()) return "Usuario"
    return clean.replaceFirstChar { it.uppercase() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFriendScreen(
    viewModel: FriendshipViewModel,
    currentUserId: String,
    onBack: () -> Unit,
    onOpenOwnProfile: () -> Unit = onBack,
    onViewProfile: (userId: String) -> Unit = {},
    onUserBlocked: (String) -> Unit = {}
) {
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    var showInviteSheet by remember { mutableStateOf(false) }
    var friendToRemove by remember { mutableStateOf<UserProfile?>(null) }
    var friendToBlock by remember { mutableStateOf<UserProfile?>(null) }

    val actualUserId = remember(currentUserId) {
        currentUserId.ifBlank { FirebaseAuth.getInstance().currentUser?.uid.orEmpty() }
    }

    LaunchedEffect(actualUserId) {
        if (actualUserId.isNotBlank()) {
            viewModel.listenToIncomingRequests(actualUserId)
            viewModel.refreshProfiles(actualUserId)
        }
    }

    val translatedError = state.errorMessage?.let { localizedUiMessage(it) }

    val requestSentToast = stringResource(R.string.friends_request_sent_toast)
    LaunchedEffect(state.requestSentSuccess) {
        if (state.requestSentSuccess) {
            Toast.makeText(context, requestSentToast, Toast.LENGTH_LONG).show()
            viewModel.clearRequestSentSuccess()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkBackground),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        item(key = "header_and_search") {
            Column(modifier = Modifier.fillMaxWidth()) {
        // Barra superior: "<   Tu gente"
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(48.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.action_back),
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            Text(
                text = stringResource(R.string.friends_screen_title),
                color = Color.White,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .semantics { heading() }
            )
        }

        Spacer(modifier = Modifier.height(30.dp))

        // Encabezado principal
        Text(
            text = stringResource(R.string.friends_hero_title),
            color = Color.White,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5).sp,
            modifier = Modifier.semantics { heading() }
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = stringResource(R.string.friends_hero_subtitle),
            color = SubtleGray,
            fontSize = 14.sp
        )

        Spacer(modifier = Modifier.height(18.dp))

        val loadingCd = stringResource(R.string.action_loading)
        // Buscador en una cápsula, con acción directa a la derecha.
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { viewModel.updateSearchQuery(it) },
            placeholder = {
                Text(
                    text = stringResource(R.string.friends_search_placeholder),
                    color = SubtleGray,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            leadingIcon = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = SubtleGray,
                        modifier = Modifier.size(22.dp)
                    )
                    Text("@", color = SubtleGray, fontSize = 20.sp)
                }
            },
            trailingIcon = {
                val canSearch = state.searchQuery.isNotBlank() && !state.isLoading
                Box(
                    modifier = Modifier
                        .padding(end = 4.dp)
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(LimeGreen.copy(alpha = if (canSearch) 0.45f else 0.30f)),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(
                        onClick = {
                            focusManager.clearFocus()
                            viewModel.searchUser()
                        },
                        enabled = canSearch,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (state.isLoading) {
                            CircularProgressIndicator(
                                color = Color.Black,
                                modifier = Modifier
                                    .size(20.dp)
                                    .semantics { contentDescription = loadingCd },
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = stringResource(R.string.friends_search_action),
                                tint = Color.Black.copy(alpha = if (canSearch) 1f else 0.65f),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    if (state.searchQuery.isNotBlank() && !state.isLoading) {
                        focusManager.clearFocus()
                        viewModel.searchUser()
                    }
                }
            ),
            shape = CircleShape,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = DarkSurface,
                unfocusedContainerColor = DarkSurface,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                focusedLabelColor = LimeGreen,
                unfocusedLabelColor = SubtleGray,
                cursorColor = LimeGreen
            ),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 60.dp)
                .border(1.dp, Color(0xFF242426), CircleShape)
                .onPreviewKeyEvent { keyEvent ->
                    if (keyEvent.type == KeyEventType.KeyUp &&
                        (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                    ) {
                        if (state.searchQuery.isNotBlank() && !state.isLoading) {
                            focusManager.clearFocus()
                            viewModel.searchUser()
                        }
                        true
                    } else {
                        false
                    }
                }
        )

        translatedError?.let { errorText ->
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF2B181A), RoundedCornerShape(12.dp))
                    .border(1.dp, Color(0xFFFF6B6B).copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Assertive },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = errorText,
                    color = Color(0xFFFFB4B4),
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { viewModel.clearError() },
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = Color(0xFFFFB4B4),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (state.usernameSuggestions.isNotEmpty() && state.userFound == null) {
            Spacer(modifier = Modifier.height(8.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkSurface, RoundedCornerShape(14.dp))
                    .border(1.dp, Color(0xFF2C2C2E), RoundedCornerShape(14.dp))
                    .semantics { liveRegion = LiveRegionMode.Polite }
            ) {
                state.usernameSuggestions.forEachIndexed { index, suggestion ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable(role = Role.Button) {
                                focusManager.clearFocus()
                                viewModel.selectSuggestedUsername(suggestion)
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = null,
                            tint = SubtleGray,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "@$suggestion",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (index < state.usernameSuggestions.lastIndex) {
                        HorizontalDivider(color = Color(0xFF2C2C2E), thickness = 0.5.dp)
                    }
                }
            }
        }

        // Resultado de búsqueda (si hay un usuario encontrado)
        state.userFound?.let { user ->
            val isSelf = user.uid == actualUserId
            val isAlreadyFriend = state.friends.any { it.uid == user.uid }
            val hasAlreadySentRequest = user.uid in state.directRequestSentUids
            val unavailableToast = stringResource(R.string.friends_search_unavailable_toast)
            val tapAddToast = stringResource(R.string.friends_search_tap_add_toast, user.username)
            val alreadySentToast = stringResource(R.string.friends_request_sent_toast)

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(DarkSurface, RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Button) {
                            when {
                                isSelf -> onOpenOwnProfile()
                                isAlreadyFriend -> onViewProfile(user.uid)
                                state.isFriendRequestBlocked -> Toast.makeText(
                                    context,
                                    unavailableToast,
                                    Toast.LENGTH_SHORT
                                ).show()
                                hasAlreadySentRequest -> Toast.makeText(
                                    context,
                                    alreadySentToast,
                                    Toast.LENGTH_SHORT
                                ).show()
                                else -> Toast.makeText(
                                    context,
                                    tapAddToast,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        .padding(end = 8.dp)
                ) {
                    UserAvatar(
                        photoUrl = user.photoUrl,
                        username = user.username,
                        size = 44.dp,
                        backgroundColor = friendAvatarColorFor(user.username),
                        fontSize = 16.sp,
                        decorative = true
                    )

                    Column {
                        Text(
                            text = formatDisplayName(user.username),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "@${user.username}",
                            color = SubtleGray,
                            fontSize = 13.sp
                        )
                    }
                }

                when {
                    isSelf -> {
                        Text(
                            text = stringResource(R.string.friends_label_you),
                            color = SubtleGray,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    state.isFriendRequestBlocked -> {
                        Text(
                            text = stringResource(R.string.friends_label_unavailable),
                            color = Color(0xFFFF5252),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    isAlreadyFriend -> {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = stringResource(R.string.friends_already_friends_cd),
                            tint = SubtleGray,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    state.incomingRequests.any { it.sender.uid == user.uid } -> {
                        Text(
                            text = stringResource(R.string.friends_sent_you_request),
                            color = LimeGreen,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    hasAlreadySentRequest -> {
                        Text(
                            text = stringResource(R.string.friends_request_sent_badge),
                            color = LimeGreen,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    else -> {
                        Button(
                            onClick = { viewModel.sendRequest(actualUserId) },
                            enabled = !state.isSendingRequest,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LimeGreen,
                                contentColor = Color.Black
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                        ) {
                            if (state.isSendingRequest) {
                                CircularProgressIndicator(
                                    color = Color.Black,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .semantics { contentDescription = loadingCd },
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = stringResource(R.string.friends_add_button),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(22.dp))

        // SECCIÓN: SOLICITUDES
        val requestsCountCd = stringResource(R.string.friends_requests_count_cd, state.incomingRequests.size)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.friends_section_requests),
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { heading() }
            )

            Surface(
                color = Color(0xFF1F2215),
                shape = CircleShape,
                modifier = Modifier
                    .size(32.dp)
                    .semantics { contentDescription = requestsCountCd }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = "${state.incomingRequests.size}",
                        color = LimeGreen,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (state.incomingRequests.isEmpty()) {
            item(key = "empty_requests") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF1A1A1D))
                        .border(1.dp, Color(0xFF28282B), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .background(LimeGreen.copy(alpha = 0.12f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = AppIcons.Group,
                            contentDescription = null,
                            tint = LimeGreen,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = stringResource(R.string.friends_requests_empty),
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.friends_requests_empty_subtitle),
                            color = SubtleGray,
                            fontSize = 14.sp,
                            lineHeight = 19.sp
                        )
                    }
                }
            }
        } else {
            items(
                items = state.incomingRequests,
                key = { request -> "req_${request.friendshipId}" }
            ) { request ->
                val tapAcceptToast = stringResource(R.string.friends_search_tap_accept_toast, request.sender.username)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1A1A1D))
                        .border(1.dp, Color(0xFF28282B), RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button) {
                                Toast.makeText(
                                    context,
                                    tapAcceptToast,
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                            .padding(end = 8.dp)
                    ) {
                        UserAvatar(
                            photoUrl = request.sender.photoUrl,
                            username = request.sender.username,
                            size = 44.dp,
                            backgroundColor = Color(0xFFA8B8F0),
                            fontSize = 16.sp,
                            decorative = true
                        )

                        Column {
                            Text(
                                text = formatDisplayName(request.sender.username),
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = stringResource(R.string.friends_request_subtitle, request.sender.username),
                                color = SubtleGray,
                                fontSize = 13.sp
                            )
                        }
                    }

                    val isResponding = request.friendshipId in state.respondingRequestIds
                    val acceptUserCd = stringResource(R.string.friends_accept_user_cd, request.sender.username)
                    val declineUserCd = stringResource(R.string.friends_decline_user_cd, request.sender.username)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Button(
                            onClick = { viewModel.acceptRequest(request.friendshipId) },
                            enabled = !isResponding,
                            shape = RoundedCornerShape(50),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = LimeGreen,
                                contentColor = Color.Black
                            ),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .semantics { contentDescription = acceptUserCd }
                        ) {
                            Text(
                                text = stringResource(R.string.friends_accept_button),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }

                        IconButton(
                            onClick = { viewModel.declineRequest(request.friendshipId) },
                            enabled = !isResponding,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = declineUserCd,
                                tint = SubtleGray,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        item(key = "friends_header") {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(modifier = Modifier.height(24.dp))
                val friendsCountCd = stringResource(R.string.friends_section_my_friends_count_cd, state.friends.size)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.friends_section_my_friends),
                        color = Color.White,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Surface(
                        color = Color(0xFF1F2215),
                        shape = CircleShape,
                        modifier = Modifier
                            .size(32.dp)
                            .semantics { contentDescription = friendsCountCd }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "${state.friends.size}",
                                color = LimeGreen,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (state.friends.isEmpty()) {
            item(key = "empty_friends") {
                Text(
                    text = stringResource(R.string.friends_empty_list),
                    color = SubtleGray,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFF1A1A1D))
                        .border(1.dp, Color(0xFF28282B), RoundedCornerShape(20.dp))
                        .padding(16.dp)
                )
            }
        } else {
            item(key = "friends_list") {
                val listShape = RoundedCornerShape(20.dp)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(listShape)
                        .background(Color(0xFF1A1A1D))
                        .border(1.dp, Color(0xFF28282B), listShape)
                ) {
                    state.friends.forEachIndexed { index, friend ->
                        var menuExpanded by remember(friend.uid) { mutableStateOf(false) }
                        val avatarColor = PastelAvatarColors[(index + 1) % PastelAvatarColors.size]
                        val viewFriendLabel = stringResource(R.string.friends_menu_view_profile)
                        val friendOptionsCd = stringResource(R.string.friends_options_user_cd, friend.username)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 88.dp)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = viewFriendLabel
                                ) { onViewProfile(friend.uid) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                UserAvatar(
                                    photoUrl = friend.photoUrl,
                                    username = friend.username,
                                    size = 52.dp,
                                    backgroundColor = avatarColor,
                                    fontSize = 20.sp,
                                    decorative = true
                                )
                                Column {
                                    Text(
                                        text = formatDisplayName(friend.username),
                                        color = Color.White,
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "@${friend.username}",
                                        color = SubtleGray,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Box {
                                IconButton(
                                    onClick = { menuExpanded = true },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.semantics { contentDescription = friendOptionsCd },
                                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        repeat(3) {
                                            Box(
                                                modifier = Modifier
                                                    .size(4.dp)
                                                    .background(SubtleGray, CircleShape)
                                            )
                                        }
                                    }
                                }
                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                    modifier = Modifier.background(Color(0xFF242424))
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.friends_menu_view_profile), color = Color.White) },
                                        onClick = {
                                            menuExpanded = false
                                            onViewProfile(friend.uid)
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.profile_remove_friend_action), color = Color.White) },
                                        onClick = {
                                            menuExpanded = false
                                            friendToRemove = friend
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.action_block), color = Color(0xFFFF5252)) },
                                        onClick = {
                                            menuExpanded = false
                                            friendToBlock = friend
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "invite_footer") {
            val inviteTitle = stringResource(R.string.friends_invite_card_title)
            val inviteSubtitle = stringResource(R.string.friends_invite_card_subtitle)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 20.dp, bottom = 12.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF1A1A1D))
                    .border(1.dp, Color(0xFF28282B), RoundedCornerShape(20.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = inviteTitle
                    ) { showInviteSheet = true }
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(60.dp)
                        .background(LimeGreen.copy(alpha = 0.14f), CircleShape)
                        .border(1.dp, LimeGreen.copy(alpha = 0.35f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = LimeGreen,
                        modifier = Modifier.size(30.dp)
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = (-3).dp, y = 2.dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(LimeGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "+",
                            color = Color.Black,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 16.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = inviteTitle,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = inviteSubtitle,
                        color = SubtleGray,
                        fontSize = 14.sp,
                        lineHeight = 18.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    tint = LimeGreen,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }

    friendToRemove?.let { target ->
        AlertDialog(
            onDismissRequest = { friendToRemove = null },
            title = { Text(stringResource(R.string.profile_remove_friend_action), color = Color.White) },
            text = {
                Text(
                    stringResource(R.string.friends_remove_dialog_body, target.username),
                    color = SubtleGray
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.removeFriend(actualUserId, target.uid)
                        friendToRemove = null
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { friendToRemove = null }) {
                    Text(stringResource(R.string.action_cancel), color = Color.White)
                }
            },
            containerColor = Color(0xFF1E1E20)
        )
    }

    friendToBlock?.let { target ->
        AlertDialog(
            onDismissRequest = { friendToBlock = null },
            title = { Text(stringResource(R.string.friends_block_dialog_title), color = Color.White) },
            text = {
                Text(
                    stringResource(R.string.friends_block_dialog_body, target.username),
                    color = SubtleGray
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val blockedUid = target.uid
                        viewModel.blockUser(actualUserId, blockedUid) {
                            onUserBlocked(blockedUid)
                        }
                        friendToBlock = null
                    }
                ) {
                    Text(stringResource(R.string.action_block), color = Color(0xFFFF5252), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { friendToBlock = null }) {
                    Text(stringResource(R.string.action_cancel), color = Color.White)
                }
            },
            containerColor = Color(0xFF1E1E20)
        )
    }

    if (showInviteSheet) {
        val usernameToShare = state.currentUsername?.takeIf { it.isNotBlank() }
        val inviteChooserTitle = stringResource(R.string.friends_invite_button)
        val inviteSubject = stringResource(R.string.friends_invite_subject)
        val inviteClipboardLabel = stringResource(R.string.friends_invite_clipboard_label)
        val inviteCopiedToast = stringResource(R.string.friends_invite_copied_toast)
        InviteFriendBottomSheet(
            username = usernameToShare,
            photoUrl = state.currentUserProfile?.photoUrl.orEmpty(),
            onDismiss = { showInviteSheet = false },
            onOpenOwnProfile = {
                showInviteSheet = false
                onOpenOwnProfile()
            },
            onShareInvite = {
                val shareText = InviteDeepLink.buildShareMessage(usernameToShare)
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, inviteSubject)
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                context.startActivity(Intent.createChooser(shareIntent, inviteChooserTitle))
            },
            onCopyDirectLink = {
                val linkToCopy = if (!usernameToShare.isNullOrBlank()) {
                    InviteDeepLink.buildWebUrl(usernameToShare)
                } else {
                    InviteDeepLink.buildShareMessage(null)
                }
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText(inviteClipboardLabel, linkToCopy))
                Toast.makeText(context, inviteCopiedToast, Toast.LENGTH_SHORT).show()
            }
        )
    }
}
