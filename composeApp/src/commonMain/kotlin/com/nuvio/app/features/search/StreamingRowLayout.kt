package com.nuvio.app.features.search

import com.nuvio.app.features.home.HomeRowStyle
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The rows of a tag page (a streaming service or any other discovery tag), in their default order.
 * [ServiceCollections] is a slot: it expands to the service's own rows (Marvel, Pixar…) and takes
 * no space on a page that has none, so one order works for every service.
 */
internal enum class StreamingRowId {
    Top10Shows, Top10Movies,
    OriginalsShows, OriginalsMovies,
    ServiceCollections,
    PopularShows, PopularMovies,
    TopRatedShows, TopRatedMovies,
    NewShows, NewMovies,
}

internal fun SearchShelfKey.rowId(): StreamingRowId = when (sort) {
    SearchShelfSort.Originals -> if (television) StreamingRowId.OriginalsShows else StreamingRowId.OriginalsMovies
    SearchShelfSort.Popular -> if (television) StreamingRowId.PopularShows else StreamingRowId.PopularMovies
    SearchShelfSort.TopRated -> if (television) StreamingRowId.TopRatedShows else StreamingRowId.TopRatedMovies
    SearchShelfSort.New -> if (television) StreamingRowId.NewShows else StreamingRowId.NewMovies
}

/** A combined movies-and-shows chart sits where the shows chart would. */
internal fun SearchTopTenCatalog.rowId(): StreamingRowId =
    if (television == false) StreamingRowId.Top10Movies else StreamingRowId.Top10Shows

/**
 * The user's row order, hidden rows and Row styles, shared by every tag page. [styles] holds the
 * styles that differ from a row's default ([defaultStyle]), by [StreamingRowId] name, or by
 * [collectionStyleKey] for one of a service's own rows.
 */
internal data class StreamingRowLayout(
    val order: List<StreamingRowId> = StreamingRowId.entries,
    val hidden: Set<StreamingRowId> = emptySet(),
    val styles: Map<String, String> = emptyMap(),
) {
    val visibleOrder: List<StreamingRowId> get() = order.filterNot(hidden::contains)

    fun styleOf(key: String): HomeRowStyle =
        styles[key]?.let(HomeRowStyle::fromId) ?: defaultStyle(key)

    fun withStyle(key: String, style: HomeRowStyle): StreamingRowLayout =
        copy(styles = if (style == defaultStyle(key)) styles - key else styles + (key to style.id))

    /**
     * [visible] is the rows a page showed, in their new order; they take back the same places in
     * [order] among themselves, so rows the page didn't show (hidden, or one this service lacks) stay put.
     */
    fun withVisibleOrder(visible: List<StreamingRowId>): StreamingRowLayout {
        val moved = visible.distinct().filter { it in order }
        if (moved.size < 2) return this
        val slots = moved.toHashSet()
        val queue = ArrayDeque(moved)
        return copy(order = order.map { if (it in slots) queue.removeFirst() else it })
    }

    fun moved(from: Int, to: Int): StreamingRowLayout {
        if (from == to || from !in order.indices || to !in order.indices) return this
        return copy(order = order.toMutableList().apply { add(to, removeAt(from)) })
    }

    fun withHidden(id: StreamingRowId, isHidden: Boolean): StreamingRowLayout =
        copy(hidden = if (isHidden) hidden + id else hidden - id)

    fun encode(): String = json.encodeToString(Stored.serializer(), Stored(order.map { it.name }, hidden.map { it.name }, styles))

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** A service's own row (Marvel, Pixar…): it has a style of its own, kept by its catalog key. */
        fun collectionStyleKey(sectionKey: String): String = "collection:$sectionKey"

        /** Top 10 shows as Numbered ranking (Large, as before row styles); every other row as Automatic. */
        fun defaultStyle(key: String): HomeRowStyle = when (key) {
            StreamingRowId.Top10Shows.name, StreamingRowId.Top10Movies.name -> HomeRowStyle.NumberedRanking
            else -> HomeRowStyle.Automatic
        }

        @Serializable
        private data class Stored(
            val order: List<String> = emptyList(),
            val hidden: List<String> = emptyList(),
            val styles: Map<String, String> = emptyMap(),
        )

        /**
         * Ids this build doesn't know are dropped; rows added since the layout was saved are
         * inserted after the row that precedes them by default, so they never go missing.
         */
        fun decode(payload: String?): StreamingRowLayout {
            val stored = payload?.takeIf { it.isNotBlank() }
                ?.let { runCatching { json.decodeFromString(Stored.serializer(), it) }.getOrNull() }
                ?: return StreamingRowLayout()
            val byName = StreamingRowId.entries.associateBy { it.name }
            val order = stored.order.mapNotNull(byName::get).distinct().toMutableList()
            StreamingRowId.entries.forEachIndexed { index, id ->
                if (id in order) return@forEachIndexed
                val previous = StreamingRowId.entries.take(index).lastOrNull { it in order }
                order.add(if (previous == null) 0 else order.indexOf(previous) + 1, id)
            }
            return StreamingRowLayout(order, stored.hidden.mapNotNull(byName::get).toSet(), stored.styles)
        }
    }
}

/** Profile-scoped, device-local row layout. */
internal object StreamingRowLayoutRepository {
    private val _layout = MutableStateFlow(StreamingRowLayout())
    val layout: StateFlow<StreamingRowLayout> = _layout.asStateFlow()
    private var loaded = false

    fun ensureLoaded() {
        if (loaded) return
        loaded = true
        _layout.value = StreamingRowLayout.decode(SearchPreferencesStorage.loadTagRowLayout())
    }

    fun onProfileChanged() {
        loaded = false
        ensureLoaded()
    }

    fun moveByIndex(from: Int, to: Int) = update { it.moved(from, to) }

    fun setHidden(id: StreamingRowId, hidden: Boolean) = update { it.withHidden(id, hidden) }

    fun setStyle(key: String, style: HomeRowStyle) = update { it.withStyle(key, style) }

    fun applyVisibleOrder(visible: List<StreamingRowId>) = update { it.withVisibleOrder(visible) }

    fun reset() = update { StreamingRowLayout() }

    private fun update(change: (StreamingRowLayout) -> StreamingRowLayout) {
        ensureLoaded()
        val next = change(_layout.value)
        if (next == _layout.value) return
        _layout.value = next
        SearchPreferencesStorage.saveTagRowLayout(next.encode())
    }
}
