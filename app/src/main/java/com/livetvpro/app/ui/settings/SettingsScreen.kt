package com.livetvpro.app.ui.settings

import android.content.Intent
import android.os.Build
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.luminance
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.livetvpro.app.R
import com.livetvpro.app.ui.navigation.Routes
import com.livetvpro.app.utils.NativeListenerManager

private val BergenSans = FontFamily(Font(R.font.bergen_sans))

private val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

interface SettingsActions {
    fun onSettingsCopyright()
    fun onSettingsNotice()
    fun onSettingsShareApp()
    fun onSettingsFloatingPlayer()
}

@Composable
fun SettingsScreen(
    navController: NavController,
    listenerManager: NativeListenerManager,
    settingsActions: SettingsActions,
) {
    val context = LocalContext.current

    val navBarBottom = WindowInsets.navigationBars
        .asPaddingValues()
        .calculateBottomPadding()

    val bottomPadding = maxOf(
        navBarBottom
            + dimensionResource(R.dimen.nav_bottom_margin)
            + dimensionResource(R.dimen.nav_height),
        90.dp
    )

    val glassBackdrop = rememberLayerBackdrop()
    val colors = MaterialTheme.colorScheme
    val isDarkTheme = colors.background.luminance() < 0.5f
    val blobAlpha = if (isDarkTheme) 0.38f else 0.30f

    Box(modifier = Modifier.fillMaxSize()) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .layerBackdrop(glassBackdrop)
            .background(colors.background)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(colors.primary.copy(alpha = blobAlpha), Color.Transparent),
                    center = Offset(size.width * 0.12f, size.height * 0.10f),
                    radius = size.width * 0.75f,
                ),
                radius = size.width * 0.75f,
                center = Offset(size.width * 0.12f, size.height * 0.10f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(colors.tertiary.copy(alpha = blobAlpha), Color.Transparent),
                    center = Offset(size.width * 0.95f, size.height * 0.45f),
                    radius = size.width * 0.8f,
                ),
                radius = size.width * 0.8f,
                center = Offset(size.width * 0.95f, size.height * 0.45f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(colors.secondary.copy(alpha = blobAlpha), Color.Transparent),
                    center = Offset(size.width * 0.1f, size.height * 0.88f),
                    radius = size.width * 0.8f,
                ),
                radius = size.width * 0.8f,
                center = Offset(size.width * 0.1f, size.height * 0.88f),
            )
        }
    }
    CompositionLocalProvider(LocalGlassBackdrop provides glassBackdrop) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = bottomPadding,
        ),
    ) {

        item { SectionHeader("Quick Access") }

        item {
            SettingsCard(icon = R.drawable.ic_network_stream, label = "Network Stream") {
                navController.navigate(Routes.NETWORK_STREAM)
            }
        }
        item {
            SettingsCard(icon = R.drawable.ic_playlist, label = "Playlists") {
                navController.navigate(Routes.PLAYLISTS)
            }
        }
        item {
            SettingsCard(icon = R.drawable.ic_cricket, label = "Cricket Score") {
                navController.navigate(Routes.CRICKET_SCORE)
            }
        }
        item {
            SettingsCard(icon = R.drawable.ic_football, label = "Football Score") {
                navController.navigate(Routes.FOOTBALL_SCORE)
            }
        }
        item {
            SettingsCard(icon = R.drawable.ic_device_id, label = "Device ID") {
                navController.navigate(Routes.DEVICE_ID)
            }
        }
        item {
            SettingsCard(icon = R.drawable.ic_pip, label = "Floating Player", bottomMargin = 16.dp) {
                settingsActions.onSettingsFloatingPlayer()
            }
        }

        item { SectionHeader("Player Settings") }

        item {
            SettingsCard(
                icon         = R.drawable.ic_settings,
                label        = "Player Settings",
                sublabel     = "Player Layouts, Aspect ratio, Quality",
                showChevron  = true,
                bottomMargin = 16.dp,
            ) {
                navController.navigate(Routes.PLAYER_LAYOUTS)
            }
        }

        item {
            SettingsCard(
                icon         = PlaybackIcon,
                label        = "Playback",
                sublabel     = "Volume, Gestures, Streaming",
                showChevron  = true,
                bottomMargin = 16.dp,
            ) {
                navController.navigate(Routes.PLAYBACK)
            }
        }

        item { SectionHeader("Appearance") }

        item {
            SettingsCard(
                icon        = R.drawable.ic_theme_auto,
                label       = "Appearance",
                sublabel    = "Theme, Light/Dark mode, AMOLED",
                iconTint    = MaterialTheme.colorScheme.primary,
                showChevron = true,
                bottomMargin = 16.dp,
            ) {
                navController.navigate(Routes.APPEARANCE)
            }
        }

        item { SectionHeader("Settings") }

        item {
            SettingsCard(icon = R.drawable.ic_share, label = "Share App") {
                settingsActions.onSettingsShareApp()
            }
        }
        item {
            SettingsCard(icon = R.drawable.ic_contact, label = "Contact") {
                val url = listenerManager.getContactUrl().takeIf { it.isNotBlank() }
                if (url != null) try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) { }
            }
        }
        item {
            SettingsCard(icon = R.drawable.ic_website, label = "Website") {
                val url = listenerManager.getWebUrl().takeIf { it.isNotBlank() }
                if (url != null) try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) { }
            }
        }
        item {
            SettingsCard(icon = R.drawable.ic_email, label = "Email Us") {
                val email = listenerManager.getEmailUs().takeIf { it.isNotBlank() }
                if (email != null) {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$email")).apply {
                        putExtra(Intent.EXTRA_SUBJECT, "LiveTVPro Support")
                    }
                    context.startActivity(Intent.createChooser(intent, "Send Email"))
                }
            }
        }
        item {
            SettingsCard(icon = R.drawable.ic_copyright, label = "Copyright") {
                settingsActions.onSettingsCopyright()
            }
        }
        item {
            SettingsCard(icon = R.drawable.ic_info, label = "Notice") {
                settingsActions.onSettingsNotice()
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }

        item {
            val exitInteraction = remember { MutableInteractionSource() }
            val exitFocused by exitInteraction.collectIsFocusedAsState()
            Card(
                modifier  = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .border(
                        width = if (exitFocused) 3.dp else 0.dp,
                        color = if (exitFocused) Color.White else Color.Transparent,
                        shape = RoundedCornerShape(12.dp),
                    )
                    .clickable(interactionSource = exitInteraction, indication = LocalIndication.current) {
                        (context as? android.app.Activity)?.finishAffinity()
                    },
                shape     = RoundedCornerShape(12.dp),
                colors    = CardDefaults.cardColors(containerColor = Color(0xFFFF4444)),
            ) {
                Row(
                    modifier          = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        painter           = painterResource(R.drawable.ic_exit),
                        contentDescription = null,
                        tint              = Color.White,
                        modifier          = Modifier.size(24.dp),
                    )
                    Text(
                        text     = "Exit",
                        fontFamily = BergenSans,
                        color    = Color.White,
                        modifier = Modifier.padding(start = 16.dp),
                    )
                }
            }
        }

    }
    }
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text     = title,
        fontFamily = BergenSans,
        fontSize = 14.sp,
        color    = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 8.dp, top = 8.dp),
    )
}

@Composable
private fun SettingsCard(
    icon: Int,
    label: String,
    sublabel: String? = null,
    iconTint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    showChevron: Boolean = false,
    bottomMargin: androidx.compose.ui.unit.Dp = 8.dp,
    onClick: () -> Unit,
) {
    SettingsCard(
        icon = {
            Icon(
                painter            = painterResource(icon),
                contentDescription = null,
                tint               = iconTint,
                modifier           = Modifier.size(24.dp),
            )
        },
        label        = label,
        sublabel     = sublabel,
        showChevron  = showChevron,
        bottomMargin = bottomMargin,
        onClick      = onClick,
    )
}

@Composable
private fun SettingsCard(
    icon: ImageVector,
    label: String,
    sublabel: String? = null,
    iconTint: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    showChevron: Boolean = false,
    bottomMargin: androidx.compose.ui.unit.Dp = 8.dp,
    onClick: () -> Unit,
) {
    SettingsCard(
        icon = {
            Icon(
                imageVector        = icon,
                contentDescription = null,
                tint               = iconTint,
                modifier           = Modifier.size(24.dp),
            )
        },
        label        = label,
        sublabel     = sublabel,
        showChevron  = showChevron,
        bottomMargin = bottomMargin,
        onClick      = onClick,
    )
}

@Composable
private fun SettingsCard(
    icon: @Composable () -> Unit,
    label: String,
    sublabel: String? = null,
    showChevron: Boolean = false,
    bottomMargin: androidx.compose.ui.unit.Dp = 8.dp,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val glassBackdrop = LocalGlassBackdrop.current
    val shape = RoundedCornerShape(16.dp)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val glassTint = if (isDark) Color.White.copy(alpha = if (supportsBlur) 0.08f else 0.14f)
    else Color.White.copy(alpha = if (supportsBlur) 0.45f else 0.8f)
    val focusColor = MaterialTheme.colorScheme.primary

    val content: @Composable () -> Unit = {
        Row(
            modifier          = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            icon()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text  = label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontFamily = BergenSans,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (sublabel != null) {
                    Text(
                        text  = sublabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = BergenSans,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
            if (showChevron) {
                Icon(
                    painter            = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = null,
                    tint               = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                    modifier           = Modifier
                        .size(18.dp)
                        .then(
                            Modifier.padding(start = 4.dp)
                        ),
                )
            }
        }
    }

    if (glassBackdrop != null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = bottomMargin)
                .drawBackdrop(
                    backdrop = glassBackdrop,
                    shape = { shape },
                    effects = {
                        vibrancy()
                        blur(10f.dp.toPx())
                        lens(10f.dp.toPx(), 14f.dp.toPx())
                    },
                    highlight = { Highlight.Default.copy(alpha = 0.5f) },
                    onDrawSurface = { drawRect(glassTint) },
                )
                .then(
                    if (isFocused) Modifier.border(width = 3.dp, color = focusColor, shape = shape)
                    else Modifier
                )
                .clip(shape)
                .clickable(interactionSource = interactionSource, indication = LocalIndication.current) { onClick() },
        ) {
            content()
        }
    } else {
        Card(
            modifier  = Modifier
                .fillMaxWidth()
                .padding(bottom = bottomMargin)
                .border(
                    width = if (isFocused) 3.dp else 0.dp,
                    color = if (isFocused) MaterialTheme.colorScheme.primary else Color.Transparent,
                    shape = RoundedCornerShape(12.dp),
                )
                .clickable(interactionSource = interactionSource, indication = LocalIndication.current) { onClick() },
            shape     = RoundedCornerShape(12.dp),
            colors    = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
            ),
        ) {
            content()
        }
    }
}
