package app.shenryu.feature.creator

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.unit.dp
import app.shenryu.core.model.Media
import app.shenryu.data.repository.MediaRepository
import app.shenryu.feature.home.MediaCarouselSection
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthorDetailsScreen(
    authorId: Int,
    initialName: String?,
    onBack: () -> Unit,
    onOpenMedia: (Media) -> Unit,
    mediaRepository: MediaRepository = koinInject(),
) {
    var title by remember { mutableStateOf(initialName ?: "Author / Staff") }
    var yearMedia by remember { mutableStateOf<Map<String, List<Media>>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(authorId) {
        isLoading = true
        val author = mediaRepository.getAuthorDetails(authorId)
        if (author != null) {
            if (author.name.isNotBlank()) title = author.name
            yearMedia = author.yearMedia.orEmpty()
        }
        isLoading = false
    }

    YearGroupedWorksScaffold(title = title, isLoading = isLoading, yearMedia = yearMedia, onBack = onBack, onOpenMedia = onOpenMedia)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioDetailsScreen(
    studioId: Int,
    initialName: String?,
    onBack: () -> Unit,
    onOpenMedia: (Media) -> Unit,
    mediaRepository: MediaRepository = koinInject(),
) {
    var title by remember { mutableStateOf(initialName ?: "Studio") }
    var yearMedia by remember { mutableStateOf<Map<String, List<Media>>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(studioId) {
        isLoading = true
        val studio = mediaRepository.getStudioDetails(studioId)
        if (studio != null) {
            if (studio.name.isNotBlank()) title = studio.name
            yearMedia = studio.yearMedia.orEmpty()
        }
        isLoading = false
    }

    YearGroupedWorksScaffold(title = title, isLoading = isLoading, yearMedia = yearMedia, onBack = onBack, onOpenMedia = onOpenMedia)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YearGroupedWorksScaffold(
    title: String,
    isLoading: Boolean,
    yearMedia: Map<String, List<Media>>,
    onBack: () -> Unit,
    onOpenMedia: (Media) -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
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
            LazyColumn(
                contentPadding = PaddingValues(vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                yearMedia.forEach { (year, list) ->
                    item(key = year) {
                        MediaCarouselSection(title = year, items = list, onOpenMedia = onOpenMedia)
                    }
                }
            }
        }
    }
}
