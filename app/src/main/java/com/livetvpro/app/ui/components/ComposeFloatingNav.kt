package com.livetvpro.app.ui.components

import android.os.Build
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.livetvpro.app.ui.main.NavTab
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

private val GlassShape = RoundedCornerShape(percent = 50)
private val TabWidth = 76.dp
private val BarPadding = 4.dp

private val LocalGlassTabScale = staticCompositionLocalOf { { 1f } }

@Composable
fun ComposeFloatingNav(
    tabs: List<NavTab>,
    currentRoute: String?,
    primaryColor: Color,
    backdrop: Backdrop,
    onTabSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isLightTheme = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val onSurface = MaterialTheme.colorScheme.onSurface
    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val containerColor =
        if (isLightTheme) Color(0xFFFAFAFA).copy(if (supportsBlur) 0.4f else 0.88f)
        else Color(0xFF121212).copy(if (supportsBlur) 0.4f else 0.88f)

    val tabsCount = tabs.size
    var lastTabIndex by remember { mutableIntStateOf(0) }
    val resolvedIndex = tabs.indexOfFirst { it.route == currentRoute }
    if (resolvedIndex >= 0) lastTabIndex = resolvedIndex
    val selectedIndexState = rememberUpdatedState(lastTabIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0)))
    val selectedTabIndex = remember { { selectedIndexState.value } }
    val latestRoute by rememberUpdatedState(currentRoute)
    val latestTabs by rememberUpdatedState(tabs)
    val latestOnSelected by rememberUpdatedState(onTabSelected)
    val selectRoute: (Int) -> Unit = { index ->
        val route = latestTabs.getOrNull(index)?.route
        if (route != null && route != latestRoute) latestOnSelected(route)
    }

    val screenWidthDp = LocalConfiguration.current.screenWidthDp.dp
    val barWidth = minOf(TabWidth * tabsCount + BarPadding * 2, screenWidthDp - 32.dp)
    val tabsBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier = modifier.width(barWidth),
        contentAlignment = Alignment.CenterStart,
    ) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - (BarPadding * 2).toPx()) / tabsCount
        }

        var panelDragPx by remember { mutableFloatStateOf(0f) }
        val panelJob = remember { arrayOfNulls<Job>(1) }
        val panelOffset by remember(density) {
            derivedStateOf {
                val fraction = (panelDragPx / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4f.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val tabWidthState = rememberUpdatedState(tabWidth)
        val isLtrState = rememberUpdatedState(isLtr)
        val animationScope = rememberCoroutineScope()
        var currentIndex by remember(selectedTabIndex) {
            mutableIntStateOf(selectedTabIndex())
        }
        val pending = remember { arrayOfNulls<Int>(1) }
        val pendingJob = remember { arrayOfNulls<Job>(1) }
        val dampedDragAnimation = remember(animationScope, tabsCount) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedTabIndex().toFloat(),
                valueRange = 0f..(tabsCount - 1).coerceAtLeast(1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    pending[0] = targetIndex
                    pendingJob[0]?.cancel()
                    pendingJob[0] = animationScope.launch {
                        delay(900)
                        pending[0] = null
                        currentIndex = selectedTabIndex()
                    }
                    selectRoute(targetIndex)
                    panelJob[0]?.cancel()
                    panelJob[0] = animationScope.launch {
                        animate(
                            initialValue = panelDragPx,
                            targetValue = 0f,
                            animationSpec = spring(1f, 300f, 0.5f),
                        ) { v, _ -> panelDragPx = v }
                    }
                },
                onDrag = { _, dragAmount ->
                    panelJob[0]?.cancel()
                    updateValue(
                        (targetValue + dragAmount.x / tabWidthState.value * if (isLtrState.value) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    )
                    panelDragPx += dragAmount.x
                },
            )
        }
        LaunchedEffect(selectedTabIndex) {
            snapshotFlow { selectedTabIndex() }
                .collectLatest { index ->
                    val expected = pending[0]
                    if (expected == null || expected == index) {
                        pending[0] = null
                        currentIndex = index
                    }
                }
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { currentIndex }
                .collect { index ->
                    if (abs(dampedDragAnimation.targetValue - index) > 0.001f) {
                        dampedDragAnimation.animateToValue(index.toFloat())
                    }
                }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    val tw = tabWidthState.value
                    Offset(
                        if (isLtrState.value) (dampedDragAnimation.value + 0.5f) * tw + panelOffset
                        else size.width - (dampedDragAnimation.value + 0.5f) * tw + panelOffset,
                        size.height / 2f
                    )
                },
            )
        }

        val tabContent: @Composable RowScope.() -> Unit = {
            tabs.forEachIndexed { index, tab ->
                GlassTab(
                    tab = tab,
                    selected = index == currentIndex,
                    tint = onSurface,
                    onClick = {
                        currentIndex = index
                        pending[0] = index
                        pendingJob[0]?.cancel()
                        pendingJob[0] = animationScope.launch {
                            delay(900)
                            pending[0] = null
                            currentIndex = selectedTabIndex()
                        }
                        selectRoute(index)
                    },
                )
            }
        }

        Row(
            Modifier
                .graphicsLayer { translationX = panelOffset }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = { GlassShape },
                    effects = {
                        vibrancy()
                        blur(8f.dp.toPx())
                        lens(24f.dp.toPx(), 24f.dp.toPx())
                    },
                    layerBlock = {
                        val progress = dampedDragAnimation.pressProgress
                        val scale = lerp(1f, 1f + 16f.dp.toPx() / size.width, progress)
                        scaleX = scale
                        scaleY = scale
                    },
                    onDrawSurface = { drawRect(containerColor) },
                )
                .then(interactiveHighlight.modifier)
                .height(64f.dp)
                .fillMaxWidth()
                .padding(BarPadding),
            verticalAlignment = Alignment.CenterVertically,
            content = tabContent,
        )

        CompositionLocalProvider(
            LocalGlassTabScale provides {
                lerp(1f, 1.2f, dampedDragAnimation.pressProgress)
            }
        ) {
            Row(
                Modifier
                    .clearAndSetSemantics {}
                    .alpha(0f)
                    .layerBackdrop(tabsBackdrop)
                    .graphicsLayer { translationX = panelOffset }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { GlassShape },
                        effects = {
                            val progress = dampedDragAnimation.pressProgress
                            vibrancy()
                            blur(8f.dp.toPx())
                            lens(24f.dp.toPx() * progress, 24f.dp.toPx() * progress)
                        },
                        highlight = {
                            val progress = dampedDragAnimation.pressProgress
                            Highlight.Default.copy(alpha = progress)
                        },
                        onDrawSurface = { drawRect(containerColor) },
                    )
                    .then(interactiveHighlight.modifier)
                    .height(56f.dp)
                    .fillMaxWidth()
                    .padding(horizontal = BarPadding)
                    .graphicsLayer(colorFilter = ColorFilter.tint(primaryColor)),
                verticalAlignment = Alignment.CenterVertically,
                content = tabContent,
            )
        }

        Box(
            Modifier
                .padding(horizontal = BarPadding)
                .graphicsLayer {
                    translationX =
                        if (isLtr) dampedDragAnimation.value * tabWidth + panelOffset
                        else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffset
                }
                .then(interactiveHighlight.gestureModifier)
                .then(dampedDragAnimation.modifier)
                .drawBackdrop(
                    backdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop),
                    shape = { GlassShape },
                    effects = {
                        val progress = dampedDragAnimation.pressProgress
                        lens(
                            10f.dp.toPx() * progress,
                            14f.dp.toPx() * progress,
                            chromaticAberration = true,
                        )
                    },
                    highlight = {
                        val progress = dampedDragAnimation.pressProgress
                        Highlight.Default.copy(alpha = progress)
                    },
                    shadow = {
                        val progress = dampedDragAnimation.pressProgress
                        Shadow(alpha = progress)
                    },
                    innerShadow = {
                        val progress = dampedDragAnimation.pressProgress
                        InnerShadow(radius = 8f.dp * progress, alpha = progress)
                    },
                    layerBlock = {
                        scaleX = dampedDragAnimation.scaleX
                        scaleY = dampedDragAnimation.scaleY
                        val velocity = dampedDragAnimation.velocity / 10f
                        scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
                        scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
                    },
                    onDrawSurface = {
                        val progress = dampedDragAnimation.pressProgress
                        drawRect(
                            if (isLightTheme) Color.Black.copy(0.1f) else Color.White.copy(0.1f),
                            alpha = 1f - progress,
                        )
                        drawRect(Color.Black.copy(alpha = 0.03f * progress))
                    },
                )
                .height(56f.dp)
                .fillMaxWidth(1f / tabsCount),
        )
    }
}

@Composable
private fun RowScope.GlassTab(
    tab: NavTab,
    selected: Boolean,
    tint: Color,
    onClick: () -> Unit,
) {
    val scale = LocalGlassTabScale.current
    Column(
        Modifier
            .clip(GlassShape)
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer {
                val s = scale()
                scaleX = s
                scaleY = s
            },
        verticalArrangement = Arrangement.spacedBy(2f.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painter = painterResource(if (selected) tab.filledIcon else tab.outlineIcon),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
        val labelSize = with(LocalDensity.current) { 10.dp.toSp() }
        Text(
            text = stringResource(tab.labelRes),
            color = tint,
            fontSize = labelSize,
            fontFamily = FontFamily.Default,
            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Normal,
            fontSynthesis = FontSynthesis.All,
            letterSpacing = 0.sp,
            textAlign = TextAlign.Center,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}
