package app.shenryu.data.anilist

import app.shenryu.core.model.Author
import app.shenryu.core.model.Character
import app.shenryu.core.model.Media
import app.shenryu.core.model.SearchResults
import app.shenryu.core.model.Studio
import app.shenryu.core.model.UserProfile
import app.shenryu.core.storage.SettingsStore
import app.shenryu.core.storage.ShowCacheStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

@Serializable
data class CachedBannerImage(
    val url: String,
    val timestampMs: Long,
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs - timestampMs > 24 * 60 * 60 * 1000L
}

@Serializable
data class CachedGenreThumb(
    val genre: String,
    val mediaId: Int,
    val thumbnail: String,
    val timestampMs: Long,
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean =
        nowMs - timestampMs > 7 * 24 * 60 * 60 * 1000L
}

class AnilistQueries(
    private val client: AnilistClient,
    private val cacheStore: ShowCacheStore,
    private val settingsStore: SettingsStore,
) {
    @Volatile
    var cachedUser: UserProfile? = null
        private set

    @Volatile
    var cachedGenres: List<String>? = null
        private set

    @Volatile
    var cachedTags: Map<Boolean, List<String>>? = null
        private set

    fun clearSessionCache() {
        cachedUser = null
    }

    suspend fun getUserData(forceRefresh: Boolean = false): UserProfile? {
        if (!forceRefresh && cachedUser != null) return cachedUser
        val query = """
            {Viewer{id name options{displayAdultContent} avatar{medium large} bannerImage
            mediaListOptions{rowOrder animeList{sectionOrder customLists} mangaList{sectionOrder customLists}}
            statistics{anime{episodesWatched} manga{chaptersRead}}}}
        """.trimIndent()
        val res = client.executeQuery<GraphQlEnvelope<ViewerData>>(query)
        val user = res?.data?.viewer?.toDomain() ?: return cachedUser
        cachedUser = user
        return user
    }

    suspend fun getMedia(id: Int, mal: Boolean = false): Media? {
        val filter = if (mal) "idMal:$id" else "id:$id"
        val query = """
            {Media($filter){id idMal type status chapters episodes nextAiringEpisode{episode}
            meanScore isAdult isFavourite format bannerImage coverImage{large}
            title{english romaji userPreferred}
            mediaListEntry{id progress private score(format:POINT_100) status notes repeat}}}
        """.trimIndent()
        val res = client.executeQuery<GraphQlEnvelope<MediaData>>(query, force = true)
        return res?.data?.media?.toDomain()
    }

    suspend fun getMediaDetails(base: Media): Media {
        val query = """
            {Media(id:${base.id}){id mediaListEntry{id status score(format:POINT_100) progress private notes repeat customLists updatedAt startedAt{year month day}completedAt{year month day}}
            isFavourite siteUrl idMal nextAiringEpisode{episode airingAt} source countryOfOrigin format duration season seasonYear
            startDate{year month day} endDate{year month day} genres studios(isMain:true){nodes{id name siteUrl}}
            description trailer{site id} synonyms tags{name rank isMediaSpoiler}
            characters(sort:[ROLE,FAVOURITES_DESC],perPage:25,page:1){edges{role node{id image{medium} name{userPreferred}}}}
            relations{edges{relationType(version:2) node{id idMal mediaListEntry{progress private score(format:POINT_100) status} episodes chapters nextAiringEpisode{episode} popularity meanScore isAdult isFavourite format title{english romaji userPreferred} type status(version:2) bannerImage coverImage{large}}}}
            staffPreview:staff(perPage:8,sort:[RELEVANCE,ID]){edges{role node{id name{userPreferred}}}}
            recommendations(sort:RATING_DESC){nodes{mediaRecommendation{id idMal mediaListEntry{progress private score(format:POINT_100) status} episodes chapters nextAiringEpisode{episode} meanScore isAdult isFavourite format title{english romaji userPreferred} type status(version:2) bannerImage coverImage{large}}}}
            externalLinks{url site}}}
        """.trimIndent()

        var res = client.executeQuery<GraphQlEnvelope<MediaData>>(query, force = true)
        if (res?.data?.media == null) {
            res = client.executeQuery(query, force = true, useToken = false)
        }
        val fetched = res?.data?.media ?: return base

        val trailerUrl = fetched.trailer?.let { tr ->
            if (tr.site.equals("youtube", ignoreCase = true) && !tr.id.isNullOrBlank()) {
                "https://www.youtube.com/embed/${tr.id.trim('"')}"
            } else null
        }

        val characters = fetched.characters?.edges.orEmpty().mapNotNull { edge ->
            val node = edge.node ?: return@mapNotNull null
            Character(
                id = node.id,
                name = node.name?.userPreferred,
                image = node.image?.medium,
                banner = base.banner ?: base.cover,
                role = edge.role ?: "",
            )
        }

        var prequel: Media? = null
        var sequel: Media? = null
        val relations = fetched.relations?.edges.orEmpty().mapNotNull { edge ->
            val node = edge.node ?: return@mapNotNull null
            val relMedia = node.toDomain().copy(relation = edge.relationType?.replace('_', ' '))
            if (edge.relationType == "SEQUEL") {
                if ((sequel?.popularity ?: 0) < (relMedia.popularity ?: 0)) sequel = relMedia
            } else if (edge.relationType == "PREQUEL") {
                if ((prequel?.popularity ?: 0) < (relMedia.popularity ?: 0)) prequel = relMedia
            }
            relMedia
        }.sortedWith(compareBy<Media> { it.relation }.thenByDescending { it.startDate?.year }.thenByDescending { it.popularity })

        val recommendations = fetched.recommendations?.nodes.orEmpty().mapNotNull {
            it.mediaRecommendation?.toDomain()
        }

        val tags = fetched.tags.orEmpty()
            .filter { it.isMediaSpoiler != true }
            .map { "${it.name} : ${it.rank ?: 0}%" }

        val mainStudio = fetched.studios?.nodes?.firstOrNull()?.let {
            Studio(id = it.id.toString(), name = it.name ?: "N/A")
        }
        val author = fetched.staffPreview?.edges
            ?.firstOrNull { edge -> AnilistConstants.authorRoles.contains(edge.role?.trim()) }
            ?.node?.let { Author(id = it.id.toString(), name = it.name?.userPreferred ?: "N/A") }

        var youtubeLink: String? = null
        var crunchySlug: String? = null
        var vrvId: String? = null
        fetched.externalLinks.orEmpty().forEach { link ->
            when (link.site.lowercase()) {
                "youtube" -> youtubeLink = link.url
                "crunchyroll" -> crunchySlug = link.url?.split("/")?.getOrNull(3)
                "vrv" -> vrvId = link.url?.split("/")?.getOrNull(4)
            }
        }

        val entry = fetched.mediaListEntry
        return base.copy(
            cameFromContinue = false,
            idMal = fetched.idMal ?: base.idMal,
            source = fetched.source?.replace('_', ' '),
            countryOfOrigin = fetched.countryOfOrigin,
            format = fetched.format?.replace('_', ' ') ?: base.format,
            startDate = fetched.startDate ?: base.startDate,
            endDate = fetched.endDate ?: base.endDate,
            genres = fetched.genres ?: base.genres,
            trailer = trailerUrl,
            synonyms = fetched.synonyms.orEmpty(),
            tags = tags,
            description = fetched.description,
            characters = characters,
            relations = relations,
            prequel = prequel,
            sequel = sequel,
            recommendations = recommendations,
            isFav = fetched.isFavourite ?: base.isFav,
            shareLink = fetched.siteUrl ?: base.shareLink,
            crunchySlug = crunchySlug,
            vrvId = vrvId,
            userListId = entry?.id,
            userStatus = entry?.status,
            userProgress = entry?.progress,
            userScore = entry?.score?.toInt() ?: 0,
            userRepeat = entry?.repeat ?: 0,
            isListPrivate = entry?.private ?: false,
            notes = entry?.notes,
            inCustomListsOf = entry?.customLists.orEmpty(),
            userUpdatedAt = entry?.updatedAt?.times(1000L),
            userStartedAt = entry?.startedAt ?: base.userStartedAt,
            userCompletedAt = entry?.completedAt ?: base.userCompletedAt,
            anime = base.anime?.copy(
                episodeDuration = fetched.duration,
                season = fetched.season,
                seasonYear = fetched.seasonYear,
                nextAiringEpisodeTime = fetched.nextAiringEpisode?.airingAt?.toLong(),
                mainStudio = mainStudio,
                author = author,
                youtube = youtubeLink,
            ),
            manga = base.manga?.copy(author = author),
        )
    }

    suspend fun continueMedia(type: String, planned: Boolean = false): List<Media> {
        val userId = getUserData()?.id ?: return emptyList()
        val statuses = if (!planned) listOf("CURRENT", "REPEATING") else listOf("PLANNING")
        val map = linkedMapOf<Int, Media>()
        for (status in statuses) {
            val query = """
                {MediaListCollection(userId:$userId,type:$type,status:$status,sort:UPDATED_TIME){
                lists{entries{progress private score(format:POINT_100) status
                media{id idMal type isAdult status chapters episodes nextAiringEpisode{episode}
                meanScore isFavourite format bannerImage coverImage{large}
                title{english romaji userPreferred}}}}}}
            """.trimIndent()
            val res = client.executeQuery<GraphQlEnvelope<MediaListCollectionData>>(query)
            res?.data?.mediaListCollection?.lists.orEmpty().forEach { group ->
                group.entries.orEmpty().reversed().forEach { entry ->
                    val apiMedia = entry.media ?: return@forEach
                    val m = apiMedia.toDomain().copy(
                        userProgress = entry.progress,
                        isListPrivate = entry.private ?: false,
                        userScore = entry.score?.toInt() ?: 0,
                        userStatus = entry.status,
                        cameFromContinue = true,
                    )
                    map[m.id] = m
                }
            }
        }
        return map.values.toList()
    }

    suspend fun favMedia(anime: Boolean): List<Media> {
        val userId = getUserData()?.id ?: return emptyList()
        val out = mutableListOf<Media>()
        var page = 1
        var hasNext = true
        val field = if (anime) "anime" else "manga"
        while (hasNext) {
            val query = """
                {User(id:$userId){id favourites{$field(page:$page){
                pageInfo{hasNextPage}
                edges{favouriteOrder node{id idMal isAdult
                mediaListEntry{progress private score(format:POINT_100) status}
                chapters isFavourite format episodes nextAiringEpisode{episode}
                meanScore startDate{year month day}
                title{english romaji userPreferred} type status(version:2)
                bannerImage coverImage{large}}}}}}}
            """.trimIndent()
            val res = client.executeQuery<GraphQlEnvelope<UserData>>(query)
            val conn = if (anime) res?.data?.user?.favourites?.anime else res?.data?.user?.favourites?.manga
            hasNext = conn?.pageInfo?.hasNextPage == true
            conn?.edges.orEmpty().forEach { edge ->
                edge.node?.let {
                    out.add(it.toDomain().copy(isFav = true, userFavOrder = edge.favouriteOrder))
                }
            }
            page++
        }
        return out
    }

    suspend fun recommendations(): List<Media> {
        val userId = getUserData()?.id ?: return emptyList()
        val map = linkedMapOf<Int, Media>()
        val recQuery = """
            {Page(page:1,perPage:30){recommendations(sort:RATING_DESC,onList:true){
            mediaRecommendation{id idMal isAdult mediaListEntry{progress private score(format:POINT_100) status}
            chapters isFavourite format episodes nextAiringEpisode{episode} popularity meanScore
            title{english romaji userPreferred} type status(version:2) bannerImage coverImage{large}}}}}
        """.trimIndent()
        client.executeQuery<GraphQlEnvelope<PageData>>(recQuery)?.data?.page?.recommendations.orEmpty().forEach { rec ->
            val node = rec.mediaRecommendation ?: return@forEach
            map[node.id] = node.toDomain().copy(relation = node.type)
        }
        for (type in listOf("ANIME", "MANGA")) {
            val planQuery = """
                {MediaListCollection(userId:$userId,type:$type,status:PLANNING,sort:MEDIA_POPULARITY_DESC){
                lists{entries{media{id mediaListEntry{progress private score(format:POINT_100) status}
                idMal type isAdult popularity status(version:2) chapters episodes nextAiringEpisode{episode}
                meanScore isFavourite format bannerImage coverImage{large} title{english romaji userPreferred}}}}}}
            """.trimIndent()
            client.executeQuery<GraphQlEnvelope<MediaListCollectionData>>(planQuery)?.data?.mediaListCollection?.lists.orEmpty()
                .forEach { group ->
                    group.entries.orEmpty().forEach { entry ->
                        val node = entry.media ?: return@forEach
                        if (node.status == "RELEASING" || node.status == "FINISHED") {
                            map[node.id] = node.toDomain().copy(relation = node.type)
                        }
                    }
                }
        }
        return map.values.sortedByDescending { it.meanScore }
    }

    suspend fun getBannerImages(): Pair<String?, String?> =
        bannerImage("ANIME") to bannerImage("MANGA")

    private suspend fun bannerImage(type: String): String? {
        val userId = getUserData()?.id ?: return null
        val cached = cacheStore.load<CachedBannerImage>("banner_$type")
        if (cached != null && !cached.isExpired()) return cached.url
        val query = """
            {MediaListCollection(userId:$userId,type:$type,chunk:1,perChunk:25,sort:[SCORE_DESC,UPDATED_TIME_DESC]){
            lists{entries{media{id bannerImage}}}}}
        """.trimIndent()
        val url = client.executeQuery<GraphQlEnvelope<MediaListCollectionData>>(query)
            ?.data?.mediaListCollection?.lists.orEmpty()
            .flatMap { it.entries.orEmpty() }
            .mapNotNull { it.media?.bannerImage?.takeIf { img -> img.isNotBlank() && img != "null" } }
            .randomOrNull() ?: return null
        cacheStore.save("banner_$type", CachedBannerImage(url, System.currentTimeMillis()))
        return url
    }

    suspend fun getGenresAndTags(): Pair<List<String>, Map<Boolean, List<String>>>? {
        if (cachedGenres != null && cachedTags != null) {
            return cachedGenres!! to cachedTags!!
        }
        val storedGenres = cacheStore.load<List<String>>("genres_list")
        val storedTags = cacheStore.load<Map<Boolean, List<String>>>("tags_map")
        val genres = storedGenres ?: client.executeQuery<GraphQlEnvelope<GenreCollectionData>>(
            "{GenreCollection}",
            force = true,
            useToken = false,
        )?.data?.genreCollection?.also { cacheStore.save("genres_list", it) }

        val tags = storedTags ?: client.executeQuery<GraphQlEnvelope<MediaTagCollectionData>>(
            "{MediaTagCollection{name isAdult}}",
            force = true,
        )?.data?.mediaTagCollection?.let { list ->
            mapOf(
                true to list.filter { it.isAdult == true }.map { it.name },
                false to list.filter { it.isAdult != true }.map { it.name },
            ).also { cacheStore.save("tags_map", it) }
        }

        if (genres != null && tags != null) {
            cachedGenres = genres
            cachedTags = tags
            return genres to tags
        }
        return null
    }

    suspend fun getGenreThumbnail(genre: String): String? {
        val allThumbs = cacheStore.load<MutableMap<String, CachedGenreThumb>>("genre_thumb") ?: mutableMapOf()
        val existing = allThumbs[genre]
        if (existing != null && !existing.isExpired()) return existing.thumbnail

        val query = """
            {Page(perPage:10){media(genre:"$genre",sort:TRENDING_DESC,type:ANIME,countryOfOrigin:"JP"){
            id bannerImage}}}
        """.trimIndent()
        val media = client.executeQuery<GraphQlEnvelope<PageData>>(query, force = true)
            ?.data?.page?.media.orEmpty()
            .firstOrNull { !it.bannerImage.isNullOrBlank() } ?: return null

        allThumbs[genre] = CachedGenreThumb(genre, media.id, media.bannerImage!!, System.currentTimeMillis())
        cacheStore.save("genre_thumb", allThumbs)
        return media.bannerImage
    }

    suspend fun search(
        type: String,
        page: Int = 1,
        perPage: Int = 50,
        search: String? = null,
        sort: String? = null,
        genres: List<String>? = null,
        tags: List<String>? = null,
        format: String? = null,
        isAdult: Boolean = false,
        onList: Boolean? = null,
        excludedGenres: List<String>? = null,
        excludedTags: List<String>? = null,
        seasonYear: Int? = null,
        season: String? = null,
        hd: Boolean = false,
    ): SearchResults? {
        val query = """
            query (${'$'}page:Int=1,${'$'}type:MediaType,${'$'}isAdult:Boolean=false,${'$'}search:String,
            ${'$'}format:[MediaFormat],${'$'}season:MediaSeason,${'$'}seasonYear:Int,${'$'}onList:Boolean,
            ${'$'}genres:[String],${'$'}excludedGenres:[String],${'$'}tags:[String],${'$'}excludedTags:[String],
            ${'$'}sort:[MediaSort]=[POPULARITY_DESC,SCORE_DESC]){
              Page(page:${'$'}page,perPage:$perPage){
                pageInfo{total perPage currentPage lastPage hasNextPage}
                media(type:${'$'}type,season:${'$'}season,format_in:${'$'}format,search:${'$'}search,
                onList:${'$'}onList,seasonYear:${'$'}seasonYear,genre_in:${'$'}genres,genre_not_in:${'$'}excludedGenres,
                tag_in:${'$'}tags,tag_not_in:${'$'}excludedTags,sort:${'$'}sort,isAdult:${'$'}isAdult){
                  id idMal isAdult status chapters episodes nextAiringEpisode{episode}
                  type genres meanScore isFavourite format bannerImage
                  coverImage{large extraLarge}
                  title{english romaji userPreferred}
                  mediaListEntry{progress private score(format:POINT_100) status}
                }
              }
            }
        """.trimIndent()

        val variables = buildJsonObject {
            put("type", type)
            put("page", page)
            put("isAdult", isAdult)
            onList?.let { put("onList", it) }
            seasonYear?.let { put("seasonYear", it) }
            season?.let { put("season", it) }
            search?.takeIf { it.isNotBlank() }?.let { put("search", it) }
            sort?.let { put("sort", it) }
            format?.let { put("format", it.replace(" ", "_")) }
            if (!genres.isNullOrEmpty()) put("genres", JsonArray(genres.map { JsonPrimitive(it) }))
            if (!excludedGenres.isNullOrEmpty()) {
                put("excludedGenres", JsonArray(excludedGenres.map { JsonPrimitive(it.removePrefix("Not ")) }))
            }
            if (!tags.isNullOrEmpty()) put("tags", JsonArray(tags.map { JsonPrimitive(it) }))
            if (!excludedTags.isNullOrEmpty()) {
                put("excludedTags", JsonArray(excludedTags.map { JsonPrimitive(it.removePrefix("Not ")) }))
            }
        }

        val pageData = client.executeQuery<GraphQlEnvelope<PageData>>(query, variables, force = true)?.data?.page ?: return null
        val items = pageData.media.orEmpty().map { apiMedia ->
            apiMedia.toDomain(preferExtraLargeCover = hd).copy(
                relation = if (onList == true) apiMedia.mediaListEntry?.status else null,
            )
        }
        return SearchResults(
            type = type,
            perPage = perPage,
            search = search,
            sort = sort,
            isAdult = isAdult,
            onList = onList,
            genres = genres,
            excludedGenres = excludedGenres,
            tags = tags,
            excludedTags = excludedTags,
            format = format,
            seasonYear = seasonYear,
            season = season,
            results = items,
            page = pageData.pageInfo?.currentPage ?: page,
            hasNextPage = pageData.pageInfo?.hasNextPage == true,
        )
    }

    suspend fun recentlyUpdated(
        smaller: Boolean = true,
        greater: Long = 0L,
        lesser: Long = System.currentTimeMillis() / 1000L - 10_000L,
    ): List<Media> {
        val listOnly = settingsStore.getGeneralSettings().recentlyListOnly
        val adultAllowed = cachedUser?.adult == true

        suspend fun fetchPage(page: Int): ApiPage? {
            val query = """
                {Page(page:$page,perPage:50){pageInfo{hasNextPage total}
                airingSchedules(airingAt_greater:$greater,airingAt_lesser:$lesser,sort:TIME_DESC){
                episode airingAt media{id idMal status chapters episodes nextAiringEpisode{episode}
                isAdult type meanScore isFavourite format bannerImage countryOfOrigin
                coverImage{large} title{english romaji userPreferred}
                mediaListEntry{progress private score(format:POINT_100) status}}}}}
            """.trimIndent()
            return client.executeQuery<GraphQlEnvelope<PageData>>(query, force = true)?.data?.page
        }

        if (smaller) {
            val seen = mutableSetOf<Int>()
            return fetchPage(1)?.airingSchedules.orEmpty().mapNotNull { schedule ->
                val m = schedule.media ?: return@mapNotNull null
                if (!seen.add(m.id)) return@mapNotNull null
                val allowed = if (listOnly) {
                    m.mediaListEntry != null
                } else {
                    m.countryOfOrigin == "JP" && (adultAllowed || m.isAdult != true)
                }
                if (allowed) m.toDomain() else null
            }
        } else {
            val all = mutableListOf<Media>()
            var page = 1
            do {
                val res = fetchPage(page)
                res?.airingSchedules.orEmpty().forEach { schedule ->
                    val m = schedule.media ?: return@forEach
                    if (m.countryOfOrigin == "JP" && (adultAllowed || m.isAdult != true)) {
                        all.add(m.toDomain().copy(relation = "${schedule.episode},${schedule.airingAt}"))
                    }
                }
                val hasNext = res?.pageInfo?.hasNextPage == true
                page++
            } while (hasNext)
            return all.reversed()
        }
    }

    suspend fun getMediaLists(anime: Boolean, userId: Int, sortOrder: String? = null): Map<String, List<Media>> =
        getMediaListsOrNull(anime, userId, sortOrder).orEmpty()

    suspend fun getMediaListsOrNull(anime: Boolean, userId: Int, sortOrder: String? = null): Map<String, List<Media>>? {
        val query = """
            {MediaListCollection(userId:$userId,type:${if (anime) "ANIME" else "MANGA"}){
            lists{name isCustomList entries{status progress private score(format:POINT_100) updatedAt
            media{id idMal isAdult type status chapters episodes nextAiringEpisode{episode}
            bannerImage meanScore isFavourite format coverImage{large} startDate{year month day}
            title{english romaji userPreferred}}}}
            user{id mediaListOptions{rowOrder animeList{sectionOrder} mangaList{sectionOrder}}}}}
        """.trimIndent()
        val res = client.executeQuery<GraphQlEnvelope<MediaListCollectionData>>(query, force = true)?.data?.mediaListCollection
            ?: return null

        val unsorted = linkedMapOf<String, MutableList<Media>>()
        val all = mutableListOf<Media>()
        val seenIds = mutableSetOf<Int>()

        res.lists.orEmpty().forEach { group ->
            val groupName = group.name?.trim('"') ?: return@forEach
            val bucket = unsorted.getOrPut(groupName) { mutableListOf() }
            group.entries.orEmpty().forEach { entry ->
                val apiMedia = entry.media ?: return@forEach
                val media = apiMedia.toDomain().copy(
                    userProgress = entry.progress,
                    isListPrivate = entry.private ?: false,
                    userScore = entry.score?.toInt() ?: 0,
                    userStatus = entry.status,
                    userUpdatedAt = entry.updatedAt,
                )
                bucket.add(media)
                if (seenIds.add(media.id)) all.add(media)
            }
        }

        val options = res.user?.mediaListOptions
        val order = (if (anime) options?.animeList?.sectionOrder else options?.mangaList?.sectionOrder).orEmpty()
        val sorted = linkedMapOf<String, MutableList<Media>>()
        order.forEach { key -> unsorted[key]?.let { sorted[key] = it } }
        unsorted.forEach { (k, v) -> if (!sorted.containsKey(k)) sorted[k] = v }

        val favs = runCatching { favMedia(anime) }.getOrDefault(emptyList())
            .sortedBy { it.userFavOrder }
            .toMutableList()
        if (favs.isNotEmpty()) sorted["Favourites"] = favs
        sorted["All"] = all

        val activeSort = sortOrder ?: options?.rowOrder
        val titleLang = runCatching { settingsStore.getGeneralSettings().titleLanguage }
            .getOrDefault(app.shenryu.core.storage.TitleLanguage.ENGLISH)
        sorted.forEach { (_, list) ->
            when (activeSort) {
                "score" -> list.sortWith(compareByDescending<Media> { it.userScore }.thenByDescending { it.meanScore })
                "title" -> list.sortBy { it.displayTitle(titleLang).lowercase() }
                "updatedAt" -> list.sortByDescending { it.userUpdatedAt ?: 0L }
                "release" -> list.sortByDescending { it.startDate }
                "id" -> list.sortBy { it.id }
            }
        }
        return sorted
    }

    suspend fun getCharacterDetails(id: Int): Character? {
        val query = """
            {Character(id:$id){id name{full native userPreferred} image{large medium} age gender description
            dateOfBirth{year month day}
            media(page:1,sort:[POPULARITY_DESC,SCORE_DESC]){edges{characterRole node{id idMal isAdult status chapters episodes
            nextAiringEpisode{episode} type meanScore isFavourite format bannerImage coverImage{large}
            title{english romaji userPreferred} mediaListEntry{progress private score(format:POINT_100) status}}}}}}
        """.trimIndent()
        val c = client.executeQuery<GraphQlEnvelope<CharacterData>>(query, force = true)?.data?.character ?: return null
        val roles = c.media?.edges.orEmpty().mapNotNull { edge ->
            edge.node?.toDomain()?.copy(relation = edge.characterRole)
        }
        return Character(
            id = c.id,
            name = c.name?.userPreferred ?: c.name?.full,
            image = c.image?.large ?: c.image?.medium,
            age = c.age,
            gender = c.gender,
            description = c.description,
            dateOfBirth = c.dateOfBirth,
            roles = roles,
        )
    }

    suspend fun getStudioDetails(id: Int): Studio? {
        var page = 1
        var hasNext = true
        var name = ""
        val yearMedia = linkedMapOf<String, MutableList<Media>>()
        while (hasNext) {
            val query = """
                {Studio(id:$id){id name media(page:$page,sort:START_DATE_DESC){
                pageInfo{hasNextPage}
                edges{node{id idMal isAdult status chapters episodes nextAiringEpisode{episode}
                type meanScore startDate{year} isFavourite format bannerImage coverImage{large}
                title{english romaji userPreferred} mediaListEntry{progress private score(format:POINT_100) status}}}}}}
            """.trimIndent()
            val studio = client.executeQuery<GraphQlEnvelope<StudioData>>(query, force = true)?.data?.studio ?: break
            if (name.isEmpty()) name = studio.name.orEmpty()
            studio.media?.edges.orEmpty().forEach { edge ->
                val node = edge.node ?: return@forEach
                val title = if (node.status == "CANCELLED") "CANCELLED" else (node.startDate?.year?.toString() ?: "TBA")
                yearMedia.getOrPut(title) { mutableListOf() }.add(node.toDomain())
            }
            hasNext = studio.media?.pageInfo?.hasNextPage == true
            page++
        }
        return if (yearMedia.isEmpty() && name.isEmpty()) null else Studio(id.toString(), name, yearMedia)
    }

    suspend fun getAuthorDetails(id: Int): Author? {
        var page = 1
        var hasNext = true
        var name = ""
        val yearMedia = linkedMapOf<String, MutableList<Media>>()
        while (hasNext) {
            val query = """
                {Staff(id:$id){id name{userPreferred} staffMedia(page:$page,sort:START_DATE_DESC){
                pageInfo{hasNextPage}
                edges{staffRole node{id idMal isAdult status chapters episodes nextAiringEpisode{episode}
                type meanScore startDate{year} isFavourite format bannerImage coverImage{large}
                title{english romaji userPreferred} mediaListEntry{progress private score(format:POINT_100) status}}}}}}
            """.trimIndent()
            val staff = client.executeQuery<GraphQlEnvelope<StaffData>>(query, force = true)?.data?.staff ?: break
            if (name.isEmpty()) name = staff.name?.userPreferred.orEmpty()
            staff.staffMedia?.edges.orEmpty().forEach { edge ->
                val node = edge.node ?: return@forEach
                val title = if (node.status == "CANCELLED") "CANCELLED" else (node.startDate?.year?.toString() ?: "TBA")
                yearMedia.getOrPut(title) { mutableListOf() }.add(node.toDomain().copy(relation = edge.staffRole))
            }
            hasNext = staff.staffMedia?.pageInfo?.hasNextPage == true
            page++
        }
        return if (yearMedia.isEmpty() && name.isEmpty()) null else Author(id.toString(), name, yearMedia)
    }
}
