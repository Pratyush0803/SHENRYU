package app.shenryu.data.anilist

import app.shenryu.core.model.FuzzyDate
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class AnilistMutations(private val client: AnilistClient) {

    suspend fun toggleFav(isAnime: Boolean, id: Int): Boolean {
        val query = """
            mutation(${'$'}animeId:Int,${'$'}mangaId:Int){
              ToggleFavourite(animeId:${'$'}animeId,mangaId:${'$'}mangaId){
                anime{edges{id}} manga{edges{id}}
              }
            }
        """.trimIndent()
        val vars = buildJsonObject {
            if (isAnime) put("animeId", id) else put("mangaId", id)
        }
        val data = client.executeQuery<JsonObject>(query, vars)?.get("data") as? JsonObject ?: return false
        val result = data["ToggleFavourite"] as? JsonObject ?: return false
        return result.isNotEmpty()
    }

    suspend fun editList(
        mediaId: Int,
        progress: Int? = null,
        score: Int? = null,
        repeat: Int? = null,
        notes: String? = null,
        status: String? = null,
        private: Boolean? = null,
        startedAt: FuzzyDate? = null,
        completedAt: FuzzyDate? = null,
        customLists: List<String>? = null,
    ): Boolean {
        val startDefault = if (startedAt != null && !startedAt.isEmpty()) "=${startedAt.toVariableString()}" else ""
        val endDefault = if (completedAt != null && !completedAt.isEmpty()) "=${completedAt.toVariableString()}" else ""
        val query = """
            mutation(${'$'}mediaID:Int,${'$'}progress:Int,${'$'}private:Boolean,${'$'}repeat:Int,
            ${'$'}notes:String,${'$'}customLists:[String],${'$'}scoreRaw:Int,${'$'}status:MediaListStatus,
            ${'$'}start:FuzzyDateInput$startDefault,${'$'}completed:FuzzyDateInput$endDefault){
              SaveMediaListEntry(mediaId:${'$'}mediaID,progress:${'$'}progress,repeat:${'$'}repeat,
              notes:${'$'}notes,private:${'$'}private,scoreRaw:${'$'}scoreRaw,status:${'$'}status,
              startedAt:${'$'}start,completedAt:${'$'}completed,customLists:${'$'}customLists){
                id score(format:POINT_10_DECIMAL) startedAt{year month day} completedAt{year month day}
              }
            }
        """.trimIndent()

        val vars = buildJsonObject {
            put("mediaID", mediaId)
            private?.let { put("private", it) }
            progress?.let { put("progress", it) }
            score?.let { put("scoreRaw", it) }
            repeat?.let { put("repeat", it) }
            notes?.let { put("notes", it) }
            status?.let { put("status", it) }
            customLists?.let { list -> put("customLists", JsonArray(list.map { JsonPrimitive(it) })) }
        }
        val data = client.executeQuery<JsonObject>(query, vars)?.get("data") as? JsonObject ?: return false
        val result = data["SaveMediaListEntry"] as? JsonObject ?: return false
        return (result["id"]?.toString()?.toIntOrNull() ?: 0) > 0
    }

    suspend fun deleteList(listId: Int): Boolean {
        val query = "mutation(${'$'}id:Int){DeleteMediaListEntry(id:${'$'}id){deleted}}"
        val vars = buildJsonObject { put("id", listId) }
        val data = client.executeQuery<JsonObject>(query, vars)?.get("data") as? JsonObject ?: return false
        val result = data["DeleteMediaListEntry"] as? JsonObject ?: return false
        return result["deleted"] == JsonPrimitive(true)
    }
}
