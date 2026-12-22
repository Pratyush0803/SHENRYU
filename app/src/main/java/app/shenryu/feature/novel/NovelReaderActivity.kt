package app.shenryu.feature.novel

import androidx.core.graphics.toColorInt

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.List
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.shenryu.core.storage.CurrentNovelReaderSettings
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.core.storage.UiSettings
import app.shenryu.ui.theme.SHENRYUTheme
import com.vipulog.ebookreader.Book
import com.vipulog.ebookreader.EbookReaderEventListener
import com.vipulog.ebookreader.EbookReaderView
import com.vipulog.ebookreader.ReaderError
import com.vipulog.ebookreader.ReaderFlow
import com.vipulog.ebookreader.ReaderTheme
import com.vipulog.ebookreader.RelocationInfo
import com.vipulog.ebookreader.TocItem
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class NovelReaderActivity : ComponentActivity() {

    private val settingsStore: SettingsStore by inject()
    private val cacheStore: ShowCacheStore by inject()
    private var readerViewRef: EbookReaderView? = null
    private var currentVolumeNav = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val targetUri: Uri? = intent.data ?: intent.getStringExtra(EXTRA_BOOK_URL)?.let(Uri::parse)
        val fallbackTitle = intent.getStringExtra(EXTRA_BOOK_TITLE) ?: "Light Novel"

        setContent {
            val uiSettings by settingsStore.uiSettings.collectAsStateWithLifecycle(initialValue = UiSettings())
            val darkTheme = uiSettings.darkMode ?: isSystemInDarkTheme()
            SHENRYUTheme(darkTheme = darkTheme) {
                NovelReaderScreen(
                    bookUri = targetUri,
                    fallbackTitle = fallbackTitle,
                    settingsStore = settingsStore,
                    cacheStore = cacheStore,
                    onBindReader = { readerViewRef = it },
                    onKeepScreenOn = { keep ->
                        if (keep) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    },
                    onVolumeFlag = { currentVolumeNav = it },
                    onBack = {
                        if (readerViewRef?.canGoBack() == true) readerViewRef?.goBack()
                        else finish()
                    },
                )
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (currentVolumeNav) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    readerViewRef?.next()
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    readerViewRef?.prev()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    companion object {
        const val EXTRA_BOOK_URL = "extra_book_url"
        const val EXTRA_BOOK_TITLE = "extra_book_title"

        fun createIntent(context: android.content.Context, title: String, url: String): Intent =
            Intent(context, NovelReaderActivity::class.java)
                .putExtra(EXTRA_BOOK_TITLE, title)
                .putExtra(EXTRA_BOOK_URL, url)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NovelReaderScreen(
    bookUri: Uri?,
    fallbackTitle: String,
    settingsStore: SettingsStore,
    cacheStore: ShowCacheStore,
    onBindReader: (EbookReaderView) -> Unit,
    onKeepScreenOn: (Boolean) -> Unit,
    onVolumeFlag: (Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val themes = remember {
        listOf(
            ReaderTheme(
                name = "SHENRYU Washi",
                lightFg = "#231F17".toColorInt(),
                lightBg = "#FBF2E6".toColorInt(),
                lightLink = "#845D27".toColorInt(),
                darkFg = "#FBF2E6".toColorInt(),
                darkBg = "#14120E".toColorInt(),
                darkLink = "#DAA85C".toColorInt(),
            ),
            ReaderTheme(
                name = "Forest",
                lightFg = Color.BLACK,
                lightBg = "#E7F6E7".toColorInt(),
                lightLink = "#008000".toColorInt(),
                darkFg = Color.WHITE,
                darkBg = "#084D08".toColorInt(),
                darkLink = "#00B200".toColorInt(),
            ),
            ReaderTheme(
                name = "Ocean",
                lightFg = Color.BLACK,
                lightBg = "#E4F0F9".toColorInt(),
                lightLink = "#007BFF".toColorInt(),
                darkFg = Color.WHITE,
                darkBg = "#0A2E3E".toColorInt(),
                darkLink = "#00A5E4".toColorInt(),
            ),
            ReaderTheme(
                name = "Sunset",
                lightFg = Color.BLACK,
                lightBg = "#FDEDE6".toColorInt(),
                lightLink = "#FF5733".toColorInt(),
                darkFg = Color.WHITE,
                darkBg = "#441517".toColorInt(),
                darkLink = "#FF6B47".toColorInt(),
            ),
        )
    }

    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var bookTitle by remember { mutableStateOf(fallbackTitle) }
    var toc by remember { mutableStateOf<List<TocItem>>(emptyList()) }
    var fraction by remember { mutableFloatStateOf(0f) }
    var currentSettings by remember { mutableStateOf(CurrentNovelReaderSettings()) }
    var sanitizedId by remember { mutableStateOf("novel_default") }
    var showTocSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var readerView by remember { mutableStateOf<EbookReaderView?>(null) }

    LaunchedEffect(Unit) {
        currentSettings = settingsStore.getNovelReaderSettings().default
    }

    fun applyAppearance(view: EbookReaderView, settings: CurrentNovelReaderSettings) {
        val base = themes.firstOrNull { it.name.equals(settings.currentThemeName, ignoreCase = true) } ?: themes.first()
        base.flow = if (settings.layout == CurrentNovelReaderSettings.Layouts.SCROLLED) {
            ReaderFlow.SCROLLED
        } else {
            ReaderFlow.PAGINATED
        }
        base.lineHeight = settings.lineHeight
        base.gap = settings.margin
        base.maxInlineSize = settings.maxInlineSize
        base.maxBlockSize = settings.maxBlockSize
        base.useDark = settings.useDarkTheme
        view.setAppearance(base)
        onKeepScreenOn(settings.keepScreenOn)
        onVolumeFlag(settings.volumeButtons)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                EbookReaderView(ctx).apply {
                    readerView = this
                    onBindReader(this)
                    setEbookReaderListener(object : EbookReaderEventListener {
                        override fun onBookLoaded(book: Book) {
                            bookTitle = book.title ?: fallbackTitle
                            toc = book.toc
                            sanitizedId = (book.identifier ?: fallbackTitle).replace(Regex("[^a-zA-Z0-9._-]"), "_")
                            isLoading = false
                            scope.launch {
                                val perBook = cacheStore.load<CurrentNovelReaderSettings>("${sanitizedId}_novel_settings")
                                    ?: settingsStore.getNovelReaderSettings().default
                                currentSettings = perBook
                                applyAppearance(this@apply, perBook)
                                cacheStore.load<String>("${sanitizedId}_cfi")?.let { goto(it) }
                            }
                        }

                        override fun onBookLoadFailed(error: ReaderError) {
                            isLoading = false
                            errorMsg = error.message
                        }

                        override fun onProgressChanged(info: RelocationInfo) {
                            fraction = info.fraction.toFloat().coerceIn(0f, 1f)
                            scope.launch {
                                if (!settingsStore.getUiSettings().incognitoMode) cacheStore.save("${sanitizedId}_cfi", info.cfi)
                            }
                        }

                        override fun onImageSelected(base64String: String) {}
                        override fun onTextSelectionModeChange(mode: Boolean) {}
                    })
                    if (bookUri != null) {
                        scope.launch { openBook(bookUri) }
                    } else {
                        isLoading = false
                        errorMsg = "No EPUB / Book URI provided"
                    }
                }
            },
        )

        if (isLoading) {
            CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
        }
        errorMsg?.let {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.align(Alignment.Center).padding(24.dp),
            ) {
                Text(it, color = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.padding(16.dp))
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding(),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Surface(color = ComposeColor.Black.copy(alpha = 0.65f)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = ComposeColor.White)
                    }
                    Text(
                        text = bookTitle,
                        color = ComposeColor.White,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Row {
                        IconButton(onClick = { showTocSheet = true }) {
                            Icon(Icons.AutoMirrored.Rounded.List, contentDescription = "Table of Contents", tint = ComposeColor.White)
                        }
                        IconButton(onClick = { showSettingsSheet = true }) {
                            Icon(Icons.Rounded.Settings, contentDescription = "Settings", tint = ComposeColor.White)
                        }
                    }
                }
            }

            Surface(color = ComposeColor.Black.copy(alpha = 0.65f)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Slider(
                        value = fraction,
                        onValueChange = { fraction = it },
                        onValueChangeFinished = { readerView?.gotoFraction(fraction.toDouble()) },
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "${(fraction * 100).toInt()}%",
                        color = ComposeColor.White,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
        }
    }

    if (showTocSheet) {
        ModalBottomSheet(onDismissRequest = { showTocSheet = false }) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Text("Table of Contents", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                LazyColumn(Modifier.height(360.dp)) {
                    items(toc) { item ->
                        ListItem(
                            headlineContent = { Text(item.label ?: "Section") },
                            modifier = Modifier.clickable {
                                readerView?.goto(item.href)
                                showTocSheet = false
                            },
                        )
                    }
                }
            }
        }
    }

    if (showSettingsSheet) {
        ModalBottomSheet(onDismissRequest = { showSettingsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Novel Reader Settings", style = MaterialTheme.typography.titleLarge)
                Text("Theme", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    themes.forEach { t ->
                        FilterChip(
                            selected = currentSettings.currentThemeName == t.name,
                            onClick = {
                                val next = currentSettings.copy(currentThemeName = t.name)
                                currentSettings = next
                                readerView?.let { applyAppearance(it, next) }
                                scope.launch { cacheStore.save("${sanitizedId}_novel_settings", next) }
                            },
                            label = { Text(t.name) },
                        )
                    }
                }
                Text("Layout", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CurrentNovelReaderSettings.Layouts.entries.forEach { layout ->
                        FilterChip(
                            selected = currentSettings.layout == layout,
                            onClick = {
                                val next = currentSettings.copy(layout = layout)
                                currentSettings = next
                                readerView?.let { applyAppearance(it, next) }
                                scope.launch { cacheStore.save("${sanitizedId}_novel_settings", next) }
                            },
                            label = { Text(layout.label) },
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Dark Mode")
                    Switch(
                        checked = currentSettings.useDarkTheme,
                        onCheckedChange = { dark ->
                            val next = currentSettings.copy(useDarkTheme = dark)
                            currentSettings = next
                            readerView?.let { applyAppearance(it, next) }
                            scope.launch { cacheStore.save("${sanitizedId}_novel_settings", next) }
                        },
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Keep Screen On")
                    Switch(
                        checked = currentSettings.keepScreenOn,
                        onCheckedChange = { keep ->
                            val next = currentSettings.copy(keepScreenOn = keep)
                            currentSettings = next
                            readerView?.let { applyAppearance(it, next) }
                            scope.launch { cacheStore.save("${sanitizedId}_novel_settings", next) }
                        },
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
