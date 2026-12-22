package app.shenryu.core.di

import aniyomi.core.common.torrent.TorrentServerApi
import app.shenryu.core.network.HttpClient
import app.shenryu.core.network.NetworkDefaults
import app.shenryu.core.network.NetworkManager
import app.shenryu.core.network.WebViewChallengeManager
import app.shenryu.core.storage.ItemProgressStore
import app.shenryu.core.storage.LocalLibraryStore
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.ShowCacheStore
import app.shenryu.core.storage.TokenStore
import app.shenryu.core.storage.db.ShenryuDatabase
import app.shenryu.data.anilist.AnilistClient
import app.shenryu.data.anilist.AnilistMutations
import app.shenryu.data.anilist.AnilistQueries
import app.shenryu.data.backup.BackupDecoder
import app.shenryu.data.backup.BackupImporter
import app.shenryu.data.mal.MalClient
import app.shenryu.data.metadata.AniSkipApi
import app.shenryu.data.metadata.AppUpdater
import app.shenryu.data.metadata.JikanApi
import app.shenryu.data.metadata.KitsuApi
import app.shenryu.data.metadata.MalSyncBackupApi
import app.shenryu.data.metadata.TraceMoeApi
import app.shenryu.data.repository.AuthRepository
import app.shenryu.data.repository.MediaRepository
import app.shenryu.data.repository.ProgressSyncUseCase
import app.shenryu.data.repository.TrackerSyncManager
import app.shenryu.worker.BackupRestoreCoordinator
import app.shenryu.worker.LibraryReleaseChecker
import app.shenryu.feature.anime.AnimeBrowseViewModel
import app.shenryu.feature.calendar.ReleaseCalendarViewModel
import app.shenryu.feature.details.MediaDetailsViewModel
import app.shenryu.feature.home.HomeViewModel
import app.shenryu.feature.manga.MangaBrowseViewModel
import app.shenryu.feature.player.VideoPlayerViewModel
import app.shenryu.feature.reader.MangaReaderViewModel
import app.shenryu.feature.search.SearchViewModel
import app.shenryu.feature.sources.SourceBrowseViewModel
import app.shenryu.feature.updates.UpdatesViewModel
import app.shenryu.feature.userlist.UserListViewModel
import app.shenryu.parsers.base.AnimeDummy
import app.shenryu.parsers.base.MangaDummy
import app.shenryu.parsers.base.NovelDummy
import app.shenryu.parsers.base.SourceRegistry
import app.shenryu.parsers.extensions.ExtensionManager
import app.shenryu.parsers.extensions.ExtensionRepoClient
import eu.kanade.tachiyomi.network.NetworkHelper
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val coreModule = module {
    single { NetworkDefaults.json }
    single { NetworkManager(androidContext()) }
    single { WebViewChallengeManager() }
    single { NetworkHelper(androidContext(), get(), get()) }
    single { TorrentServerApi(get(), get()) }
    single { HttpClient(get(), get()) }
    single { SettingsStore(androidContext(), get()) }
    single { ShenryuDatabase.create(androidContext()) }
    single { get<ShenryuDatabase>().libraryDao() }
    single { LocalLibraryStore(androidContext(), get(), get()) }
    single { TokenStore(androidContext(), get()) }
    single { ShowCacheStore(androidContext(), get()) }
    single { ItemProgressStore(get()) }
}

val dataModule = module {
    single { AnilistClient(get(), get()) }
    single { AnilistQueries(get(), get(), get()) }
    single { AnilistMutations(get()) }
    single { MalClient(get(), get()) }

    single { JikanApi(get()) }
    single { KitsuApi(get()) }
    single { AniSkipApi(get()) }
    single { MalSyncBackupApi(get()) }
    single { TraceMoeApi(get()) }
    single { AppUpdater(androidContext(), get()) }

    single { AuthRepository(get(), get(), get(), get()) }
    single { MediaRepository(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    single { TrackerSyncManager(get(), get(), get(), get()) }
    single { LibraryReleaseChecker(androidContext(), get(), get(), get(), get(), get()) }
    single { BackupDecoder(androidContext()) }
    single { BackupImporter(get(), get(), get(), get(), get(), get(), get()) }
    single { BackupRestoreCoordinator(context = androidContext(), backupDecoder = get(), tokenStore = get()) }
    factory { ProgressSyncUseCase(get(), get(), get()) }
}

val parserModule = module {
    single { AnimeDummy(get(), get(), get()) }
    single { MangaDummy(get(), get()) }
    single { NovelDummy(get(), get()) }
    single { ExtensionRepoClient(get(), get()) }
    single { ExtensionManager(androidContext(), get(), get(), get()) }
    single { SourceRegistry(get(), get(), get(), get()) }
}

val viewModelModule = module {
    viewModel { HomeViewModel(androidContext().applicationContext as android.app.Application, get(), get(), get(), get(), get()) }
    viewModel { AnimeBrowseViewModel(get(), get(), get()) }
    viewModel { MangaBrowseViewModel(get(), get(), get()) }
    viewModel { SearchViewModel(get(), get(), get()) }
    viewModel { UserListViewModel(get()) }
    viewModel { ReleaseCalendarViewModel(get()) }
    viewModel { MediaDetailsViewModel(get(), get(), get(), get(), get(), get(), get()) }
    viewModel { VideoPlayerViewModel(get(), get(), get(), get(), get(), get()) }
    viewModel { MangaReaderViewModel(get(), get(), get(), get(), get()) }
    viewModel { UpdatesViewModel(androidContext().applicationContext as android.app.Application, get(), get(), get()) }
    viewModel { SourceBrowseViewModel(get(), get()) }
}
