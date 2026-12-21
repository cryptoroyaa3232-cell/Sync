package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ui.theme.LocalGlassTokens

/**
 * Circular user profile avatar powered by Coil with crossfade and a clean
 * tinted monogram/icon fallback when signed out or offline.
 */
@Composable
fun UserAvatar(
    displayName: String,
    photoUrl: String,
    size: Dp = 36.dp,
    borderColor: Color? = null,
    contentDescription: String? = null,
    modifier: Modifier = Modifier
) {
    val tokens = LocalGlassTokens.current
    val context = LocalContext.current
    var loadFailed by remember(photoUrl) { mutableStateOf(false) }

    val initial = remember(displayName) {
        displayName.trim().firstOrNull()?.uppercase().orEmpty()
    }
    val effectiveBorder = borderColor ?: tokens.primary.copy(alpha = 0.28f)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(tokens.primarySoft)
            .border(1.dp, effectiveBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (photoUrl.isNotBlank() && !loadFailed) {
            AsyncImage(
                model = remember(context, photoUrl) {
                    ImageRequest.Builder(context)
                        .data(photoUrl)
                        .crossfade(true)
                        .build()
                },
                contentDescription = contentDescription ?: displayName,
                contentScale = ContentScale.Crop,
                onError = { loadFailed = true },
                modifier = Modifier.fillMaxSize()
            )
        } else if (initial.isNotBlank()) {
            Text(
                text = initial,
                style = if (size >= 44.dp) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = tokens.primary
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Person,
                contentDescription = contentDescription,
                tint = tokens.primary,
                modifier = Modifier.size(size * 0.54f)
            )
        }
    }
}
