package app.shenryu.feature.character

import android.text.Html
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.shenryu.core.model.Character
import app.shenryu.core.model.Media
import app.shenryu.core.ui.ExpandableText
import app.shenryu.core.ui.MediaCompactCard
import app.shenryu.core.ui.ShenryuImage
import app.shenryu.data.repository.MediaRepository
import app.shenryu.ui.theme.LocalTitleLanguage
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CharacterDetailsScreen(
    characterId: Int,
    initialName: String?,
    initialImage: String?,
    onBack: () -> Unit,
    onOpenMedia: (Media) -> Unit,
    mediaRepository: MediaRepository = koinInject(),
) {
    var character by remember { mutableStateOf<Character?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(characterId) {
        isLoading = true
        character = mediaRepository.getCharacterDetails(characterId)
        isLoading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(character?.name ?: initialName ?: "Character") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (isLoading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            val c = character
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                item {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ShenryuImage(
                            url = c?.image ?: initialImage,
                            contentDescription = c?.name,
                            modifier = Modifier.size(96.dp).clip(CircleShape),
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(c?.name ?: initialName.orEmpty(), style = MaterialTheme.typography.titleLarge)
                            c?.age?.let { Text("Age: $it", style = MaterialTheme.typography.bodySmall) }
                            c?.gender?.let { Text("Gender: $it", style = MaterialTheme.typography.bodySmall) }
                            c?.dateOfBirth?.let { Text("Birthday: $it", style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
                c?.description?.takeIf { it.isNotBlank() }?.let { raw ->
                    val plain = Html.fromHtml(raw, Html.FROM_HTML_MODE_COMPACT).toString().trim()
                    item { ExpandableText(text = plain, collapsedMaxLines = 6) }
                }
                val roles = c?.roles.orEmpty()
                if (roles.isNotEmpty()) {
                    item { Text("Appearances", style = MaterialTheme.typography.titleMedium) }
                    item {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(112.dp),
                            modifier = Modifier.fillMaxWidth().size(480.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(roles, key = { "char_${it.id}_${it.relation}" }) { media ->
                                MediaCompactCard(
                                    title = media.displayTitle(LocalTitleLanguage.current),
                                    coverUrl = media.cover,
                                    score = media.meanScore,
                                    badgeText = media.relation,
                                    onClick = { onOpenMedia(media) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
