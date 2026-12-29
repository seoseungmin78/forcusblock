package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import com.example.data.repository.InstalledAppsProvider

/**
 * Displays an installed app icon. When [isBlocked] is true, applies a Power-Saving-inspired
 * desaturated dimmed filter with a crisp lock badge overlay so actively blocked apps are
 * instantly recognizable at a glance.
 */
@Composable
fun AppIconView(
    packageName: String,
    appName: String,
    appsProvider: InstalledAppsProvider,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    isBlocked: Boolean = false
) {
    val imageBitmap = remember(packageName) {
        appsProvider.getAppIcon(packageName)?.let { drawable ->
            runCatching { drawable.toBitmap(width = 96, height = 96).asImageBitmap() }.getOrNull()
        }
    }

    val blockedColorFilter = remember {
        val matrix = ColorMatrix().apply { setToSaturation(0.16f) }
        ColorFilter.colorMatrix(matrix)
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        val iconShape = RoundedCornerShape(12.dp)
        if (imageBitmap != null) {
            Image(
                bitmap = imageBitmap,
                contentDescription = if (isBlocked) "$appName (차단 중)" else appName,
                colorFilter = if (isBlocked) blockedColorFilter else null,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(iconShape)
                    .alpha(if (isBlocked) 0.58f else 1f)
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(iconShape)
                    .background(
                        if (isBlocked) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                    )
                    .alpha(if (isBlocked) 0.65f else 1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = appName.take(1).uppercase(),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isBlocked) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    }
                )
            }
        }

        if (isBlocked) {
            // Subtle dark veil like Samsung One UI Power Saving mode
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(iconShape)
                    .background(Color.Black.copy(alpha = 0.28f))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), iconShape)
            )
            // Crisp lock badge in bottom-right corner
            val badgeSize = (size.value * 0.44f).coerceIn(16f, 22f).dp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(badgeSize)
                    .clip(CircleShape)
                    .background(Color(0xFF0E1629))
                    .border(1.2.dp, Color(0xFFF59E0B), CircleShape)
                    .padding(2.dp),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = "차단됨",
                    tint = Color(0xFFFBBF24),
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
