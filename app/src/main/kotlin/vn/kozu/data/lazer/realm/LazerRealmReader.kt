package vn.kozu.data.lazer.realm

import android.content.Context
import android.util.Log
import io.realm.kotlin.internal.RealmInitializer
import io.realm.kotlin.internal.interop.Link
import io.realm.kotlin.internal.interop.PropertyKey
import io.realm.kotlin.internal.interop.RealmInterop
import io.realm.kotlin.internal.interop.RealmObjectPointer
import io.realm.kotlin.internal.interop.RealmPointer
import io.realm.kotlin.internal.interop.RealmSchedulerPointer
import io.realm.kotlin.internal.interop.SchemaMode
import io.realm.kotlin.internal.interop.ValueType
import io.realm.kotlin.internal.interop.getterScope
import io.realm.kotlin.internal.interop.inputScope
import io.realm.kotlin.internal.interop.use
import java.io.File
import vn.kozu.data.lazer.LazerAccessException
import vn.kozu.data.lazer.LazerAccessProblem
import vn.kozu.data.lazer.LazerCollection
import vn.kozu.data.lazer.LazerLibraryData
import vn.kozu.data.lazer.LazerLibrarySet

internal class LazerRealmReader {
    private data class OpenedRealm(
        val realm: RealmPointer,
        val scheduler: RealmSchedulerPointer,
    )

    private class ClassMeta(
        val key: io.realm.kotlin.internal.interop.ClassKey,
        val properties: Map<String, PropertyKey>,
    )

    fun read(database: File): LazerLibraryData {
        if (!database.isFile || !database.canRead()) {
            throw LazerAccessException(
                LazerAccessProblem.DATABASE,
                "Copied Realm file is missing or unreadable",
            )
        }
        Log.i(TAG, "read:start bytes=${database.length()}")
        val opened = open(database)
        try {
            Log.i(TAG, "read:realm-opened scheduler=retained")
            val data = readAll(opened.realm)
            Log.i(
                TAG,
                "read:complete beatmapSets=${data.sets.size} collections=${data.collections.size}",
            )
            return data
        } catch (e: LazerAccessException) {
            Log.e(TAG, "read:failed problem=${e.problem}", e)
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "read:failed while parsing copied Realm", e)
            throw LazerAccessException(LazerAccessProblem.DATABASE, e.message, e)
        } finally {
            try {
                Log.i(TAG, "cleanup:closing Realm")
                RealmInterop.realm_close(opened.realm)
                Log.i(TAG, "cleanup:Realm closed")
            } catch (closeError: Throwable) {
                Log.w(TAG, "realm_close failed", closeError)
            } finally {
                try {
                    opened.realm.release()
                } catch (releaseError: Throwable) {
                    Log.w(TAG, "realm pointer release failed", releaseError)
                } finally {
                    try {

                        opened.scheduler.release()
                    } catch (releaseError: Throwable) {
                        Log.w(TAG, "realm scheduler release failed", releaseError)
                    }
                }
            }
        }
    }

    private fun open(database: File): OpenedRealm {
        val mode = SchemaMode.RLM_SCHEMA_MODE_ADDITIVE_DISCOVERED
        val config = RealmInterop.realm_config_new()
        var scheduler: RealmSchedulerPointer? = null
        var openedRealm: RealmPointer? = null
        var schedulerTransferred = false
        try {
            Log.i(TAG, "open:trying schemaMode=$mode bytes=${database.length()}")
            RealmInterop.realm_config_set_path(config, database.absolutePath)
            RealmInterop.realm_config_set_schema_mode(config, mode)

            val activeScheduler = RealmInterop.realm_create_scheduler()
            scheduler = activeScheduler

            val realmPointer = RealmInterop.realm_open(config, activeScheduler).first
            openedRealm = realmPointer
            Log.i(TAG, "open:success schemaMode=$mode")

            val opened = OpenedRealm(realmPointer, activeScheduler)
            schedulerTransferred = true
            return opened
        } catch (error: Throwable) {
            Log.e(TAG, "open:failed schemaMode=$mode", error)
            throw LazerAccessException(
                LazerAccessProblem.DATABASE,
                "Realm could not open the copied database with additive schema discovery: ${error.message}",
                error,
            )
        } finally {

            runCatching { config.release() }
                .onFailure { Log.w(TAG, "failed config pointer release", it) }
            if (!schedulerTransferred) {
                openedRealm?.let { realm ->
                    runCatching { RealmInterop.realm_close(realm) }
                        .onFailure { Log.w(TAG, "failed Realm cleanup after open error", it) }
                    runCatching { realm.release() }
                        .onFailure {
                            Log.w(TAG, "failed Realm pointer cleanup after open error", it)
                        }
                }
                runCatching { scheduler?.release() }
                    .onFailure { Log.w(TAG, "failed scheduler pointer release", it) }
            }
        }
    }

    private fun readAll(realm: RealmPointer): LazerLibraryData {
        val sets =
            meta(realm, "BeatmapSet", "BeatmapSetInfo")
                ?: throw LazerAccessException(
                    LazerAccessProblem.NOT_LAZER,
                    "Realm does not contain BeatmapSet",
                )
        val beatmaps = meta(realm, "Beatmap", "BeatmapInfo")
        val metadata = meta(realm, "BeatmapMetadata")
        val rulesets = meta(realm, "Ruleset", "RulesetInfo")
        val usages = meta(realm, "RealmNamedFileUsage")
        val files = meta(realm, "File", "RealmFile")
        val users = meta(realm, "RealmUser")
        val collections = meta(realm, "BeatmapCollection")
        val byMd5 = HashMap<String, Int>()
        val output = ArrayList<LazerLibrarySet>()

        queryResults(realm, sets.key).use { results ->
            val count = checkedCount(RealmInterop.realm_results_count(results), "BeatmapSet")
            Log.i(TAG, "read:beatmapSetCount=$count")
            for (index in 0 until count) {
                if (index == 0 || (index + 1) % LOG_INTERVAL == 0) {
                    Log.d(TAG, "read:processing beatmapSet=${index + 1}/$count")
                }
                val objectLink = resultLink(results, index.toLong())
                val parsed =
                    RealmInterop.realm_get_object(realm, objectLink).use { set ->
                        readSet(
                            realm = realm,
                            set = set,
                            sets = sets,
                            beatmaps = beatmaps,
                            metadata = metadata,
                            rulesets = rulesets,
                            usages = usages,
                            files = files,
                            users = users,
                            position = output.size,
                            byMd5 = byMd5,
                        )
                    }
                if (parsed != null) output += parsed
            }
        }

        return LazerLibraryData(output, readCollections(realm, collections, output, byMd5))
    }

    private fun readSet(
        realm: RealmPointer,
        set: RealmObjectPointer,
        sets: ClassMeta,
        beatmaps: ClassMeta?,
        metadata: ClassMeta?,
        rulesets: ClassMeta?,
        usages: ClassMeta?,
        files: ClassMeta?,
        users: ClassMeta?,
        position: Int,
        byMd5: MutableMap<String, Int>,
    ): LazerLibrarySet? {
        if (bool(set, sets, "DeletePending") || bool(set, sets, "Protected")) return null

        val fileMap = LinkedHashMap<String, String>()
        if (usages != null) {
            for (usageLink in listLinks(set, sets, "Files")) {
                RealmInterop.realm_get_object(realm, usageLink).use { usage ->
                    val name = string(usage, usages, "Filename")
                    val fileLink = link(usage, usages, "File")
                    val hash =
                        if (fileLink != null && files != null) {
                            RealmInterop.realm_get_object(realm, fileLink).use { file ->
                                string(file, files, "Hash")
                            }
                        } else {
                            ""
                        }
                    if (name.isNotBlank() && hash.isNotBlank()) fileMap[name] = hash
                }
            }
        }
        if (fileMap.isEmpty()) return null

        val difficultyLinks =
            if (beatmaps != null) listLinks(set, sets, "Beatmaps") else emptyList()
        val modes = LinkedHashSet<Int>()
        var title = ""
        var titleUnicode = ""
        var artist = ""
        var artistUnicode = ""
        var author = ""
        var source = ""
        var tags = ""
        var stars = 0.0

        for (difficultyLink in difficultyLinks) {
            RealmInterop.realm_get_object(realm, difficultyLink).use { difficulty ->
                if (beatmaps != null) {
                    stars = maxOf(stars, double(difficulty, beatmaps, "StarRating"))
                    val md5 = string(difficulty, beatmaps, "MD5Hash")
                    if (md5.isNotBlank()) byMd5[md5.lowercase()] = position
                }

                if (beatmaps != null && rulesets != null) {
                    val rulesetLink = link(difficulty, beatmaps, "Ruleset")
                    if (rulesetLink != null) {
                        RealmInterop.realm_get_object(realm, rulesetLink).use { ruleset ->
                            val mode = long(ruleset, rulesets, "OnlineID", -1L)
                            if (mode in 0L..3L) modes += mode.toInt()
                        }
                    }
                }

                if (
                    (title.isNotBlank() && artist.isNotBlank()) ||
                        beatmaps == null ||
                        metadata == null
                ) {
                    return@use
                }
                val metadataLink = link(difficulty, beatmaps, "Metadata")
                if (metadataLink != null) {
                    RealmInterop.realm_get_object(realm, metadataLink).use { data ->
                        title = title.ifBlank { string(data, metadata, "Title") }
                        titleUnicode = titleUnicode.ifBlank {
                            string(data, metadata, "TitleUnicode")
                        }
                        artist = artist.ifBlank { string(data, metadata, "Artist") }
                        artistUnicode = artistUnicode.ifBlank {
                            string(data, metadata, "ArtistUnicode")
                        }
                        source = source.ifBlank { string(data, metadata, "Source") }
                        tags = tags.ifBlank { string(data, metadata, "Tags") }
                        if (author.isBlank()) author = authorOf(realm, data, metadata, users)
                    }
                }
            }
        }

        return LazerLibrarySet(
            key = "$position:${string(set, sets, "Hash")}",
            onlineId = long(set, sets, "OnlineID", -1L),
            title = title,
            titleUnicode = titleUnicode,
            artist = artist,
            artistUnicode = artistUnicode,
            author = author,
            source = source,
            tags = tags,
            rulesets = modes,
            difficulties = difficultyLinks.size,
            files = fileMap,
            status = long(set, sets, "Status", -3L).toInt(),
            addedAt = timestampMillis(set, sets, "DateAdded"),
            stars = stars,
        )
    }

    private fun readCollections(
        realm: RealmPointer,
        collections: ClassMeta?,
        sets: List<LazerLibrarySet>,
        byMd5: Map<String, Int>,
    ): List<LazerCollection> {
        if (collections == null) return emptyList()
        val output = ArrayList<LazerCollection>()
        queryResults(realm, collections.key).use { results ->
            val count = checkedCount(RealmInterop.realm_results_count(results), "BeatmapCollection")
            Log.i(TAG, "read:collectionCount=$count")
            for (index in 0 until count) {
                if (index == 0 || (index + 1) % LOG_INTERVAL == 0) {
                    Log.d(TAG, "read:processing collection=${index + 1}/$count")
                }
                val objectLink = resultLink(results, index.toLong())
                RealmInterop.realm_get_object(realm, objectLink).use { collection ->
                    val name =
                        string(collection, collections, "Name").ifBlank {
                            "Collection ${index + 1}"
                        }
                    val members = LinkedHashSet<Int>()
                    for (md5 in listStrings(collection, collections, "BeatmapMD5Hashes")) {
                        byMd5[md5.lowercase()]?.let(members::add)
                    }
                    if (members.isNotEmpty())
                        output += LazerCollection(name, members.map { sets[it] })
                }
            }
        }
        return output
    }

    private fun queryResults(
        realm: RealmPointer,
        classKey: io.realm.kotlin.internal.interop.ClassKey,
    ): io.realm.kotlin.internal.interop.RealmResultsPointer = inputScope {
        val query =
            RealmInterop.realm_query_parse(
                realm,
                classKey,
                "TRUEPREDICATE",
                queryArgsOf(emptyList()),
            )
        query.use { RealmInterop.realm_query_find_all(it) }
    }

    private fun resultLink(
        results: io.realm.kotlin.internal.interop.RealmResultsPointer,
        index: Long,
    ): Link = with(RealmInterop) { getterScope { realm_results_get(results, index).getLink() } }

    private fun meta(
        realm: RealmPointer,
        vararg names: String,
    ): ClassMeta? {
        val key =
            names.firstNotNullOfOrNull { RealmInterop.realm_find_class(realm, it) } ?: return null
        val info = RealmInterop.realm_get_class(realm, key)
        val properties =
            RealmInterop.realm_get_class_properties(
                realm,
                key,
                info.numProperties + info.numComputedProperties,
            )
        return ClassMeta(key, properties.associate { it.name to it.key })
    }

    private fun authorOf(
        realm: RealmPointer,
        data: RealmObjectPointer,
        metadata: ClassMeta,
        users: ClassMeta?,
    ): String {
        val key = metadata.properties["Author"] ?: return ""
        return when (val value = scalar(data, key)) {
            is String -> {
                value
            }

            is Link -> {
                if (users != null) {
                    RealmInterop.realm_get_object(realm, value).use { user ->
                        string(user, users, "Username")
                    }
                } else {
                    ""
                }
            }

            else -> {
                ""
            }
        }
    }

    private fun scalar(
        obj: RealmObjectPointer,
        key: PropertyKey,
    ): Any? =
        with(RealmInterop) {
            getterScope {
                val value = realm_get_value(obj, key)
                when (value.getType()) {
                    ValueType.RLM_TYPE_INT -> value.getLong()
                    ValueType.RLM_TYPE_BOOL -> value.getBoolean()
                    ValueType.RLM_TYPE_STRING -> value.getString()
                    ValueType.RLM_TYPE_LINK -> value.getLink()
                    ValueType.RLM_TYPE_DOUBLE -> value.getDouble()
                    ValueType.RLM_TYPE_TIMESTAMP -> TimestampSeconds(value.getTimestamp().seconds)
                    else -> null
                }
            }
        }

    private fun string(
        obj: RealmObjectPointer,
        meta: ClassMeta,
        name: String,
    ): String {
        val key = meta.properties[name] ?: return ""
        return scalar(obj, key) as? String ?: ""
    }

    private fun long(
        obj: RealmObjectPointer,
        meta: ClassMeta,
        name: String,
        default: Long,
    ): Long {
        val key = meta.properties[name] ?: return default
        return scalar(obj, key) as? Long ?: default
    }

    private class TimestampSeconds(
        val seconds: Long,
    )

    private fun double(
        obj: RealmObjectPointer,
        meta: ClassMeta,
        name: String,
    ): Double {
        val key = meta.properties[name] ?: return 0.0
        return scalar(obj, key) as? Double ?: 0.0
    }

    private fun timestampMillis(
        obj: RealmObjectPointer,
        meta: ClassMeta,
        name: String,
    ): Long {
        val key = meta.properties[name] ?: return 0L
        return (scalar(obj, key) as? TimestampSeconds)?.seconds?.times(1000L) ?: 0L
    }

    private fun listStrings(
        obj: RealmObjectPointer,
        meta: ClassMeta,
        name: String,
    ): List<String> {
        val key = meta.properties[name] ?: return emptyList()
        return RealmInterop.realm_get_list(obj, key).use { list ->
            val size = checkedCount(RealmInterop.realm_list_size(list), "$name")
            val values = ArrayList<String>(size)
            for (position in 0 until size) {
                val text =
                    with(RealmInterop) {
                        getterScope {
                            val value = realm_list_get(list, position.toLong())
                            if (value.getType() == ValueType.RLM_TYPE_STRING) value.getString()
                            else ""
                        }
                    }
                if (text.isNotBlank()) values += text
            }
            values
        }
    }

    private fun bool(
        obj: RealmObjectPointer,
        meta: ClassMeta,
        name: String,
    ): Boolean {
        val key = meta.properties[name] ?: return false
        return scalar(obj, key) as? Boolean ?: false
    }

    private fun link(
        obj: RealmObjectPointer,
        meta: ClassMeta,
        name: String,
    ): Link? {
        val key = meta.properties[name] ?: return null
        return scalar(obj, key) as? Link
    }

    private fun listLinks(
        obj: RealmObjectPointer,
        meta: ClassMeta,
        name: String,
    ): List<Link> {
        val key = meta.properties[name] ?: return emptyList()
        return RealmInterop.realm_get_list(obj, key).use { list ->
            val size = checkedCount(RealmInterop.realm_list_size(list), "$name")
            val links = ArrayList<Link>(size)
            for (position in 0 until size) {
                links +=
                    with(RealmInterop) {
                        getterScope { realm_list_get(list, position.toLong()).getLink() }
                    }
            }
            links
        }
    }

    private fun checkedCount(
        count: Long,
        description: String,
    ): Int {
        if (count < 0L || count > MAX_NATIVE_ITEMS) {
            throw LazerAccessException(
                LazerAccessProblem.DATABASE,
                "Invalid $description count reported by Realm: $count",
            )
        }
        return count.toInt()
    }

    companion object {
        private const val TAG = "KozuRealm"
        private const val MAX_NATIVE_ITEMS = 500_000L
        private const val LOG_INTERVAL = 100

        @Volatile private var initialized = false

        @Synchronized
        fun ensureLoaded(context: Context) {
            if (initialized) return
            Log.i(TAG, "initialize:loading Realm native libraries")
            RealmInitializer().create(context.applicationContext)
            val version = RealmInterop.realm_get_library_version()
            Log.i(TAG, "initialize:Realm native library version=$version")
            initialized = true
        }
    }
}
