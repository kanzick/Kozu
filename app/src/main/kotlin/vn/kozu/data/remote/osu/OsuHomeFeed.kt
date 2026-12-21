package vn.kozu.data.remote.osu

import java.time.OffsetDateTime

data class OsuFriend(
    val id: Long,
    val username: String,
    val avatarUrl: String?,
    val online: Boolean,
    val lastVisitMillis: Long,
) {
    val url: String
        get() = "https://osu.ppy.sh/users/$id"
}

/** Live data for the home page: the signed-in user's friends. */
class OsuHomeFeed(private val api: OsuApi, private val auth: OsuAuth) {
    /** Empty when signed out, or when the stored login predates the `friends.read` scope. */
    suspend fun friends(): List<OsuFriend> {
        val token = auth.userBearer()?.takeIf { it.isNotBlank() } ?: return emptyList()
        return runCatching { api.friends("Bearer $token") }
            .getOrDefault(emptyList())
            .mapNotNull { relation ->
                val user = relation.target ?: return@mapNotNull null
                val name = user.username?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                OsuFriend(
                    id = user.id.takeIf { it > 0 } ?: relation.targetId,
                    username = name,
                    avatarUrl = user.avatarUrl,
                    online = user.isOnline,
                    lastVisitMillis = parseMillis(user.lastVisit),
                )
            }
            .sortedWith(compareByDescending<OsuFriend> { it.online }.thenByDescending { it.lastVisitMillis })
    }

    private fun parseMillis(value: String?): Long =
        value?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() } ?: 0L

}
