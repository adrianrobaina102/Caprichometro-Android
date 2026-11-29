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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.example.caprichometro.infrastructure.ui.components.AppIcons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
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
private val DividerDark = Color(0xFF222222)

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
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp)
    ) {
        item(key = "header_and_search") {
            Column(modifier = Modifier.fillMaxWidth()) {
        // Barra superior: "<   Tu gente"
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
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
                    modifier = Modifier.size(28.dp)
                )
            }

            Text(
                text = stringResource(R.string.friends_screen_title),
                color = Color.White,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .semantics { heading() }
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        // Encabezado principal
        Text(
            text = stringResource(R.string.friends_hero_title),
            color = Color.White,
            fontSize = 30.sp,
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

        Spacer(modifier = Modifier.height(22.dp))

        val loadingCd = stringResource(R.string.action_loading)
        // Buscador redondeado estilo mockup
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { viewModel.updateSearchQuery(it) },
            label = {
                Text(
                    text = stringResource(R.string.friends_search_placeholder),
                    color = SubtleGray,
                    fontSize = 15.sp
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Default.Search,
                    contentDescription = null,
                    tint = SubtleGray
                )
            },
            trailingIcon = {
                if (state.isLoading) {
                    CircularProgressIndicator(
                        color = LimeGreen,
                        modifier = Modifier
                            .size(20.dp)
                            .semantics { contentDescription = loadingCd },
                        strokeWidth = 2.dp
                    )
                } else if (state.searchQuery.isNotBlank()) {
                    TextButton(
                        onClick = {
                            focusManager.clearFocus()
                            viewModel.searchUser()
                        }
                    ) {
                        Text(
                            text = stringResource(R.string.friends_search_action),
                            color = LimeGreen,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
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
            shape = RoundedCornerShape(16.dp),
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

        Spacer(modifier = Modifier.height(28.dp))

        // SECCIÓN: SOLICITUDES
        val requestsCountCd = stringResource(R.string.friends_requests_count_cd, state.incomingRequests.size)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = stringResource(R.string.friends_section_requests),
                color = SubtleGray,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                modifier = Modifier.semantics { heading() }
            )

            Surface(
                color = Color(0xFF1F2215),
                shape = RoundedCornerShape(50),
                modifier = Modifier.semantics { contentDescription = requestsCountCd }
            ) {
                Text(
                    text = "${state.incomingRequests.size}",
                    color = LimeGreen,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))
            }
        }

        if (state.incomingRequests.isEmpty()) {
            item(key = "empty_requests") {
                Text(
                    text = stringResource(R.string.friends_requests_empty),
                    color = SubtleGray,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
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
                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = DividerDark, thickness = 1.dp)
                Spacer(modifier = Modifier.height(20.dp))

                // SECCIÓN: MIS AMIGOS · N
                Text(
                    text = stringResource(R.string.friends_section_my_friends, state.friends.size),
                    color = SubtleGray,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.semantics { heading() }
                )

                Spacer(modifier = Modifier.height(14.dp))
            }
        }

        if (state.friends.isEmpty()) {
            item(key = "empty_friends") {
                Text(
                    text = stringResource(R.string.friends_empty_list),
                    color = SubtleGray,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        } else {
            itemsIndexed(
                items = state.friends,
                key = { _, friend -> "friend_${friend.uid}" }
            ) { index, friend ->
                var menuExpanded by remember(friend.uid) { mutableStateOf(false) }
                val avatarColor = PastelAvatarColors[(index + 1) % PastelAvatarColors.size]

                val viewFriendLabel = stringResource(R.string.friends_menu_view_profile)
                val friendOptionsCd = stringResource(R.string.friends_options_user_cd, friend.username)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1A1A1D))
                        .border(1.dp, Color(0xFF28282B), RoundedCornerShape(16.dp))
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
                            size = 44.dp,
                            backgroundColor = avatarColor,
                            fontSize = 16.sp,
                            decorative = true
                        )

                        Column {
                            Text(
                                text = formatDisplayName(friend.username),
                                color = Color.White,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = "@${friend.username}",
                                color = SubtleGray,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { menuExpanded = true },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = friendOptionsCd,
                                tint = SubtleGray,
                                modifier = Modifier.size(20.dp)
                            )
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

        item(key = "invite_footer") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 16.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF1A1A1D))
                    .border(1.dp, Color(0xFF28282B), RoundedCornerShape(18.dp))
                    .padding(16.dp)
            ) {
                // Botón inferior: "Invitar a un amigo"
                Button(
                    onClick = { showInviteSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFF2F2F2),
                        contentColor = Color.Black
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.friends_invite_button),
                        color = Color.Black,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Pie de privacidad: "Sin seguidores públicos. Sin desconocidos."
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Icon(
                        imageVector = AppIcons.VerifiedUser,
                        contentDescription = null,
                        tint = SubtleGray,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.friends_privacy_footer),
                        color = SubtleGray,
                        fontSize = 12.sp
                    )
                }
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
