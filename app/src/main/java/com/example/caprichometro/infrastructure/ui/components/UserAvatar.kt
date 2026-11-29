package com.example.caprichometro.infrastructure.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import coil.compose.AsyncImage
import com.example.caprichometro.R
import com.example.caprichometro.infrastructure.util.rememberImageModel

@Composable
fun UserAvatar(
    photoUrl: String,
    username: String,
    size: Dp,
    backgroundColor: Color,
    fontSize: TextUnit,
    modifier: Modifier = Modifier,
    textColor: Color = Color(0xFF1A1A1A),
    decorative: Boolean = false
) {
    val initial = username.removePrefix("@").trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    var loadFailed by remember(photoUrl) { mutableStateOf(false) }
    val imageModel = rememberImageModel(photoUrl)
    val avatarCd = if (decorative) null else stringResource(R.string.avatar_cd, username)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(backgroundColor)
            .then(if (decorative) Modifier.clearAndSetSemantics {} else Modifier),
        contentAlignment = Alignment.Center
    ) {
        if (photoUrl.isNotBlank() && !loadFailed) {
            AsyncImage(
                model = imageModel,
                contentDescription = avatarCd,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = initial,
                color = textColor,
                fontSize = fontSize,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
