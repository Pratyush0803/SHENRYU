package app.shenryu.feature.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.shenryu.core.model.Media
import app.shenryu.core.model.UserProfile
import app.shenryu.core.ui.MediaCompactCard
import app.shenryu.core.ui.ShenryuImage
import app.shenryu.data.discord.DiscordUser
import app.shenryu.data.mal.MalUser
import app.shenryu.ui.theme.LocalTitleLanguage
import app.shenryu.ui.theme.shenryuColors

@Composable
fun MediaCarouselSection(
    title: String,
    items: List<Media>,
    onOpenMedia: (Media) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(items, key = { "${title}_${it.id}_${it.isAnime}" }) { media ->
                val displayTitle = media.displayTitle(LocalTitleLanguage.current)
                MediaCompactCard(
                    title = displayTitle,
                    coverUrl = media.cover,
                    score = media.meanScore,
                    onClick = { onOpenMedia(media) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileQuickSheet(
    user: UserProfile?,
    malUser: MalUser?,
    discordUser: DiscordUser?,
    onDismiss: () -> Unit,
    onLoginAnilist: () -> Unit,
    onLogoutAnilist: () -> Unit,
    onToggleMal: () -> Unit,
    onToggleDiscord: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    border = BorderStroke(1.5.dp, MaterialTheme.shenryuColors.dragonGold),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape),
                ) {
                    ShenryuImage(
                        url = user?.avatar,
                        contentDescription = user?.username ?: "Account",
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = user?.username ?: "Guest Account",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = if (user != null) {
                            "${user.episodesWatched} ep · ${user.chaptersRead} ch"
                        } else {
                            "Sign in to sync progress"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            ListItem(
                headlineContent = { Text(if (user != null) "Sign Out of AniList" else "Sign In with AniList") },
                leadingContent = {
                    Icon(
                        if (user != null) Icons.AutoMirrored.Rounded.Logout else Icons.AutoMirrored.Rounded.Login,
                        contentDescription = null,
                    )
                },
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = if (user != null) onLogoutAnilist else onLoginAnilist),
            )
            ListItem(
                headlineContent = { Text("MyAnimeList") },
                supportingContent = { Text(malUser?.name ?: "Tap to connect MAL") },
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleMal),
            )
            ListItem(
                headlineContent = { Text("Discord Rich Presence") },
                supportingContent = { Text(discordUser?.username ?: "Configure in Settings") },
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onToggleDiscord),
            )
            ListItem(
                headlineContent = { Text("Extensions") },
                leadingContent = { Icon(Icons.Rounded.Extension, contentDescription = null) },
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenExtensions),
            )
            ListItem(
                headlineContent = { Text("Settings") },
                leadingContent = { Icon(Icons.Rounded.Settings, contentDescription = null) },
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(onClick = onOpenSettings),
            )
        }
    }
}
