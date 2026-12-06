package com.feiyl.app.v2

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import coil.compose.AsyncImage
import coil.request.ImageRequest

val Blue = Color(0xFF2F8CFF)

private val Light = lightColorScheme(
    primary = Blue, onPrimary = Color.White, primaryContainer = Color(0xFFD8E9FF), onPrimaryContainer = Color(0xFF001D36),
    secondaryContainer = Color(0xFFD8E9FF), background = Color.White, surface = Color.White,
    surfaceVariant = Color(0xFFF2F2F7), onSurfaceVariant = Color(0xFF6B7280), surfaceContainer = Color(0xFFF7F7FA)
)

private val Dark = darkColorScheme(
    primary = Color(0xFF5AA7FF), onPrimary = Color(0xFF00213F), primaryContainer = Color(0xFF214D7A), onPrimaryContainer = Color.White,
    secondaryContainer = Color(0xFF214D7A), background = Color(0xFF0F1621), surface = Color(0xFF0F1621),
    surfaceVariant = Color(0xFF1C2733), onSurfaceVariant = Color(0xFF93A1B1), surfaceContainer = Color(0xFF17212B)
)

/** mode: 0 ikut sistem, 1 terang, 2 gelap */
@Composable
fun FeiylTheme(mode: Int, content: @Composable () -> Unit) {
    val dark = when (mode) { 1 -> false; 2 -> true; else -> isSystemInDarkTheme() }
    val base = if (dark) Dark else Light
    val accent = Prefs.accents[Prefs.accent.coerceIn(0, Prefs.accents.lastIndex)]
    val colors = if (Prefs.accent == 0) base else base.copy(primary = accent, primaryContainer = lerp(base.surface, accent, 0.3f))
    val view = LocalView.current
    SideEffect {
        val window = (view.context as Activity).window
        window.statusBarColor = colors.surface.toArgb()
        window.navigationBarColor = colors.surfaceContainer.toArgb()
        val insets = WindowCompat.getInsetsController(window, view)
        insets.isAppearanceLightStatusBars = !dark
        insets.isAppearanceLightNavigationBars = !dark
    }
    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(20.dp),
            extraLarge = RoundedCornerShape(26.dp)
        )
    ) { Surface(Modifier.fillMaxSize(), content = content) }
}

private val avatarColors = listOf(
    Color(0xFFE17076), Color(0xFF7BC862), Color(0xFFE5A64E), Color(0xFF65AADD),
    Color(0xFFA695E7), Color(0xFFEE7AAE), Color(0xFF6EC9CB)
)

@Composable
fun Avatar(seed: String, title: String, size: Dp = 52.dp, photo: String = "", onClick: (() -> Unit)? = null) {
    Box(
        Modifier.size(size).clip(CircleShape)
            .background(avatarColors[(seed.hashCode() and 0x7fffffff) % avatarColors.size])
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        // huruf awal tetap di bawah; foto menutupinya setelah berhasil dimuat
        Text(
            title.trim().take(1).uppercase().ifEmpty { "?" },
            color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp
        )
        if (photo.isNotEmpty()) AsyncImage(
            model = ImageRequest.Builder(LocalContext.current).data(mediaUrl(photo)).crossfade(true).build(),
            contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
fun BackBar(title: String, onBack: () -> Unit) {
    CenterAlignedTopAppBar(
        expandedHeight = 56.dp,
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold) },
        navigationIcon = {
            IconButton(onClick = onBack) { Icon(FeiylIcons.Back, "Kembali", tint = MaterialTheme.colorScheme.primary) }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
    )
}

@Composable
fun Row2(
    seed: String, title: String, subtitle: String, trailing: String = "",
    unread: Boolean = false, photo: String = "", verified: Boolean = false,
    onLongClick: (() -> Unit)? = null, tags: List<String> = emptyList(), onClick: () -> Unit
) {
    Column {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Avatar(seed, title.removePrefix("@"), photo = photo)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            TitleWithBadge(title, verified, fontWeight = FontWeight.SemiBold, tags = tags)
            if (subtitle.isNotEmpty()) EmojiText(
                subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            if (trailing.isNotEmpty()) Text(trailing, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            if (unread) Box(Modifier.padding(top = 6.dp).size(11.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
    }
    HorizontalDivider(Modifier.padding(start = 78.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f))
    }
}

@Composable
fun Hint(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
