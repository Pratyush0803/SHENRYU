package app.shenryu.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import app.shenryu.core.ui.ShenryuImage
import app.shenryu.data.repository.MediaRepository
import app.shenryu.ui.theme.shenryuColors
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GenreDirectoryScreen(
    type: String,
    onBack: () -> Unit,
    onSelectGenre: (String) -> Unit,
    mediaRepository: MediaRepository = koinInject(),
) {
    var genres by remember { mutableStateOf<List<String>>(emptyList()) }
    val thumbs = remember { mutableStateMapOf<String, String>() }

    LaunchedEffect(Unit) {
        val loaded = mediaRepository.getGenresAndTags()?.first.orEmpty()
        genres = loaded
        loaded.forEach { genre ->
            mediaRepository.getGenreThumbnail(genre)?.let { thumbs[genre] = it }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Genres") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            items(genres, key = { it }) { genre ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                        .clip(MaterialTheme.shapes.large)
                        .clickable { onSelectGenre(genre) },
                    shape = MaterialTheme.shapes.large,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        thumbs[genre]?.let { url ->
                            ShenryuImage(
                                url = url,
                                contentDescription = genre,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.Transparent,
                                            MaterialTheme.shenryuColors.sumiInk.copy(alpha = 0.85f),
                                        ),
                                    ),
                                ),
                        )
                        Text(
                            text = genre,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.shenryuColors.parchmentCream,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(12.dp),
                        )
                    }
                }
            }
        }
    }
}
