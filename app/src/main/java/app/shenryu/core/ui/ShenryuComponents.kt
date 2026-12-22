package app.shenryu.core.ui

import android.annotation.SuppressLint
import android.graphics.drawable.Drawable
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import app.shenryu.core.model.Media
import app.shenryu.core.model.ShowResponse
import app.shenryu.core.network.WebViewChallenge
import app.shenryu.ui.theme.LocalTitleLanguage
import app.shenryu.ui.theme.shenryuColors
import coil3.compose.AsyncImage
import coil3.compose.SubcomposeAsyncImage

@Composable
fun ShenryuImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    SubcomposeAsyncImage(
        model = url,
        contentDescription = contentDescription,
        modifier = modifier,
        contentScale = contentScale,
        loading = { ShimmerBox(modifier = Modifier.fillMaxSize()) },
        error = {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.BrokenImage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                )
            }
        },
    )
}

@Composable
fun ShimmerBox(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(16.dp),
) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val translateAnim by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1000f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerOffset",
    )
    val base = MaterialTheme.colorScheme.surfaceContainerHigh
    val highlight = MaterialTheme.colorScheme.surfaceContainerHighest
    val brush = Brush.linearGradient(
        colors = listOf(base, highlight, base),
        start = Offset(translateAnim - 300f, translateAnim - 300f),
        end = Offset(translateAnim, translateAnim),
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(brush),
    )
}

@Composable
fun KenBurnsBanner(
    imageUrl: String?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    animationSpeed: Float = 1f,
) {
    val durationMs = (14000 / animationSpeed.coerceAtLeast(0.25f)).toInt()
    val transition = rememberInfiniteTransition(label = "kenBurns")
    val scale by if (enabled) {
        transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.14f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = durationMs, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "kenBurnsScale",
        )
    } else {
        remember { mutableFloatStateOf(1f) }
    }

    Box(modifier = modifier.clip(RoundedCornerShape(0.dp))) {
        ShenryuImage(
            url = imageUrl,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            MaterialTheme.shenryuColors.bannerScrimTop,
                            MaterialTheme.colorScheme.background.copy(alpha = 0.28f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
                            MaterialTheme.colorScheme.background,
                        ),
                    ),
                ),
        )
    }
}

/**
 * Compact media poster card styled in SHENRYUTheme:
 * 108x160 rounded poster with bottom-right score badge, bottom-left ongoing indicator,
 * 2-line title, and user progress / total row.
 */
@Composable
fun MediaCompactCard(
    title: String,
    coverUrl: String?,
    score: Int?,
    modifier: Modifier = Modifier,
    userProgress: Int? = null,
    totalCount: Int? = null,
    progressText: String? = null,
    badgeText: String? = null,
    isOngoing: Boolean = false,
    isAdult: Boolean = false,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    width: Dp = 108.dp,
) {
    Column(
        modifier = modifier
            .width(width)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        horizontalAlignment = Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .width(width)
                .height(160.dp),
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    ShenryuImage(
                        url = coverUrl,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (score != null && score > 0) {
                        Surface(
                            color = MaterialTheme.shenryuColors.sumiInk.copy(alpha = 0.78f),
                            shape = RoundedCornerShape(topStart = 12.dp),
                            modifier = Modifier.align(Alignment.BottomEnd),
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 8.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = String.format(androidx.compose.ui.platform.LocalLocale.current.platformLocale, "%.1f", score / 10f),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.shenryuColors.parchmentCream,
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = MaterialTheme.shenryuColors.dragonGold,
                                    modifier = Modifier.size(12.dp),
                                )
                            }
                        }
                    }
                    if (isAdult) {
                        Surface(
                            color = MaterialTheme.shenryuColors.nsfwBadge,
                            shape = RoundedCornerShape(bottomStart = 10.dp),
                            modifier = Modifier.align(Alignment.TopEnd),
                        ) {
                            Text(
                                text = "18+",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
            }

            if (isOngoing) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.shenryuColors.statusWatching),
                )
            }
        }

        if (!badgeText.isNullOrBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = badgeText.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontStyle = FontStyle.Italic),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        } else {
            Spacer(Modifier.height(6.dp))
        }

        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp, lineHeight = 16.sp),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        if (userProgress != null || totalCount != null || !progressText.isNullOrBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (userProgress != null) {
                    Text(
                        text = "$userProgress",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "/${totalCount?.toString() ?: "??"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    )
                } else if (totalCount != null) {
                    Text(
                        text = "??/$totalCount",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                    )
                } else if (!progressText.isNullOrBlank()) {
                    Text(
                        text = progressText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/**
 * Large featured media card styled in SHENRYUTheme:
 * 28.dp rounded card with 152.dp faded banner, left 108x160 cover poster, and bottom-aligned title + episode/chapter count.
 */
@Composable
fun MediaLargeCard(
    title: String,
    subtitle: String?,
    coverUrl: String?,
    bannerUrl: String?,
    score: Int?,
    extraInfo: String?,
    modifier: Modifier = Modifier,
    totalCount: Int? = null,
    totalUnit: String = "Episodes",
    isOngoing: Boolean = false,
    onClick: () -> Unit,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            if (!bannerUrl.isNullOrBlank()) {
                ShenryuImage(
                    url = bannerUrl,
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .graphicsLayer { alpha = 0.30f },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.92f),
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.65f),
                            ),
                        ),
                    ),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Box(modifier = Modifier.size(108.dp, 152.dp)) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        Box(modifier = Modifier.fillMaxSize()) {
                            ShenryuImage(
                                url = coverUrl,
                                contentDescription = title,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (score != null && score > 0) {
                                Surface(
                                    color = MaterialTheme.shenryuColors.sumiInk.copy(alpha = 0.78f),
                                    shape = RoundedCornerShape(topStart = 12.dp),
                                    modifier = Modifier.align(Alignment.BottomEnd),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 8.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            text = String.format(androidx.compose.ui.platform.LocalLocale.current.platformLocale, "%.1f", score / 10f),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.shenryuColors.parchmentCream,
                                        )
                                        Icon(
                                            imageVector = Icons.Rounded.Star,
                                            contentDescription = null,
                                            tint = MaterialTheme.shenryuColors.dragonGold,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (isOngoing) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(6.dp)
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.shenryuColors.statusWatching),
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(bottom = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (totalCount != null) {
                            Text(
                                text = "$totalCount",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                            Text(
                                text = totalUnit,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        } else if (!extraInfo.isNullOrBlank()) {
                            Text(
                                text = extraInfo,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 72.dp hero action card (`homeAnimeList` / `animeGenre` / `animeCalendar`)
 * with dark scrim, centered uppercase bold title, and 64.dp x 2.dp Dragon Gold underline bar.
 */
@Composable
fun ShenryuHeroActionCard(
    title: String,
    imageUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier
            .height(72.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (!imageUrl.isNullOrBlank()) {
                ShenryuImage(
                    url = imageUrl,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.shenryuColors.sumiInk.copy(alpha = 0.68f)),
            )
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = title.uppercase(),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.shenryuColors.parchmentCream,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(2.dp)
                        .background(MaterialTheme.shenryuColors.dragonGold, CircleShape),
                )
            }
        }
    }
}

/**
 * Floating search pill + 52.dp user avatar overlaid on top of the 464.dp Trending ViewPager.
 */
@Composable
fun ShenryuTopSearchRow(
    hint: String,
    avatarUrl: String?,
    onSearchClick: () -> Unit,
    modifier: Modifier = Modifier,
    onImageSearchClick: (() -> Unit)? = null,
    onAvatarClick: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(54.dp)
                .clip(RoundedCornerShape(28.dp))
                .clickable(onClick = onSearchClick),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            shadowElevation = 4.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = hint,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (onImageSearchClick != null) {
                        IconButton(onClick = onImageSearchClick, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.ImageSearch,
                                contentDescription = "Search by Image",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search $hint",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }

        Card(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .clickable(onClick = onAvatarClick),
            shape = CircleShape,
            border = BorderStroke(1.5.dp, MaterialTheme.shenryuColors.dragonGold.copy(alpha = 0.7f)),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
            ),
        ) {
            ShenryuImage(
                url = avatarUrl,
                contentDescription = "Account & Settings",
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * 464.dp tall HorizontalPager for featured trending anime/manga banners (large and small view modes).
 */
@Composable
fun ShenryuTrendingPager(
    items: List<Media>,
    smallView: Boolean,
    bannerAnimations: Boolean,
    animationSpeed: Float,
    unitLabel: String,
    onOpenMedia: (Media) -> Unit,
    modifier: Modifier = Modifier,
) {
    val height = if (smallView) 410.dp else 464.dp
    if (items.isEmpty()) {
        ShimmerBox(
            modifier = modifier
                .fillMaxWidth()
                .height(height),
            shape = RoundedCornerShape(0.dp),
        )
        return
    }

    val pagerState = rememberPagerState(pageCount = { items.size })
    HorizontalPager(
        state = pagerState,
        modifier = modifier
            .fillMaxWidth()
            .height(height),
    ) { page ->
        val media = items[page]
        val total = media.anime?.totalEpisodes ?: media.manga?.totalChapters
        val isOngoing = media.status.equals("RELEASING", ignoreCase = true)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable { onOpenMedia(media) },
        ) {
            KenBurnsBanner(
                imageUrl = media.banner ?: media.cover,
                enabled = bannerAnimations,
                animationSpeed = animationSpeed,
                modifier = Modifier.fillMaxSize(),
            )

            if (!smallView) {
                val displayTitle = media.displayTitle(LocalTitleLanguage.current)
                // `item_media_page.xml`: centered 172x256 poster + title + /total below
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(modifier = Modifier.size(172.dp, 256.dp)) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                ShenryuImage(
                                    url = media.cover,
                                    contentDescription = displayTitle,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                if (media.meanScore != null && media.meanScore > 0) {
                                    Surface(
                                        color = MaterialTheme.shenryuColors.sumiInk.copy(alpha = 0.78f),
                                        shape = RoundedCornerShape(topStart = 12.dp),
                                        modifier = Modifier.align(Alignment.BottomEnd),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 8.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = String.format(androidx.compose.ui.platform.LocalLocale.current.platformLocale, "%.1f", media.meanScore / 10f),
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.shenryuColors.parchmentCream,
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.Star,
                                                contentDescription = null,
                                                tint = MaterialTheme.shenryuColors.dragonGold,
                                                modifier = Modifier.size(12.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (isOngoing) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp)
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.shenryuColors.statusWatching),
                            )
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = displayTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${media.userProgress ?: "??"} / ${total ?: "??"} $unitLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                // `item_media_page_small.xml`: bottom row with 108x160 poster + title/status + genres
                val displayTitle = media.displayTitle(LocalTitleLanguage.current)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 24.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        Box(modifier = Modifier.size(108.dp, 160.dp)) {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                Box(modifier = Modifier.fillMaxSize()) {
                                    ShenryuImage(
                                        url = media.cover,
                                        contentDescription = displayTitle,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    if (media.meanScore != null && media.meanScore > 0) {
                                        Surface(
                                            color = MaterialTheme.shenryuColors.sumiInk.copy(alpha = 0.78f),
                                            shape = RoundedCornerShape(topStart = 12.dp),
                                            modifier = Modifier.align(Alignment.BottomEnd),
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(start = 8.dp, end = 6.dp, top = 2.dp, bottom = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = String.format(androidx.compose.ui.platform.LocalLocale.current.platformLocale, "%.1f", media.meanScore / 10f),
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.shenryuColors.parchmentCream,
                                                )
                                                Icon(
                                                    imageVector = Icons.Rounded.Star,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.shenryuColors.dragonGold,
                                                    modifier = Modifier.size(12.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (isOngoing) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(6.dp)
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.shenryuColors.statusWatching),
                                )
                            }
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = displayTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            media.status?.let { st ->
                                Text(
                                    text = st,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${media.userProgress ?: "??"} / ${total ?: "??"} $unitLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = media.genres.take(3).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
            }
        }
    }
}

data class ShenryuNavTab(
    val index: Int,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
)

val ShenryuNavClearance: Dp = 104.dp

/**
 * Floating translucent capsule bottom navigation bar paired with a detached
 * rounded-square Quick Search / Action FAB, styled with SHENRYU's Washi & Sumi palette.
 */
@Composable
fun ShenryuBottomBar(
    tabs: List<ShenryuNavTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    fabIcon: ImageVector? = Icons.Rounded.Search,
    fabContentDescription: String = "Global search",
    onFabClick: (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(64.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.92f),
            tonalElevation = 2.dp,
            shadowElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                tabs.forEach { tab ->
                    val selected = tab.index == selectedIndex
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        },
                        animationSpec = tween(120),
                        label = "navPillBg",
                    )
                    val tint by animateColorAsState(
                        targetValue = if (selected) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = tween(120),
                        label = "navTint",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(pillBg)
                            .clickable { onSelect(tab.index) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = if (selected) tab.selectedIcon else tab.icon,
                            contentDescription = tab.label,
                            tint = tint,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = tint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (fabIcon != null && onFabClick != null) {
            Surface(
                onClick = onFabClick,
                modifier = Modifier.size(56.dp),
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 6.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = fabIcon,
                        contentDescription = fabContentDescription,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun ErrorStateView(
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (onRetry != null) {
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Retry")
            }
        }
    }
}

@Composable
fun ExpandableText(
    text: String,
    modifier: Modifier = Modifier,
    collapsedMaxLines: Int = 4,
) {
    var expanded by remember { mutableStateOf(false) }
    Column(modifier = modifier) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else collapsedMaxLines,
            overflow = TextOverflow.Ellipsis,
        )
        if (text.length > 160) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "Show less" else "Read more")
            }
        }
    }
}

@Composable
fun ImagePreviewDialog(
    title: String,
    imageUrl: String?,
    onDismiss: () -> Unit,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 5f)
                        offset = if (scale > 1f) offset + pan else Offset.Zero
                    }
                },
        ) {
            ShenryuImage(
                url = imageUrl,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebViewChallengeSheet(
    challenge: WebViewChallenge,
    onResult: (Map<String, String>?) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { onResult(null) },
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(challenge.title, style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = { onResult(null) }) { Text("Cancel") }
            }
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        challenge.headers["User-Agent"]?.let { settings.userAgentString = it }
                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        webViewClient = object : WebViewClient() {
                            override fun shouldOverrideUrlLoading(
                                view: WebView?,
                                request: WebResourceRequest?,
                            ): Boolean = false

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                val cookies = cookieManager.getCookie(url ?: challenge.url).orEmpty()
                                val cookieMap = cookies.split(";")
                                    .mapNotNull { part ->
                                        val idx = part.indexOf('=')
                                        if (idx > 0) {
                                            part.substring(0, idx).trim() to part.substring(idx + 1).trim()
                                        } else null
                                    }.toMap()
                                if (cookieMap.containsKey(challenge.targetCookieName)) {
                                    onResult(cookieMap + mapOf("Cookie" to cookies))
                                }
                            }
                        }
                        loadUrl(challenge.url, challenge.headers)
                    }
                },
            )
        }
    }
}

@Composable
fun ExtensionLogo(
    icon: Any?,
    name: String,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
) {
    val shape = RoundedCornerShape((size.value * 0.25f).coerceAtLeast(4f).dp)
    when {
        icon is Drawable -> {
            val bitmap = remember(icon) {
                runCatching { icon.toBitmap().asImageBitmap() }.getOrNull()
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "$name icon",
                    contentScale = ContentScale.Crop,
                    modifier = modifier.size(size).clip(shape),
                )
            } else {
                ExtensionInitialBadge(name = name, size = size, shape = shape, modifier = modifier)
            }
        }
        icon is String && icon.isNotBlank() -> {
            AsyncImage(
                model = icon,
                contentDescription = "$name icon",
                contentScale = ContentScale.Crop,
                modifier = modifier
                    .size(size)
                    .clip(shape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            )
        }
        else -> ExtensionInitialBadge(name = name, size = size, shape = shape, modifier = modifier)
    }
}

@Composable
private fun ExtensionInitialBadge(
    name: String,
    size: Dp,
    shape: RoundedCornerShape,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(shape)
            .background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.trim().firstOrNull()?.uppercase() ?: "?",
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.45f).coerceAtLeast(10f).sp,
            ),
            color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
fun ActiveSourcesRow(
    sourceNames: List<String>,
    modifier: Modifier = Modifier,
    sourceIcons: List<Any?> = emptyList(),
    onSelectSource: (Int) -> Unit,
    onOpenExtensions: () -> Unit,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Sources (${sourceNames.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            TextButton(onClick = onOpenExtensions) {
                Text("Extensions")
            }
        }
        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (sourceNames.isEmpty()) {
                item {
                    FilterChip(
                        selected = false,
                        onClick = onOpenExtensions,
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Extension,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        label = { Text("Trust extensions to browse sources") },
                    )
                }
            } else {
                itemsIndexed(sourceNames) { idx, name ->
                    FilterChip(
                        selected = false,
                        onClick = { onSelectSource(idx) },
                        leadingIcon = {
                            ExtensionLogo(
                                icon = sourceIcons.getOrNull(idx),
                                name = name,
                                size = 18.dp,
                            )
                        },
                        label = { Text(name) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceCatalogSheet(
    sourceName: String,
    items: List<ShowResponse>,
    isLoading: Boolean,
    errorMessage: String? = null,
    initialQuery: String = "",
    onDismiss: () -> Unit,
    onSearch: (String) -> Unit,
    onSelectItem: (ShowResponse) -> Unit,
) {
    var query by remember(sourceName, initialQuery) { mutableStateOf(initialQuery) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(540.dp)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = sourceName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Search $sourceName...") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch(query.trim()) }),
                    modifier = Modifier.weight(1f),
                )
                Button(onClick = { onSearch(query.trim()) }) {
                    Icon(Icons.Rounded.Search, contentDescription = "Search")
                }
            }
            when {
                isLoading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                items.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = errorMessage?.takeIf { it.isNotBlank() }
                                    ?: "No results returned by $sourceName.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                            TextButton(onClick = { onSearch(query.trim()) }) {
                                Text("Retry")
                            }
                        }
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(bottom = 24.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        gridItemsIndexed(items, key = { idx, item -> "${item.name}_${item.link}#$idx" }) { _, item ->
                            MediaCompactCard(
                                title = item.name,
                                coverUrl = item.coverUrl.url,
                                score = null,
                                onClick = { onSelectItem(item) },
                            )
                        }
                    }
                }
            }
        }
    }
}
